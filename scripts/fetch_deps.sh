#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LLAMA_COMMIT="${LLAMA_COMMIT:-882eca0}"
SOURCE_MODELS="${SOURCE_MODELS:?Define SOURCE_MODELS con la ruta del proyecto Python legado}"

mkdir -p "$ROOT/vendor" "$ROOT/models/vision" "$ROOT/models/voice"

if [ ! -d "$ROOT/vendor/llama.cpp/.git" ]; then
  git clone --filter=blob:none https://github.com/ggml-org/llama.cpp.git "$ROOT/vendor/llama.cpp"
fi
if ! git -C "$ROOT/vendor/llama.cpp" cat-file -e "$LLAMA_COMMIT^{commit}" 2>/dev/null; then
  git -C "$ROOT/vendor/llama.cpp" fetch --depth 1 origin "$LLAMA_COMMIT"
fi
git -C "$ROOT/vendor/llama.cpp" checkout "$LLAMA_COMMIT"

if [ -f "$SOURCE_MODELS/vision/billetes_detector.onnx" ]; then
  cp "$SOURCE_MODELS/vision/billetes_detector.onnx" "$ROOT/models/vision/"
fi
if [ -f "$SOURCE_MODELS/vision/billetes_classifier.onnx" ]; then
  cp "$SOURCE_MODELS/vision/billetes_classifier.onnx" "$ROOT/models/vision/"
fi
if [ -f "$SOURCE_MODELS/voice/vosk-model-small-es-0.42.zip" ]; then
  cp "$SOURCE_MODELS/voice/vosk-model-small-es-0.42.zip" "$ROOT/models/voice/"
fi

mkdir -p "$ROOT/android/app/src/main/assets/vision" "$ROOT/android/app/src/main/assets/vosk"
if [ -f "$ROOT/models/vision/billetes_detector.onnx" ]; then
  cp "$ROOT/models/vision/billetes_detector.onnx" "$ROOT/android/app/src/main/assets/vision/"
fi
if [ -f "$ROOT/models/vision/billetes_classifier.onnx" ]; then
  cp "$ROOT/models/vision/billetes_classifier.onnx" "$ROOT/android/app/src/main/assets/vision/"
fi
if [ -f "$ROOT/models/voice/vosk-model-small-es-0.42.zip" ]; then
  cp "$ROOT/models/voice/vosk-model-small-es-0.42.zip" "$ROOT/android/app/src/main/assets/vosk/"
fi

printf 'Dependencias listas.\n'
printf 'llama.cpp: %s\n' "$ROOT/vendor/llama.cpp"
printf 'visión:   %s\n' "$ROOT/android/app/src/main/assets/vision"
printf 'vosk:     %s\n' "$ROOT/android/app/src/main/assets/vosk"
