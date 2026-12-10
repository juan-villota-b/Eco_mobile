# Evaluación de ASR para Eco

Fecha: 2026-12-10. Estado: integrado y probado en el Infinix.

## Situación actual

- Motor: Vosk `vosk-android:0.3.47`.
- Modelo: `vosk-model-small-es-0.42` (español, ~38 MB comprimido, ~57,5 MB
  extraído).
- Ventajas: streaming nativo, bajo consumo, licencia Apache 2.0, ya integrado.
- Limitaciones: modelo pequeño de 2022, vocabulario fijo, sin puntuación ni
  mayúsculas, y errores altos con ruido, acento colombiano y frases largas.

## Candidato principal: Moonshine Base Spanish v2

Modelo: `sherpa-onnx-moonshine-base-es-quantized-2026-02-27`.

| Dato | Valor |
|---|---|
| Arquitectura | Moonshine v2, encoder streaming ergódico |
| Parámetros | ~62 M (base) |
| Tamaño en disco | ~63 MB (`encoder_model.ort` 20,5 MB + `decoder_model_merged.ort` 42,6 MB + tokens) |
| Empaquetado | 50,8 MB (`.tar.bz2`) |
| Idioma | Español específico |
| Puntuación/mayúsculas | Sí |
| Ejecución | CPU, offline, vía sherpa-onnx |
| Licencia | Moonshine Community License, **no comercial** para modelos no ingleses |

Ventaja clave: ocupa casi lo mismo que Vosk small, pero es un modelo de 2026
diseñado para edge y entrenado específicamente en español.

### Prueba empírica rápida

Audio de muestra incluido en el propio modelo: `test_wavs/0.wav`, 5,33 s,
22.050 Hz.

Vosk small español 0.42:

> no te montes que puede hacer tu país parker que egoísta que puedes hacer tu
> cuarto país

Moonshine Base Spanish v2 (int8, 2 hilos):

> No preguntes qué puede hacer tu país por ti. Pregunta qué puedes hacer qué
> por tu país.

RTF en este portátil (no en el Infinix): Vosk 0,134; Moonshine 0,361. Es una
sola muestra y no reemplaza la evaluación con las grabaciones reales, pero
muestra la diferencia de calidad.

## Alternativas

| Modelo | Tamaño | Ventaja | Riesgo |
|---|---:|---|---|
| **Moonshine Base ES v2** | ~63 MB | Español, edge, puntuación, mismo tamaño que Vosk | Licencia no comercial |
| **NeMo FastConformer ES CTC int8** | ~132 MB | 1.424 h de español, puntuación, robusto | Casi el doble de tamaño y más lento |
| **NeMo Canary 180M flash int8** | ~207 MB | Multilingüe con español | Muy grande para el APK |
| **Whisper tiny int8** | ~103 MB | Multilingüe, robusto | Más lento, alucina en silencios, no es específico de español |
| **Android SpeechRecognizer** | 0 MB | Mejor precisión típica | Depende de Google; puede usar red; no es local-first |

## Recomendación

Integrar **sherpa-onnx + Moonshine Base Spanish v2 + Silero VAD**, manteniendo:

- El mismo `AudioRecord`, filtro paso alto y compuerta de ruido.
- El mismo contrato `AsrState` y los modos push-to-talk / manos libres.
- Un flag para volver a Vosk durante la evaluación.

La ASR de Moonshine es no streaming, pero con VAD se segmenta por utterance:
la respuesta llega al terminar la frase, no palabra por palabra. Para órdenes
cortas es aceptable; si se necesitan parciales, se pueden mostrar los parciales
de Vosk o usar un modelo streaming de sherpa-onnx.

### Plan de integración

1. Añadir el AAR oficial de sherpa-onnx (recortado a `arm64-v8a`) o solo sus
   `.so` + API Kotlin.
2. Crear `SherpaAsr` con `Vad` + `OfflineRecognizer` y el modelo Moonshine ES.
3. Extraer el modelo del APK a `filesDir`, verificar tamaño/hash y mostrar su
   estado en la pantalla avanzada.
4. Reutilizar la captura actual; el VAD cierra la utterance y dispara el
   reconocimiento.
5. Medir en el Infinix: latencia, RAM, batería y precisión con 30–50 comandos
   grabados con la voz del usuario.
6. Comparar contra Vosk con el mismo set; conservar el mejor.

### Costo esperado

- Modelo: +63 MB (reemplaza los 57,5 MB de Vosk).
- Runtime sherpa-onnx arm64: ~20–30 MB.
- APK final estimado: +25–35 MB respecto al actual.

## Resultado en el Infinix

Prueba instrumentada `SherpaTest` (2026-12-10):

- Modelo copiado y cargado en **1.303 ms** (62,1 MB en `files/asr/moonshine-es`).
- Transcripción del audio de 5,33 s: "No preguntes qué puede hacer tu país por
ti. Pregunta qué puedes hacer qué por tu país."
- Tiempo total del test: 8,2 s, incluyendo carga y decodificación.
- Resultado: `tests=1, failures=0, errors=0`.

El camino de micrófono reutiliza la captura y los filtros que ya usaba Vosk;
VAD segmenta manos libres y push-to-talk bufferiza hasta soltar el botón.

## Decisión

Integrado Moonshine Base ES v2 con sherpa-onnx. La licencia no comercial es
válida para el proyecto académico. Si Eco se distribuye comercialmente, elegir
NeMo FastConformer ES o Whisper tiny, revisando la licencia del modelo y del
runtime.
