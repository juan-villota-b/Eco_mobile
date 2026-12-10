# Modelos

Los modelos grandes no se versionan. Se descargan o se copian con `scripts/`.

| Modelo | Ruta esperada | Tamaño | Licencia |
|---|---|---:|---|
| Detector de cajas | `android/app/src/main/assets/vision/billetes_detector.onnx` | 9,9 MB | Proyecto Eco |
| Clasificador de billetes | `android/app/src/main/assets/vision/billetes_classifier.onnx` | 6,2 MB | Proyecto Eco |
| Moonshine Base ES v2 | `android/app/src/main/assets/asr/moonshine-es/` | ~63 MB | Moonshine Community, no comercial |
| Silero VAD | `android/app/src/main/assets/asr/silero_vad.onnx` | ~630 KB | MIT |
| Router de intenciones | `android/app/src/main/assets/intent_model.json` | 5,2 MB | Proyecto Eco (versionado) |

## Preparación

```bash
# Runtime sherpa-onnx + Moonshine + VAD
scripts/fetch_asr.sh

# Visión desde el proyecto Python legado
SOURCE_MODELS=/ruta/al/proyecto/python scripts/fetch_deps.sh
```

`fetch_deps.sh` llama a `fetch_asr.sh`. Para visión también puedes copiar los dos
ONNX manualmente a `android/app/src/main/assets/vision/`.

## Verificación

```bash
scripts/verify_ml_assets.sh
```

Comprueba tamaños de visión, ASR y del AAR. Los modelos no se commitean; las
rutas están en `.gitignore`.
