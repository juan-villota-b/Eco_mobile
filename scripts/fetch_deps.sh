#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SOURCE_MODELS="${SOURCE_MODELS:?Define SOURCE_MODELS con la ruta del proyecto Python legado}"

mkdir -p "$ROOT/models/vision"

if [ -f "$SOURCE_MODELS/vision/billetes_detector.onnx" ]; then
  cp "$SOURCE_MODELS/vision/billetes_detector.onnx" "$ROOT/models/vision/"
fi
if [ -f "$SOURCE_MODELS/vision/billetes_classifier.onnx" ]; then
  cp "$SOURCE_MODELS/vision/billetes_classifier.onnx" "$ROOT/models/vision/"
fi
mkdir -p "$ROOT/android/app/src/main/assets/vision"
if [ -f "$ROOT/models/vision/billetes_detector.onnx" ]; then
  cp "$ROOT/models/vision/billetes_detector.onnx" "$ROOT/android/app/src/main/assets/vision/"
fi
if [ -f "$ROOT/models/vision/billetes_classifier.onnx" ]; then
  cp "$ROOT/models/vision/billetes_classifier.onnx" "$ROOT/android/app/src/main/assets/vision/"
fi
"$ROOT/scripts/fetch_asr.sh"

printf 'Dependencias listas.\n'
printf 'visión:   %s\n' "$ROOT/android/app/src/main/assets/vision"
printf 'ASR:      %s\n' "$ROOT/android/app/src/main/assets/asr"
