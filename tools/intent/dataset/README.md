# Dataset generator

Genera el dataset sintético grande del router de Eco.

```bash
python3 -m tools.intent.dataset.build_dataset --out data/intent --augment 16
```

## Qué incluye

- 32 clases: 30 tools + `chat` + `unknown`.
- Gramáticas combinatorias por tool con sinónimos, montos, horas, ciudades y
  conceptos.
- Números en dígitos, palabras y formatos colombianos (`20.000`, `20 mil`,
  `veinte mil`, `20k`).
- Ruido ASR: minúsculas, sin tildes, sin puntuación, confusiones fonéticas,
  palabras caídas/intercambiadas, muletillas, typos y ruido pesado.
- Pares difíciles (`expense_add` vs `expense_total`, `count_total` vs
  `wallet_summary`, etc.).
- Multi-orden con conectores (`y`, `luego`, `después`, `también`).
- `heldout_clean` / `heldout_asr`: paráfrasis manuales que el generador nunca
  vio. Evaluar ahí, no en `test_clean`.

## Split

Se agrupa por plantilla (`template_key`) y se separan plantillas completas entre
train/val/test. Las augmentaciones de una misma frase comparten `base_id`.
Nunca se parte por frase individual.

## Archivos

| Archivo | Uso |
|---|---|
| `train.jsonl` | entrenamiento |
| `val.jsonl` | validación |
| `test_clean.jsonl` | test en distribución (plantillas no vistas) |
| `test_asr.jsonl` | ASR simulado |
| `test_numbers.jsonl` | números en palabras |
| `test_hard.jsonl` | pares confundibles |
| `heldout_clean.jsonl` | paráfrasis manuales limpias |
| `heldout_asr.jsonl` | paráfrasis manuales con ASR |
| `test_multi.jsonl` | órdenes concatenadas con `clauses` y `labels` |
| `test_context.jsonl` | seguimiento conversacional para la capa de contexto |
| `labels.json` | orden de clases y clases críticas |
| `dataset_stats.json` | conteos y fuentes |

## Nota

El dataset es sintético. El held-out manual es la métrica honesta; aun así,
antes de producción hay que grabar 30–50 comandos con la voz real y el
micrófono del Infinix, y evaluar esos transcripts con el modelo final.
