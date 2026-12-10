#!/usr/bin/env bash
# Verifies the ML assets packaged by the android-ml lane: exact sizes, the
# ONNX tensor contracts (when onnxruntime is importable) and the SHA-256 that
# LlmManager uses to validate the LFM2.5-1.2B download.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ASSETS="$ROOT/android/app/src/main/assets"
ERRORS=0

fail() {
  printf 'ERROR: %s\n' "$1" >&2
  ERRORS=$((ERRORS + 1))
}

check_size() {
  local path="$1" expected="$2" label="$3"
  if [[ ! -f "$path" ]]; then
    fail "$label no existe: $path"
    return
  fi
  local actual
  actual="$(stat -Lc '%s' "$path")"
  if [[ "$actual" != "$expected" ]]; then
    fail "$label: tamaño $actual, esperado $expected"
  else
    printf 'OK  %-38s %s bytes\n' "$label" "$actual"
  fi
}

printf '== Visión ==\n'
check_size "$ASSETS/vision/billetes_detector.onnx" 9863571 "billetes_detector.onnx"
check_size "$ASSETS/vision/billetes_classifier.onnx" 6186716 "billetes_classifier.onnx"

printf '\n== Muestras ==\n'
check_size "$ASSETS/samples/20000.jpg" 23184 "samples/20000.jpg"
check_size "$ASSETS/samples/10000.jpg" 36584 "samples/10000.jpg"
check_size "$ASSETS/samples/dos-billetes.jpg" 33154 "samples/dos-billetes.jpg"

printf '\n== Vosk ==\n'
VOSK_ZIP="$ASSETS/vosk/vosk-model-small-es-0.42.zip"
check_size "$VOSK_ZIP" 39817833 "vosk-model-small-es-0.42.zip"
if [[ -f "$VOSK_ZIP" ]]; then
  if unzip -l "$VOSK_ZIP" 2>/dev/null | grep -q 'vosk-model-small-es-0.42/conf/model.conf'; then
    printf 'OK  %-38s contiene conf/model.conf\n' "vosk zip"
  else
    fail "el zip de Vosk no contiene vosk-model-small-es-0.42/conf/model.conf"
  fi
fi

printf '\n== Contratos ONNX ==\n'
PYTHON="${PYTHON:-python3}"
if "$PYTHON" - <<'PY' 2>/dev/null
import onnxruntime  # noqa: F401
PY
then
  "$PYTHON" - "$ASSETS" <<'PY'
import ast
import sys
from pathlib import Path

import onnxruntime as ort

assets = Path(sys.argv[1])
expected = {
    "billetes_detector.onnx": ((1, 3, 640, 640), (1, 300, 6), (0, "billete")),
    "billetes_classifier.onnx": ((1, 3, 224, 224), (1, 7), None),
}
status = 0
for name, (input_shape, output_shape, names) in expected.items():
    session = ort.InferenceSession(str(assets / "vision" / name), providers=["CPUExecutionProvider"])
    got_in = tuple(session.get_inputs()[0].shape)
    got_out = tuple(session.get_outputs()[0].shape)
    if got_in != input_shape or got_out != output_shape:
        print(f"ERROR: {name}: {got_in} -> {got_out}", file=sys.stderr)
        status = 1
        continue
    if names is not None:
        meta = session.get_modelmeta().custom_metadata_map
        parsed = ast.literal_eval(meta.get("names", "{}"))
        if {int(k): str(v) for k, v in parsed.items()} != {names[0]: names[1]}:
            print(f"ERROR: {name}: names inesperados {parsed}", file=sys.stderr)
            status = 1
            continue
    print(f"OK  {name:38s} {got_in} -> {got_out}")
sys.exit(status)
PY
  if [[ $? -ne 0 ]]; then
    fail "contratos ONNX inesperados"
  fi
else
  printf 'SKIP onnxruntime de Python no disponible; se validan solo los tamaños\n'
fi

printf '\n== LFM2.5-1.2B ==\n'
MODEL="$ROOT/models/llm/LFM2.5-1.2B-Instruct-Q4_0.gguf"
LLM_CONSTANT="$ROOT/android/app/src/main/java/com/juanvillota/eco/llm/LlmManager.kt"
EXPECTED_SHA="$(grep -oE 'EXPECTED_SHA256 = "[0-9a-f]{64}"' "$LLM_CONSTANT" | grep -oE '[0-9a-f]{64}' || true)"
EXPECTED_BYTES="$(grep -oE 'MODEL_BYTES = [0-9][0-9_]*L' "$LLM_CONSTANT" | grep -oE '[0-9][0-9_]*' | tr -d '_' || true)"
if [[ -z "$EXPECTED_SHA" || -z "$EXPECTED_BYTES" ]]; then
  fail "no se pudieron leer las constantes del modelo en LlmManager.kt"
elif [[ ! -f "$MODEL" ]]; then
  printf 'SKIP %s no está descargado en este equipo\n' "LFM2.5-1.2B-Instruct-Q4_0.gguf"
else
  check_size "$MODEL" "$EXPECTED_BYTES" "LFM2.5-1.2B-Instruct-Q4_0.gguf"
  ACTUAL_SHA="$(sha256sum "$MODEL" | cut -d' ' -f1)"
  if [[ "$ACTUAL_SHA" != "$EXPECTED_SHA" ]]; then
    fail "SHA-256 real $ACTUAL_SHA != constante $EXPECTED_SHA"
  else
    printf 'OK  %-38s sha256 %s\n' "LFM2.5-1.2B-Instruct-Q4_0.gguf" "$ACTUAL_SHA"
  fi
fi

printf '\n'
if [[ $ERRORS -ne 0 ]]; then
  printf 'FALLÓ con %d error(es)\n' "$ERRORS" >&2
  exit 1
fi
printf 'Todos los assets de ML coinciden.\n'
