# Plan — Eco Android

> **Etapa 3 (2026-12-10):** el LLM fue eliminado. El agente usa un router de
> intenciones local por texto, 29 tools y un inspector de trazas. Clima y
> noticias son online opcionales. Ver [`docs/plan-intent-router.md`](docs/plan-intent-router.md).
> Las secciones de LLM de este documento son históricas.


**Proyecto:** raíz de este repositorio  
**Estado (2026-12-09):** plan ejecutado end-to-end en el emulador `eco`. Core,
UI y ML integrados en `main`; rediseño Intaglio de la pantalla Ahora
(`docs/design/eco-ui-redesign.md`), catálogo de skills/tools visible en Avanzado
y billetera diaria con efectivo, compras y saldo; router de texto local, 129 tests JVM y 41 tests instrumentados en verde; APK debug y release firmado para sideload verificados.
Evidencia completa en [`docs/verification.md`](docs/verification.md).  
**Pendiente:** validación en el Infinix real (rendimiento, cámara, micrófono,
batería/temperatura) del router y la visión; el emulador no representa al teléfono.

---

## 1. Objetivo

Migrar Eco a una app Android nativa que corra **todo en el teléfono**:

- Detección de billetes con detector de una clase + clasificador de 7 clases.
- Voz a texto offline con Moonshine Base ES y sherpa-onnx.
- Texto a voz local.
- Agente determinístico para dinero, hora, conteo, recordatorios, vueltas y
  navegación.
- LLM local **LFM2.5-1.2B-Instruct Q4_0** como único modelo de esta etapa.
- **Sin OCR**: se elimina Tesseract y toda la ruta “leer texto”.
- UI minimalista para baja visión.
- Pantalla avanzada oculta para métricas, modelos, arquitectura y diagnóstico.

---

## 2. Restricciones y decisiones

1. **No hay teléfono físico en esta etapa.** Todo se valida en el emulador
   Android `eco` (Android 35, x86_64). El rendimiento del emulador no
   representa al Infinix Note 40 Pro.
2. **1.2B es el modelo de esta etapa.** El flujo completo se valida con
   LFM2.5-1.2B-Instruct; el 350M queda retirado.
3. **Sin OCR.** No se instala Tesseract4Android ni se porta `app/ocr.py`.
4. **Lo crítico no pasa por el LLM.** El LLM conversa y redacta; el dinero, la
   hora, el conteo y los recordatorios son determinísticos.
5. **Kotlin + Compose** para UI y plataforma. **C++/JNI** para llama.cpp.
   **Moonshine Base ES** con sherpa-onnx para ASR. **Android TTS** como base; Piper/sherpa-onnx como
   evolución.
6. **Emulador x86_64 + arm64-v8a** en el APK, para probar en emulador y quedar
   listo para el Infinix.
7. **Los modelos no se commitean.** Se preparan con `scripts/fetch_deps.sh` o se
   descargan en el primer arranque.

---

## 3. Hardware objetivo

Dos variantes del Infinix Note 40 Pro:

| | 4G | 5G |
|---|---|---|
| Chip | Helio G99 Ultimate | Dimensity 7020 |
| CPU | 2× A76 2.2 GHz + 6× A55 2.0 GHz | 2× A78 2.2 GHz + 6× A55 2.0 GHz |
| GPU | Mali-G57 MC2 | IMG BXM-8-256 |
| RAM | 8 GB / 12 GB | 8 GB |
| Almacenamiento | 256 GB | 256 GB |
| Android | 14 / XOS 14 | 14 / XOS 14 |

Presupuesto:

- Visión: ~16 MB.
- Moonshine Base ES: ~64 MB + runtime sherpa-onnx arm64.
- TTS: variable; Android TTS no ocupa modelo propio.
- LFM2.5-1.2B Q4_0: ~696 MB.
- App + nativos: ~100–150 MB.

El Infinix de 8 GB es el mínimo justo para 1.2B; el de 12 GB es el objetivo
cómodo.

---

## 4. Herramientas instaladas

### Sistema y Android

| Herramienta | Versión / ruta |
|---|---|
| JDK | OpenJDK 17.0.21.1 (`/usr/lib/jvm/java-17-openjdk-amd64`) |
| Android SDK | `$HOME/Android/Sdk` (platform 35) |
| Build Tools | 35.0.0 |
| Platform Tools | 37.0.3 (adb 1.0.41) |
| Emulator | 37.3.10.0 |
| AVD | `eco` (Android 35, default x86_64) |
| NDK | 28.1.13356709 |
| CMake | 3.22.1 |
| Gradle | 8.13 (`$HOME/Android/gradle-8.13`) |
| Android Studio | 2026.2.3.6 (snap) |
| scrcpy | 3.3.4 |
| FFmpeg | 8.0.1 |
| Node.js / npm | 22.22.1 / 9.2.0 |
| Maestro | 2.13.0 (`~/.maestro/bin`) |
| bundletool | 1.18.3 (`~/bin/bundletool`) |
| jadx | 1.5.7 (`~/bin/jadx`) |
| apkanalyzer | SDK command-line tools |
| MCP Android | `androidbuild-mcp` 0.1.1, `scrcpy-mcp` 0.5.0 |

### Dependencias Android previstas

| Dependencia | Uso |
|---|---|
| `com.microsoft.onnxruntime:onnxruntime-android:1.22.0` | Detector + clasificador |
| `sherpa-onnx.aar` (local, ABI arm64/x86_64) | ASR offline |
| `androidx.camera:camera-*:1.4.2` | Cámara |
| `androidx.compose:compose-bom:2025.06.01` | UI |
| `llama.cpp` commit `882eca0` | LLM 1.2B |
| Android `TextToSpeech` | TTS base |
| `okhttp:4.12.0` | Descarga de modelos |

### MCP configurado

`opencode.jsonc` incluye:

- `androidbuild`: build, install, launch, logcat, tests.
- `scrcpy`: espejo, screenshots, toques, UI tree.

Si `scrcpy-mcp` falla por la versión de Node, instalar Node 24 y apuntar el MCP
a ese binario. Node 22 lo inicia correctamente en la prueba inicial.

---

## 5. Estructura del repositorio

```text
Vision_mobile/
├── plan.md
├── AGENTS.md
├── opencode.jsonc
├── .opencode/agents/
│   ├── android-core.md
│   ├── android-ui.md
│   ├── android-ml.md
│   └── android-qa.md
├── android/
│   ├── app/
│   ├── llama/              módulo JNI de llama.cpp
│   └── gradle/
├── models/                 modelos locales (ignorado por git)
├── vendor/                 llama.cpp fijado (ignorado por git)
├── scripts/fetch_deps.sh
└── .slim/                  worktrees y estado de orquestación
```

`android/` contiene el esqueleto inicial: Gradle, manifest, tema, `AppContainer`
parcial, `MainActivity` mínima y módulo `llama`. Falta implementar core, UI, ML
y QA.

---

## 6. Estrategia de modelos

### Visión

- `models/vision/billetes_detector.onnx`: YOLO26n 1 clase, `640×640`, salida
  `[1,300,6]`.
- `models/vision/billetes_classifier.onnx`: 7 clases, `224×224`, salida
  `[1,7]`.
- ONNX Runtime Android con CPU/XNNPACK; NNAPI solo si la medición lo justifica.
- Preprocesado idéntico al Python: borde 3%, letterbox, recorte adaptativo 0%/5%,
  4 rotaciones, `/255`.
- Umbral combinado 0.90; guardias de caja pequeña y ambigüedad 5.000/10.000/20.000.

### LLM

- **Modelo:** `LFM2.5-1.2B-Instruct-Q4_0.gguf`, 696 MB.
  URL: `https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/resolve/main/LFM2.5-1.2B-Instruct-Q4_0.gguf`
- Runtime: `llama.cpp` por JNI, usando el módulo `android/llama` copiado del
  ejemplo oficial.
- Contexto 4096, 4 hilos, `predictLength` 256–512.
- El modelo se descarga o se copia a `filesDir/models/`; no va en el APK.
- Si el modelo no está, la app funciona sin LLM y usa respuestas determinísticas.

### Voz

- Moonshine Base ES: assets `asr/moonshine-es/`, copiado a `filesDir/asr/`.
- TTS: Android `TextToSpeech` con locale `es-MX`/`es-CO`.
- Piper/sherpa-onnx queda como fase posterior; la interfaz `TtsEngine` debe
  permitir cambiarlo sin tocar la UI.

---

## 7. Subagentes y worktrees

### Lanes mínimos

| Agente | Rama | Worktree | Propiedad | Entregable |
|---|---|---|---|---|
| `android-core` | `omos/android-core` | `.slim/worktrees/android-core` | `core/**`, `data/**`, tests JVM | Agente, números, horas, conteo, gastos, recordatorios, chats, métricas, ajustes |
| `android-ui` | `omos/android-ui` | `.slim/worktrees/android-ui` | `ui/**`, `res/**` | Pantalla Ahora y Avanzado, tema, accesibilidad |
| `android-ml` | `omos/android-ml` | `.slim/worktrees/android-ml` | `vision/**`, `speech/**`, `llm/**`, `android/llama/**`, `app/src/main/cpp/**`, assets | ONNX, Moonshine/sherpa-onnx, TTS, HUD |
| `android-qa` | `omos/android-qa` | `.slim/worktrees/android-qa` | `androidTest/**`, `tools/**`, `docs/**` | Pruebas instrumentadas, APK, rendimiento, evidencia |

### Reglas

1. Los worktrees ya existen en `.slim/worktrees/` con ramas `omos/*`; el
   orquestador los reutiliza y mantiene `.slim/worktrees.json`.
2. Cada subagente recibe la ruta absoluta de su worktree y no sale de ahí.
3. Archivos compartidos (`AppContainer.kt`, `MainActivity.kt`,
   `build.gradle.kts`, `settings.gradle.kts`) los integra solo el orquestador.
4. Antes de lanzar lanes, el orquestador deja contratos/interfaces estables en
   `main`.
5. Cada lane compila o pasa sus pruebas y reporta comandos, exit status y
   evidencia.
6. La integración se hace al final, en una sola pasada, y se valida en el estado
   integrado.
7. No se commitean modelos, binarios, `build/`, `.gradle/` ni worktrees.
8. Si un lane falla dos veces por la misma causa, se detiene y se replantea.

### Dependencias entre lanes

```text
Contratos base (orquestador)
        │
        ├── android-ml ──┐
        ├── android-core ┤
        │                ├── android-ui
        │                │
        └────────────────┴── android-qa (después de integrar)
```

`android-ui` puede avanzar con mocks de estado mientras core/ml terminan.

---

## 8. Fases

### Fase 0 — Entorno y tooling ✅

- SDK, emulador, NDK, CMake, Gradle, Android Studio, scrcpy, Maestro, bundletool,
  jadx, MCP.
- AVD `eco`.
- `opencode.jsonc` y agentes.
- `scripts/fetch_deps.sh`.
- Commit base `e8d2bf1`.
- Worktrees `android-core`, `android-ui`, `android-ml` y `android-qa` creados.

**Pendiente:** ejecutar `scripts/fetch_deps.sh` para traer llama.cpp y modelos.

### Fase 1 — Esqueleto compilable

- Completar `AppContainer`, `EcoApp`, `MainActivity`.
- Gradle wrapper y `local.properties`.
- Tema, recursos, strings.
- Build debug vacío + instalación en emulador.
- Contratos: `VisionResult`, `AgentResult`, `UiState`, `LlmState`.

**Aceptación:** `./gradlew :app:assembleDebug` y la app abre en `eco`.

### Fase 2 — Core determinístico

- `SpanishNumbers`, `SpanishTime`, `AgentEngine`, `Ledger`, `ReminderStore`,
  `ExpenseStore`, `ChatStore`, `MetricsStore`, `SettingsStore`.
- Pruebas JVM.
- Sin OCR.

**Aceptación:** comandos de conteo, hora, vueltas, gastos y recordatorios
funcionan sin LLM.

### Fase 3 — Visión

- Detector + clasificador ONNX.
- Preprocesado y guardias.
- Cámara CameraX y modo “probar muestra”.
- Estabilidad temporal y anuncio TTS.

**Aceptación:** 20.000, 10.000 y dos billetes dan el resultado esperado; FPS
estable; sin anuncios falsos.

### Fase 4 — Voz y LLM 1.2B

- Moonshine + extracción de modelo.
- TTS Android.
- llama.cpp JNI + LFM2.5-1.2B.
- Descarga/copia de modelo y streaming.
- Fallback determinístico si el LLM no está.

**Aceptación:** conversación corta en español; el flujo crítico sigue funcionando
sin LLM; memoria estable en emulador.

### Fase 5 — UI final y accesibilidad

- Pantalla Ahora: botón gigante, estado, última respuesta, repetir/detener.
- Avanzado oculto: ajustes, métricas, modelos, arquitectura, diagnóstico.
- TalkBack, contraste, texto 200%, haptics, sin configuración obligatoria.

**Aceptación:** flujo principal con una mano y sin mirar; avanzado no aparece en
la navegación normal.

### Fase 6 — Model manager y empaquetado

- Descarga del 1.2B con progreso, SHA-256 y reanudación.
- Gestión de almacenamiento y borrado.
- APK/AAB, `arm64-v8a` + `x86_64`, 16 KB page size.
- Sin analítica, sin cuentas, sin nube.

**Aceptación:** instalación limpia, descarga, funcionamiento offline y borrado
de datos.

### Fase 7 — QA y release

- Pruebas instrumentadas, Maestro, capturas, `adb logcat`.
- `apkanalyzer`, `bundletool`, `jadx`.
- Perfilado de memoria, batería y temperatura.
- Prueba con 1.2B en emulador y en el Infinix.
- Documento de evidencia.

**Aceptación:** sin crashes/ANR en el flujo principal; evidencia reproducible.

---

## 9. UI propuesta

### Pantalla “Ahora”

- Título “Eco” y estado (“Listo”, “Escuchando”, “Pensando”, “Hablando”).
- Botón gigante de 160–200 dp: “Hablar” / “Manos libres”.
- Última respuesta en texto grande.
- Botones “Repetir” y “Detener”.
- Vista de cámara opcional para acompañantes.
- Botones de muestra para probar visión sin cámara.
- Campo de texto para comandos sin micrófono.

### Pantalla “Avanzado” (oculta)

- Ajustes: umbral, FPS, anuncios, voz, bajo consumo, tema, texto.
- Métricas: visión, ASR, TTS, LLM, RAM, temperatura, batería.
- Modelos: nombre, tamaño, hash, licencia, ruta, estado.
- Arquitectura: diagrama y versiones.
- Diagnóstico: self-test, logs, exportar JSON/CSV.
- Descarga/carga del LLM 1.2B.
- Acceso: mantener pulsado el título o 5 toques en “Acerca de”.

### Accesibilidad

- TalkBack, semántica, regiones vivas.
- Contraste alto, texto escalable, botones de 96 dp.
- Haptics y earcons.
- Sin animaciones innecesarias.
- La configuración nunca es obligatoria.

---

## 10. Comandos de desarrollo

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
export PATH="$HOME/Android/Sdk/platform-tools:$HOME/Android/Sdk/emulator:$HOME/Android/gradle-8.13/bin:$HOME/bin:$HOME/.maestro/bin:$PATH"

# Dependencias (llama.cpp + modelos)
bash scripts/fetch_deps.sh

# Emulador
$ANDROID_HOME/emulator/emulator -avd eco -no-snapshot -gpu swiftshader_indirect -memory 2048 -cores 4 &

# Build / instalar
cd android
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.juanvillota.eco.debug/com.juanvillota.eco.MainActivity

# Ver en vivo
scrcpy --window-title "Eco" --stay-awake
adb logcat -s Eco:V AndroidRuntime:E
adb exec-out screencap -p > /tmp/opencode/eco.png

# Pruebas
./gradlew :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest
```

---

## 11. Riesgos

| Riesgo | Mitigación |
|---|---|
| Emulador lento para 1.2B | Usarlo para integración, no para rendimiento; medir en Infinix después |
| RAM del emulador | 2 GB, 4 cores; cerrar apps; no correr 1.2B en emulador |
| llama.cpp no compila para x86_64 | Probar primero `arm64-v8a` y `x86_64` por separado; reducir variantes CPU |
| ONNX no rinde en emulador | CPU/XNNPACK; comparar LiteRT/NCNN solo si hace falta |
| Moonshine no carga en el emulador | Es offline; validar extracción y ABI x86_64 |
| TTS Android sin voz española | Fallback a texto; integrar Piper/sherpa después |
| Falta de modelo 1.2B | Descarga o `adb push`; la app funciona sin LLM |
| Conflictos de worktrees | Propiedad de archivos y contratos congelados antes de lanes |
| Licencia AGPL de YOLO | Uso personal/sideload; revisar antes de distribuir |
| 16 KB page size | NDK 28.1 + `zipalign -P 16` + prueba en Android 15 |

---

## 12. Siguiente sesión — orden exacto

1. Ejecutar `scripts/fetch_deps.sh`.
2. Completar el esqueleto para que `assembleDebug` funcione.
3. Lanzar `android-core` y `android-ml` en paralelo sobre los worktrees ya creados.
5. Lanzar `android-ui` con mocks cuando los contratos estén estables.
6. Integrar core + ml + ui en `main`.
7. Lanzar `android-qa` sobre el estado integrado.
8. Medir 1.2B en emulador y documentar; 1.2B queda para el Infinix.

---

## 13. Herramientas opcionales que faltan

- `perfetto` host CLI (el emulador ya trae `perfetto` device-side).
- `simpleperf`/`ndk-stack` (incluidos en el NDK).
- `scrcpy-mcp` con Node 24 si la versión actual falla.
- Piper/sherpa-onnx Android para TTS de mayor calidad.
- Firebase Test Lab o un dispositivo físico para la validación final.
