#!/usr/bin/env bash
# Download the three finalist GGUFs for Eco's on-device LLM evaluation.
# Verified on: Infinix X6850 (Helio G99, 8 GB, Android 16, arm64-v8a).
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
DEST="${DEST:-$ROOT/models/llm}"
BASE="https://huggingface.co"

mkdir -p "$DEST"

declare -A FILES=(
  ["LFM2.5-1.2B-Instruct-Q4_K_M.gguf"]="$BASE/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/resolve/main/LFM2.5-1.2B-Instruct-Q4_K_M.gguf"
  ["Qwen3.5-2B-Q4_K_M.gguf"]="$BASE/unsloth/Qwen3.5-2B-GGUF/resolve/main/Qwen3.5-2B-Q4_K_M.gguf"
  ["MiniCPM5-2B-Q4_K_M.gguf"]="$BASE/openbmb/MiniCPM5-2B-GGUF/resolve/main/MiniCPM5-2B-Q4_K_M.gguf"
)

declare -A SHA256=(
  ["LFM2.5-1.2B-Instruct-Q4_K_M.gguf"]="b1b3de114215d9507409a662a501a631095a479a419584e8a2ded6304b19b4f5"
  ["Qwen3.5-2B-Q4_K_M.gguf"]="aaf42c8b7c3cab2bf3d69c355048d4a0ee9973d48f16c731c0520ee914699223"
  ["MiniCPM5-2B-Q4_K_M.gguf"]="ec2d5801640099e97d8d7e8003ad4d81f336e757811f03a26173dddf386602fd"
)

for name in "${!FILES[@]}"; do
  url="${FILES[$name]}"
  path="$DEST/$name"
  if [ ! -f "$path" ]; then
    echo "== downloading $name"
    curl -L --fail --continue-at - --output "$path" "$url"
  fi
  echo "$name  $(stat -c %s "$path") bytes"
  echo "${SHA256[$name]}  $path" | sha256sum -c -
done

echo
echo "Listo. Para probar en el celular:"
echo "  adb shell mkdir -p /data/local/tmp/eco-llm/models/llm"
echo "  adb push $DEST/*.gguf /data/local/tmp/eco-llm/models/llm/"
