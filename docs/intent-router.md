# Router de intenciones

Eco usa dos capas para entender una orden:

1. **Reglas determinísticas** (`core/AgentRouter.kt`) para lo crítico: hora,
   dinero, conteo, recordatorios, vueltas, billetera, linterna y navegación.
2. **Clasificador lineal** (`nlu/IntentRouter.kt`) para elegir entre las tools
   restantes y `chat`/`unknown`.

El clasificador nunca calcula dinero, hora ni recordatorios. Solo decide qué
tool ejecutar; los argumentos y el resultado los produce código determinístico.

## Modelo

| Dato | Valor |
|---|---:|
| Clases | 32 (30 tools + `chat` + `unknown`) |
| Features | 18.000 |
| Archivo | `android/app/src/main/assets/intent_model.json` |
| Tamaño | 5,2 MB |
| Features de texto | palabras `w:<token>` + n-gramas de caracteres 3–5 |
| Vectorizador | TF-IDF L2 |
| Clasificador | regresión logística (`SGDClassifier`, `log_loss`) |
| Inferencia | Kotlin puro, sin ONNX ni tokenizer externo |

Si la confianza o el margen entre las dos mejores clases son bajos, el asistente
pide una aclaración. Las tools críticas tienen además una ruta determinística
que se ejecuta antes del modelo.

## Dataset

- **75.033** ejemplos de entrenamiento.
- **54,4 %** frases limpias/parafraseadas; **45,6 %** ruido ASR.
- Splits: `heldout_clean`, `heldout_asr`, `test_clean`, `test_asr`, `test_hard`
  y `test_multi`.
- Generación: `tools/intent/dataset/build_dataset.py`.
- El dataset no se versiona; se regenera con la semilla del generador.

Métricas del modelo Android (18k features):

| Split | Accuracy |
|---|---:|
| heldout_clean | 99,38 % |
| heldout_asr | 99,38 % |
| test_asr | 97,38 % |
| test_hard | 96,57 % |
| test_clean | 99,92 % |

El splitter de multi-orden acierta **99,20 % exact** en 2.000 órdenes
concatenadas del dataset.

## Entrenamiento

```bash
python3 tools/intent/train_android_model.py --data data/intent
```

El script:

1. Carga `train.jsonl` y `labels.json`.
2. Ajusta TF-IDF con las mismas features de `nlu/IntentRouter.kt`.
3. Entrena regresión logística.
4. Evalúa los splits.
5. Exporta `classes`, `vocab`, `idf`, `coef` e `intercept` al JSON de Android.

Para reducir tamaño se usan `--max-features 18000 --min-df 3`. El modelo de
40k features pesa 11,3 MB y no mejora de forma medible.

## Multi-orden

`core/ClauseSplitter.kt` divide frases por `y`, `luego`, `después`, `también`,
etc., sin partir:

- números: “treinta y un mil”, “suma 10 y 6”;
- horas: “una hora y media”, “a las seis y cuarto”;
- porcentajes: “el 50 por ciento de 60 mil”.

`AgentEngine` ejecuta cada cláusula en secuencia. Si una pide un dato o falla,
se detiene y pregunta en vez de adivinar.

## Archivos

```text
android/app/src/main/java/com/juanvillota/eco/nlu/IntentRouter.kt
android/app/src/main/java/com/juanvillota/eco/core/AgentRouter.kt
android/app/src/main/java/com/juanvillota/eco/core/ClauseSplitter.kt
android/app/src/main/assets/intent_model.json
tools/intent/train_android_model.py
tools/intent/dataset/build_dataset.py
tools/intent/reports/android_model_metrics.json
```

La evaluación del transformer, pausada, está en
[archive/transformer-candidate.md](archive/transformer-candidate.md).
