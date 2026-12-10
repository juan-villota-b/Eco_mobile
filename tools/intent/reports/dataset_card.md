# Eco intent dataset

Generado con `tools/intent/dataset/build_dataset.py` (seed=42).

- Clases: 32 (30 tools + chat + unknown)
- Train: 75,033 ejemplos
- Val: 2,448
- Test limpio: 1,196
- Test ASR: 3,326
- Test números en palabras: 260
- Test pares difíciles: 437
- Held-out manual limpio: 320
- Held-out manual ASR: 960
- Test multi-orden: 2,000
- Test contexto: 20

Cada fila de train/val/test incluye `text`, `label`, `label_id`, `slots`,
`source`, `base_id` y `split`. Las filas multi incluyen `labels`, `label_ids` y
`clauses`.

Fuentes de ruido: ASR ligero (minúsculas, sin tildes, sin puntuación), números
en palabras, confusiones fonéticas, palabras caídas/intercambiadas, muletillas,
typos y ruido pesado. El split se hace por `base_id`, no por variante, para
evitar fuga.
