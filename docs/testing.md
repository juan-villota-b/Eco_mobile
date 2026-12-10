# Pruebas

## Suite JVM

Cubre el asistente, el router determinístico, el catálogo de tools, los slots, los
recordatorios, la billetera, el splitter de multi-orden, los números y el tiempo.
Estado actual: **146 tests, 0 fallos, 0 errores**.

```bash
cd android
./gradlew :app:testDebugUnitTest
```

El resultado queda en:

```text
android/app/build/reports/tests/testDebugUnitTest/index.html
android/app/build/test-results/testDebugUnitTest/
```

## Matriz de frases en el teléfono

`PhraseMatrixTest` usa el router real y ejecuta 5 grupos de frases sin UI:

- críticas: hora, fecha, suma, porcentaje, vueltas, linterna, volumen, batería,
  cámara, estado, ajustes, pantalla avanzada y ayuda;
- billetera y gastos: abrir, agregar, gastar, saldo, lista, historial y total;
- conteo: iniciar, total y terminar;
- memoria y multi-orden;
- recordatorios: crear y cancelar.

Resultado en el Infinix: **5 tests, 0 fallos, 0 errores**, ~16 s.

```bash
cd android
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.juanvillota.eco.qa.PhraseMatrixTest
```

## Prueba instrumentada de voz

`SherpaTest` valida en el dispositivo:

1. Que el modelo Moonshine se copia a `filesDir/asr/moonshine-es`.
2. Que `SherpaAsr.ensureModel()` carga el runtime y el VAD.
3. Que un WAV español de 5,33 s se transcribe correctamente.

```bash
cd android
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.juanvillota.eco.qa.SherpaTest
```

Evidencia en el Infinix X6850 (Android 16, arm64-v8a), 2026-12-10:

```text
Modelo Moonshine listo en 1.303 ms (62,1 MB)
Transcripción: No preguntes qué puede hacer tu país por ti.
               Pregunta qué puedes hacer qué por tu país.
tests=1 failures=0 errors=0 time=8.227 s
```

La app release se instaló y el modelo cargó en `com.juanvillota.eco`. El camino
de micrófono se probó reproduciendo el audio del modelo cerca del teléfono: la
transcripción llegó al asistente y ejecutó una tool. Es una prueba de integración,
no un benchmark de precisión.

## Pruebas manuales recomendadas

- **Billetes**: 10.000, 20.000, 50.000 y 100.000, con y sin cámara estable.
- **Billetera**: abrir contando, confirmar, reintentar, agregar efectivo, gastar
  y consultar historial.
- **Multi-orden**: “dime la hora y anota cinco mil en taxi”.
- **Pendientes**: “recuérdame comprar pan” → “en diez minutos”.
- **Noticias**: una por defecto, dos o tres si se piden, sin repetir.
- **Voz real**: 30–50 comandos con la voz del usuario y el micrófono del
  Infinix; comparar contra las grabaciones del dataset.

## Historial

La evidencia instrumentada anterior (Vosk, apariencia y QA del emulador) está en
[archive/verification-2026-12.md](archive/verification-2026-12.md). No describe
el estado actual de la voz.
