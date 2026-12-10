# Documentación de Eco Android

Eco es un asistente local para una persona con baja visión en Colombia. Esta
carpeta reúne la arquitectura vigente, la puesta en marcha, las pruebas y las
decisiones de diseño.

## Empezar aquí

| Documento | Para qué |
|---|---|
| [architecture.md](architecture.md) | Capas, flujo de una orden y límites de determinismo. |
| [setup.md](setup.md) | Requisitos, modelos, compilación, instalación y emulador. |
| [testing.md](testing.md) | Pruebas JVM, instrumentadas y evidencia actual. |
| [privacy.md](privacy.md) | Qué se procesa en el teléfono y qué sale a internet. |
| [intent-router.md](intent-router.md) | Router TF-IDF, dataset, entrenamiento y multi-orden. |
| [asr.md](asr.md) | Moonshine Base ES, sherpa-onnx, VAD y evaluación. |
| [roadmap.md](roadmap.md) | Estado actual y siguientes pasos. |
| [design/eco-ui-redesign.md](design/eco-ui-redesign.md) | Sistema visual “Intaglio”. |

## Historial

Los documentos que ya no describen el estado vigente se conservan en
[archive/](archive/):

- `plan-2026-12.md`: plan inicial de la migración.
- `verification-2026-12.md`: evidencia instrumentada previa a Moonshine.
- `transformer-candidate.md`: evaluación pausada de un transformer.
- `llm-candidates.md`: investigación de LLM en el teléfono, ya retirada.
- `llm-bench/`: scripts y resultados de esa investigación.

## Regla editorial

- La raíz `README.md` es la portada pública.
- `docs/` describe el estado actual.
- `docs/archive/` es historia; no se actualiza salvo para corregir enlaces.
- Los modelos y binarios no se versionan; se preparan con `scripts/`.
