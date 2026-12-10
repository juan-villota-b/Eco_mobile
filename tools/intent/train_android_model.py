#!/usr/bin/env python3
"""Train the Android TF-IDF linear router on the large dataset and export JSON.

The exported features must match `nlu/IntentRouter.kt`:
word tokens + char 3-5 grams, TF-IDF L2, logistic logits.
"""
from __future__ import annotations

import argparse
import json
import sys
from collections import Counter
from pathlib import Path

import numpy as np
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import SGDClassifier
from sklearn.metrics import accuracy_score, classification_report

sys.path.insert(0, str(Path(__file__).resolve().parent))
from train_router import features  # noqa: E402


def load_jsonl(path: Path) -> list[dict]:
    rows = []
    with path.open(encoding="utf-8") as handle:
        for line in handle:
            line = line.strip()
            if line:
                rows.append(json.loads(line))
    return rows


def evaluate(model, vectorizer, rows, labels, name: str) -> dict:
    if not rows:
        return {}
    x = vectorizer.transform([row["text"] for row in rows])
    y_true = [row["label"] for row in rows]
    y_pred = model.predict(x)
    report = classification_report(
        y_true, y_pred, labels=labels, output_dict=True, zero_division=0
    )
    acc = accuracy_score(y_true, y_pred)
    print(f"{name}: n={len(rows)} acc={acc:.4f} macro_f1={report['macro avg']['f1-score']:.4f}")
    return {
        "n": len(rows),
        "accuracy": acc,
        "macro_f1": report["macro avg"]["f1-score"],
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


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", default="data/intent")
    parser.add_argument("--out", default="android/app/src/main/assets/intent_model.json")
    parser.add_argument("--report", default="tools/intent/reports/android_model_metrics.json")
    parser.add_argument("--max-features", type=int, default=40000)
    parser.add_argument("--min-df", type=int, default=2)
    args = parser.parse_args()

    data = Path(args.data)
    labels_data = json.loads((data / "labels.json").read_text(encoding="utf-8"))
    labels = labels_data["labels"]
    train = load_jsonl(data / "train.jsonl")
    print(f"train={len(train)} classes={len(labels)}")

    x_text = [row["text"] for row in train]
    y = [row["label"] for row in train]
    vectorizer = TfidfVectorizer(
        analyzer=features,
        lowercase=False,
        preprocessor=None,
        tokenizer=None,
        min_df=args.min_df,
        max_features=args.max_features,
        sublinear_tf=False,
        norm="l2",
    )
    x = vectorizer.fit_transform(x_text)
    print("features", x.shape)

    model = SGDClassifier(
        loss="log_loss",
        penalty="l2",
        alpha=1e-6,
        max_iter=80,
        tol=1e-4,
        class_weight="balanced",
        random_state=42,
        n_jobs=-1,
    )
    model.fit(x, y)
    print("classes", list(model.classes_))
    print("coef", model.coef_.shape, "intercept", model.intercept_.shape)

    metrics = {"train": len(train), "features": x.shape[1], "classes": list(model.classes_)}
    for name, filename in (
        ("heldout_clean", "heldout_clean.jsonl"),
        ("heldout_asr", "heldout_asr.jsonl"),
        ("test_asr", "test_asr.jsonl"),
        ("test_hard", "test_hard.jsonl"),
        ("test_clean", "test_clean.jsonl"),
    ):
        path = data / filename
        if path.exists():
            metrics[name] = evaluate(model, vectorizer, load_jsonl(path), labels, name)

    classes = [str(c) for c in model.classes_]
    vocab = {key: int(value) for key, value in vectorizer.vocabulary_.items()}
    idf = [round(float(v), 5) for v in vectorizer.idf_]
    coef = [[round(float(v), 5) for v in row] for row in model.coef_]
    intercept = [round(float(v), 5) for v in model.intercept_]
    out = {
        "version": 2,
        "classes": classes,
        "vocab": vocab,
        "idf": idf,
        "coef": coef,
        "intercept": intercept,
    }
    destination = Path(args.out)
    destination.parent.mkdir(parents=True, exist_ok=True)
    destination.write_text(
        json.dumps(out, ensure_ascii=False, separators=(",", ":")),
        encoding="utf-8",
    )
    report_path = Path(args.report)
    report_path.parent.mkdir(parents=True, exist_ok=True)
    report_path.write_text(
        json.dumps(metrics, ensure_ascii=False, indent=2),
        encoding="utf-8",
    )
    print(f"wrote {destination} ({destination.stat().st_size / 1048576:.1f} MB)")
    print(f"wrote {report_path}")


if __name__ == "__main__":
    main()
