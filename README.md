# Eco Android

Asistente offline para una persona con baja visión en Colombia. Lee billetes
con la cámara, escucha órdenes en español, habla con TTS y conversa con un
modelo local **LFM2.5-1.2B-Instruct**. El dinero, la hora, el conteo, los
recordatorios y la billetera se ejecutan con código determinístico: el modelo
no inventa cifras críticas.

## Funcionalidad

- **Billetes**: detector + clasificador ONNX, sin OCR, con cajas y confianza.
- **Voz**: Vosk offline en español; captura push-to-talk solo mientras se
  mantiene presionado el botón.
- **Conversación**: LFM2.5-1.2B Q4_0 local, con un protocolo de tools/skills.
- **Recordatorios**: AlarmManager, alarmas exactas y fallback inexacto.
- **Billetera**: efectivo inicial del día, compras, gasto y saldo.
- **UI**: pantalla única para baja visión, cámara grande, conversación tipo
  registro y pantalla Avanzado oculta con ajustes, métricas y catálogo de tools.

## Skills y tools

El catálogo vive en `AgentToolCatalog` y alimenta tanto el prompt del agente
como la vista **Avanzado → Herramientas del agente**:

| Skill | Tools |
|---|---|
| Asistente general | `time_now`, `help` |
| Recordatorios | `reminder`, `reminder_clock`, `reminder_list`, `reminder_cancel` |
| Cámara | `camera`, `torch`, `camera_settings` |
| Billetes | `inspect_money`, `count_start`, `count_add`, `count_stop`, `count_total` |
| Billetera | `wallet_open`, `expense_add`, `expense_total`, `expense_list`, `wallet_summary`, `wallet_reset` |
| Calculadora | `math`, `percent`, `change` |
| Sistema | `system_status`, `open`, `hands_free` |

Cada tool declara parámetros, query JSON e implementación. La denominación de un
billete es un resultado de `inspect_money`, no una tool separada: una tool por
denominación duplicaría la misma capacidad siete veces.

## Modelo

El APK **no** incluye el LLM. La app descarga
`LFM2.5-1.2B-Instruct-Q4_0.gguf` (695.751.488 bytes) desde Hugging Face y
verifica su SHA-256 antes de cargarlo. El 350M queda retirado de esta etapa.

## Requisitos

- JDK 17
- Android SDK 35, build-tools 35, platform-tools, emulator
- NDK 28.1, CMake 3.22.1
- Gradle 8.13 (wrapper incluido)

## Compilar

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
cd android
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

Para el APK release local:

```bash
./gradlew :app:assembleRelease
```

El release debe firmarse con una keystore propia antes de distribuirse. Para
sideload se puede usar la debug key local, como en las pruebas del proyecto.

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
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
```

La suite instrumentada incluye 25 mensajes de texto variados contra el modelo
1.2B (`ConversationTextTest`). En el emulador es lenta porque el modelo corre
en CPU; en el teléfono es la referencia real.

## Assets y modelos

Los binarios no se versionan. `scripts/fetch_deps.sh` clona llama.cpp y copia
visión/Vosk desde el proyecto Python legado; el LLM se descarga desde la app.
Para un clone limpio, define `SOURCE_MODELS` con la ruta de esos assets o
colócalos en `models/vision` y `models/voice`.

## Privacidad

Imágenes, audio y texto se procesan en el teléfono. La descarga del LLM es la
única operación de red; no se envían fotos, audio ni conversaciones.

## Estado

Versión `0.0.1`. Validado en el AVD `eco` (Android 35, x86_64). La cámara,
micrófono, flash y rendimiento reales deben validarse en el dispositivo
objetivo (Infinix Note 40 Pro).

## Estructura

```text
android/app/src/main/java/com/juanvillota/eco/
  core/       agente, tools, stores, números y tiempo
  vision/     ONNX de billetes
  speech/     Vosk, TTS, filtros de audio
  llm/        llama.cpp y descarga del modelo
  ui/         Compose: Ahora, Avanzado y componentes
docs/         diseño y verificación
scripts/      preparación de dependencias
tools/        runner de QA
```
