# Muestras del dataset de intenciones

Generado desde `data/intent` con `preview_samples.py`.

## Tamaño

| Split | Filas |
|---|---:|
| train | 95,337 |
| val | 2,443 |
| test_clean | 1,196 |
| test_asr | 6,776 |
| test_numbers | 260 |
| test_hard | 771 |
| heldout_clean | 320 |
| heldout_asr | 960 |
| test_multi | 2,000 |
| test_context | 20 |

## Criterio de generación

- **Una intención por cláusula**: cada frase se etiqueta con una sola tool; las órdenes concatenadas se guardan aparte con `labels` y `clauses`.
- **Slots**: la frase y los slots se generan juntos (monto, hora, minutos, ciudad, pantalla, texto del recordatorio).
- **Números**: dígitos, palabras y formatos colombianos (`20.000`, `20 mil`, `veinte mil`, `20k`).
- **Signos y operadores**: `por`, `entre`, `más`, `menos`, `por ciento`, `%`.
- **Sinónimos y formas**: pregunta, imperativo, cortesía, muletillas y frases largas.
- **Ruido ASR**: minúsculas, sin tildes, sin puntuación, confusiones fonéticas, palabras caídas/intercambiadas, typos y ruido pesado.
- **Pares difíciles**: se generan pares casi idénticos entre tools confundibles (`expense_add`/`expense_total`, `count_total`/`wallet_summary`, `reminder`/`reminder_clock`, etc.).
- **Split por plantilla**: todas las variantes de una plantilla caen en el mismo split; el held-out manual nunca lo ve el generador.


## Ejemplos por tool (train)

### `time_now`

_Hora, fecha o cuánto falta para una hora._

| Texto | Fuente | Slots |
|---|---|---|
| ¿cuánto tiempo falta para las ¿en qué día de la semana estamos?? | `clean` | `{"scope": "until"}` |
| agame el favor cuanto falta para las die | `asr_phonetic` | `{"scope": "until"}` |
| oye me regalas la hora si puede, por favor | `long_natural` | `{"scope": "time"}` |

Held-out: `dime la hora que tienes en el teléfono`

ASR: `vea que hora tienes`


### `help`

_Explica qué puede hacer Eco._

| Texto | Fuente | Slots |
|---|---|---|
| ¿en qué eres capaz de ayudarme ¿me entiende?? | `clean` | `{}` |
| disculpe ke estas capasitado para aser | `asr_phonetic` | `{}` |
| hágame el favor, disculpe en que eres capaz de ayudarme muchas gracias | `long_natural` | `{}` |

Held-out: `no sé qué puedo pedirte, ¿me explicas?`

ASR: `vea que puedes hacer`


### `open`

_Abre una pantalla de Eco._

| Texto | Fuente | Slots |
|---|---|---|
| vea, abre el panel avanzado ¿me entiende? | `clean` | `{"screen": "help"}` |
| entra a opsiones grasia | `asr_phonetic` | `{"screen": "settings"}` |
| oiga, vea abrir ayuda pues muchas gracias | `long_natural` | `{"screen": "help"}` |

Held-out: `pásame a la sección de ayuda`

ASR: `por favor muestra avanzado`


### `repeat_last`

_Repite la última respuesta._

| Texto | Fuente | Slots |
|---|---|---|
| puedes repetir ¿me entiende? | `clean` | `{}` |
| puede repetir me entiende | `asr_phonetic` | `{}` |
| o sea oiga, hagame el favor repiteme la ultima frase muchas gracias | `long_natural` | `{}` |

Held-out: `no me quedó claro, dilo de nuevo`

ASR: `repite la ultima respuesta si`


### `volume_control`

_Sube, baja, silencia o quita el silencio._

| Texto | Fuente | Slots |
|---|---|---|
| pon el audio más alto ¿me entiende? | `clean` | `{"action": "up"}` |
| disculpe bagale | `asr_phonetic` | `{"action": "down"}` |
| oiga, audio al maximo | `long_natural` | `{"action": "down"}` |

Held-out: `bájale al volumen`

ASR: `subele me entiende`


### `battery_status`

_Nivel de batería y carga._

| Texto | Fuente | Slots |
|---|---|---|
| ya cargó del todo gracias | `clean` | `{}` |
| cuanto le keda a la pila si | `asr_phonetic` | `{}` |
| mire, le cuento que por favor esta enchufado a la luz si eh | `long_natural` | `{}` |

Held-out: `¿está conectado al cargador?`

ASR: `disculpe me aguanta hasta la noche`


### `system_status`

_Estado de visión, voz, conteo y router._

| Texto | Fuente | Slots |
|---|---|---|
| mire, todo funciona bien | `clean` | `{}` |
| todo esta listo grasias | `asr_phonetic` | `{}` |
| oiga, mire esta mire operativo el asistente muchas gracias | `long_natural` | `{}` |

Held-out: `revisa que todo esté en orden`

ASR: `funciona la camara gracias`


### `weather`

_Clima actual y pronóstico._

| Texto | Fuente | Slots |
|---|---|---|
| qué tan caluroso está en Cúcuta | `clean` | `{"city": "Cúcuta"}` |
| va a aser sol si | `asr_phonetic` | `{}` |
| hágame el favor, pronostico del clima por vea favor muchas gracias | `long_natural` | `{}` |

Held-out: `dime la temperatura de Medellín`

ASR: `como esta el tiempo por favor`


### `news`

_Titulares de noticias._

| Texto | Fuente | Slots |
|---|---|---|
| dame los titulares ¿sí? | `clean` | `{}` |
| por favor leeme las notisias de tecnologia | `asr_phonetic` | `{"topic": "tecnología"}` |
| hágame el favor, que esta pasando en colombia digamos | `long_natural` | `{"topic": "Colombia"}` |

Held-out: `dame un resumen de las noticias`

ASR: `disculpe que esta pasando en el pais`


### `reminder`

_Recordatorio dentro de N minutos._

| Texto | Fuente | Slots |
|---|---|---|
| disculpe, recuérdame llamar a mamá en veinte minutos por favor | `clean` | `{"minutes": 20, "kind": "reminder", "text": "llamar a mamá"}` |
| aviso para ir al mercado en ciento veinte minutos | `asr_numbers` | `{"minutes": 120, "kind": "alarm", "text": "ir al mercado"}` |
| recuerdame sacar la basura dentro de una ora | `asr_phonetic` | `{"minutes": 60, "kind": "alarm", "text": "sacar la basura"}` |

Held-out: `en un cuarto de hora recuérdame llamar a mi hermana`

ASR: `hagame el favor recuerdame descansar en diez minutos`


### `reminder_clock`

_Recordatorio a una hora del día._

| Texto | Fuente | Slots |
|---|---|---|
| avísame a las siete en punto de la noche que regar las plantas | `clean` | `{"hour": 19, "minute": 0, "day_offset": 0, "text": "regar las plantas"}` |
| avisame a las tre meno cuarto de la tarde ke recoger a los nino | `asr_phonetic` | `{"hour": 14, "minute": 45, "day_offset": 0, "text": "recoger a los niños"}` |
| oiga, recordatorio para las tres y media de la pues tarde por favor muchas gracias | `long_natural` | `{"hour": 15, "minute": 30, "day_offset": 0}` |

Held-out: `alarma para las seis y media de la mañana`

ASR: `recordatorio para las cinco en punto de la tarde si`


### `reminder_list`

_Lista recordatorios pendientes._

| Texto | Fuente | Slots |
|---|---|---|
| oye, tengo alarmas | `clean` | `{}` |
| vea ke aviso tengo programado grasias | `asr_phonetic` | `{}` |
| mire, le cuento que vea cuales son mis recordatorios pues ¿sí? | `long_natural` | `{}` |

Held-out: `lee mis alarmas pendientes`

ASR: `hagame el favor que tengo programado`


### `reminder_cancel`

_Cancela, borra o cambia un recordatorio._

| Texto | Fuente | Slots |
|---|---|---|
| oye, elimina la alarma de las siete | `clean` | `{}` |
| cansela la alarma por favor | `asr_phonetic` | `{}` |
| oiga, elimina la alarma de las ocho si puede, por favor mire | `long_natural` | `{}` |

Held-out: `mueve la alarma para las siete`

ASR: `cambia el recordatorio de sacar la basura a las once si`


### `torch`

_Enciende o apaga la linterna._

| Texto | Fuente | Slots |
|---|---|---|
| hágame el favor, apaga el flash por favor | `clean` | `{}` |
| por favor prende la lus | `asr_phonetic` | `{}` |
| alumbra el camino muchas gracias | `long_natural` | `{}` |

Held-out: `necesito alumbrar, prende el flash`

ASR: `hagame el favor necesito luz gracias`


### `hands_free`

_Activa o desactiva la escucha continua._

| Texto | Fuente | Slots |
|---|---|---|
| vea, ya no me escuches por favor | `clean` | `{}` |
| manos libre me entiende | `asr_phonetic` | `{}` |
| vea, una cosa, oye digamos modo escucha | `long_natural` | `{}` |

Held-out: `deja el micrófono abierto`

ASR: `microfono abierto`


### `inspect_money`

_Identifica el billete visible._

| Texto | Fuente | Slots |
|---|---|---|
| oye, cuánto vale este billete pues | `clean` | `{"expected": "cien mil"}` |
| este biyete es de sinco mil | `asr_phonetic` | `{"expected": "cinco mil"}` |
| vea este billete es de dos mil ¿sí? | `long_natural` | `{"expected": "dos mil"}` |

Held-out: `reconoce la denominación`

ASR: `que denominacion es pues`


### `count_start`

_Inicia o reinicia el conteo._

| Texto | Fuente | Slots |
|---|---|---|
| inicia el conteo de billetes gracias | `clean` | `{}` |
| oye empesemo a contar | `asr_phonetic` | `{}` |
| hagame el favor modo conteo vea ¿sí? | `long_natural` | `{}` |

Held-out: `vamos a contar lo que tengo`

ASR: `vea activa el conteo gracias`


### `count_add`

_Agrega, sigue o deshace un billete._

| Texto | Fuente | Slots |
|---|---|---|
| cuenta el que está en la mesa ¿me entiende? | `clean` | `{}` |
| agame el favor agrega el bilete ke te estoy mostrando | `asr_phonetic` | `{}` |
| perdone, cuenta el billete gracias si mire bueno puede, por favor | `long_natural` | `{}` |

Held-out: `añade el que acabo de poner`

ASR: `mire quita el ultimo billete si`


### `count_stop`

_Termina el conteo._

| Texto | Fuente | Slots |
|---|---|---|
| vea, para de contar | `clean` | `{}` |
| sierra el conteo si | `asr_phonetic` | `{}` |
| mire oiga, hasta aqui el conteo pues ¿sí? | `long_natural` | `{}` |

Held-out: `finaliza el conteo`

ASR: `oye finaliza el conteo`


### `count_total`

_Total parcial del conteo._

| Texto | Fuente | Slots |
|---|---|---|
| hágame el favor, cuántos billetes hay | `clean` | `{}` |
| agame el favor cuanto ay en la cuenta | `asr_phonetic` | `{}` |
| perdone, eh como va la suma ¿sí? | `long_natural` | `{}` |

Held-out: `¿cuál es el total parcial?`

ASR: `vea cuanta plata salio`


### `wallet_open`

_Registra el efectivo inicial._

| Texto | Fuente | Slots |
|---|---|---|
| mire, abre caja con 50.000 | `clean` | `{"cash": 50000}` |
| abre la billetera con mil | `asr_numbers` | `{"cash": 1000}` |
| empese el dia con sesenta mil | `asr_phonetic` | `{"cash": 60000}` |

Held-out: `empiezo el día con cincuenta mil`

ASR: `vea cargo 40000 en la billetera`


### `expense_add`

_Anota una compra._

| Texto | Fuente | Slots |
|---|---|---|
| hágame el favor, me gasté 200.000 en el internet | `clean` | `{"amount": 200000, "concept": "el internet"}` |
| gaste treinta y cinco mil en la luz hoy | `asr_numbers` | `{"amount": 35000, "concept": "la luz"}` |
| pague viente mil de el arriendo | `asr_phonetic` | `{"amount": 20000, "concept": "el arriendo"}` |

Held-out: `gasté ocho mil en la droguería`

ASR: `anota una compra de 50 000`


### `expense_total`

_Total de gastos de hoy._

| Texto | Fuente | Slots |
|---|---|---|
| total del día gracias | `clean` | `{}` |
| cuanto yevo en gasto pue | `asr_phonetic` | `{}` |
| oiga, oye total gastado | `long_natural` | `{}` |

Held-out: `¿cuánto se ha gastado en el día?`

ASR: `disculpe cuanto gaste hoy`


### `expense_list`

_Lista las compras de hoy._

| Texto | Fuente | Slots |
|---|---|---|
| mire, dime en qué gasté | `clean` | `{}` |
| ke pago anote | `asr_phonetic` | `{}` |
| por favor detalle de gastos ¿me colabora? | `long_natural` | `{}` |

Held-out: `¿en qué se me fue la plata hoy?`

ASR: `vea que pague hoy`


### `wallet_summary`

_Cuánto queda en la billetera._

| Texto | Fuente | Slots |
|---|---|---|
| hágame el favor, cómo va la billetera | `clean` | `{}` |
| cuanta plata tengo grasias | `asr_phonetic` | `{}` |
| perdone, mire cuanta plata tengo por favor ¿sí? | `long_natural` | `{}` |

Held-out: `dime el saldo de la billetera`

ASR: `oye saldo del dia me entiende`


### `wallet_reset`

_Borra la billetera de hoy._

| Texto | Fuente | Slots |
|---|---|---|
| disculpe, resetea el efectivo | `clean` | `{}` |
| vea limpia los gastos de oy | `asr_phonetic` | `{}` |
| disculpe, necesito que vea borra todo lo de la billetera si puede, por favor | `long_natural` | `{}` |

Held-out: `reinicia el día desde cero`

ASR: `mire reinicia la billetera`


### `math`

_Suma, resta, multiplica o divide._

| Texto | Fuente | Slots |
|---|---|---|
| quiero saber 231 dividido entre 3 | `clean` | `{"left": 231, "right": 3, "operator": "div"}` |
| noventa y ocho veces cinco | `asr_numbers` | `{"left": 98, "right": 5, "operator": "mul"}` |
| as la suma de veinte mas veintido | `asr_phonetic` | `{"left": 20, "right": 22, "operator": "add"}` |

Held-out: `multiplica cuarenta por doce`

ASR: `por favor cuanto da 13 sumado a doce`


### `percent`

_Porcentaje de un monto._

| Texto | Fuente | Slots |
|---|---|---|
| sácame el cincuenta por ciento de 1.000 | `clean` | `{"base": 1000, "rate": 50}` |
| el 5 por ciento de 2 mil | `asr_light` | `{"base": 2000, "rate": 5}` |
| dime el setenta y cinco por ciento de doce mil | `asr_numbers` | `{"base": 12000, "rate": 75}` |

Held-out: `¿qué es el cincuenta por ciento de doscientos mil?`

ASR: `oye el diez por ciento de 100 mil`


### `change`

_Vueltas entre lo pagado y el precio._

| Texto | Fuente | Slots |
|---|---|---|
| me sobra algo si pago 35 mil y vale 5 mil | `clean` | `{"paid": 35000, "price": 5000}` |
| si pago cincuenta mil y vale cuarenta y cinco mil cuanto me devuelven | `asr_numbers` | `{"paid": 50000, "price": 45000}` |
| me sobra algo si pago sinco mil y vale treinta y sinco miel | `asr_phonetic` | `{"paid": 5000, "price": 35000}` |

Held-out: `calcula el cambio de ochenta mil menos cuarenta mil`

ASR: `mire me devuelven algo si pago 100 mil y vale 95 000`


### `memory`

_Recuerda la conversación o la última respuesta._

| Texto | Fuente | Slots |
|---|---|---|
| por favor, qué compré al final gracias | `clean` | `{"field": "last_expense"}` |
| disculpe asme un resumen de lo anterior | `asr_phonetic` | `{"field": "summary"}` |
| vea, una cosa, dime tu ultima respuesta muchas gracias | `long_natural` | `{"field": "last_answer"}` |

Held-out: `¿cuál fue el último gasto que anoté?`

ASR: `hagame el favor memoria de la ultima respuesta`


### `chat`

_Charla general._

| Texto | Fuente | Slots |
|---|---|---|
| vecino, ¿qué opinas del día de hoy? pues | `clean` | `{}` |
| disculpa kiero charlar un rato | `asr_phonetic` | `{}` |
| perdone, hola dime algo para digamos animarme amigo | `long_natural` | `{}` |

Held-out: `necesito compañía`

ASR: `vecino quiero charlar un rato`


### `unknown`

_Fuera de las tools de Eco._

| Texto | Fuente | Slots |
|---|---|---|
| siguiente canción | `clean` | `{}` |
| envia un mensage | `asr_phonetic` | `{}` |
| vea manda un correo si puede, por favor | `long_natural` | `{}` |

Held-out: `¿cuánto vale el dólar hoy?`

ASR: `por favor cual es la capital de francia`


## Variantes de una misma frase

Base: `recuerdame sacar la basura dentro de una ora`

| Variante | Tipo |
|---|---|
| recuerdame sacar la basura dentro de una ora | `clean` |
| recuerdame la basura dentro de una ora | `asr_drop` |
| recuerdame sacar la basura dentro de ora una | `asr_swap` |
| recuerdame sacar la basura dentro de eh una ora | `asr_filler` |
| recuerdame sacar la basura ddentro de una ora | `typo` |
| recuerdame sacar la basura de una ora | `asr_heavy` |
| vea, pues una cosa, recuerdame sacar la basura dentro de una ora | `long_natural` |
| recuerdame sacar la basura dentro de ora | `asr_random` |

## Órdenes concatenadas (test_multi)

| Texto | Cláusulas | Labels |
|---|---|---|
| total de gastos y también va a llover en Cali | total de gastos / va a llover en Cali | `expense_total, weather` |
| mire, qué está pasando en el país ¿me entiende y luego disculpe, saldo de la billetera | mire, qué está pasando en el país ¿me entiende / disculpe, saldo de la billetera | `news, wallet_summary` |
| vea, escucha permanente pues y también hágame el favor, recuérdame mañana a las ocho y media de la noche ir al mercado | vea, escucha permanente pues / hágame el favor, recuérdame mañana a las ocho y media de la noche ir al mercado | `hands_free, reminder_clock` |
| recuérdame lavar la ropa dentro de 1 hora también disculpe, muéstrame conversaciones | recuérdame lavar la ropa dentro de 1 hora / disculpe, muéstrame conversaciones | `reminder, open` |
| mire, qué recordatorios tengo después pon una alarma a las seis y media de la mañana | mire, qué recordatorios tengo / pon una alarma a las seis y media de la mañana | `reminder_list, reminder_clock` |
| quita el recordatorio de dormir y también mire, activa la escucha continua | quita el recordatorio de dormir / mire, activa la escucha continua | `reminder_cancel, hands_free` |
| hágame el favor, necesito luz gracias y también 98 más 35k y luego oye, ¿el conteo está disponible | hágame el favor, necesito luz gracias / 98 más 35k / oye, ¿el conteo está disponible | `torch, math, system_status` |
| quiero contar mis billetes ¿me entiende y hágame el favor, dime el 50 por ciento de 15.000 | quiero contar mis billetes ¿me entiende / hágame el favor, dime el 50 por ciento de 15.000 | `count_start, percent` |
| ve a estadísticas luego oye, qué temperatura hace en Santa Marta | ve a estadísticas / oye, qué temperatura hace en Santa Marta | `open, weather` |
| qué te acabo de decir por favor después oye, ¿qué avisos tengo programados y también por favor, empieza el día con trescientos mil | qué te acabo de decir por favor / oye, ¿qué avisos tengo programados / por favor, empieza el día con trescientos mil | `memory, reminder_list, wallet_open` |
| hágame el favor, empieza el día con 15 mil por favor luego hasta aquí ¿me entiende | hágame el favor, empieza el día con 15 mil por favor / hasta aquí ¿me entiende | `wallet_open, count_stop` |
| disculpe, reinicia la billetera por favor y también no alcancé a oírte ¿sí | disculpe, reinicia la billetera por favor / no alcancé a oírte ¿sí | `wallet_reset, repeat_last` |
