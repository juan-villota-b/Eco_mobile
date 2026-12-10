#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
AAR="$ROOT/android/app/libs/sherpa-onnx.aar"
ASSETS="$ROOT/android/app/src/main/assets/asr"
MODEL_DIR="$ASSETS/moonshine-es"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

AAR_URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-static-link-onnxruntime-2.0.4.aar"
MODEL_NAME="sherpa-onnx-moonshine-base-es-quantized-2026-02-27"
MODEL_URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/${MODEL_NAME}.tar.bz2"
VAD_URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.onnx"

mkdir -p "$ROOT/android/app/libs" "$MODEL_DIR"

if [ ! -f "$AAR" ]; then
  printf 'Descargando runtime sherpa-onnx…\n'
  curl -L --fail --retry 2 -o "$AAR" "$AAR_URL"
fi

if [ ! -f "$MODEL_DIR/encoder_model.ort" ] || [ ! -f "$MODEL_DIR/decoder_model_merged.ort" ]; then
  printf 'Descargando modelo Moonshine Base ES…\n'
  curl -L --fail --retry 2 -o "$TMP/model.tar.bz2" "$MODEL_URL"
  tar xjf "$TMP/model.tar.bz2" -C "$TMP"
  cp "$TMP/$MODEL_NAME/encoder_model.ort" "$MODEL_DIR/"
  cp "$TMP/$MODEL_NAME/decoder_model_merged.ort" "$MODEL_DIR/"
  cp "$TMP/$MODEL_NAME/tokens.txt" "$MODEL_DIR/"
  cp "$TMP/$MODEL_NAME/LICENSE" "$MODEL_DIR/"
fi

if [ ! -f "$ASSETS/silero_vad.onnx" ]; then
  printf 'Descargando VAD Silero…\n'
  curl -L --fail --retry 2 -o "$ASSETS/silero_vad.onnx" "$VAD_URL"
fi

check_size() {
  local file="$1" minimum="$2" label="$3"
  local bytes
  bytes="$(stat -c%s "$file" 2>/dev/null || echo 0)"
  if [ "$bytes" -lt "$minimum" ]; then
    printf 'ERROR: %s demasiado pequeño (%s bytes)\n' "$label" "$bytes" >&2
    exit 1
  fi
}

check_size "$AAR" 30000000 "sherpa-onnx.aar"
check_size "$MODEL_DIR/encoder_model.ort" 15000000 "encoder_model.ort"
check_size "$MODEL_DIR/decoder_model_merged.ort" 30000000 "decoder_model_merged.ort"
check_size "$MODEL_DIR/tokens.txt" 100000 "tokens.txt"
check_size "$ASSETS/silero_vad.onnx" 500000 "silero_vad.onnx"

printf 'ASR listo.\n'
printf 'runtime: %s\n' "$AAR"
printf 'modelo:  %s\n' "$MODEL_DIR"
printf 'vad:     %s\n' "$ASSETS/silero_vad.onnx"
