#!/usr/bin/env python3
"""Build the large Eco intent dataset.

Output (default `data/intent`):
  train.jsonl, val.jsonl, test_clean.jsonl, test_asr.jsonl,
  test_numbers.jsonl, test_multi.jsonl, test_context.jsonl,
  labels.json, dataset_stats.json, dataset_card.md

Run from the repository root:
  python3 -m tools.intent.dataset.build_dataset --quick
  python3 -m tools.intent.dataset.build_dataset
"""
from __future__ import annotations

import argparse
import hashlib
import json
import random
import re
import unicodedata
from collections import Counter, defaultdict
from pathlib import Path

from .common import CRITICAL, LABELS, Sample, amount_variants, spanish_number
from .generators import DEFAULT_TARGET, GENERATORS, TOOL_TARGETS
from .hard_negatives import make_hard
from .heldout import HELDOUT
from .noise import augment, light_asr, number_asr, phonetic_asr


def normalize_key(text: str) -> str:
    text = unicodedata.normalize("NFD", text)
    text = "".join(ch for ch in text if not unicodedata.combining(ch))
    text = text.lower()
    text = re.sub(r"[^a-z0-9ñ ]+", " ", text)
    return re.sub(r"\s+", " ", text).strip()


def collect(gen, target: int, rng: random.Random) -> list[Sample]:
    seen = set()
    out: list[Sample] = []
    attempts = 0
    limit = max(target * 40, 2000)
    while len(out) < target and attempts < limit:
        attempts += 1
        sample = gen(rng)
        key = normalize_key(sample.text)
        if not key or key in seen:
            continue
        seen.add(key)
        out.append(sample)
    if len(out) < target:
        print(f"  warning: only {len(out)}/{target} unique base samples")
    return out


def template_key(sample: Sample) -> str:
    text = sample.text
    for key, value in sample.slots.items():
        if isinstance(value, str):
            text = text.replace(value, "{" + key + "}")
        elif isinstance(value, bool):
            continue
        elif isinstance(value, (int, float)):
            number = int(value)
            for form in amount_variants(number) + [str(number)]:
                text = text.replace(form, "{" + key + "}")
    text = re.sub(r"\d+", "{n}", text)
    return normalize_key(text)


def split_by_template(items: list[Sample], rng: random.Random):
    groups: dict[str, list[Sample]] = defaultdict(list)
    for item in items:
        groups[template_key(item)].append(item)
    keys = list(groups)
    rng.shuffle(keys)
    if len(keys) <= 2:
        # Too few templates: keep at least one for train and one for test.
        train = groups[keys[0]] if keys else []
        test = groups[keys[1 % len(keys)]] if len(keys) > 1 else []
        return train, test, []
    n_test = max(1, int(len(keys) * 0.12))
    n_val = max(1, int(len(keys) * 0.12))
    test_keys = keys[:n_test]
    val_keys = keys[n_test:n_test + n_val]
    train_keys = keys[n_test + n_val:]
    flatten = lambda selected: [sample for key in selected for sample in groups[key]]
    return flatten(train_keys), flatten(test_keys), flatten(val_keys)


def row(sample: Sample, text: str, source: str, base_id: str, split: str) -> dict:
    return {
        "id": f"{base_id}-{hashlib.sha1((text + source).encode('utf-8')).hexdigest()[:8]}",
        "text": text,
        "label": sample.label,
        "label_id": LABELS.index(sample.label),
        "slots": sample.slots,
        "source": source,
        "base_id": base_id,
        "split": split,
    }


def add_unique(target: list[dict], seen: set[tuple[str, str]], item: dict) -> None:
    key = (normalize_key(item["text"]), item["label"])
    if key in seen:
        return
    seen.add(key)
    target.append(item)


def build_multi(
    test_bases: dict[str, list[Sample]],
    rng: random.Random,
    count: int,
) -> list[dict]:
    tool_labels = [label for label in LABELS if label not in ("chat", "unknown")]
    available = {label: items for label, items in test_bases.items() if items and label in tool_labels}
    connectors = [" y ", " y luego ", " después ", " también ", " y también ", " luego "]
    out = []
    for i in range(count):
        k = rng.choices([2, 3], weights=[0.8, 0.2])[0]
        labels = rng.sample(list(available), k=min(k, len(available)))
        clauses = []
        for label in labels:
            sample = rng.choice(available[label])
            text = re.sub(r"[?¿!¡]+$", "", sample.text).strip()
            clauses.append((text, sample))
        pieces = [clauses[0][0]]
        for text, _ in clauses[1:]:
            pieces.append(rng.choice(connectors).strip())
            pieces.append(text)
        out.append({
            "id": f"multi-{i:05d}",
            "text": " ".join(pieces),
            "labels": [sample.label for _, sample in clauses],
            "label_ids": [LABELS.index(sample.label) for _, sample in clauses],
            "clauses": [text for text, _ in clauses],
            "source": "multi",
            "split": "test_multi",
        })
    return out


CONTEXT_CASES = [
    (["¿cuánto me queda?"], "¿y el saldo?", "wallet_summary", "follow-up saldo"),
    (["¿qué hora es?"], "¿y la fecha?", "time_now", "follow-up fecha"),
    (["recuérdame comprar pan"], "¿a qué hora?", "reminder_clock", "missing clock time"),
    (["recuérdame comprar pan"], "en 10 minutos", "reminder", "missing relative time"),
    (["gasté 12 mil en taxi"], "¿cuánto llevo?", "expense_total", "follow-up total"),
    (["gasté 12 mil en taxi"], "¿qué compré?", "expense_list", "follow-up list"),
    (["abre la billetera"], "con 100 mil", "wallet_open", "missing cash"),
    (["¿qué billete es este?"], "¿y el total?", "count_total", "follow-up count"),
    (["ponme una alarma"], "a las 6 y media", "reminder_clock", "missing alarm time"),
    (["cambia el recordatorio de agua"], "a las 4", "reminder_cancel", "reschedule time"),
    (["prende la linterna"], "apágala", "torch", "follow-up off"),
    (["sube el volumen"], "un poco más", "volume_control", "follow-up volume"),
    (["¿cómo está el clima?"], "en Medellín", "weather", "missing city"),
    (["dime las noticias"], "de deportes", "news", "missing topic"),
    (["abre los ajustes"], "no, los chats", "open", "correction"),
    (["gasté 5 mil"], "en el bus", "expense_add", "missing concept"),
    (["¿qué te pregunté?"], "no, lo anterior", "memory", "correction"),
    (["¿cuánto me queda?"], "sí", "wallet_summary", "confirmation"),
    (["¿quieres que identifique el billete?"], "sí", "inspect_money", "confirmation"),
    (["¿quieres que identifique el billete?"], "no", "chat", "negative confirmation"),
]


def build_context() -> list[dict]:
    out = []
    for i, (history, text, tool, note) in enumerate(CONTEXT_CASES):
        out.append({
            "id": f"context-{i:03d}",
            "history": history,
            "text": text,
            "expected_tool": tool,
            "note": note,
            "split": "test_context",
        })
    return out


def write_jsonl(path: Path, rows: list[dict]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8") as handle:
        for item in rows:
            handle.write(json.dumps(item, ensure_ascii=False) + "\n")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", default="data/intent")
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--quick", action="store_true")
    parser.add_argument("--augment", type=int, default=10)
    parser.add_argument("--multi", type=int, default=2000)
    args = parser.parse_args()

    rng = random.Random(args.seed)
    random.seed(args.seed)
    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)

    base: dict[str, list[Sample]] = {}
    print("Generating base samples...")
    for label in LABELS:
        target = TOOL_TARGETS.get(label, DEFAULT_TARGET)
        if args.quick:
            target = min(target, 12)
        samples = collect(GENERATORS[label], target, rng)
        base[label] = samples
        print(f"  {label:16s} {len(samples):4d}")

    train_rows: list[dict] = []
    val_rows: list[dict] = []
    test_clean: list[dict] = []
    test_asr: list[dict] = []
    test_numbers: list[dict] = []
    test_hard: list[dict] = []
    heldout_clean: list[dict] = []
    heldout_asr: list[dict] = []
    test_base: dict[str, list[Sample]] = {}
    train_seen: set[tuple[str, str]] = set()
    val_seen: set[tuple[str, str]] = set()
    test_seen: set[tuple[str, str]] = set()

    print("Splitting, augmenting and writing...")
    for label in LABELS:
        samples = base[label]
        train, test, val = split_by_template(samples, rng)
        test_base[label] = test
        for index, sample in enumerate(train):
            base_id = f"{label}-tr-{index:05d}"
            add_unique(train_rows, train_seen, row(sample, sample.text, "clean", base_id, "train"))
            for text, source in augment(sample, n=args.augment):
                add_unique(train_rows, train_seen, row(sample, text, source, base_id, "train"))
        for index, sample in enumerate(val):
            base_id = f"{label}-va-{index:05d}"
            add_unique(val_rows, val_seen, row(sample, sample.text, "clean", base_id, "val"))
            add_unique(val_rows, val_seen, row(sample, light_asr(sample.text), "asr_light", base_id, "val"))
            add_unique(val_rows, val_seen, row(sample, phonetic_asr(sample.text), "asr_phonetic", base_id, "val"))
        for index, sample in enumerate(test):
            base_id = f"{label}-te-{index:05d}"
            add_unique(test_clean, test_seen, row(sample, sample.text, "clean", base_id, "test"))
            for text, source in augment(sample, n=6):
                if source.startswith("asr"):
                    test_asr.append(row(sample, text, source, base_id, "test_asr"))
            if label in ("math", "percent", "change"):
                test_numbers.append(row(sample, number_asr(sample.text), "numbers_words", base_id, "test_numbers"))
                test_numbers.append(row(sample, phonetic_asr(sample.text), "numbers_phonetic", base_id, "test_numbers"))
        print(f"  {label:16s} train={len(train_rows):6d} val={len(val_rows):5d} test={len(test_clean):5d}")

    hard_per = 2 if args.quick else 8
    hard_train = make_hard(rng, hard_per)
    for index, sample in enumerate(hard_train):
        base_id = f"hard-tr-{index:05d}"
        add_unique(train_rows, train_seen, row(sample, sample.text, "hard_negative", base_id, "train"))
        for text, source in augment(sample, n=args.augment):
            add_unique(train_rows, train_seen, row(sample, text, "hard_" + source, base_id, "train"))
    hard_seen: set[tuple[str, str]] = set()
    hard_test_samples = make_hard(random.Random(args.seed + 7), max(1, hard_per // 2))
    for index, sample in enumerate(hard_test_samples):
        base_id = f"hard-te-{index:05d}"
        add_unique(test_hard, hard_seen, row(sample, sample.text, "hard_clean", base_id, "test_hard"))
        for text, source in augment(sample, n=4):
            if source.startswith("asr"):
                add_unique(test_hard, hard_seen, row(sample, text, "hard_" + source, base_id, "test_hard"))

    for label, phrases in HELDOUT.items():
        for index, text in enumerate(phrases):
            sample = Sample(text, label)
            base_id = f"heldout-{label}-{index:02d}"
            heldout_clean.append(row(sample, text, "heldout_clean", base_id, "heldout"))
            for variant, source in (
                (light_asr(text), "heldout_asr_light"),
                (number_asr(text), "heldout_asr_numbers"),
                (phonetic_asr(text), "heldout_asr_phonetic"),
            ):
                heldout_asr.append(row(sample, variant, source, base_id, "heldout_asr"))

    multi = build_multi(test_base, rng, 80 if args.quick else args.multi)
    context = build_context()

    write_jsonl(out_dir / "train.jsonl", train_rows)
    write_jsonl(out_dir / "val.jsonl", val_rows)
    write_jsonl(out_dir / "test_clean.jsonl", test_clean)
    write_jsonl(out_dir / "test_asr.jsonl", test_asr)
    write_jsonl(out_dir / "test_numbers.jsonl", test_numbers)
    write_jsonl(out_dir / "test_hard.jsonl", test_hard)
    write_jsonl(out_dir / "heldout_clean.jsonl", heldout_clean)
    write_jsonl(out_dir / "heldout_asr.jsonl", heldout_asr)
    write_jsonl(out_dir / "test_multi.jsonl", multi)
    write_jsonl(out_dir / "test_context.jsonl", context)

    labels = {label: i for i, label in enumerate(LABELS)}
    (out_dir / "labels.json").write_text(
        json.dumps({"labels": LABELS, "label_ids": labels, "critical": sorted(CRITICAL)}, ensure_ascii=False, indent=2),
        encoding="utf-8",
    )

    def counts(rows):
        return dict(Counter(row["label"] for row in rows))

    def avg_words(rows):
        if not rows:
            return 0.0
        return round(sum(len(row["text"].split()) for row in rows) / len(rows), 2)

    stats = {
        "seed": args.seed,
        "quick": args.quick,
        "labels": LABELS,
        "sizes": {
            "train": len(train_rows),
            "val": len(val_rows),
            "test_clean": len(test_clean),
            "test_asr": len(test_asr),
            "test_numbers": len(test_numbers),
            "test_hard": len(test_hard),
            "heldout_clean": len(heldout_clean),
            "heldout_asr": len(heldout_asr),
            "test_multi": len(multi),
            "test_context": len(context),
        },
        "avg_words": {
            "train": avg_words(train_rows),
            "test_clean": avg_words(test_clean),
            "test_asr": avg_words(test_asr),
        },
        "train_counts": counts(train_rows),
        "test_counts": counts(test_clean),
        "sources": dict(Counter(row["source"] for row in train_rows)),
    }
    (out_dir / "dataset_stats.json").write_text(
        json.dumps(stats, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    card = f"""# Eco intent dataset

Generado con `tools/intent/dataset/build_dataset.py` (seed={args.seed}).

- Clases: {len(LABELS)} (30 tools + chat + unknown)
- Train: {len(train_rows):,} ejemplos
- Val: {len(val_rows):,}
- Test limpio: {len(test_clean):,}
- Test ASR: {len(test_asr):,}
- Test números en palabras: {len(test_numbers):,}
- Test pares difíciles: {len(test_hard):,}
- Held-out manual limpio: {len(heldout_clean):,}
- Held-out manual ASR: {len(heldout_asr):,}
- Test multi-orden: {len(multi):,}
- Test contexto: {len(context):,}

Cada fila de train/val/test incluye `text`, `label`, `label_id`, `slots`,
`source`, `base_id` y `split`. Las filas multi incluyen `labels`, `label_ids` y
`clauses`.

Fuentes de ruido: ASR ligero (minúsculas, sin tildes, sin puntuación), números
en palabras, confusiones fonéticas, palabras caídas/intercambiadas, muletillas,
typos y ruido pesado. El split se hace por `base_id`, no por variante, para
evitar fuga.
"""
    (out_dir / "dataset_card.md").write_text(card, encoding="utf-8")
    print("\nDone.")
    print(json.dumps(stats["sizes"], indent=2))


if __name__ == "__main__":
    main()
