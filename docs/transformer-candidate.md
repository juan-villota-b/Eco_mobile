# Candidato transformer — estado y pausa

**Fecha:** 2026-12-10.
**Rama:** `feat/intent-router`.
**Estado:** dataset grande generado y baseline validado. **No se ha entrenado
el transformer todavía**; esta es la pausa para revisar antes de Kaggle.

---

## 1. Dataset

Generado por `tools/intent/dataset/build_dataset.py`, en `data/intent/`
(ignorado por git; se regenera en ~3 s).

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
| test_context | 20 |

- **32 clases**: 30 tools + `chat` + `unknown`. Incluye `memory` para recordar
  la conversación anterior.
- Split **por plantilla**, no por frase. Las augmentaciones de una frase
  comparten `base_id`.
- Números en dígitos, palabras y formatos colombianos (`20.000`, `20 mil`,
  `veinte mil`, `20k`).
- Ruido ASR: sin tildes/puntuación, confusiones fonéticas, palabras caídas o
  intercambiadas, muletillas, typos.
- Pares difíciles: `expense_add`/`expense_total`, `count_total`/`wallet_summary`,
  `reminder`/`reminder_clock`, `math`/`percent`/`change`, etc.
- Multi-orden con `y`, `luego`, `después`, `también`.
- `heldout_clean`/`heldout_asr`: paráfrasis manuales que el generador nunca vio.
  Son la métrica honesta.

Regenerar:

```bash
python3 -m tools.intent.dataset.build_dataset --out data/intent --augment 16
```

---

## 2. Baseline TF-IDF (referencia)

`tools/intent/train_baseline.py`, HashingVectorizer char+word + SGD log-loss.

| Test | Accuracy | Macro F1 (presentes) |
|---|---:|---:|
| test_asr | 99,01 % | 98,62 % |
| test_hard | 97,67 % | 97,42 % |
| heldout_clean | 99,38 % | 99,37 % |
| heldout_asr | 99,58 % | 99,59 % |
| test_numbers | 99,23 % | 99,30 % |
| test_multi (splitter) | 93,40 % exact | — |

El baseline es fuerte porque el dataset es sintético y las keywords son claras.
El transformer debe mejorar sobre todo en ASR, pares difíciles y multi-orden.
Métricas completas en `tools/intent/reports/baseline_metrics.json`.

---

## 3. Modelo candidato

| Modelo | Params | Capas | Dim | Tokenizer | ONNX int8 aprox. | Papel |
|---|---:|---:|---:|---|---:|---|
| `dccuchile/distilbert-base-spanish-uncased` | 66 M | 6 | 768 | WordPiece | ~66 MB | **Recomendado** |
| `distilbert-base-multilingual-cased` | 135 M | 6 | 768 | WordPiece | ~135 MB | Fallback multilingüe |
| `sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2` | 117 M | 12 | 384 | SentencePiece | ~113 MB | Alternativa semántica; tokenizer más difícil |
| `bert-base-multilingual-cased` | 178 M | 12 | 768 | WordPiece | ~178 MB | Más preciso, más lento |

Recomendación: empezar por **español DistilBERT**. Si el held-out ASR no supera
al baseline, probar el multilingüe DistilBERT. No entrenar los dos a la vez en
la primera corrida.

---

## 4. Kaggle

Todo está en `tools/intent/kaggle/`:

- `train_transformer.py`: fine-tuning + evaluación de todos los splits +
  `metrics.json`, `confusion_asr.csv`, `classification_report_asr.json`.
- `requirements.txt`.
- `multi_splitter.py`: copia del splitter para evaluar multi-orden.
- `README.md`: pasos exactos.

Comando:

```bash
pip install -q -r requirements.txt
python train_transformer.py \
  --data /kaggle/input/eco-intent \
  --model dccuchile/distilbert-base-spanish-uncased \
  --output /kaggle/working/eco-distilbert-es \
  --epochs 3 --batch-size 32 --lr 3e-5
```

Subir `data/intent/` como Kaggle Dataset `eco-intent`. Tiempo estimado:
20–45 min en T4.

**Criterio para seguir:**

- `heldout_clean` y `heldout_asr` ≥ 99,5 %.
- `test_hard` ≥ 99 %.
- `test_multi.split_exact` ≥ 97 %.
- `macro_f1_present` ≥ 0,99.
- Revisar a mano la confusión de dinero/hora/recordatorios.

Si no lo cumple, no se integra: se queda el TF-IDF y se mejora el dataset.

---

## 5. Pendiente después de la aprobación

1. Entrenar en Kaggle y comparar contra el baseline.
2. Exportar ONNX + cuantizar int8.
3. Integrar en Android (`nlu/IntentRouter` con ONNX + tokenizer), conservando
   el TF-IDF como fallback.
4. Implementar en la app las tools nuevas del dataset (`memory`, multi-orden) y
   el contexto conversacional.
5. Grabar 30–50 comandos reales con el micrófono del Infinix y evaluar el
   modelo final; el dataset sintético no reemplaza esa prueba.
