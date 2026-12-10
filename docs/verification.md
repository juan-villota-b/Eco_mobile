# Eco Android — verificación instrumentada (QA)

> Nota de versión: las primeras secciones documentan la corrida histórica con
> LFM2.5-350M. La versión actual y las secciones de cierre usan
> **LFM2.5-1.2B-Instruct-Q4_0**; el 350M queda retirado.

Fecha: 2026-12-09. Rama: `omos/android-qa`. Worktree:
`.slim/worktrees/android-qa`. Estado validado: `main` integrado (core + UI +
ML) con 95 tests JVM en verde.

Esta verificación usa el APK integrado tal como está: no se modificó código de
app, Gradle, manifest ni recursos. Todo el trabajo vive en
`android/app/src/androidTest/**`, `tools/qa_smoke.sh` y este documento.

## Entorno

| Elemento | Valor |
|---|---|
| Emulador | AVD `eco`, `emulator-5554`, Android 15 / SDK 35, x86_64 |
| Modelo | Android SDK built for x86_64 (AOSP, sin capa de fabricante) |
| TTS | eSpeak NG (`com.reecedunn.espeak`), `tts_default_synth` configurado, 141 voces |
| Modelo LLM | `/data/data/com.juanvillota.eco.debug/files/models/LFM2.5-350M-Q4_0.gguf` (219.309.792 bytes) |
| Modelo Vosk | `files/vosk/vosk-model-small-es-0.42` (57,5 MB) |
| JDK / SDK | JDK 17, Android SDK 35, build-tools 35, NDK 28.1 |
| RAM del emulador | 2.5 GB (`MemTotal: 2532428 kB`) |

No hay teléfono físico: **ningún número de este documento representa al Infinix
del usuario** (ver Limitaciones).

## Comandos exactos y exit status

Build inicial (incluye la compilación nativa de `:llama`, ~6 min la primera vez):

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
cd android
./gradlew :app:assembleDebug --console=plain
# exit 0 — BUILD SUCCESSFUL in 4m 5s
```

Build del APK de instrumentación:

```bash
./gradlew :app:assembleDebugAndroidTest --console=plain
# exit 0 — BUILD SUCCESSFUL
```

Suite completa (comando de validación):

```bash
./gradlew :app:connectedDebugAndroidTest --console=plain \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
# exit 0 — Starting 15 tests on eco(AVD) - 15
#          Finished 15 tests on eco(AVD) - 15
#          BUILD SUCCESSFUL in 45s
```

Runner reproducible (build + install sin borrar datos + permisos + modelo +
suite + evidencia):

```bash
./tools/qa_smoke.sh
# exit 0 — 15 tests, 0 failures, 0 skipped, 0 FATAL/ANR
```

`-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true` es necesario:
por defecto AGP **desinstala** las APKs al terminar `connectedDebugAndroidTest`,
lo que borra `files/models` (219 MB) y fuerza a recargar el GGUF en cada
corrida. El script nunca ejecuta `adb uninstall` ni `pm clear`.

## Resultado global

| Métrica | Valor |
|---|---|
| Tests ejecutados | **15** |
| Fallos | **0** |
| Omitidos | **0** |
| Errores | **0** |
| FATAL EXCEPTION / ANR en logcat | **0** |
| Exit `connectedDebugAndroidTest` | **0** |

Tiempo de la suite en el reporte JUnit: 35,6 s (clases en paralelo de
instrumentación no aplica; es suma de casos). Duración total del comando:
44–45 s incluyendo instalación.

### Tabla por clase

| Clase | Tests | Resultado | Tiempos (s) |
|---|---|---|---|
| `ManifestAndNativeTest` | 2 | OK | 0,010 / 0,009 |
| `VisionEngineTest` | 1 | OK | 1,814 |
| `AppSmokeTest` | 2 | OK | 3,487 / 1,787 |
| `CommandsTest` | 4 | OK | 3,138 / 4,501 / 2,997 / 2,979 |
| `VisionUiTest` | 2 | OK | 2,503 / 1,892 |
| `TtsTest` | 1 | OK | 0,102 |
| `VoskTest` | 1 | OK | 0,637 |
| `LlmTest` | 1 | OK | 3,470 |
| `ReminderAlarmTest` | 1 | OK | 5,568 |

Reporte XML/HTML copiado en
`qa-artifacts/20261209-173632/androidTest-results/` y
`androidTest-reports/`.

## Evidencia por área

### Permisos y librerías nativas

`EcoQaManifest` (logcat de la corrida completa):

```text
Permisos declarados: [CAMERA, INTERNET, POST_NOTIFICATIONS,
 RECEIVE_BOOT_COMPLETED, RECORD_AUDIO, SCHEDULE_EXACT_ALARM, VIBRATE,
 com.juanvillota.eco.debug.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION]
nativeLibraryDir=/data/app/.../lib/x86_64 extractNativeLibs=true
libai-chat.so -> 675424 bytes
libllama.so -> 53431472 bytes
libggml.so -> 1754344 bytes
libggml-cpu.so -> 4986056 bytes
```

Confirma el empaquetado JNI legacy (`extractNativeLibs=true`), necesario porque
llama.cpp carga su backend CPU desde `nativeLibraryDir`.

### Visión ONNX (sin OCR)

Corrida enfocada de `VisionEngineTest` (el pipeline real de dos etapas):

| Asset | Estado | Detecciones | Confianza | Inferencia |
|---|---|---|---|---|
| `samples/20000.jpg` | `single` | 20000 | **0,98454** | **386,74 ms** |
| `samples/10000.jpg` | `single` | 10000 | **0,97598** | **150,14 ms** |
| `samples/dos-billetes.jpg` | `multiple` | 5000 + 100000 | **0,91130** / **0,90153** | **290,24 ms** |

La corrida completa reprodujo el mismo resultado (0,98454 / 0,97598 /
0,91130 + 0,90153) con 181,7 / 174,65 / 303,05 ms. El umbral combinado por
defecto es 0,90 y ambos billetes de la muestra doble quedan por encima.

La UI valida además los textos hablados: `sample_20000` → “veinte mil pesos”;
`sample_two` → “Veo 2 billetes” + “cien mil pesos” + “cinco mil pesos”.

### LLM local LFM2.5-350M-Q4_0

Corrida enfocada de `LlmTest` (llama.cpp, x86_64 del emulador):

```text
LLM loadModel=true loadMs=1637
LLM answer='Soy una herramienta de asistencia para personas con baja visión.'
chatMs=592 tokensPerSecond=23.688663
```

En la suite completa (proceso más cargado) se midió `loadMs=2391`, `chatMs=1074`,
`30.75 tok/s`; una segunda reproducción dio `loadMs=2340`, `chatMs=404`,
`19.80 tok/s`. La variación es esperable en un emulador compartido.

Memoria del proceso de test con el GGUF cargado (PSS, no RSS; el mmap del
modelo es parcialmente compartido):

```text
Memoria (modelo cargado): totalPss=629693kB nativePss=265365kB
dalvikPss=11386kB privateDirty=361088kB javaHeap=13MB javaMax=576MB
Memoria (tras generar):   totalPss=630125kB nativePss=266429kB
```

El muestreo de `dumpsys meminfo` durante la suite registra picos de PSS de
393–466 MB antes del caso LLM. La cifra incluye visión, Vosk, TTS y el runtime
Compose, no solo el modelo.

### TTS

```text
TTS synth=com.reecedunn.espeak status=READY language=es-CO message=
```

`AndroidTts.initialize()` se ejecutó en el hilo principal y el estado llegó a
`READY` (no `UNAVAILABLE`/`INITIALIZING`) con voz española. El test se omite con
`Assume` si `tts_default_synth` es `null`, para distinguir un fallo de app de un
emulador sin motor de voz.

### Vosk

```text
Vosk listo en 2111ms, modelo=.../files/vosk/vosk-model-small-es-0.42,
tamaño=57.5MB
```

El modelo se extrae del asset `vosk/vosk-model-small-es-0.42.zip`, existe
`conf/model.conf`, pesa >30 MB y `asrState.isAvailable` es verdadero. En la
suite completa la carga en caliente fue de 405–846 ms.

### Recordatorio y alarma exacta

`ReminderAlarmTest` concede `SCHEDULE_EXACT_ALARM` vía appops (UiAutomation),
programa un recordatorio a +2 s, y verifica el receptor real:

```text
EcoQaAlarm: Programado recordatorio id=1 para ...
EcoQaAlarm: Resultado alarma id=1 pending=false notified=true
```

El recordatorio desaparece de `ReminderStore` y la notificación con el mismo id
aparece en `NotificationManager.activeNotifications` (POST_NOTIFICATIONS
concedido). Sin alarma exacta el test se omite, porque el fallback inexacto no
permite medir 4 s de forma fiable.

### Comandos de texto

Los cuatro comandos deterministas se envían por la UI real
(`command_input` + `send_button` con `performScrollTo`):

| Entrada | Texto esperado en `answer_text` |
|---|---|
| `¿Qué día es hoy?` | “Hoy es …” |
| `cuanto es 50 mil mas 20 mil` | “setenta mil pesos” |
| `pague con 50 y vale 32` | “dieciocho mil pesos” |
| `recuerdame en 10 minutos tomar agua` | “tomar agua” + recordatorio en `ReminderStore` |

El recordatorio se cancela después por el mismo cuadro de texto y se comprueba
que no queda pendiente.

## Verificación del APK

APK: `android/app/build/outputs/apk/debug/app-debug.apk`,
**180.643.963 bytes (172,3 MiB)**.

```text
apkanalyzer apk summary      -> com.juanvillota.eco.debug  1  0.1.0-debug   (exit 0)
apkanalyzer manifest perm... -> CAMERA, RECORD_AUDIO, INTERNET, POST_NOTIFICATIONS,
                                SCHEDULE_EXACT_ALARM, RECEIVE_BOOT_COMPLETED, VIBRATE
apkanalyzer files list       -> lib/x86_64/{libai-chat,libllama,libggml,libggml-cpu}.so
                                assets/samples/{20000,10000,dos-billetes}.jpg
                                assets/vision/{detector,classifier}.onnx
                                assets/vosk/vosk-model-small-es-0.42.zip
jadx --version               -> 1.5.7
jadx --single-class com.juanvillota.eco.MainActivity
                             -> MainActivity.java generado (exit 3 por 2 errores no
                                fatales de clases internas; el archivo es válido)
bundletool version           -> 1.18.3
```

`bundletool` no aplica al flujo de QA actual: el proyecto produce APK debug, no
AAB. Se dejó constancia de la versión; para release habría que generar el bundle
y validarlo con `bundletool validate --bundle`.

Comprobaciones `adb`:

```bash
adb shell pm path com.juanvillota.eco.debug
adb shell run-as com.juanvillota.eco.debug ls -l files/models/
adb shell run-as com.juanvillota.eco.debug ls -l files/vosk/vosk-model-small-es-0.42/conf/
```

## Artefactos

En `qa-artifacts/20261209-173632/` (corrida canónica de la suite completa):

```text
gradle-connected.log       log de Gradle (Starting/Finished 15 tests)
logcat.txt                 logcat completo; 0 FATAL EXCEPTION / ANR
screenshot.png             captura del emulador al final de la suite
meminfo.txt                dumpsys meminfo posterior (proceso ya cerrado)
package.txt                dumpsys package del APK
qa_smoke.log               log del runner
androidTest-results/       XML JUnit
androidTest-reports/       reporte HTML
```

`qa-artifacts/20261209-173803/` es una reproducción de la suite completa (15/15)
con muestreo de memoria (`meminfo-samples.txt`, `meminfo-peak.txt`). Ambos
directorios están ignorados por git (`qa-artifacts/`).

## Limitaciones del emulador

- **Rendimiento no representativo**: x86_64 AOSP sobre KVM, sin NPU ni
  throttling de un teléfono real. Los tok/s del 350M y los ms de ONNX sirven
  para detectar regresiones, no para prometer cifras en el Infinix.
- **RAM**: 2.5 GB de emulador; el Infinix puede tener otra presión de memoria.
  El PSS medido incluye todos los subsistemas del proceso.
- **Cámara**: el emulador no tiene cámara útil; la visión se valida con las
  muestras empaquetadas y el mismo pipeline, no con captura en vivo.
- **TTS**: eSpeak NG, no el motor del fabricante. Calidad y latencia de voz no
  representan al dispositivo final.
- **Alarmas exactas**: el test habilita `SCHEDULE_EXACT_ALARM` con appops; en un
  dispositivo real el usuario debe conceder el acceso especial.
- **ASR**: se valida la carga del modelo Vosk y su disponibilidad, no la
  precisión de reconocimiento con micrófono físico.
- **Sin OCR**: por diseño no hay Tesseract ni ruta de lectura de texto; el
  pipeline solo detecta y clasifica denominaciones.

## Reproducción

1. Emulador `eco` encendido (Android 35, x86_64) con eSpeak NG instalado y
   `tts_default_synth=com.reecedunn.espeak`.
2. Modelo 350M disponible en `models/` del repo, en `QA_MODEL_FILE`, o en
   `/data/local/tmp/LFM2.5-350M-Q4_0.gguf` del dispositivo.
3. Ejecutar `./tools/qa_smoke.sh`. El script compila, instala con `-r`, concede
   permisos, restaura el GGUF si falta y corre toda la suite.
4. Salida esperada: `[qa] tests=15 failures=0 skipped=0 fatal_lines=0` y
   `[qa] QA smoke OK`, exit 0.

## Corrida final integrada en `main` (2026-12-09)

Después de integrar `core`, UI, ML y QA en `main`, se desinstaló el paquete
debug para simular una instalación limpia y se ejecutó el runner desde el
estado integrado:

```bash
adb uninstall com.juanvillota.eco.debug
bash tools/qa_smoke.sh
# exit 0 — 15 tests, 0 failures, 0 skipped, 0 FATAL/ANR
# artefactos: qa-artifacts/20261209-174144/
```

La suite volvió a pasar completa (15/15) y el script restauró el GGUF de 350M
en el sandbox de la app. También se verificó el APK release firmado para
sideload: instala, abre y clasifica la muestra de 20.000 sin crash.

| APK | Tamaño | SHA-256 |
|---|---:|---|
| `android/app/build/outputs/apk/debug/app-debug.apk` | 180.920.243 B | `b33370ddc4f0c79c4bc881a57ff5b1230143747185b82d70b5eecb5cf5a3264c` |
| `eco-release-signed.apk` (release, firma debug local) | 163.129.675 B | `5caddd8387d32dc1b09b93bfd707e6781421d1b2936d260b3907e8dfbb244a95` |

El release se firma con `~/.android/debug.keystore` solo para sideload local;
para distribución hay que configurar una clave de release propia.

## Rediseño Intaglio de la pantalla Ahora (2026-12-09)

La UI se reemplazó completa según `docs/design/eco-ui-redesign.md`: una sola
placa con cabecera, banda de cámara con cajas y confianza, conversación tipo
registro, sello de voz de 88 dp con presión sostenida y hojas secundarias.
`AdvancedScreen` conserva su estructura y hereda la nueva paleta/tipografía.

### Comandos y resultados

```bash
cd android
./gradlew :app:testDebugUnitTest --console=plain
# exit 0 — 113 tests, 0 failures, 0 errors
./gradlew :app:assembleDebug --console=plain
# exit 0
./gradlew :app:lintDebug --console=plain
# exit 0 — 0 errors (75 warnings de dependencias/atributos)
./gradlew :app:connectedDebugAndroidTest --console=plain \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
# exit 0 — Starting 15 tests ... Finished 15 tests, 0 failed, 0 skipped
```

### Verificación visual y de interacción

- **Idle:** cabecera, banda apagada, estado vacío y dock caben en 411×914 dp
  sin scroll raíz. El único nodo desplazable es la conversación.
- **Cámara:** preview 168 dp + readout 48 dp, recortado al radio 14 de la
  banda; cajas confirmadas 2 dp mint con chip `$ 20.000 + %`, candidatas al
  45 %, guía 2:1, linterna y expansión 168↔288 dp.
- **Push-to-talk:** mantener el sello captura; soltar finaliza. Un toque corto
  engancha la escucha (`Escuchando. Toca el botón para terminar.`), el
  segundo toque finaliza. Arrastrar 80 dp hacia arriba cancela. La tira del
  dock muestra transcripción parcial + cronómetro y el chip de manos libres
  se colapsa a glifo mientras escucha.
- **Conversación:** el comando `cuanto es 50 mil mas 20 mil` produjo una
  burbuja de persona a la derecha y `La suma es setenta mil pesos.` a la
  izquierda con la regla ámbar; `answer_text` contiene la última respuesta.
- **Colores/tipografía:** paleta `EcoPalette` sobre `#070907`, body 15–16 sp,
  máximo 34 sp solo para montos; barras del sistema oscuras con iconos claros.
- **Font scale 1.3:** sin recortes; el dock y la cabecera crecen y la
  conversación absorbe el espacio. Se restauró a 1.0 al terminar.
- **Capturas locales:** `qa-artifacts/ui-redesign/` (ignorado por git) con
  `idle.png`, `camera.png`, `listening.png`, `conversation.png`, `tools.png`,
  `composer.png`, `font13.png` y `gallery.html`.

### Pruebas puras añadidas

- `VisionOverlayTest`: mapeo FILL_CENTER de `NormBox` a la vista (3 casos).
- `TimelineBuilderTest`: autocuración de transcript/answer, deduplicación,
  dos billetes idénticos, borrador en escucha y spans de montos (5 casos).

### Limitaciones de esta verificación

- El emulador AOSP x86_64 no tiene un billete real frente a la cámara virtual:
  las cajas se validaron con pruebas de mapeo y el resumen accesible, no con
  una detección visual en vivo. La escena virtual de CameraX/SwiftShader
  aparece con bloques de color en las capturas; el recorte y la posición sí
  se verificaron (la cabecera y la conversación quedan intactas).
- Los efectos `NoiseSuppressor`/`AcousticEchoCanceler` no están disponibles en
  el emulador; el pipeline degrada sin fallar. La calidad del filtro con voz
  real y la latencia de ASR quedan para el Infinix.
- La cámara del emulador no representa la cámara del Infinix; la validación
  final de encuadre, cajas sobre billetes y rendimiento sigue pendiente en el
  teléfono.

### APK de esta corrida

| APK | Tamaño | SHA-256 |
|---|---:|---|
| `android/app/build/outputs/apk/debug/app-debug.apk` | 180.941.386 B | `bc0595db4f00e12dbc43adff56eb2d44e4bb62bf862fb48778a1e26a154bbc08` |
| `android/app/build/outputs/apk/release/eco-release-signed.apk` | 163.264.843 B | `0accb3f82659d29acc4f47dbb4f0a8bf2b400956d7c8d9544fe52cca31a8393c` |

El release se firma con `~/.android/debug.keystore` solo para sideload local;
para distribución hay que configurar una clave de release propia.

## Herramientas del agente y captura push-to-talk (2026-12-09 noche)

### Captura estrictamente mientras se sostiene

`VoskAsr` ahora distingue dos modos:

- **Push-to-talk** (`startListening(..., holdToTalk = true)`): si Vosk cierra un
  segmento por una pausa mientras el botón sigue presionado, el texto se
  acumula en `TranscriptAccumulator` y **no** se entrega como turno. Solo
  `finish()` —al soltar— combina los segmentos y entrega una única transcripción
  al ViewModel. Una pausa o un silencio ya no envía el mensaje antes de tiempo.
- **Manos libres**: conserva el endpoint de Vosk y reinicia la escucha como
  antes.

Pruebas: `TranscriptAccumulatorTest` (3 casos). En emulador, con
`motionevent DOWN` durante 5 s no aparece ningún mensaje nuevo; al hacer `UP`
vuelve a `Listo` sin texto (no había voz). La captura real con voz se valida en
el Infinix.

### Catálogo de tools en Avanzado

`AgentToolCatalog` es la fuente única de las herramientas: nombre, título,
descripción, parámetros, consulta JSON de ejemplo e implementación interna.
La pantalla **Avanzado → Herramientas del agente** muestra cada tool con:

- parámetros y tipo (`text`, `minutes`, `kind`, …);
- la consulta que recibe el agente;
- la ruta Kotlin que la ejecuta (`AgentRoute`, store o motor).

El mismo catálogo construye el prompt del protocolo JSON del modelo. El chip
del chat ahora usa el ícono de llave inglesa y el texto `tool · nombre`
(ej. `tool · system_time`).

Con el 350M el planner local elige las tools exactas (hora, recordatorios,
calculadora, gastos, conteo, visión); el modelo se usa para conversación. El
protocolo de selección por LLM queda habilitado para modelos que lo soportan
(`LlmPort.supportsTools`, hoy el 1.2B), porque el 350M devolvía JSON inválido y
tardaba decenas de segundos en el emulador. Los resultados críticos siguen
siendo determinísticos y exactos.

### Cambios visuales

- Cámara en **un solo modo grande** (288 dp de preview + 48 dp de lectura), sin
  chevron de expandir/contraer; la conversación absorbe el espacio restante.
- Wordmark con el logo de la app y tipografía sans bold; se retiró el serif del
  título.
- Mensajes de Eco con superficie tenue, regla ámbar y `tool · nombre`; se
  eliminó la autocuración duplicada del timeline cuando ya hay mensajes.

### Comandos y resultados

```bash
./gradlew :app:testDebugUnitTest --console=plain
# exit 0 — 119 tests, 0 failures, 0 errors
./gradlew :app:connectedDebugAndroidTest --console=plain \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
# exit 0 — 15/15, 0 failed, 0 skipped
./gradlew :app:lintDebug --console=plain
# exit 0 — 0 errors
./gradlew :app:assembleRelease --console=plain
# exit 0
```

### APK de esta corrida

| APK | Tamaño | SHA-256 |
|---|---:|---|
| `android/app/build/outputs/apk/debug/app-debug.apk` | 180.944.582 B | `cb74e3977d314af55a24c6a5945e886be91683f3fefe728c1614139c69f897a1` |
| `android/app/build/outputs/apk/release/eco-release-signed.apk` | 163.289.475 B | `4c7694d187ff6df295e50f08e521e5f4c6fcf4a5746f3dd24bf3bb71e933f735` |

## Skills, billetera y cámara por grupos (2026-12-09 cierre)

### Arquitectura de skills

`AgentToolCatalog` ahora agrupa las tools en skills con una frase de cuándo
usarlas. La pantalla **Avanzado → Herramientas del agente** muestra el mismo
catálogo que lee el agente:

| Skill | Tools |
|---|---|
| Asistente general | `time_now`, `help` |
| Recordatorios y alarmas | `reminder`, `reminder_clock`, `reminder_list`, `reminder_cancel` |
| Cámara y flash | `camera`, `torch`, `camera_settings` |
| Billetes y conteo | `inspect_money`, `count_start`, `count_add`, `count_stop`, `count_total` |
| Billetera y compras | `wallet_open`, `expense_add`, `expense_total`, `expense_list`, `wallet_summary`, `wallet_reset` |
| Calculadora | `math`, `percent`, `change` |
| Sistema y configuración | `system_status`, `open`, `hands_free` |

Cada tool muestra parámetros, query JSON e implementación interna. El prompt
del protocolo JSON se construye desde este catálogo, no desde una lista
paralela.

**Decisión de diseño:** no se creó una tool por denominación de billete. La
denominación es un dato que devuelve `inspect_money`; una tool por billete
duplicaría la misma capacidad siete veces y confundiría al modelo. La skill
`billetes` agrupa las capacidades reales: identificar, iniciar, agregar,
terminar y totalizar.

### Billetera del día

`ExpenseStore` ahora guarda el efectivo inicial y calcula:

- efectivo con el que empezó el día;
- total gastado hoy;
- cuánto queda (o cuánto falta);
- número de compras.

Comandos comprobados en el emulador:

```text
Empecé el día con cien mil pesos
→ tool · wallet | Billetera abierta con cien mil pesos.

Gasté veinte mil en taxi
→ tool · wallet | Anoté veinte mil pesos en taxi. Hoy llevas veinte mil
  pesos en gastos. Te quedan ochenta mil pesos.

¿Cuánto me queda?
→ tool · wallet | Tenías cien mil pesos, has gastado veinte mil pesos en
  1 compra. Te quedan ochenta mil pesos.
```

También acepta abrir la billetera desde el conteo de billetes:
`Abre la billetera con el conteo` usa `Ledger.snapshot().total`.

### Cámara y flash

- `camera {"on":true|false}` enciende/apaga.
- `torch {"on":true|false}` controla el flash mediante `UiState.torchOn`; la
  cámara se enciende si estaba apagada.
- `camera_settings {}` abre Avanzado para FPS, confianza y bajo consumo.
- Verificado por texto: `Prende el flash` → `tool · camera` + “Enciendo el
  flash.”, sin crash.

### Bug de idioma corregido

`SpanishNumbers.amountToWords(100_000)` devolvía “ciento mil pesos”; ahora
devuelve “cien mil pesos”, igual que la denominación hablada del billete.

### Comandos y resultados de la corrida

```bash
./gradlew :app:testDebugUnitTest --console=plain
# exit 0 — 126 tests, 0 failures, 0 errors
./gradlew :app:connectedDebugAndroidTest --console=plain \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
# exit 0 — 15/15, 0 failed, 0 skipped
./gradlew :app:lintDebug --console=plain
# exit 0 — 0 errors
./gradlew :app:assembleRelease --console=plain
# exit 0
```

### APK de esta corrida

| APK | Tamaño | SHA-256 |
|---|---:|---|
| `android/app/build/outputs/apk/debug/app-debug.apk` | 180.944.582 B | `e6319b3f6b14baaac2d55de070041691613d3124a4c2055b5a824e2a9179e352` |
| `android/app/build/outputs/apk/release/eco-release-signed.apk` | 163.293.571 B | `780eb893ceff6bf56b825542460fa19a4d7295a76d281d248b17ad9af8bbd8a1` |

### Límites

- El clima queda fuera: requiere proveedor, ubicación y una decisión de
  privacidad; no se inventó una tool que prometa datos que no puede dar.
- En esta etapa el 350M quedó como perfil rápido y el 1.2B como perfil más
  capaz; ambos usan el mismo protocolo de tools con gramática.
- La voz real, el flash físico y la billetera en el Infinix quedan por validar
  en el teléfono.

## Cierre 1.2B, texto y limpieza de repositorio (2026-12-09)

### Modelo

En esta etapa se migró el foco a LFM2.5-1.2B; luego se reincorporó el 350M
como perfil rápido. El modelo de referencia fue
`LFM2.5-1.2B-Instruct-Q4_0.gguf`:

| Dato | Valor |
|---|---|
| Tamaño | 695.751.488 bytes (663,5 MiB) |
| SHA-256 | `2ea801949d760cdf1a2cc04a54262c22c3c0c54f0769d57760c9adeb0e59233f` |
| URL | `https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/resolve/main/LFM2.5-1.2B-Instruct-Q4_0.gguf` |
| Carga en emulador | ~15 s |
| Respuesta de texto | 2–5 s por turno en la suite (CPU x86_64) |

La app descarga el modelo y verifica tamaño + SHA-256 antes de cargarlo. El APK
no incluye el GGUF.

### Suite de conversación por texto

`ConversationTextTest` es una suite parametrizada con **25 mensajes distintos**
(no audio): fotosíntesis, Colombia, Luna, cielo azul, ahorro, motivación,
ríos, internet, semáforo, frutas, energía solar, volcán, ingeniería, delfines,
aritmética, biodiversidad, organización, sueño, café, IA, clima, cocina,
saludo, agujero negro y reciclaje.

```bash
./gradlew :app:connectedDebugAndroidTest --console=plain \
  -Pandroid.testInstrumentationRunnerArguments.class=com.juanvillota.eco.qa.ConversationTextTest \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
# 25 tests, 0 failed, 0 skipped
```

Ejemplos reales del log:

- Fotosíntesis → “La fotosíntesis es el proceso mediante el cual las plantas
  convierten la luz solar en energía química…”
- Cielo azul → “El cielo se ve azul… dispersión de Rayleigh…”
- Internet → “Internet es una red global de computadoras interconectadas…”
- Ingeniero electrónico → “trabaja con dispositivos electrónicos… diseñar,
  construir y mantener circuitos…”

La suite completa integrada dio **41/41 tests, 0 failed, 0 skipped** (16 de
UI/integración + 25 de conversación) en 2m 37s.

### Push-to-talk definitivo

Se eliminó el latch por toque corto. Ahora:

1. `DOWN` inicia la captura.
2. Cualquier `UP` fuera de la zona de cancelar llama a `onTalkStop()`.
3. Vosk acumula los segmentos por pausas y solo entrega la transcripción al
   soltar; el mensaje no se envía antes.
4. La cancelación por arrastre sigue existiendo.

En emulador se comprobó que mantener `DOWN` 5 s no agrega ningún mensaje; al
soltar vuelve a `Listo`. La transcripción con voz real se valida en el teléfono.

### Repositorio

- Versión `0.0.1` (`versionCode 1`).
- `README.md` nuevo con arquitectura, skills, build, tests, privacidad y límites.
- `.gitignore` reescrito; `.slim/`, `qa-artifacts/`, builds, modelos, claves y
  `dist/` quedan fuera de Git.
- Rutas absolutas con nombre de usuario eliminadas de `AGENTS.md`, `plan.md` y
  `scripts/fetch_deps.sh`.
- `android/local.properties` eliminado.
- Worktrees, artefactos de QA, `.cxx`, `build`, `vendor` y modelos locales
  eliminados del árbol de trabajo; `scripts/fetch_deps.sh` los reconstruye.
- APKs finales copiados a `dist/` (ignorado por Git) y documentados abajo.

### APK final

| APK | Tamaño | SHA-256 |
|---|---:|---|
| `dist/eco-0.0.1-debug.apk` | 180.867.130 B | `211e5e46803258d598707de9b14b489a33d60af825681a37fa93700faf858247` |
| `dist/eco-0.0.1-release.apk` | 163.309.955 B | `c7a3cdd2b0b84797e84a08e422f83881ec8ca139c1faf0b52cf802a74f7e1472` |

El release usa la debug key local para sideload; para GitHub/distribución hay
que firmarlo con una keystore propia.


## LLM como agente: skills, tools y gramática (2026-12-09 final)

Se eliminó el enrutador determinista del camino normal. Con el modelo 1.2B
cargado, **todo texto escrito o dictado pasa al LLM**. El LLM elige una skill,
luego una tool, y la tool ejecuta el código determinista. El enrutador local
solo queda como emergencia cuando no hay modelo cargado (tests/offline).

### Protocolo

1. El prompt de skill lista las 8 skills y su `whenToUse`; la generación está
   limitada por una gramática GBNF que obliga a `{"skill":"id"}`.
2. El prompt de tool lista solo las tools de esa skill; otra gramática obliga a
   `{"tool":"nombre","args":{...}}`.
3. La tool se ejecuta en Kotlin; el chip del chat muestra `tool · nombre`.
4. La skill `conversacion` tiene la tool `respond`; así una charla abierta
   también es una llamada de herramienta y no un texto libre fuera del protocolo.

### Verificación real con 1.2B

- `¿Qué hora es?` → skill `asistente` → tool `time_now` → “Son las nueve y
  treinta y cinco de la noche.” Chip `tool · time_now`.
- La generación está forzada por gramática; el modelo ya no puede devolver JSON
  inválido.
- El emulador tarda ~85 s por turno de tool (CPU x86_64, 2.5 GB) y puede abortar
  por presión de memoria; no representa al Infinix de 8 GB.

### Settings visible

Se agregó un botón de **Ajustes** (llave/sliders) en la cabecera, además del
gesto oculto de 5 toques. Abre Avanzado con Ajustes, Modelos, Herramientas del
agente, Billetera, Recordatorios, Historial y Diagnóstico.

### Modelo ausente

Se retiró el texto enlatado “Puedo identificar billetes…”. Si el 1.2B no está
cargado:

- la tira del dock muestra `Modelo no cargado · Avanzado → Modelos`;
- una pregunta abierta responde que falta cargar el modelo, sin fingir una
  respuesta;
- los comandos críticos siguen funcionando en modo offline de emergencia.

### Suite final

- 129 tests JVM, 0 fallos.
- 41 tests instrumentados (16 UI/integración + 25 conversación), 0 fallos.
- Lint 0 errores.
- APK final 0.0.1 instalado y abierto sin crash; botón Ajustes verificado.


## Selector 350M / 1.2B y gestor de modelos (2026-12-09 final)

El gestor ahora permite elegir explícitamente entre dos checkpoints, cada uno
con su descarga, verificación, carga, liberación y borrado:

| Opción | Archivo | Bytes | Uso |
|---|---|---:|---|
| 350M · rápido | `LFM2.5-350M-Q4_0.gguf` | 219.309.792 | Perfil rápido; mismo prompt de tools, respuesta ~8 s en emulador |
| 1.2B · más capaz | `LFM2.5-1.2B-Instruct-Q4_0.gguf` | 695.751.488 | Misma skill/prompt; más calidad, más latencia |

En **Avanzado → Modelos** hay dos botones de selección y un solo juego de
acciones **Descargar modelo / Cancelar / Cargar / Liberar memoria / Borrar**.
El estado, la ruta y el progreso corresponden al modelo seleccionado.

### Comportamiento por modelo

- **350M seleccionado y cargado**: todo texto pasa al mismo system prompt de
  una sola skill; el LLM elige tool y la gramática obliga JSON. Verificado
  `¿Qué hora es?` → `tool · time_now` en ~8 s de extremo a extremo en el AVD.
- **1.2B seleccionado y cargado**: mismo system prompt y tools; más calidad,
  más latencia en CPU.
- **Contexto**: 4096 tokens en ambos (`DEFAULT_CONTEXT_SIZE = 4096`).
- **Ningún modelo cargado**: la app usa el modo offline de emergencia para
  comandos críticos y una pregunta abierta dice claramente que falta cargar el
  modelo. Ya no aparece el texto “Puedo identificar billetes…”.

### Verificación del gestor

- Descarga real del 350M desde Hugging Face: 219.309.792 bytes, SHA-256
  verificado, archivo publicado en `files/models`.
- Carga del 350M y respuesta `¿Qué hora es?` → `tool · time_now` en ~8 s
  (incluye arranque de la app); el mismo perfil usa una sola skill.
- El 1.2B ya estaba descargado; se cargó y eligió `time_now` con gramática.
- Borrar libera solo el archivo seleccionado; no borra el otro checkpoint.

### APK final

| APK | Tamaño | SHA-256 |
|---|---:|---|
| `dist/eco-0.0.1-debug.apk` | 180.867.130 B | `211e5e46803258d598707de9b14b489a33d60af825681a37fa93700faf858247` |
| `dist/eco-0.0.1-release.apk` | 163.309.955 B | `c7a3cdd2b0b84797e84a08e422f83881ec8ca139c1faf0b52cf802a74f7e1472` |
