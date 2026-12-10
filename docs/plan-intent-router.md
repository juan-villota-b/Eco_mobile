# Plan — Router de intenciones por texto (10 horas, sin entrenamiento)

**Rama:** `feat/intent-router`.
**Fecha:** 2026-12-09.
**Estado (2026-12-10):** implementado y probado en Infinix X6850 (Android 16,
arm64-v8a). 29 tools + `chat` + `unknown` = 31 clases. Modelo TF-IDF +
regresión logística en `assets/intent_model.json`, entrenado con 125
transcripciones reales de Vosk (`tools/intent/asr_loop.py`). El LLM y el módulo
`:llama` fueron eliminados; el APK debug quedó en ~90 MB. Clima y noticias
funcionan con Open-Meteo/Google News RSS y fallback sin conexión. El inspector
de Avanzado muestra la entrada y salida de la última llamada de cada tool.
**Etapa 4 (2026-12-10):** dataset grande de 95.337 ejemplos de train, 32 clases
(incluye `memory`), multi-orden y held-out manual; baseline TF-IDF validado y
candidato transformer listo para Kaggle. Ver
[`docs/transformer-candidate.md`](transformer-candidate.md). **Pausa:** no se
entrena ni se sube a Kaggle hasta aprobación.
**Restricciones:** entrada solo texto (el ASR ya existe fuera de este router),
sin entrenar ni fine-tunear modelos, entrega mañana, offline, Android/Kotlin.

---

## 1. Decisión

Usar un **clasificador de intenciones por prototipos TF-IDF** (Rocchio) con
n-gramas de caracteres y palabras. No es un LLM, no es un transformer y **no
hay entrenamiento**: los prototipos son promedios de vectores de ejemplos
escritos a mano.

```text
texto → normalización (tildes, sinónimos) → TF-IDF
      → coseno contra 28 prototipos (26 tools + chat + unknown)
      → softmax + umbral
      → tool | chat | aclaración
```

- **26 tools** del catálogo actual + `chat` + `unknown`.
- **10–15 ejemplos por tool**, escritos una vez (no se generan con LLM).
- **~1 MB de assets**, inferencia **<5 ms**, sin descargar modelos.
- Se ejecuta en Kotlin puro; no agrega ONNX, tokenizer ni dependencias nativas.
- Si la confianza es baja o el margen entre las dos mejores tools es pequeño,
  **pregunta** en vez de ejecutar. Esto protege dinero, horas y recordatorios.
- El 350M queda **solo para chat**, con un prompt corto y carga bajo demanda.

Esto sigue siendo un modelo de ML: vectoriza el texto y elige la clase más
cercana. No hay `if palabra == "hora"` decidiendo la tool. El diccionario de
sinónimos solo normaliza variantes (“plata” → “dinero”), no decide.

---

## 2. Por qué no las otras opciones

| Opción | Problema para 10 horas |
|---|---|
| MiniLM int8 + prototipos | 113 MB + tokenizer DJL + ONNX. En la prueba difícil sacó **21/26**, apenas 1 más que TF-IDF (22/26). No compensa el riesgo. |
| MiniLM + cabeza entrenada | Requiere dataset y ajuste; el usuario pidió no entrenar. |
| Model2Vec estático 256d (58 MB) | En la prueba de descripciones sacó **10/26**. Muy débil para estas tools. |
| OVOS intent classifier (8.3 MB, preentrenado) | Acierta hora, fecha, alarma y recordatorios, pero no entiende billetera, billetes, conteo, gastos ni cámara/torch de Eco. Habría que mapear labels ajenos. |
| Rhino Speech-to-Intent | Es audio→intención, no texto; gramática fija; AccessKey/licencia; cada tool nueva se reentrena en consola. |
| mDeBERTa zero-shot NLI | ~340 MB y una pasada por cada una de las 28 etiquetas; segundos por comando. |
| 350M con gramática | Ya está integrado, pero el prefill del catálogo es justo el cuello de botella que se quiere eliminar. Solo plan de emergencia. |

### Evidencia de la prueba (PC, no teléfono)

| Enfoque | 26 comandos naturales | 26 paráfrasis difíciles | Tamaño | Latencia |
|---|---:|---:|---:|---:|
| TF-IDF + prototipos | **26/26** | **22/26** | ~1 MB | <1 ms |
| MiniLM int8 + prototipos | 18/26 (descripciones) | 21/26 | 113 MB | 6 ms |

Las paráfrasis difíciles incluyen “me regalas la hora”, “cuánta plata se me
fue hoy”, “necesito luz”, “llévame a configuración”. Los 4 errores de TF-IDF
son casos ambiguos entre `expense_total`/`wallet_summary` y
`count_start`/`count_total`; para eso está la aclaración.

La muestra es pequeña y no es un benchmark formal, pero alcanza para decidir:
**el costo/beneficio de MiniLM no justifica el riesgo con 10 horas.**

---

## 3. Componentes Android

Paquete nuevo `com.juanvillota.eco.nlu`:

| Archivo | Responsabilidad |
|---|---|
| `TextNormalizer.kt` | minúsculas, sin tildes, signos, sinónimos básicos |
| `TfidfVectorizer.kt` | n-gramas char 3–5 + word 1–2, IDF, vector disperso |
| `CentroidClassifier.kt` | coseno contra prototipos, softmax, umbral y margen |
| `IntentRouter.kt` | `route(text): IntentDecision` (tool / chat / unknown) |
| `SlotExtractor.kt` | montos, horas, minutos, on/off, pantalla; reutiliza `SpanishNumbers` y `SpanishTime` |
| `IntentAssets.kt` | lee `intent_model.json` de assets (vocabulario, IDF, prototipos, umbrales) |

Contrato:

```kotlin
data class IntentDecision(
    val tool: String?,          // null = chat o unknown
    val confidence: Float,
    val margin: Float,
    val scores: Map<String, Float>,
    val slots: Map<String, Any>,
    val needsClarification: Boolean,
)
```

Cambios en lo existente:

- `AgentEngine.dispatch`: reemplaza la llamada al LLM por `router.route(text)`.
  Si hay tool, ejecuta `executeTool(tool, slots, text, now)` (la lógica
  determinística ya existe). Si es `chat`, llama `conversation(text)`.
  Si es ambiguo, pide aclaración.
- `LlmManager`: `PROMPT_ECO` pierde el catálogo de tools; queda un prompt
  corto de conversación. El 350M se carga solo cuando hay chat.
- `AppContainer`: construye `IntentRouter` y lo inicializa en segundo plano.
- `Avanzado`: muestra top-3, confianza, margen y latencia.

No se agregan dependencias de modelos. Se reutiliza el motor de rutas y los
parsers que ya existen en `AgentEngine`.

---

## 4. Construcción de prototipos (sin entrenamiento)

Script de PC `tools/intent/build_prototypes.py`:

1. Lee `tools/intent/examples.yaml` con 10–15 frases por tool.
2. Normaliza y vectoriza con TF-IDF (char 3–5 + word 1–2).
3. Calcula el **promedio** de los vectores de cada clase (Rocchio).
4. Exporta `intent_model.json` con vocabulario, IDF, prototipos y umbrales.
5. Evalúa contra un set aparte y reporta matriz de confusión.

No hay descenso de gradiente, ni epochs, ni GPU. Es contar y promediar.

Frases mínimas por tool (ejemplos):

- `time_now`: “qué hora es”, “me dice la hora”, “hora actual”.
- `expense_add`: “gasté 10 mil en el bus”, “anota una compra”, “pagué 12 mil”.
- `wallet_summary`: “cuánto me queda”, “saldo de la billetera”, “cuánta plata tengo”.
- `inspect_money`: “qué billete es este”, “¿este billete es de veinte?”.
- `help`: “qué puedes hacer”, “ayuda”, “para qué sirves”.

Sinónimos que se normalizan antes de vectorizar: plata/efectivo → dinero;
linterna/luz → flash; vueltas/sobra → cambio; prende/alumbra → enciende;
apaga/quita → desactiva; recuérdame/avísame → recordatorio.

---

## 5. Horario de 10 horas

| Bloque | Horas | Entregable |
|---|---:|---|
| 0. Etiquetas y ejemplos | 1.0 | `examples.yaml` con 10–15 frases/tool |
| 1. Prototipos + evaluación | 1.0 | `intent_model.json`, matriz de confusión |
| 2. `nlu/` en Kotlin | 1.5 | normalizador, TF-IDF, coseno, router |
| 3. Integración con `AgentEngine` | 1.0 | texto → tool → ejecución existente |
| 4. Slots + aclaraciones | 1.5 | montos, horas, on/off, pantalla; preguntas |
| 5. Chat 350M | 1.0 | prompt corto, carga bajo demanda |
| 6. Pruebas en emulador | 1.5 | 30–50 comandos de texto, ajustes |
| 7. QA y APK | 1.0 | build, capturas, evidencia, commit |
| 8. Colchón | 0.5 | imprevistos |

Orden recomendado: primero el clasificador puro en Kotlin con pruebas JVM
(sin Android), porque se puede validar en minutos. Después se integra.

---

## 6. Criterios de aceptación

- 30 comandos de texto representativos: **≥90%** de acción correcta.
- 0 acciones incorrectas de dinero, hora o recordatorios: si hay duda, pregunta.
- Router **<10 ms** en el teléfono; sin cargar el LLM para tools.
- APK compila e instala; sin modelos nuevos de 113 MB.
- El chat general sigue funcionando con el 350M cuando está disponible; si no,
  responde con un texto de respaldo.
- `main` intacto; todo en `feat/intent-router`.

---

## 7. Riesgos y mitigaciones

| Riesgo | Mitigación |
|---|---|
| Sinónimo no visto (“se me fue la plata”) | diccionario de sinónimos + 10–15 ejemplos + aclaración |
| Tools ambiguas (`expense_total`/`wallet_summary`) | umbral alto y pregunta “¿cuánto gastaste o cuánto te queda?” |
| Texto muy corto (“hora”) | prototipos de una palabra + regla de margen |
| El 350M no carga | chat con respuesta de respaldo; las tools no dependen de él |
| Se acaba el tiempo | el router puro Kotlin ya funciona sin LLM; el chat es lo último |

---

## 8. Lo que NO se hace

- No se entrena ni se fine-tunea ningún modelo.
- No se descarga MiniLM ni se integra tokenizer.
- No se usa Rhino.
- No se usa el 1.2B en el camino caliente.
- No se le pide al LLM elegir tools ni extraer montos.
