# Voz a texto

## Estado actual

Eco usa **Moonshine Base ES v2** con **sherpa-onnx** por defecto y permite
seleccionar **Vosk small** desde Avanzado. Moonshine viene en el APK; Vosk se
descarga la primera vez que se elige.

| Dato | Valor |
|---|---|
| Modelo | `sherpa-onnx-moonshine-base-es-quantized-2026-02-27` |
| Arquitectura | Moonshine v2, encoder/decoder específico de español |
| Parámetros | ~62 M |
| Tamaño en disco | ~63 MB |
| Runtime | sherpa-onnx 2.0.4, JNI arm64-v8a/x86_64 |
| VAD | Silero VAD, ventana 512 muestras a 16 kHz |
| Puntuación/mayúsculas | Sí |
| Licencia | Moonshine Community License, **no comercial** |

El modelo Moonshine se copia de `assets/asr/moonshine-es/` a
`filesDir/asr/moonshine-es/` la primera vez. El VAD se carga desde
`assets/asr/silero_vad.onnx`. Vosk se descarga desde alphacephei.com a
`files/vosk/`.

## Selección

`AsrManager` mantiene un solo motor activo. En Avanzado puedes elegir:

- **Moonshine**: incluido, sin descarga, mejor precisión.
- **Vosk**: modelo anterior, ~40 MB de descarga única; útil como respaldo.

El cambio detiene la captura y carga el motor elegido sin reiniciar la app.

## Captura

- `AudioRecord` a 16 kHz mono PCM16, fuente `VOICE_RECOGNITION` con fallback a
  `MIC`.
- `AudioFilters`: paso alto Butterworth de 100 Hz, medidor de nivel y compuerta
  de ruido adaptativa.
- **Push-to-talk**: acumula la utterance y decodifica al soltar el botón.
- **Manos libres**: Silero VAD cierra la utterance por silencio y la decodifica.
- `AcousticEchoCanceler` y `NoiseSuppressor` se activan si el dispositivo los
  soporta.
- La decodificación corre en el hilo de captura; no bloquea la UI.

## Decodificación

`SherpaAsr` crea un `OfflineRecognizer` con:

```kotlin
OfflineRecognizerConfig(
    featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
    modelConfig = OfflineModelConfig(
        moonshine = OfflineMoonshineModelConfig(
            encoder = "encoder_model.ort",
            mergedDecoder = "decoder_model_merged.ort",
        ),
        tokens = "tokens.txt",
        numThreads = 2,
        provider = "cpu",
    ),
)
```

Cada utterance se decodifica con un `OfflineStream` independiente. El texto
sale con puntuación y mayúsculas; el asistente lo normaliza después.

## Evidencia en el Infinix

Prueba instrumentada `SherpaTest` (2026-12-10):

```text
Modelo Moonshine listo en 1.303 ms (62,1 MB)
Transcripción: No preguntes qué puede hacer tu país por ti.
               Pregunta qué puedes hacer qué por tu país.
tests=1 failures=0 errors=0
```

El audio de prueba dura 5,33 s y se decodificó en unos 4,6 s en el Infinix con
2 hilos. Es una frase larga; para órdenes de 2–4 s la latencia esperada es
menor, pero falta medirla con la voz real del usuario.

## Por qué Moonshine es el predeterminado

En la misma muestra de 5,33 s:

- **Vosk small español 0.42**: “no te montes que puede hacer tu país parker que
  egoísta que puedes hacer tu cuarto país”.
- **Moonshine Base ES v2**: la frase correcta con puntuación.

Moonshine ocupa casi lo mismo que Vosk small (~63 MB vs ~57,5 MB extraídos),
pero es un modelo de 2026 específico de español y con puntuación. Vosk queda
como alternativa descargable. La licencia no
comercial es el principal costo; para distribución comercial hay que cambiarlo.

## Alternativas evaluadas

| Modelo | Tamaño | Ventaja | Riesgo |
|---|---:|---|---|
| Moonshine Base ES v2 | ~63 MB | Español, edge, puntuación, mismo tamaño que Vosk | Licencia no comercial |
| NeMo FastConformer ES CTC int8 | ~132 MB | 1.424 h de español, robusto | Doble tamaño y más lento |
| NeMo Canary 180M int8 | ~207 MB | Multilingüe | Muy grande para el APK |
| Whisper tiny int8 | ~103 MB | Multilingüe | Más lento y alucina en silencios |
| Android SpeechRecognizer | 0 MB | Mejor precisión típica | Depende de Google/red |

## Preparar el modelo

```bash
scripts/fetch_asr.sh
```

Descarga el AAR de sherpa-onnx, el modelo Moonshine y el VAD. Las rutas están
ignoradas por git. Para actualizar el modelo, cambia las URLs del script y el
`MODEL_MARKER` de `SherpaAsr`.

## Pendiente

Grabar 30–50 comandos con la voz del usuario y el micrófono del Infinix, medir
WER/latencia y comparar contra el dataset. Es la validación que falta antes de
dar la voz por cerrada.
