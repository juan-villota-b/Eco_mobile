# Eco intent transformer — Kaggle

Este folder entrena el **candidato transformer** del router de Eco. No toca la
app Android y no sube nada a Kaggle automáticamente.

## Dataset

Sube `data/intent/` como un **Kaggle Dataset** llamado `eco-intent`.

Contenido actual:

| Split | Filas |
|---|---:|
| train | 95.337 |
| val | 2.443 |
| test_clean | 1.196 |
| test_asr | 6.776 |
| test_numbers | 260 |
| test_hard | 771 |
| heldout_clean | 320 |
| heldout_asr | 960 |
| test_multi | 2.000 |

El split es por plantilla, no por frase. `heldout_*` son paráfrasis manuales que
el generador nunca vio: son la métrica honesta de generalización.

## Baseline local (TF-IDF)

| Test | Accuracy | Nota |
|---|---:|---|
| test_asr | 99,01 % | ASR simulado |
| test_hard | 97,67 % | pares confundibles |
| heldout_clean | 99,38 % | paráfrasis manuales |
| heldout_asr | 99,58 % | paráfrasis + ASR |
| test_multi | 93,40 % exact | splitter heurístico |

El baseline es fuerte porque el dataset es sintético y las keywords son claras.
El transformer debe mejorar sobre todo en ASR, pares difíciles y multi-orden.

## Modelos candidatos

| Modelo | Params | Capas | Dim | Tokenizer | ONNX int8 aprox. | Papel |
|---|---:|---:|---:|---|---:|---|
| `dccuchile/distilbert-base-spanish-uncased` | 66 M | 6 | 768 | WordPiece | ~66 MB | **Recomendado** para el teléfono |
| `distilbert-base-multilingual-cased` | 135 M | 6 | 768 | WordPiece | ~135 MB | Fallback multilingüe |
| `sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2` | 117 M | 12 | 384 | SentencePiece | ~113 MB | Alternativa semántica; tokenizer más difícil |
| `bert-base-multilingual-cased` | 178 M | 12 | 768 | WordPiece | ~178 MB | Más preciso, más lento |

Recomendación: entrenar **español DistilBERT** primero. Si el held-out ASR no
supera al baseline, probar el multilingüe DistilBERT. No entrenar los dos a la
vez en la primera corrida.

## Pasos en Kaggle

1. Crear un Dataset con `data/intent` (`eco-intent`).
2. Subir este folder `tools/intent/kaggle/` (incluye `multi_splitter.py`).
3. En el notebook, activar **GPU T4** e internet para descargar el modelo base.
4. Ejecutar:

```bash
pip install -q -r requirements.txt
python train_transformer.py \
  --data /kaggle/input/eco-intent \
  --model dccuchile/distilbert-base-spanish-uncased \
  --output /kaggle/working/eco-distilbert-es \
  --epochs 3 \
  --batch-size 32 \
  --lr 3e-5
```

5. Revisar `metrics.json`, `confusion_asr.csv` y `classification_report_asr.json`.
6. **Pausa:** no exportar a ONNX ni tocar Android hasta validar que el
   transformer supera al baseline en `heldout_asr`, `test_hard` y `test_multi`.
7. Si pasa, exportar a ONNX y seguir con la integración Android.

Tiempo estimado: 20–45 min en T4 con 95k ejemplos, `max_length=64`, 3 epochs.
Si hay OOM, bajar `batch-size` a 16 y usar `gradient_accumulation_steps=2` (el
script actual usa 1; ajustar `TrainingArguments` si hace falta).

## Criterio de aceptación

- `heldout_clean` y `heldout_asr` ≥ 99,5 %.
- `test_hard` ≥ 99 %.
- `test_multi` `split_exact` ≥ 97 %.
- `macro_f1_present` ≥ 0,99 en held-out.
- Confusión crítica (dinero/hora/recordatorios) revisada a mano.

Si el transformer no supera estos números, no se integra: se queda el TF-IDF y
se mejora el dataset.

## Después de la aprobación

Export ONNX:

```bash
optimum-cli export onnx \
  --model /kaggle/working/eco-distilbert-es \
  --task text-classification \
  /kaggle/working/eco-distilbert-es-onnx
```

Cuantizar int8 y medir latencia en el Infinix antes de reemplazar el router
TF-IDF. La app debe conservar el TF-IDF como fallback si el ONNX no está
instalado.
