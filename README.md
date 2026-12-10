<p align="center">
  <img src="docs/images/icon.png" width="96" alt="Eco" />
</p>

<h1 align="center">Eco</h1>

<p align="center">
  Asistente de bolsillo para personas con baja visión: lee billetes, cuenta efectivo,
  lleva la billetera, pone recordatorios y conversa en español. Todo ocurre en el teléfono.
</p>

<p align="center">
  <a href="https://github.com/juan-villota-b/Eco_mobile/releases/latest"><img alt="Descargar APK" src="https://img.shields.io/badge/Descargar-APK%20v1.1.0-F3B33D?style=for-the-badge&logo=android&logoColor=white" /></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white" />
  <img alt="Compose" src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white" />
  <img alt="Offline" src="https://img.shields.io/badge/Procesamiento-100%25%20local-0A7B83" />
  <img alt="MIT" src="https://img.shields.io/badge/Código-MIT-blue" />
</p>

## Capturas

<p align="center">
  <img src="docs/images/android-now.png" width="23%" alt="Pantalla principal de Eco" />
  <img src="docs/images/android-camera.png" width="23%" alt="Detección de un billete de 10.000" />
  <img src="docs/images/android-wallet.png" width="23%" alt="Historial de la billetera" />
  <img src="docs/images/android-advanced.png" width="23%" alt="Pantalla avanzada con modelos y métricas" />
</p>

## Descargar e instalar

1. Descarga el APK desde **[Releases](https://github.com/juan-villota-b/Eco_mobile/releases/latest)**.
2. Abre el archivo en el teléfono y permite “Instalar apps desconocidas” para el navegador o el explorador de archivos.
3. Concede cámara, micrófono y notificaciones cuando la app las pida.

**Requisitos**

- Android **8.0 (API 26)** o superior.
- Arquitectura **arm64-v8a** (cualquier teléfono moderno) o **x86_64** (emulador).
- Alrededor de **250 MB libres**: el APK pesa ~107 MB y el modelo de voz se copia una vez al almacenamiento interno.
- Cámara trasera para leer billetes; micrófono para órdenes de voz. La app funciona sin conexión.

> La versión publicada está firmada para instalación directa (sideload). No está publicada en Google Play.

## Qué hace

| Área | Detalle |
|---|---|
| **Billetes** | Detector y clasificador ONNX de 7 denominaciones, sin OCR, con cajas y confianza. |
| **Voz** | Moonshine Base ES + sherpa-onnx + Silero VAD. Push-to-talk y manos libres, offline. |
| **Billetera** | Abre contando billetes, confirma, reintenta, guarda historial y descuenta cada compra. |
| **Gastos** | Anota compras, consulta el total y la lista del día. |
| **Recordatorios** | Alarmas, temporizadores y recordatorios con AlarmManager. |
| **Cálculo** | Sumas, restas, porcentajes y vueltas en pesos colombianos. |
| **Memoria** | Última pregunta, última respuesta, último gasto o resumen de la conversación. |
| **Multi-orden** | “Dime la hora y anota cinco mil en taxi”. |
| **Accesibilidad** | UI de bajo ruido visual, texto grande, repetición por voz, volumen y batería. |
| **Online opcional** | Clima (Open-Meteo) y noticias (Google News RSS). El resto es local. |

## Cómo está pensado

Eco separa lo crítico de lo conversacional:

- **Router local**: TF-IDF + regresión logística, 32 clases y 5,2 MB. Elige la tool; si duda, pregunta.
- **Reglas determinísticas**: hora, dinero, conteo, recordatorios, vueltas y billetera no pasan por ningún modelo generativo.
- **Sin OCR**. El audio y las imágenes no salen del dispositivo. El modo Ollama es opcional, local en la red, y solo se usa para conversación cuando dices “Eco”.
- **Stores JSON locales** para chats, gastos, conteo, recordatorios y ajustes.

La arquitectura completa está en [docs/architecture.md](docs/architecture.md).

## Privacidad

- Cámara, micrófono, textos, gastos y recordatorios se procesan y guardan en el teléfono.
- Solo **clima** y **noticias** consultan internet, enviando la ciudad o el tema.
- No hay cuentas, analytics, publicidad ni telemetría.
- El modelo de voz Moonshine ES tiene licencia **no comercial**; ver [NOTICE.md](NOTICE.md).

Más detalle en [docs/privacy.md](docs/privacy.md).

## Documentación

| Documento | Contenido |
|---|---|
| [docs/architecture.md](docs/architecture.md) | Capas, flujo de una orden y límites de determinismo. |
| [docs/intent-router.md](docs/intent-router.md) | Router, dataset, métricas y multi-orden. |
| [docs/asr.md](docs/asr.md) | Moonshine, sherpa-onnx, VAD y evaluación. |
| [docs/testing.md](docs/testing.md) | 146 tests JVM y prueba instrumentada en el Infinix. |
| [docs/privacy.md](docs/privacy.md) | Datos, permisos y conexiones. |
| [docs/README.md](docs/README.md) | Índice completo. |

## Estado

- Versión **1.1.0** (`versionCode 3`).
- APK release firmado, probado en un Infinix X6850 (Android 16, arm64-v8a) y en el AVD `eco` (Android 35, x86_64).
- Suite JVM: **146 tests, 0 fallos**. Matriz de frases en el Infinix: **5/5**.
- APK release descargable en [Releases](https://github.com/juan-villota-b/Eco_mobile/releases/latest).
- Voz validada con prueba instrumentada y micrófono; falta la evaluación con 30–50 comandos de la voz del usuario.

## Licencia

Código: **MIT** (ver [LICENSE](LICENSE)). Modelos y dependencias: ver [NOTICE.md](NOTICE.md).
El modelo de voz no es comercial; si Eco se distribuye comercialmente, hay que
reemplazarlo o licenciarlo aparte. El modo Ollama es opcional, local y solo para
conversación; no decide acciones críticas.
