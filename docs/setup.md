# Puesta en marcha

## Requisitos

- Ubuntu/Linux con JDK 17.
- Android SDK 35 y build-tools 35.
- `adb` y, opcional, un teléfono arm64 o el AVD `eco` (x86_64).
- Python 3.10+ solo para entrenar o regenerar el router.
- `curl`, `tar`, `unzip` para los scripts de modelos.

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
```

## Modelos y binarios

Los modelos grandes no se versionan. El repositorio incluye el router
(`android/app/src/main/assets/intent_model.json`) y las muestras pequeñas.

### Voz: Moonshine Base ES + sherpa-onnx

```bash
scripts/fetch_asr.sh
```

Descarga y deja en rutas ignoradas por git:

| Recurso | Ruta | Tamaño |
|---|---|---:|
| Runtime sherpa-onnx | `android/app/libs/sherpa-onnx.aar` | ~42 MB |
| Modelo Moonshine ES | `android/app/src/main/assets/asr/moonshine-es/` | ~63 MB |
| Silero VAD | `android/app/src/main/assets/asr/silero_vad.onnx` | ~630 KB |

El modelo se copia una vez a `filesDir/asr/moonshine-es` al arrancar la app.
La licencia del modelo es **Moonshine Community License, no comercial** para
idiomas distintos del inglés. Ver [asr.md](asr.md) y `NOTICE.md`.

### Visión: detector y clasificador ONNX

Coloca los dos archivos en:

```text
android/app/src/main/assets/vision/
  billetes_detector.onnx
  billetes_classifier.onnx
```

O copia desde el proyecto Python legado:

```bash
SOURCE_MODELS=/ruta/al/proyecto/python scripts/fetch_deps.sh
```

El script también llama a `fetch_asr.sh`. Los tamaños esperados están en
`models/README.md` y `scripts/verify_ml_assets.sh`.

## Compilar

```bash
cd android
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

El APK release queda en `android/app/build/outputs/apk/release/app-release.apk`.
Con los modelos actuales ronda los **107 MB**.

## Instalar

```bash
adb install -r android/app/build/outputs/apk/release/app-release.apk
adb shell am start -n com.juanvillota.eco/com.juanvillota.eco.MainActivity
```

El paquete release es `com.juanvillota.eco`; el debug es
`com.juanvillota.eco.debug` y puede convivir con el release.

## Emulador

```bash
$ANDROID_HOME/emulator/emulator -avd eco -no-snapshot -gpu swiftshader_indirect
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
```

El AVD `eco` es Android 35, x86_64. El rendimiento del emulador no representa
al Infinix; úsalo para UI y pruebas funcionales, no para latencias.

## Tests

```bash
cd android
./gradlew :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.juanvillota.eco.qa.SherpaTest
```

La prueba de Sherpa carga el modelo y transcribe un WAV español en el
dispositivo. En el Infinix tarda unos 8 s la primera vez y valida que el
runtime, el modelo y el decoder funcionan.

## Router de intenciones

El modelo versionado ya está entrenado. Para regenerarlo:

```bash
python3 tools/intent/train_android_model.py --data data/intent
```

Requiere el dataset en `data/intent/` (no versionado) y las dependencias de
`tools/intent`. Más detalles en [intent-router.md](intent-router.md).

## Problemas comunes

- **Falta `sherpa-onnx.aar`**: ejecuta `scripts/fetch_asr.sh`.
- **Falta el modelo de visión**: copia los ONNX a `assets/vision/`.
- **El APK no compila por ABI**: el proyecto empaqueta `arm64-v8a` y `x86_64`;
  el AAR de sherpa trae varias ABI y Gradle descarta las no usadas.
- **La app no reconoce voz**: revisa el permiso de micrófono y el log
  `adb logcat -s EcoAsr:V`.
- **La cámara detecta fuera del visor**: el análisis se recorta al área visible;
  no cambies el `ResolutionSelector` sin mantener preview y análisis iguales.
