# Eco Android

Asistente local para una persona con baja visión en Colombia. Lee billetes con
la cámara, escucha órdenes en español, responde con TTS y ejecuta acciones
críticas con código determinístico. No hay OCR ni LLM generativo en el teléfono.

[Documentación](docs/README.md) · [Arquitectura](docs/architecture.md) ·
[Puesta en marcha](docs/setup.md) · [Pruebas](docs/testing.md)

## Funcionalidad

- **Billetes**: detector + clasificador ONNX, sin OCR, con cajas y confianza.
- **Voz offline**: Moonshine Base ES + sherpa-onnx + Silero VAD; push-to-talk y
  manos libres.
- **Router local**: TF-IDF + regresión logística, 32 clases, 5,2 MB; si duda,
  pregunta. Suite JVM: 142 tests.
- **Asistente determinístico**: hora, conteo, billetera, gastos, recordatorios,
  alarmas, temporizadores, vueltas, porcentajes, linterna y volumen.
- **Memoria**: última pregunta, última respuesta, último gasto o resumen.
- **Multi-orden**: “dime la hora y anota cinco mil en taxi”.
- **Billetera**: abre contando, confirma, reintenta, guarda historial y descuenta
  cada compra.
- **Noticias**: una por defecto, dos o tres si se piden, sin repetir.
- **UI accesible**: pantalla Ahora para baja visión y pantalla Avanzado oculta
  con ajustes, métricas, chats y catálogo de tools.
- **Online opcional**: clima (Open-Meteo) y noticias (Google News RSS). El resto
  es local.

## Arquitectura en una frase

`UI Compose → AgentEngine → (AgentRouter determinístico | IntentRouter TF-IDF) →
tools determinísticas → stores JSON locales`.

El router solo elige la tool. El dinero, la hora, el conteo, los recordatorios y
la billetera no dependen del modelo. Ver [architecture.md](docs/architecture.md).

## Inicio rápido

Requisitos: JDK 17, Android SDK 35, `adb`, `curl`, `tar`, `unzip`.

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64

# Runtime de voz + modelo Moonshine + VAD (rutas ignoradas por git)
scripts/fetch_asr.sh

# Visión: copia los dos ONNX a android/app/src/main/assets/vision/
# o define SOURCE_MODELS y ejecuta scripts/fetch_deps.sh

cd android
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell am start -n com.juanvillota.eco/com.juanvillota.eco.MainActivity
```

El APK release con los modelos actuales ronda los **107 MB**. Los modelos
grandes no se versionan; ver [setup.md](docs/setup.md).

## Router y modelo

- `android/app/src/main/assets/intent_model.json`: 32 clases, 18.000 features,
  5,2 MB.
- Entrenamiento: `tools/intent/train_android_model.py`.
- Dataset: 75.033 ejemplos, 54,4 % limpios/parafraseados y 45,6 % ruido ASR.
- Métricas: 99,38 % en held-out limpio/ASR, 97,38 % en test ASR y 96,57 % en
  test difícil.
- Multi-orden: 99,20 % exact en 2.000 órdenes concatenadas.

Detalles en [intent-router.md](docs/intent-router.md).

## Voz

- Modelo: Moonshine Base ES v2 cuantizado, ~63 MB.
- Runtime: sherpa-onnx 2.0.4, CPU, sin red.
- VAD: Silero.
- Licencia del modelo: **Moonshine Community License, no comercial** para
  idiomas distintos del inglés.

Ver [asr.md](docs/asr.md) y [NOTICE.md](NOTICE.md).

## Privacidad

Imágenes, audio, textos, gastos y recordatorios se procesan y guardan en el
teléfono. Solo clima y noticias consultan internet, enviando la ciudad o el
tema. No hay cuentas, analytics ni telemetría. Ver [privacy.md](docs/privacy.md).

## Estructura

```text
android/app/src/main/java/com/juanvillota/eco/
  core/       asistente, router determinístico, stores, números y tiempo
  nlu/        router TF-IDF y features
  vision/     detector y clasificador ONNX
  speech/     Moonshine/sherpa-onnx, TTS, filtros de audio
  platform/   clima, noticias, recordatorios y diagnóstico
  ui/         Compose: Ahora, Avanzado y componentes
tools/intent/ dataset, entrenamiento y evaluación del router
scripts/      descarga de modelos y verificación
docs/         arquitectura, setup, pruebas, privacidad e historia
```

## Estado

Versión `0.0.1`. Release instalada y probada en un Infinix X6850 (Android 16,
arm64-v8a); también corre en el AVD `eco` (Android 35, x86_64). La voz se validó
con una prueba instrumentada y una prueba de micrófono; falta la evaluación con
30–50 comandos reales. Ver [testing.md](docs/testing.md) y
[roadmap.md](docs/roadmap.md).

## Licencia

Código: MIT. Modelos y dependencias: ver [NOTICE.md](NOTICE.md). El modelo de
voz no es comercial; si se distribuye Eco comercialmente, hay que reemplazarlo o
licenciarlo aparte.
