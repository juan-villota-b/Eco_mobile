# Privacidad

Eco está diseñado para funcionar sin cuenta, sin nube y sin enviar audio,
imágenes o conversaciones a un servidor.

## Qué se procesa en el teléfono

| Dato | Dónde | Sale del teléfono |
|---|---|---|
| Video de cámara | ONNX local | No |
| Audio del micrófono | Moonshine + sherpa-onnx local | No |
| Texto de la conversación | Router y asistente locales | No |
| Gastos, billetera, conteo | JSON en `filesDir` | No |
| Recordatorios | `AlarmManager` local | No |
| Chats y métricas | JSON local | No |

## Únicas conexiones

- **Clima**: se envía la ciudad a Open-Meteo.
- **Noticias**: se envía el tema a Google News RSS.

Si no hay red, ambas tools responden con un mensaje de “sin conexión”. No se
envían fotos, audio, chats ni datos de la billetera.

## Permisos

- `CAMERA`: leer billetes y contar.
- `RECORD_AUDIO`: órdenes de voz.
- `POST_NOTIFICATIONS`: recordatorios.
- `SCHEDULE_EXACT_ALARM`: alarmas exactas; si no se concede, hay fallback.
- `INTERNET` / `ACCESS_NETWORK_STATE`: solo clima y noticias.

## Almacenamiento

Los datos viven en el sandbox de la app:

```text
files/eco/chats.json
files/eco/expenses.json
files/eco/ledger.json
files/eco/reminders.json
files/eco/settings.json
files/asr/moonshine-es/
```

Se pueden borrar desde los ajustes o desinstalando la app. No hay analytics,
publicidad, login ni telemetría.

## Modelos y licencias

- Código de Eco: MIT (ver `LICENSE`).
- Moonshine Base ES: Moonshine Community License, **no comercial** para idiomas
  distintos del inglés. Ver `NOTICE.md`.
- sherpa-onnx y ONNX Runtime: Apache 2.0 / MIT según el componente.
- AndroidX, CameraX y Compose: Apache 2.0.

Si Eco se distribuye comercialmente, hay que revisar la licencia del modelo de
voz o reemplazarlo por uno con licencia comercial.
