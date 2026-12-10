# Plan — Router de intenciones con tools (Eco Android)

**Rama:** `feat/intent-router` (creada desde `main` en `46afa74`).
**Estado:** propuesta para validar. `main` queda intacto; el experimento
model-only quedó guardado en `model/class` (`953dbf1`).
**Objetivo:** sacar al LLM del camino caliente. Un encoder pequeño decide qué
tool usar; el LLM de 350M queda solo para charla general.

---

## 1. Decisión de arquitectura

```text
Micrófono → Vosk small ES → texto
                               │
                     encoder multilingüe int8 (ONNX)
                               │  384 dimensiones
                     cabeza softmax: score_t = W_t · x + b_t
                               │
                     argmax → tool candidata + probabilidad p
                               │
        ┌──────────────────────┼──────────────────────┐
   tool p ≥ τ            chat p ≥ τ             ambiguo / unknown
        │                      │                      │
 SlotExtractor          LFM2.5-350M            pedir aclaración
 (determinístico)       (prompt corto,         (sin LLM)
        │                carga lazy)
 ToolExecutor → TTS          → TTS
```

**Quién elige la tool:** la cabeza, no el encoder. El encoder solo convierte
texto en un vector de 384 números; no sabe qué es una tool. La cabeza tiene un
vector de pesos aprendido por cada tool y calcula:

```text
score_t = W_t · x + b_t          para cada t ∈ {26 tools, chat, unknown}
p_t     = softmax(score)_t
tool    = argmax(p_t)
```

Ejemplo real de una frase:

| Frase | `wallet_summary` | `expense_total` | `count_total` | `chat` | Decisión |
|---|---:|---:|---:|---:|---|
| “¿cuánto me queda?” | 0.91 | 0.04 | 0.03 | 0.01 | `wallet_summary` |
| “cuéntame un chiste” | 0.01 | 0.01 | 0.01 | 0.94 | `chat` → 350M |
| “¿cuánto es esto?” | 0.22 | 0.19 | 0.18 | 0.11 | ambiguo → aclarar |

La cabeza pesa ~50 KB (28 clases × 384 floats) y se entrena con ejemplos, no
con reglas. Agregar una tool es agregar ejemplos y reentrenar la cabeza; el
encoder queda congelado.

Regla de diseño:

- **El ML decide qué quiere el usuario.** No hay reglas de intención.
- **El código decide cuánto y cuándo.** Montos, horas, minutos y saldos no
  pasan por el LLM ni por el clasificador; los extrae un parser y los ejecuta
  Kotlin.
- **El LLM solo conversa.** Si el clasificador dice `chat`, se carga el 350M
  con un prompt corto sin catálogo de tools. Si dice `tool`, el LLM no se toca.

Esto no es “volver a lo determinístico”: el ruteo es un modelo entrenado. Lo
determinístico es la ejecución de datos críticos, que es donde no se puede
alucinar.

---

## 2. Modelos investigados

Tamaños verificados contra los archivos reales de Hugging Face (no estimados).

| Modelo | Parámetros | Tamaño desplegable | Licencia | Papel |
|---|---:|---:|---|---|
| `paraphrase-multilingual-MiniLM-L12-v2` | 117.6M | **112.8 MB** int8 ONNX | Apache-2.0 | **Encoder recomendado** (384d, 50+ idiomas) |
| `intfloat/multilingual-e5-small` | 117.6M | 112.8 MB int8 | MIT | Alternativa; requiere prefijo `query: ` |
| `ibm-granite/granite-embedding-107m-multilingual` | 107.0M | ~107 MB int8 | Apache-2.0 | Alternativa corporativa, 12 idiomas |
| `jinaai/jina-embeddings-v2-base-es` | 160.9M | 154.3 MB int8 | Apache-2.0 | Español/inglés, 768d; más pesado |
| `sentence-transformers/all-MiniLM-L6-v2` | 22M | ~23 MB int8 | Apache-2.0 | **No sirve**: solo inglés |
| fastText supervisado | — | ~2–20 MB | MIT | Ultra liviano; menos generalización semántica |
| Vosk `vosk-model-small-es-0.42` | — | **39 MB** | Apache-2.0 | ASR offline; WER 16.02 (CV test) |
| Picovoice Rhino ES | — | 0.98 MB + contexto | Proprietaria / AccessKey | Audio→intención, gramática fija; **no recomendado** |
| LFM2.5-350M-Instruct Q4_0 | 350M | **209.2 MB** | LFM Open License 1.0 | Solo chat de respaldo |
| LFM2.5-1.2B-Instruct Q4_0 | 1.2B | 663.5 MB | LFM Open License 1.0 | **Retirado del camino caliente** |

### Corrección importante de tamaño

`paraphrase-multilingual-MiniLM-L12-v2` **no pesa 50 MB en int8: pesa 113 MB**.
La matriz de embeddings del tokenizer XLM-R (250k tokens × 384) domina el
archivo. El `model_quantized.onnx` de Xenova y el `model_qint8_arm64.onnx`
oficial pesan 112.6–112.9 MB. Los “50 MB” corresponden, a lo sumo, al cuerpo
del transformer sin la matriz de vocabulario.

Si 113 MB es inaceptable, las opciones reales son:

1. fastText (2–20 MB) con más datos sintéticos.
2. Podar el vocabulario a español y reentrenar (trabajo extra, no v1).
3. Aceptar un encoder solo-inglés (no recomendado para español).

### Rhino vs Vosk + clasificador

| Criterio | Rhino | Vosk + clasificador |
|---|---|---|
| Entrada | Audio directo | Audio → texto → clasificador |
| Modelo ES | 0.98 MB | Vosk 39 MB + encoder 113 MB |
| Agregar una tool | Reentrenar contexto en Picovoice Console | Agregar ejemplos y reentrenar la cabeza (minutos) |
| Texto escrito | No | Sí |
| Transcripción | No | Sí (charla, logs, accesibilidad) |
| Chat general | No | Sí, con el 350M |
| Licencia | AccessKey / licencia comercial; el free tier habría cerrado en jun-2026 | Apache-2.0 / MIT |
| Generalización | Gramática cerrada | Semántica, aprende paráfrasis |

**Recomendación:** Vosk + encoder + cabeza lineal. Rhino es rápido y diminuto,
pero es una gramática cerrada, no un clasificador semántico de texto, y mete
una dependencia comercial en el camino crítico.

### Prueba rápida ya hecha

Se corrió el encoder int8 en el PC con 26 descripciones de tools y 26 frases de
prueba, similitud coseno directa (sin cabeza entrenada): **18/26 top-1**. Los
errores están en pares confundibles (`math`/`percent`, `change`/`wallet`,
`reminder`/`reminder_clock`, `chat`). Latencia: **6 ms por frase** en un
i5-13420H. Conclusión: la descripción sola no alcanza; hace falta la cabeza
entrenada con ejemplos. Eso confirma el plan, no lo invalida.

---

## 3. Componentes Android

Paquete nuevo `com.juanvillota.eco.nlu`:

| Archivo | Responsabilidad |
|---|---|
| `TextEncoder.kt` | ONNX Runtime + tokenizer DJL; mean pooling + L2 norm; 384d |
| `IntentClassifier.kt` | Cabeza lineal (`W·x+b`), softmax, temperatura y umbrales |
| `IntentRouter.kt` | `route(text): IntentDecision`; tool / chat / unknown |
| `SlotExtractor.kt` | Montos, horas, minutos, pantallas, on/off; reutiliza `SpanishNumbers` y `SpanishTime` |
| `IntentAssets.kt` | Descarga/verificación SHA-256 del encoder y la cabeza |

Contratos:

```kotlin
data class IntentDecision(
    val tool: String?,          // null = chat o unknown
    val confidence: Float,
    val scores: Map<String, Float>,
    val slots: Map<String, Any>,
    val needsClarification: Boolean,
)
```

Cambios en lo existente:

- `AgentEngine`: reemplaza `agenticAttempt()` por `router.route()`. Ejecuta la
  tool con `SlotExtractor`; solo llama `llm.chat()` cuando la decisión es
  `chat`. `deterministicDispatch()` queda como respaldo para tests y para el
  caso “encoder no instalado”.
- `LlmManager`: `PROMPT_ECO` pierde el catálogo de tools; queda un prompt corto
  de conversación. Carga lazy y descarga el modelo tras N minutos sin uso.
- `AppContainer`: construye `IntentRouter`, lo inicializa en segundo plano y
  expone su estado.
- `Avanzado`: muestra top-3 de intenciones, confianza, latencia y si el LLM
  está cargado. Sirve para depurar el dataset y para la evidencia.

Dependencias nuevas:

```kotlin
implementation("ai.djl.huggingface:tokenizers:0.33.0")
implementation("ai.djl.android:tokenizer-native:0.33.0")
```

ONNX Runtime Android ya está en el proyecto. No se agrega otro runtime.

---

## 4. Dataset y entrenamiento (offline, en el PC)

1. **Etiquetas:** 26 tools del `AgentToolCatalog` + `chat` + `unknown`.
2. **Datos:** 60–100 frases por tool, español colombiano, mezclando:
   - estilo voz (“hágame el favor y me dice la hora”),
   - estilo texto (“hora”, “gasté 12k”, “alarma 6:30”),
   - muletillas y errores de ASR,
   - negativos difíciles (“¿cómo funciona el conteo?” → chat, no `count_start`).
3. **Aumento con ASR real:** generar audio con TTS, transcribirlo con Vosk y
   usar las transcripciones como ejemplos. Así el clasificador aprende los
   errores que realmente comete el ASR.
4. **Split:** 70/15/15 por familia de plantilla, no por frase, para evitar fuga.
5. **Modelo:** encoder congelado + regresión logística (o MLP 384→128→28) con
   `class_weight`. Comparar contra prototipos coseno.
6. **Calibración:** temperatura y umbrales por clase; los críticos
   (dinero, recordatorios, billetera) exigen más confianza.
7. **Export:** `intent_head.json` (W, b, labels, temperatura, umbrales) +
   `model_qint8_arm64.onnx` + `tokenizer.json`.

La cabeza pesa ~50 KB. Agregar una tool nueva es agregar ejemplos y reentrenar
la cabeza; no se toca el encoder ni se reentrena un LLM.

---

## 5. Fases (≈5 días)

| Fase | Día | Entregable | Aceptación |
|---|---:|---|---|
| 0. Rama y línea base | 0.5 | `feat/intent-router`, métricas actuales | build verde; main intacto |
| 1. Dataset + modelo offline | 1.5 | dataset, cabeza, matriz de confusión | top-1 ≥95%; críticos ≥98% |
| 2. Router Android | 1.5 | `nlu/`, `AgentEngine` integrado | tool sin cargar LLM; latencia <150 ms en teléfono |
| 3. Slots + fallback | 1.0 | parser, aclaraciones, multi-turno | 0 acciones erróneas de dinero/hora |
| 4. QA + métricas | 0.5 | 50 comandos de voz, evidencia | ≥90% end-to-end; chat con 350M |

Orden de trabajo:

1. Validar el tokenizer DJL en Android con un “hola mundo” antes de entrenar.
2. Congelar el contrato `IntentDecision` y el catálogo de labels.
3. Entrenar y evaluar offline; no tocar Android hasta tener números.
4. Integrar el router y medir con `adb logcat`/Perfetto.
5. Recién al final, ajustar el prompt de chat del 350M y la carga lazy.

---

## 6. Criterios de aceptación

- **Offline:** top-1 ≥95% en test; recall de tools críticas ≥98%; `chat` +
  `unknown` ≥90%; matriz de confusión revisada.
- **End-to-end:** 50 comandos de voz reales; ≥90% acción correcta; 0 acciones
  incorrectas de dinero, hora o recordatorios.
- **Latencia:** router <150 ms en el Infinix; <400 ms en el emulador; primer
  token de chat <1.5 s en el Infinix.
- **Memoria:** router + Vosk <600 MB; el 350M solo se carga para chat y se
  descarga por inactividad.
- **APK:** sin 1.2B; 350M opcional; encoder descargado con SHA-256.
- **Ética del proyecto:** sin OCR, sin nube, sin analítica.

---

## 7. Riesgos y mitigaciones

| Riesgo | Mitigación |
|---|---|
| Tokenizer DJL no compila/empaqueta en Android | Prototipo el día 1; fallback a WordPiece puro o fastText |
| Vosk confunde números (“seis/siete”, “mil/cien”) | Entrenar con transcripciones reales; confirmar montos críticos |
| Dataset sintético poco natural | TTS→Vosk, grabaciones propias, revisión manual del 20% |
| Softmax overconfidente | Calibración, umbrales por clase, clase `unknown`, aclaración |
| 113 MB extra | Descarga en primer arranque; no va en el APK; sigue siendo 6× menos que 1.2B |
| Agregar tools rompe el router | La cabeza se reentrena en minutos; encoder fijo |
| El usuario pide algo que parece tool pero es charla | Negativos difíciles + umbral de chat + respuesta del 350M |

---

## 8. Lo que NO se hace en esta etapa

- No se usa Rhino como router principal.
- No se usa el 1.2B en el camino caliente.
- No se le pide al LLM extraer montos, horas ni argumentos críticos.
- No se entrena un transformer desde cero ni se fine-tunea el encoder en v1.
- No se elimina el respaldo determinístico: es la red de seguridad si el
  encoder no está instalado.
