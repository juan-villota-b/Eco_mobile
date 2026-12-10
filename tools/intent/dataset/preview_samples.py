#!/usr/bin/env python3
"""Render a human-readable sample of the generated Eco dataset."""
from __future__ import annotations

import argparse
import json
import random
from collections import defaultdict
from pathlib import Path

from .common import LABELS, Sample, TOOL_DESCRIPTIONS
from .noise import augment


def load_jsonl(path: Path) -> list[dict]:
    rows = []
    with path.open(encoding="utf-8") as handle:
        for line in handle:
            line = line.strip()
            if line:
                rows.append(json.loads(line))
    return rows


def pick(rows: list[dict], n: int) -> list[dict]:
    buckets: dict[str, list[dict]] = defaultdict(list)
    for row in rows:
        buckets[row.get("source", "")].append(row)
    order = [
        "clean", "paraphrase_synonym", "paraphrase_numbers", "paraphrase_polite",
        "paraphrase_reorder", "asr_light", "asr_numbers", "asr_phonetic",
        "long_natural", "hard_negative", "asr_drop", "typo", "asr_heavy",
        "asr_random",
    ]
    out = []
    for source in order:
        if buckets[source]:
            out.append(buckets[source][0])
        if len(out) >= n:
            break
    if len(out) < n:
        for row in rows:
            if row not in out:
                out.append(row)
            if len(out) >= n:
                break
    return out


def md_escape(text: str) -> str:
    return text.replace("|", "\\|").replace("\n", " ")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", default="data/intent")
    parser.add_argument("--out", default="tools/intent/reports/dataset_samples.md")
    parser.add_argument("--seed", type=int, default=7)
    args = parser.parse_args()

    data = Path(args.data)
    train = load_jsonl(data / "train.jsonl")
    asr = load_jsonl(data / "test_asr.jsonl")
    heldout = load_jsonl(data / "heldout_clean.jsonl")
    multi = load_jsonl(data / "test_multi.jsonl")
    stats = json.loads((data / "dataset_stats.json").read_text(encoding="utf-8"))

    rng = random.Random(args.seed)
    by_label: dict[str, list[dict]] = defaultdict(list)
    for row in train:
        by_label[row["label"]].append(row)
    for rows in by_label.values():
        rng.shuffle(rows)
    by_asr: dict[str, list[dict]] = defaultdict(list)
    for row in asr:
        by_asr[row["label"]].append(row)
    for rows in by_asr.values():
        rng.shuffle(rows)
    by_held: dict[str, list[dict]] = defaultdict(list)
    for row in heldout:
        by_held[row["label"]].append(row)
    for rows in by_held.values():
        rng.shuffle(rows)

    lines = []
    lines.append("# Muestras del dataset de intenciones\n")
    lines.append("Generado desde `data/intent` con `preview_samples.py`.\n")
    lines.append("## Tamaño\n")
    lines.append("| Split | Filas |\n|---|---:|")
    for key, value in stats["sizes"].items():
        lines.append(f"| {key} | {value:,} |")
    lines.append("\n## Criterio de generación\n")
    lines.append(
        "- **Una intención por cláusula**: cada frase se etiqueta con una sola tool; "
        "las órdenes concatenadas se guardan aparte con `labels` y `clauses`.\n"
        "- **Slots**: la frase y los slots se generan juntos (monto, hora, minutos, "
        "ciudad, pantalla, texto del recordatorio).\n"
        "- **Números**: dígitos, palabras y formatos colombianos "
        "(`20.000`, `20 mil`, `veinte mil`, `20k`).\n"
        "- **Signos y operadores**: `por`, `entre`, `más`, `menos`, `por ciento`, "
        "`%`.\n"
        "- **Sinónimos y formas**: pregunta, imperativo, cortesía, muletillas y "
        "frases largas.\n"
        "- **Ruido ASR**: minúsculas, sin tildes, sin puntuación, confusiones "
        "fonéticas, palabras caídas/intercambiadas, typos y ruido pesado.\n"
        "- **Pares difíciles**: se generan pares casi idénticos entre tools "
        "confundibles (`expense_add`/`expense_total`, `count_total`/`wallet_summary`, "
        "`reminder`/`reminder_clock`, etc.).\n"
        "- **Split por plantilla**: todas las variantes de una plantilla caen en el "
        "mismo split; el held-out manual nunca lo ve el generador.\n"
    )
    lines.append("\n## Ejemplos por tool (train)\n")

    for label in LABELS:
        rows = pick(by_label[label], 3)
        lines.append(f"### `{label}`\n")
        lines.append(f"_{TOOL_DESCRIPTIONS[label]}_\n")
        lines.append("| Texto | Fuente | Slots |")
        lines.append("|---|---|---|")
        for row in rows:
            slots = json.dumps(row.get("slots", {}), ensure_ascii=False)
            lines.append(f"| {md_escape(row['text'])} | `{row['source']}` | `{md_escape(slots)}` |")
        held = pick(by_held[label], 1)
        if held:
            lines.append(f"\nHeld-out: `{md_escape(held[0]['text'])}`\n")
        asr_row = pick(by_asr[label], 1)
        if asr_row:
            lines.append(f"ASR: `{md_escape(asr_row[0]['text'])}`\n")
        lines.append("")

    lines.append("## Variantes de una misma frase\n")
    seed_sample = by_label["reminder"][0]
    sample = Sample(seed_sample["text"], seed_sample["label"], seed_sample.get("slots", {}))
    lines.append(f"Base: `{md_escape(sample.text)}`\n")
    lines.append("| Variante | Tipo |")
    lines.append("|---|---|")
    for text, source in augment(sample, n=14):
        lines.append(f"| {md_escape(text)} | `{source}` |")

    lines.append("\n## Órdenes concatenadas (test_multi)\n")
    lines.append("| Texto | Cláusulas | Labels |")
    lines.append("|---|---|---|")
    for row in multi[:12]:
        clauses = " / ".join(row.get("clauses", []))
        labels = ", ".join(row.get("labels", []))
        lines.append(f"| {md_escape(row['text'])} | {md_escape(clauses)} | `{labels}` |")

    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"wrote {out}")


if __name__ == "__main__":
    main()
