# Estado y siguientes pasos

## Implementado

- Visión de billetes ONNX sin OCR, con recorte al visor y sin guía central.
- Voz offline con Moonshine Base ES + sherpa-onnx + Silero VAD.
- Router TF-IDF de 32 clases, 18.000 features y 5,2 MB.
- Asistente determinístico: hora, conteo, billetera, gastos, recordatorios,
  vueltas, porcentajes, linterna y volumen.
- Memoria de la última pregunta/respuesta/gasto y resumen.
- Multi-orden con splitter que respeta números y horas.
- Billetera con conteo, confirmación, reintento, historial y descuento.
- Noticias con cantidad configurable y sin repetir titulares.
- UI Compose para baja visión y pantalla Avanzado con catálogo, métricas y
  trazas.
- Pruebas JVM e instrumentadas; release instalada en el Infinix.

## Siguiente

1. **Evaluación de voz real**: grabar 30–50 comandos con el micrófono del
   Infinix, transcribirlos y medir precisión/latencia. Es la prueba que falta
   para validar Moonshine con el acento y el ruido del usuario.
2. **Ajuste de latencia**: si la decodificación supera ~2 s en frases cortas,
   probar `numThreads=4` o un modelo español más pequeño, midiendo batería y
   temperatura.
3. **Release de distribución**: definir firma de release propia (hoy usa la
   clave debug para sideload), versión y canal de actualización.
4. **Transformer**: solo si la evaluación real muestra que el router lineal no
   alcanza. Está pausado; no se entrena ni se sube a Kaggle sin aprobación.

## No se hace por ahora

- OCR.
- LLM generativo local en el teléfono: solo el modo Ollama opcional por red; no decide acciones críticas.
- Dependencia de Google Speech o de servicios en la nube para voz.
- Entrenamiento o descarga del transformer.
