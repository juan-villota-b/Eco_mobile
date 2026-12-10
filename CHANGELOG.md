# Changelog

## 1.1.1 — 2026-12-10

- Ollama local habilitado para HTTP en la red local (modo Eco).
- Pruebas instrumentadas del cliente Ollama y de la palabra clave “Eco”.

## 1.1.0 — 2026-12-10

- Comandos de cámara por voz: “activa la cámara” y “apaga la cámara”.
- Selector de voz a texto en Avanzado: Moonshine Base ES o Vosk small.
- Vosk se descarga la primera vez que se selecciona; Moonshine sigue incluido.
- Modo Eco con Ollama opcional: si dices “Eco”, la conversación puede responder un LLM local de la red.
- Modelo de voz, router y acciones críticas siguen siendo determinísticos.

## 1.0.0 — 2026-12-10

Primera versión instalable de Eco Android.

### Voz

- Moonshine Base ES v2 cuantizado con sherpa-onnx, reemplazando Vosk.
- Silero VAD para manos libres y buffer completo para push-to-talk.
- Modelo empaquetado en el APK y copiado a almacenamiento interno en el primer arranque.

### Visión

- Detección y clasificación de billetes con ONNX.
- El análisis se recorta al área visible del visor.
- Se retiró la guía central del visor.

### Asistente

- Router TF-IDF de 32 clases, 18.000 features y 5,2 MB.
- Multi-orden con splitter que respeta números y horas.
- Memoria de la última pregunta, respuesta, gasto o resumen.
- Billetera con conteo, confirmación, reintento, historial y descuento.
- Noticias con cantidad configurable y sin repetir titulares.

### Accesibilidad y plataforma

- UI Compose para baja visión y pantalla Avanzado con catálogo, métricas y trazas.
- Recordatorios, alarmas, temporizadores, linterna, volumen y batería por voz.
- Clima y noticias opcionales con fallback sin conexión.

### Distribución

- APK release firmado.
- Documentación pública, licencia MIT para el código y avisos de terceros.
- Modelos y binarios fuera del repositorio; se preparan con `scripts/` para desarrollo.
