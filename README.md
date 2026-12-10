# Eco Android

Asistente para una persona con baja visión en Colombia. Lee billetes con la
cámara, escucha órdenes en español, habla con TTS y elige la herramienta con un
**router de intenciones local por texto**. No hay LLM generativo: el dinero, la
hora, el conteo, los recordatorios y la billetera se ejecutan con código
determinístico.

## Funcionalidad

- **Billetes**: detector + clasificador ONNX, sin OCR, con cajas y confianza.
- **Voz**: Moonshine Base ES offline con sherpa-onnx; captura push-to-talk solo mientras se
  mantiene presionado el botón.
- **Router de texto**: TF-IDF + regresión logística, 30 tools + `chat` +
  `unknown`; si duda, pregunta.
- **Memoria**: última pregunta, última respuesta, último gasto o resumen.
- **Multi-orden**: ejecuta varias órdenes separadas por y/luego/después.
- **Recordatorios**: AlarmManager, alarmas exactas y fallback inexacto.
- **Billetera**: abre contando billetes, confirma el conteo, permite reintentarlo,
  guarda el historial de aperturas y descuenta cada compra del efectivo.
- **Accesibilidad**: repetir la última respuesta, volumen y batería por voz.
- **Online opcional**: clima (Open-Meteo) y noticias (Google News RSS). Las
  noticias dan un titular por defecto, aceptan "dos" o "tres" y no repiten los
  ya leídos en la sesión. Si no
  hay conexión, responden “No hay conexión a internet”.
- **UI**: pantalla única para baja visión, cámara grande, conversación tipo
  registro y pantalla Avanzado oculta con ajustes, métricas y catálogo de tools.
  Al expandir una tool se ve su resumen, su entrada y la última salida.

## Skills y tools

El catálogo vive en `AgentToolCatalog` y alimenta la vista **Avanzado →
Herramientas del agente**:

| Skill | Tools |
|---|---|
| Asistente general | `time_now`, `help`, `open`, `memory`, `multi` |
| Voz y accesibilidad | `repeat_last`, `volume_control` |
| Teléfono | `battery_status`, `system_status` |
| Clima y noticias | `weather`, `news` |
| Recordatorios | `reminder`, `reminder_clock`, `reminder_list`, `reminder_cancel` |
| Linterna y manos libres | `torch`, `hands_free` |
| Billetes | `inspect_money`, `count_start`, `count_add`, `count_stop`, `count_total` |
| Billetera | `wallet_open`, `expense_add`, `expense_total`, `expense_list`, `wallet_summary`, `wallet_reset` |
| Calculadora | `math`, `percent`, `change` |

Cada tool declara parámetros, query JSON, implementación y un resumen corto.
La denominación de un billete es un resultado de `inspect_money`, no una tool
separada.

## Router de intenciones

- Modelo: `assets/intent_model.json` (TF-IDF de palabras + n-gramas de
  caracteres, regresión logística).
- Entrenamiento: `tools/intent/train_router.py`.
- Loop de ASR para dataset: `tools/intent/asr_loop.py` (gTTS → ffmpeg → Vosk small ES)
  para aprender los errores del ASR.
- Inferencia: `nlu/IntentRouter.kt`, Kotlin puro, sin ONNX, sin tokenizer.
- Si la confianza o el margen son bajos, el router pide una aclaración y no
  ejecuta una acción crítica.

## Requisitos

- JDK 17
- Android SDK 35, build-tools 35, platform-tools
- NDK 28.1, CMake 3.22.1 (solo para el módulo de visión)
- Gradle 8.13 (wrapper incluido)

## Compilar

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
cd android
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

## Instalar

```bash
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.juanvillota.eco.debug/com.juanvillota.eco.MainActivity
```

El paquete release es `com.juanvillota.eco`; el debug es
`com.juanvillota.eco.debug` y puede convivir con el release.

## Tests

```bash
cd android
./gradlew :app:testDebugUnitTest
```

La suite JVM cubre el router determinístico, el catálogo, los slots, los
recordatorios, la billetera y la normalización de texto. Las pruebas de teléfono
se hacen con `adb`/scrcpy sobre el Infinix.

## Assets y modelos

Los binarios no se versionan. Visión y ASR se preparan con
`scripts/fetch_deps.sh` o se copian desde `models/vision` y `models/voice`.
El router se versiona como JSON pequeño y no requiere descarga.

## Privacidad

Imágenes y audio se procesan en el teléfono. Solo clima y noticias consultan
internet, enviando la ciudad o el tema; no se envían fotos, audio ni
conversaciones.

## Estado

Versión `0.0.1`. Probado en Infinix X6850 (Android 16, arm64-v8a) y en el AVD
`eco` (Android 35, x86_64). El APK debug ronda los 90 MB.

## Estructura

```text
android/app/src/main/java/com/juanvillota/eco/
  core/       agente, router determinístico, tools, stores, números y tiempo
  nlu/        router de intenciones TF-IDF y trazas de tools
  vision/     ONNX de billetes
  speech/     Moonshine/sherpa-onnx, TTS, filtros de audio
  platform/   clima, noticias, diagnóstico y recordatorios
  ui/         Compose: Ahora, Avanzado y componentes
tools/intent/ dataset, aumento, ASR real, entrenamiento y evaluación
docs/         diseño, plan y verificación
scripts/      preparación de dependencias
```
