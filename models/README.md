# models

Modelos locales. No se versionan.

| Modelo | Ruta esperada | Tamaño |
|---|---|---:|
| Detector de cajas | `vision/billetes_detector.onnx` | 9,9 MB |
| Clasificador | `vision/billetes_classifier.onnx` | 6,2 MB |
| Vosk small español | `voice/vosk-model-small-es-0.42.zip` | 39 MB |
| LFM2.5-350M Q4_0 | `llm/LFM2.5-350M-Q4_0.gguf` | 219 MB |
| LFM2.5-1.2B Q4_0 (futuro) | `llm/LFM2.5-1.2B-Instruct-Q4_0.gguf` | 664 MB |

`scripts/fetch_deps.sh` copia visión y Vosk desde el proyecto Python y clona
llama.cpp. El LLM se descarga desde Hugging Face o se copia con `adb push`.
