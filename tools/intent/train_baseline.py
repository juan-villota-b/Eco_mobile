#!/usr/bin/env python3
"""Fast TF-IDF baseline for the Eco intent dataset.

This is not the final model; it validates that the generated dataset is
learnable and gives a reference for the transformer on Kaggle.

  python3 tools/intent/train_baseline.py --data data/intent --sample 30000
"""
from __future__ import annotations

import argparse
import csv
import json
import random
import time
from collections import Counter
from pathlib import Path

from sklearn.feature_extraction.text import HashingVectorizer, TfidfTransformer
from sklearn.linear_model import SGDClassifier
from sklearn.metrics import accuracy_score, classification_report, confusion_matrix
from sklearn.pipeline import FeatureUnion, Pipeline

from multi_splitter import split_multi


def load_jsonl(path: Path) -> list[dict]:
    rows = []
    with path.open(encoding="utf-8") as handle:
        for line in handle:
            line = line.strip()
            if line:
                rows.append(json.loads(line))
    return rows


def texts_labels(rows: list[dict]) -> tuple[list[str], list[str]]:
    return [row["text"] for row in rows], [row["label"] for row in rows]


def make_pipeline() -> Pipeline:
    features = FeatureUnion([
        ("char", HashingVectorizer(
            analyzer="char_wb",
            ngram_range=(2, 5),
            n_features=2 ** 18,
            alternate_sign=False,
            norm=None,
        )),
        ("word", HashingVectorizer(
            analyzer="word",
            ngram_range=(1, 2),
            n_features=2 ** 16,
            alternate_sign=False,
            norm=None,
        )),
    ])
    return Pipeline([
        ("features", features),
        ("tfidf", TfidfTransformer(sublinear_tf=True)),
        ("clf", SGDClassifier(
            loss="log_loss",
            penalty="l2",
            alpha=1e-6,
            max_iter=30,
            tol=1e-4,
            class_weight="balanced",
            random_state=42,
            n_jobs=-1,
        )),
    ])


def evaluate(model, rows: list[dict], labels: list[str], name: str) -> dict:
    if not rows:
        return {}
    x, y = texts_labels(rows)
    pred = model.predict(x)
    report = classification_report(
        y, pred, labels=labels, output_dict=True, zero_division=0
    )
    acc = accuracy_score(y, pred)
    present = sorted(set(y))
    macro_present = sum(report[label]["f1-score"] for label in present) / max(1, len(present))
    print(f"{name}: n={len(rows)} acc={acc:.4f} macro_f1={report['macro avg']['f1-score']:.4f} "
          f"macro_present={macro_present:.4f}")
    return {
        "n": len(rows),
        "accuracy": acc,
        "macro_f1": report["macro avg"]["f1-score"],
        "macro_f1_present": macro_present,
        "weighted_f1": report["weighted avg"]["f1-score"],
        "per_label": {
            label: {
                "precision": report[label]["precision"],
                "recall": report[label]["recall"],
                "f1": report[label]["f1-score"],
                "support": report[label]["support"],
            }
            for label in labels if label in report
        },
    }


def evaluate_multi(model, rows: list[dict], name: str) -> dict:
    if not rows:
        return {}
    clause_correct = 0
    clause_total = 0
    exact = 0
    split_exact = 0
    split_clause_correct = 0
    split_count_match = 0
    for row in rows:
        clauses = row.get("clauses") or [row["text"]]
        expected = row.get("labels") or [row["label"]]
        predicted = list(model.predict(clauses))
        clause_total += len(expected)
        clause_correct += sum(a == b for a, b in zip(predicted, expected))
        if predicted == expected:
            exact += 1
        split = split_multi(row["text"])
        split_pred = list(model.predict(split)) if split else []
        if len(split) == len(expected):
            split_count_match += 1
            split_clause_total = len(expected)
            split_clause_correct += sum(
                a == b for a, b in zip(split_pred, expected)
            )
        if split_pred == expected:
            split_exact += 1
    metrics = {
        "n": len(rows),
        "exact_match": exact / len(rows),
        "clause_accuracy": clause_correct / max(1, clause_total),
        "split_exact_match": split_exact / len(rows),
        "split_clause_accuracy": split_clause_correct / max(1, clause_total),
        "split_count_match": split_count_match / len(rows),
    }
    print(f"{name}: n={len(rows)} oracle_exact={metrics['exact_match']:.4f} "
          f"oracle_clause_acc={metrics['clause_accuracy']:.4f} "
          f"split_exact={metrics['split_exact_match']:.4f} "
          f"split_count={metrics['split_count_match']:.4f}")
    return metrics


def top_confusions(y_true, y_pred, labels: list[str], limit: int = 20) -> list[tuple[str, str, int]]:
    matrix = confusion_matrix(y_true, y_pred, labels=labels)
    pairs = []
    for i, true_label in enumerate(labels):
        for j, pred_label in enumerate(labels):
            if i != j and matrix[i, j] > 0:
                pairs.append((true_label, pred_label, int(matrix[i, j])))
    pairs.sort(key=lambda item: -item[2])
    return pairs[:limit]


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", default="data/intent")
    parser.add_argument("--out", default="data/intent/baseline")
    parser.add_argument("--sample", type=int, default=0, help="limit train rows")
    args = parser.parse_args()

    data = Path(args.data)
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    labels = json.loads((data / "labels.json").read_text(encoding="utf-8"))["labels"]

    train = load_jsonl(data / "train.jsonl")
    if args.sample:
        random.Random(42).shuffle(train)
        train = train[: args.sample]
    val = load_jsonl(data / "val.jsonl")
    tests = {
        "test_clean": load_jsonl(data / "test_clean.jsonl"),
        "test_asr": load_jsonl(data / "test_asr.jsonl"),
        "test_numbers": load_jsonl(data / "test_numbers.jsonl"),
        "test_hard": load_jsonl(data / "test_hard.jsonl"),
        "heldout_clean": load_jsonl(data / "heldout_clean.jsonl"),
        "heldout_asr": load_jsonl(data / "heldout_asr.jsonl"),
    }

    print(f"train={len(train)} val={len(val)} labels={len(labels)}")
    x_train, y_train = texts_labels(train)
    started = time.time()
    model = make_pipeline()
    model.fit(x_train, y_train)
    elapsed = time.time() - started
    print(f"fit in {elapsed:.1f}s")

    metrics = {"fit_seconds": elapsed, "train": len(train), "labels": labels}
    metrics["val"] = evaluate(model, val, labels, "val")
    for name, rows in tests.items():
        metrics[name] = evaluate(model, rows, labels, name)
    metrics["test_multi"] = evaluate_multi(
        model, load_jsonl(data / "test_multi.jsonl"), "test_multi"
    )

    # held-out errors for dataset iteration
    heldout = tests["heldout_clean"]
    x_held, y_held = texts_labels(heldout)
    pred_held = model.predict(x_held)
    errors = [
        {"text": text, "expected": expected, "predicted": predicted}
        for text, expected, predicted in zip(x_held, y_held, pred_held)
        if expected != predicted
    ]
    with (out / "heldout_errors.csv").open("w", newline="", encoding="utf-8") as handle:
        writer = csv.writer(handle)
        writer.writerow(["text", "expected", "predicted"])
        for item in errors:
            writer.writerow([item["text"], item["expected"], item["predicted"]])
    print(f"heldout errors: {len(errors)}/{len(heldout)}")
    for item in errors[:25]:
        print(f"  ERR {item['text']!r} -> {item['predicted']} (exp {item['expected']})")

    # top confusions on ASR (the realistic test)
    x_asr, y_asr = texts_labels(tests["test_asr"])
    pred_asr = model.predict(x_asr)
    confusions = top_confusions(y_asr, pred_asr, labels, limit=30)
    metrics["top_confusions"] = [
        {"true": t, "predicted": p, "count": c} for t, p, c in confusions
    ]
    with (out / "metrics.json").open("w", encoding="utf-8") as handle:
        json.dump(metrics, handle, ensure_ascii=False, indent=2)
    with (out / "top_confusions.csv").open("w", newline="", encoding="utf-8") as handle:
        writer = csv.writer(handle)
        writer.writerow(["true", "predicted", "count"])
        writer.writerows(confusions)
    matrix = confusion_matrix(y_asr, pred_asr, labels=labels)
    with (out / "confusion_asr.csv").open("w", newline="", encoding="utf-8") as handle:
        writer = csv.writer(handle)
        writer.writerow(["true\\pred"] + labels)
        for label, row in zip(labels, matrix.tolist()):
            writer.writerow([label] + row)
    print("saved to", out)


if __name__ == "__main__":
    main()
