#!/usr/bin/env python3
"""Fine-tune a transformer intent classifier for Eco on Kaggle.

Run from the folder that contains this script and `multi_splitter.py`:
  python train_transformer.py \
    --data /kaggle/input/eco-intent \
    --model dccuchile/distilbert-base-spanish-uncased \
    --output /kaggle/working/eco-distilbert-es

The script trains, evaluates on every test split, and saves metrics/confusion.
It does not upload anything and does not touch the Android app.
"""
from __future__ import annotations

import argparse
import json
import random
from collections import Counter
from pathlib import Path

import numpy as np
import pandas as pd
import torch
import torch.nn.functional as F
from datasets import Dataset, load_dataset
from sklearn.metrics import accuracy_score, classification_report, confusion_matrix, f1_score
from transformers import (
    AutoModelForSequenceClassification,
    AutoTokenizer,
    DataCollatorWithPadding,
    EarlyStoppingCallback,
    Trainer,
    TrainingArguments,
)

from multi_splitter import split_multi


def load_rows(path: Path) -> list[dict]:
    rows = []
    with path.open(encoding="utf-8") as handle:
        for line in handle:
            line = line.strip()
            if line:
                rows.append(json.loads(line))
    return rows


def predict(model, tokenizer, texts, device, max_length: int, batch_size: int) -> np.ndarray:
    model.eval()
    predictions = []
    for start in range(0, len(texts), batch_size):
        batch = texts[start:start + batch_size]
        inputs = tokenizer(
            batch,
            truncation=True,
            padding=True,
            max_length=max_length,
            return_tensors="pt",
        ).to(device)
        with torch.no_grad():
            logits = model(**inputs).logits
        predictions.extend(logits.argmax(dim=-1).cpu().numpy().tolist())
    return np.array(predictions)


def metrics_for(y_true: list[int], y_pred: np.ndarray, labels: list[str]) -> dict:
    present = sorted(set(y_true))
    report = classification_report(
        y_true, y_pred, labels=present, target_names=[labels[i] for i in present],
        output_dict=True, zero_division=0,
    )
    macro_present = float(np.mean([report[labels[i]]["f1-score"] for i in present]))
    return {
        "n": len(y_true),
        "accuracy": float(accuracy_score(y_true, y_pred)),
        "macro_f1": float(f1_score(y_true, y_pred, average="macro", zero_division=0)),
        "macro_f1_present": macro_present,
        "per_label": {
            labels[i]: {
                "precision": report[labels[i]]["precision"],
                "recall": report[labels[i]]["recall"],
                "f1": report[labels[i]]["f1-score"],
                "support": report[labels[i]]["support"],
            }
            for i in present
        },
    }


def evaluate_file(model, tokenizer, path: Path, label2id, labels, device, args) -> dict:
    rows = load_rows(path)
    texts = [row["text"] for row in rows]
    y_true = [label2id[row["label"]] for row in rows]
    y_pred = predict(model, tokenizer, texts, device, args.max_length, args.batch_size)
    return metrics_for(y_true, y_pred, labels)


def evaluate_multi(model, tokenizer, path: Path, label2id, labels, device, args) -> dict:
    rows = load_rows(path)
    oracle_exact = 0
    split_exact = 0
    split_count_match = 0
    clause_correct = 0
    clause_total = 0
    for row in rows:
        expected = [label2id[label] for label in row["labels"]]
        clauses = row.get("clauses") or [row["text"]]
        predicted = predict(model, tokenizer, clauses, device, args.max_length, args.batch_size)
        clause_total += len(expected)
        clause_correct += int(np.sum(predicted == np.array(expected)))
        if list(predicted) == expected:
            oracle_exact += 1
        split = split_multi(row["text"])
        split_pred = predict(model, tokenizer, split, device, args.max_length, args.batch_size) if split else []
        if len(split) == len(expected):
            split_count_match += 1
        if list(split_pred) == expected:
            split_exact += 1
    return {
        "n": len(rows),
        "oracle_exact": oracle_exact / max(1, len(rows)),
        "oracle_clause_accuracy": clause_correct / max(1, clause_total),
        "split_exact": split_exact / max(1, len(rows)),
        "split_count_match": split_count_match / max(1, len(rows)),
    }


class WeightedTrainer(Trainer):
    def __init__(self, class_weights, **kwargs):
        super().__init__(**kwargs)
        self.class_weights = class_weights

    def compute_loss(self, model, inputs, return_outputs=False, **kwargs):
        labels = inputs.pop("labels")
        outputs = model(**inputs)
        loss = F.cross_entropy(outputs.logits, labels, weight=self.class_weights)
        return (loss, outputs) if return_outputs else loss


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", default="/kaggle/input/eco-intent")
    parser.add_argument("--model", default="dccuchile/distilbert-base-spanish-uncased")
    parser.add_argument("--output", default="/kaggle/working/eco-intent-transformer")
    parser.add_argument("--epochs", type=float, default=3)
    parser.add_argument("--batch-size", type=int, default=32)
    parser.add_argument("--lr", type=float, default=3e-5)
    parser.add_argument("--max-length", type=int, default=64)
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--sample", type=int, default=0, help="limit train rows for a smoke run")
    args = parser.parse_args()

    data = Path(args.data)
    labels_data = json.loads((data / "labels.json").read_text(encoding="utf-8"))
    labels = labels_data["labels"]
    label2id = {label: i for i, label in enumerate(labels)}
    id2label = {i: label for i, label in enumerate(labels)}

    raw = load_dataset("json", data_files={
        "train": str(data / "train.jsonl"),
        "validation": str(data / "val.jsonl"),
    })
    if args.sample:
        raw["train"] = raw["train"].shuffle(seed=args.seed).select(range(min(args.sample, len(raw["train"]))))

    def encode(example):
        example["labels"] = label2id[example["label"]]
        return example

    raw = raw.map(encode)
    tokenizer = AutoTokenizer.from_pretrained(args.model)
    tokenized = raw.map(
        lambda batch: tokenizer(batch["text"], truncation=True, max_length=args.max_length),
        batched=True,
        remove_columns=["text", "id", "label", "label_id", "slots", "source", "base_id", "split"],
    )
    tokenized = tokenized.rename_column("labels", "labels")
    tokenized.set_format("torch")

    counts = Counter(raw["train"]["labels"])
    total = sum(counts.values())
    weights = [total / (len(labels) * max(1, counts.get(i, 1))) for i in range(len(labels))]
    class_weights = torch.tensor(weights, dtype=torch.float32)
    if torch.cuda.is_available():
        class_weights = class_weights.cuda()

    model = AutoModelForSequenceClassification.from_pretrained(
        args.model,
        num_labels=len(labels),
        id2label=id2label,
        label2id=label2id,
    )

    def compute_metrics(eval_pred):
        logits, y_true = eval_pred
        y_pred = np.argmax(logits, axis=-1)
        return {
            "accuracy": float(accuracy_score(y_true, y_pred)),
            "macro_f1": float(f1_score(y_true, y_pred, average="macro", zero_division=0)),
        }

    training_args = TrainingArguments(
        output_dir=args.output,
        learning_rate=args.lr,
        per_device_train_batch_size=args.batch_size,
        per_device_eval_batch_size=args.batch_size,
        num_train_epochs=args.epochs,
        weight_decay=0.01,
        warmup_ratio=0.1,
        eval_strategy="epoch",
        save_strategy="epoch",
        load_best_model_at_end=True,
        metric_for_best_model="macro_f1",
        greater_is_better=True,
        logging_steps=50,
        save_total_limit=2,
        report_to="none",
        fp16=torch.cuda.is_available(),
        seed=args.seed,
        dataloader_num_workers=2,
    )

    trainer = WeightedTrainer(
        class_weights=class_weights,
        model=model,
        args=training_args,
        train_dataset=tokenized["train"],
        eval_dataset=tokenized["validation"],
        data_collator=DataCollatorWithPadding(tokenizer),
        compute_metrics=compute_metrics,
        callbacks=[EarlyStoppingCallback(early_stopping_patience=1)],
    )
    trainer.train()
    trainer.save_model(args.output)
    tokenizer.save_pretrained(args.output)

    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    model.to(device)
    out = Path(args.output)
    metrics = {"model": args.model, "labels": labels, "args": vars(args)}
    for name, filename in [
        ("val", "val.jsonl"),
        ("test_clean", "test_clean.jsonl"),
        ("test_asr", "test_asr.jsonl"),
        ("test_numbers", "test_numbers.jsonl"),
        ("test_hard", "test_hard.jsonl"),
        ("heldout_clean", "heldout_clean.jsonl"),
        ("heldout_asr", "heldout_asr.jsonl"),
    ]:
        path = data / filename
        if path.exists():
            metrics[name] = evaluate_file(model, tokenizer, path, label2id, labels, device, args)
            print(name, metrics[name]["accuracy"], metrics[name]["macro_f1_present"])
    if (data / "test_multi.jsonl").exists():
        metrics["test_multi"] = evaluate_multi(
            model, tokenizer, data / "test_multi.jsonl", label2id, labels, device, args
        )
        print("test_multi", metrics["test_multi"])

    (out / "metrics.json").write_text(json.dumps(metrics, ensure_ascii=False, indent=2), encoding="utf-8")

    # Confusion matrix on ASR (the realistic test).
    asr = load_rows(data / "test_asr.jsonl")
    x = [row["text"] for row in asr]
    y_true = [label2id[row["label"]] for row in asr]
    y_pred = predict(model, tokenizer, x, device, args.max_length, args.batch_size)
    matrix = confusion_matrix(y_true, y_pred, labels=list(range(len(labels))))
    pd.DataFrame(matrix, index=labels, columns=labels).to_csv(out / "confusion_asr.csv")
    report = classification_report(
        y_true, y_pred, labels=list(range(len(labels))),
        target_names=labels, output_dict=True, zero_division=0,
    )
    (out / "classification_report_asr.json").write_text(
        json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    print("saved", out)


if __name__ == "__main__":
    main()
