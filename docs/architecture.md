# Arquitectura

Eco es una app Android nativa, offline por defecto, para leer billetes, contar
efectivo, anotar gastos, poner recordatorios y responder órdenes cortas en
español. El dinero, la hora, el conteo, la billetera y los recordatorios son
código determinístico; el router de texto solo elige la herramienta.

```text
┌─────────────────────────────────────────────────────────────┐
│ UI Compose (Ahora / Avanzado)                               │
│  cámara, conversación, ajustes, métricas y catálogo de tools │
└───────────────┬─────────────────────────────────────────────┘
                │ EcoActions
┌───────────────▼─────────────────────────────────────────────┐
│ AgentEngine                                                 │
│  pendientes · multi-orden · memoria · trazas · ejecución    │
└───────┬───────────────────────┬─────────────────────────────┘
        │                       │
┌───────▼─────────┐   ┌─────────▼─────────────────────────────┐
│ IntentRouter    │   │ AgentRouter (reglas determinísticas)   │
│ TF-IDF + logit  │   │ hora, dinero, conteo, recordatorios    │
│ 32 clases       │   │ vueltas, billetera, navegación         │
└───────┬─────────┘   └─────────┬─────────────────────────────┘
        └───────────┬───────────┘
                    │ tool + argumentos
        ┌───────────▼─────────────────────────────────────────┐
        │ Tools determinísticas                                │
        │  stores JSON: chats, gastos, ledger, recordatorios   │
        │  plataforma: TTS, clima, noticias, batería, volumen  │
        │  visión: detector + clasificador ONNX               │
        │  voz: Moonshine ES + sherpa-onnx + VAD              │
        └─────────────────────────────────────────────────────┘
```

## Capas

### UI (`ui/`)

- Pantalla **Ahora**: cámara grande, conversación y botón de voz.
- Pantalla **Avanzado** oculta: ajustes, métricas, chats, modelos y catálogo de
  herramientas con su última entrada/salida.
- Compose no toca stores, ONNX ni sherpa-onnx; consume contratos y `EcoActions`.

### Asistente (`core/`)

- `AgentEngine` resuelve pendientes, divide órdenes concatenadas, ejecuta tools y
  registra trazas.
- `AgentRouter` reconoce las órdenes críticas sin modelo: hora, dinero, conteo,
  recordatorios, vueltas, billetera, linterna, volumen y navegación.
- `AgentToolCatalog` es la fuente del catálogo visible y de los hints.
- Los stores (`ChatStore`, `ExpenseStore`, `Ledger`, `ReminderStore`) escriben
  JSON local con reemplazo atómico.

### NLU (`nlu/`)

- `IntentRouter` carga `assets/intent_model.json` y calcula TF-IDF de palabras y
  n-gramas de caracteres.
- 32 clases: 30 tools + `chat` + `unknown`.
- Si la confianza o el margen son bajos, pide aclaración; no ejecuta una acción
  crítica por adivinar.
- `ClauseSplitter` separa multi-orden respetando números y horas.

### Voz (`speech/`)

- `SherpaAsr`: Moonshine Base ES v2 cuantizado, ejecutado con sherpa-onnx.
- `AudioFilters`: paso alto, medidor de nivel y compuerta de ruido adaptativa.
- Silero VAD segmenta manos libres; push-to-talk bufferiza hasta soltar.
- `AndroidTts` lee las respuestas; no hay audio en la nube.

### Visión (`vision/`)

- Detector ONNX de una clase + clasificador de 7 denominaciones.
- El frame de análisis se recorta al área visible del visor.
- Sin OCR: no se lee texto impreso ni se usan modelos de lenguaje para vision.

### Plataforma (`platform/`)

- Clima (Open-Meteo) y noticias (Google News RSS) son las únicas tools online.
- Recordatorios con `AlarmManager`, notificaciones y fallback inexacto.
- Diagnóstico, batería, volumen y linterna.

## Flujo de una orden

1. El usuario escribe o habla.
2. Si hay un pendiente (confirmación o slot), se resuelve primero.
3. `ClauseSplitter` detecta multi-orden.
4. Para cada cláusula, `AgentRouter` intenta una regla determinística.
5. Si no hay regla, `IntentRouter` elige una tool.
6. `AgentEngine` ejecuta la tool, actualiza el store y genera una respuesta corta.
7. La UI muestra el chip de tool, la respuesta y, en Avanzado, la traza.

## Límites de determinismo

| Dominio | Quién decide |
|---|---|
| Hora/fecha | `spanishTime` + reloj del sistema |
| Dinero, gastos, billetera | `ExpenseStore` y reglas |
| Conteo de billetes | `Ledger` + visión |
| Recordatorios | `ReminderStore` + `AlarmManager` |
| Vueltas y porcentajes | `SpanishNumbers` + cálculo Kotlin |
| Elección de tool | `AgentRouter` y `IntentRouter` |
| Charla general | respuesta local de `AgentEngine` |

El modo Ollama es opcional y solo se usa para conversación cuando dices “Eco”.
El router es un clasificador lineal pequeño y las tools críticas no dependen de
él ni de la red.

## Estructura del repositorio

```text
android/app/src/main/java/com/juanvillota/eco/
  core/       asistente, router determinístico, stores, números y tiempo
  nlu/        router TF-IDF, features y trazas
  vision/     detector y clasificador ONNX
  speech/     Moonshine/sherpa-onnx, TTS y filtros
  platform/   clima, noticias, recordatorios y diagnóstico
  ui/         Compose: Ahora, Avanzado y componentes
android/app/src/main/assets/  intent_model.json y muestras (modelos grandes no versionados)
tools/intent/                 dataset, entrenamiento y evaluación del router
scripts/                      descarga de modelos y verificación
docs/                         arquitectura, setup, pruebas e historia
```
