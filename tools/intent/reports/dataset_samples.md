# Muestras del dataset de intenciones

Generado desde `data/intent` con `preview_samples.py`.

## Tamaño

| Split | Filas |
|---|---:|
| train | 75,033 |
| val | 2,448 |
| test_clean | 1,196 |
| test_asr | 3,326 |
| test_numbers | 260 |
| test_hard | 437 |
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
| ¿cuánto falta para las tres? | `clean` | `{"scope": "until"}` |
| ¿qué cantidad falta para las ¿cuánto falta para la medianoche? | `paraphrase_synonym` | `{"scope": "until"}` |
| si eres tan amable, ¿cuánto falta para la cinco ¿me entiende por favor? | `paraphrase_polite` | `{"scope": "until"}` |

Held-out: `¿me harías el favor de decirme qué hora marca el reloj?`

ASR: `en ke fecha estamo grasias`


### `help`

_Explica qué puede hacer Eco._

| Texto | Fuente | Slots |
|---|---|---|
| dime tus funciones pues | `clean` | `{}` |
| ¿en qué eres capaz de ayudarme mil gracias? | `paraphrase_synonym` | `{}` |
| disculpe, mire, dime tus capacidades gracias | `paraphrase_polite` | `{}` |

Held-out: `¿qué cosas puedo hacer contigo?`

ASR: `mire para ke sirve grasia`


### `open`

_Abre una pantalla de Eco._

| Texto | Fuente | Slots |
|---|---|---|
| muestra ayuda ¿sí? | `clean` | `{"screen": "help"}` |
| pásame a historial mil gracias | `paraphrase_synonym` | `{"screen": "chats"}` |
| si eres tan amable, hágame el favor, entra a ayuda | `paraphrase_polite` | `{"screen": "help"}` |

Held-out: `quiero ir a la parte de configuración`

ASR: `yevame a metricas`


### `repeat_last`

_Repite la última respuesta._

| Texto | Fuente | Slots |
|---|---|---|
| hágame el favor, no alcancé a oírte | `clean` | `{}` |
| vea, me dices la respuesta anterior | `paraphrase_synonym` | `{}` |
| me colaboras con puedes decirlo de nuevo gracias | `paraphrase_polite` | `{}` |

Held-out: `no te entendí, otra vez`

ASR: `vea dime otra ves`


### `volume_control`

_Sube, baja, silencia o quita el silencio._

| Texto | Fuente | Slots |
|---|---|---|
| hágame el favor, sube el sonido | `clean` | `{"action": "up"}` |
| vea, baja el sonido si eres tan amable | `paraphrase_synonym` | `{"action": "down"}` |
| me colaboras con disculpe, sube el audio | `paraphrase_polite` | `{"action": "up"}` |

Held-out: `súbeme el sonido un poquito`

ASR: `oye ponlo en silensio pues`


### `battery_status`

_Nivel de batería y carga._

| Texto | Fuente | Slots |
|---|---|---|
| conectado a la corriente ¿me entiende? | `clean` | `{}` |
| mire, me dices el nivel de batería | `paraphrase_synonym` | `{}` |
| me colaboras con mire, dime el nivel de batería | `paraphrase_polite` | `{}` |

Held-out: `¿la batería está baja?`

ASR: `oye bateria baga`


### `system_status`

_Estado de visión, voz, conteo y router._

| Texto | Fuente | Slots |
|---|---|---|
| todo está listo | `clean` | `{}` |
| si eres tan amable, está funcionando la visión pues | `paraphrase_synonym` | `{}` |
| por favor, por favor, ¿están cargados los modelos por favor? | `paraphrase_polite` | `{}` |

Held-out: `¿está todo listo para usar?`

ASR: `agame el favor como va el asistente`


### `weather`

_Clima actual y pronóstico._

| Texto | Fuente | Slots |
|---|---|---|
| vea, cómo está el clima | `clean` | `{}` |
| oye, cómo está el tiempo | `paraphrase_synonym` | `{}` |
| me colaboras con necesito sombrilla ¿sí si puede? | `paraphrase_polite` | `{}` |

Held-out: `¿me va a llover si salgo ahora?`

ASR: `ase frio en bogota`


### `news`

_Titulares de noticias._

| Texto | Fuente | Slots |
|---|---|---|
| léeme las noticias de economía | `clean` | `{"topic": "economía"}` |
| si eres tan amable, qué está pasando | `paraphrase_synonym` | `{}` |
| si eres tan amable, vea, lee las noticias gracias si puede | `paraphrase_polite` | `{}` |

Held-out: `lee los titulares del día`

ASR: `notisia del dia pue`


### `reminder`

_Recordatorio dentro de N minutos._

| Texto | Fuente | Slots |
|---|---|---|
| por favor, temporizador de cuarenta y cinco minutos ¿me entiende? | `clean` | `{"minutes": 45, "kind": "timer"}` |
| pon un aviso en tres minutos para recoger a los niños | `paraphrase_synonym` | `{"minutes": 3, "kind": "timer", "text": "recoger a los niños"}` |
| disculpe aviso para dormir en ciento veinte minutos | `paraphrase_numbers` | `{"minutes": 120, "kind": "reminder", "text": "dormir"}` |

Held-out: `avísame cuando pasen veinte minutos para sacar la comida`

ASR: `recuerdame en 30 minutos que tengo que tomar la pastilla pues`


### `reminder_clock`

_Recordatorio a una hora del día._

| Texto | Fuente | Slots |
|---|---|---|
| avísame a las nueve en punto de la noche que sacar la basura | `clean` | `{"hour": 21, "minute": 0, "day_offset": 0, "text": "sacar la basura"}` |
| avísame mañana a las seis y cuarto de la tarde si eres tan amable | `paraphrase_synonym` | `{"hour": 18, "minute": 15, "day_offset": 1}` |
| alarma a las ocho en punto de la noche para hacer la comida si puede | `paraphrase_polite` | `{"hour": 20, "minute": 0, "day_offset": 0, "text": "hacer la comida"}` |

Held-out: `mañana temprano, a las seis, despiértame`

ASR: `recordatorio para las sinco en punto de la tarde si`


### `reminder_list`

_Lista recordatorios pendientes._

| Texto | Fuente | Slots |
|---|---|---|
| qué tengo programado ¿sí? | `clean` | `{}` |
| qué alarmas tengo mil gracias | `paraphrase_synonym` | `{}` |
| por favor, qué tengo para hoy | `paraphrase_polite` | `{}` |

Held-out: `dime todos mis pendientes`

ASR: `oye ke temporisadore tengo`


### `reminder_cancel`

_Cancela, borra o cambia un recordatorio._

| Texto | Fuente | Slots |
|---|---|---|
| disculpe, cancela el recordatorio de comprar pan | `clean` | `{}` |
| cancela el aviso de descansar | `paraphrase_synonym` | `{}` |
| me colaboras con cambia el recordatorio de dormir a las seis por favor | `paraphrase_polite` | `{}` |

Held-out: `elimina todos los avisos`

ASR: `reprograma el recordatorio de aser la comida`


### `torch`

_Enciende o apaga la linterna._

| Texto | Fuente | Slots |
|---|---|---|
| mire, quita el flash | `clean` | `{}` |
| hágame el favor, quita la flash ¿me entiende? | `paraphrase_synonym` | `{}` |
| por favor, alumbra el camino gracias | `paraphrase_polite` | `{}` |

Held-out: `quita la linterna`

ASR: `agame el favor alumbra`


### `hands_free`

_Activa o desactiva la escucha continua._

| Texto | Fuente | Slots |
|---|---|---|
| manos libres por favor | `clean` | `{}` |
| activa el micrófono permanente mil gracias | `paraphrase_synonym` | `{}` |
| vea, vea, manos libres | `paraphrase_polite` | `{}` |

Held-out: `deja de escuchar por un momento`

ASR: `disculpe modo manos libre`


### `inspect_money`

_Identifica el billete visible._

| Texto | Fuente | Slots |
|---|---|---|
| disculpe, reconoce este billete ¿me entiende? | `clean` | `{"expected": "cien mil"}` |
| este billete cuánto es mil gracias | `paraphrase_synonym` | `{"expected": "cinco mil"}` |
| oye, hágame el favor, este billete cuánto es | `paraphrase_polite` | `{"expected": "cinco mil"}` |

Held-out: `identifica este papel`

ASR: `disculpe mira este bilete por favor`


### `count_start`

_Inicia o reinicia el conteo._

| Texto | Fuente | Slots |
|---|---|---|
| empezar de cero el conteo por favor | `clean` | `{}` |
| empezar de cero el conteo si eres tan amable | `paraphrase_synonym` | `{}` |
| vea, quiero contar plata pues | `paraphrase_polite` | `{}` |

Held-out: `vamos a sumar los billetes`

ASR: `agame el favor empiesa a contar`


### `count_add`

_Agrega, sigue o deshace un billete._

| Texto | Fuente | Slots |
|---|---|---|
| mire, agrega otro billete | `clean` | `{}` |
| si eres tan amable, quita el último billete ¿sí? | `paraphrase_synonym` | `{}` |
| si eres tan amable, oye, quita el último billete gracias | `paraphrase_polite` | `{}` |

Held-out: `quita el último que agregué`

ASR: `agame el favor kita el ultimo`


### `count_stop`

_Termina el conteo._

| Texto | Fuente | Slots |
|---|---|---|
| oye, hasta aquí | `clean` | `{}` |
| para el conteo mil gracias | `paraphrase_synonym` | `{}` |
| disculpe, para el conteo gracias | `paraphrase_polite` | `{}` |

Held-out: `hasta aquí`

ASR: `agame el favor sal del conteo por favor`


### `count_total`

_Total parcial del conteo._

| Texto | Fuente | Slots |
|---|---|---|
| hágame el favor, cuánta plata llevo | `clean` | `{}` |
| qué cantidad hay en el conteo pues | `paraphrase_synonym` | `{}` |
| disculpe, mire, cuánta plata conté por favor | `paraphrase_polite` | `{}` |

Held-out: `¿cuánto es el total hasta ahora?`

ASR: `disculpe total parsial pue`


### `wallet_open`

_Registra el efectivo inicial._

| Texto | Fuente | Slots |
|---|---|---|
| hágame el favor, abre la billetera con el conteo por favor | `clean` | `{"from_count": true}` |
| cargo 35.000 en la cartera | `paraphrase_synonym` | `{"cash": 35000}` |
| empece el dia con quince mil | `paraphrase_numbers` | `{"cash": 15000}` |

Held-out: `empecemos con sesenta mil`

ASR: `hagame el favor empieza el dia con 15 mil por favor`


### `expense_add`

_Anota una compra._

| Texto | Fuente | Slots |
|---|---|---|
| gasté 80000 en los pañales | `clean` | `{"amount": 80000, "concept": "los pañales"}` |
| vea, adquirí la carne por 500 mil | `paraphrase_synonym` | `{"amount": 500000, "concept": "la carne"}` |
| oye registra cuarenta mil en el domicilio | `paraphrase_numbers` | `{"amount": 40000, "concept": "el domicilio"}` |

Held-out: `registra doce mil en comida`

ASR: `anota que gaste 500 000 en los panales`


### `expense_total`

_Total de gastos de hoy._

| Texto | Fuente | Slots |
|---|---|---|
| vea, cuánto llevo gastado | `clean` | `{}` |
| hágame el favor, qué cantidad llevo en gastos | `paraphrase_synonym` | `{}` |
| me colaboras con por favor, cuánto gasté en total por favor ¿me colaboras? | `paraphrase_polite` | `{}` |

Held-out: `¿cuánta plata se me ha ido hoy?`

ASR: `cuanta plata se me a ido`


### `expense_list`

_Lista las compras de hoy._

| Texto | Fuente | Slots |
|---|---|---|
| hágame el favor, dime en qué gasté | `clean` | `{}` |
| disculpe, qué pagué hoy mil gracias | `paraphrase_synonym` | `{}` |
| vea, lista de compras de hoy | `paraphrase_polite` | `{}` |

Held-out: `dime en qué he gastado`

ASR: `agame el favor dime las compra del dia por favor`


### `wallet_summary`

_Cuánto queda en la billetera._

| Texto | Fuente | Slots |
|---|---|---|
| cuánto me queda pues | `clean` | `{}` |
| vea, qué cantidad me sobra | `paraphrase_synonym` | `{}` |
| vea, cómo está la billetera pues gracias | `paraphrase_polite` | `{}` |

Held-out: `¿me alcanza para el resto del día?`

ASR: `agame el favor resumen de la biyetera grasia`


### `wallet_reset`

_Borra la billetera de hoy._

| Texto | Fuente | Slots |
|---|---|---|
| vea, reinicia la billetera | `clean` | `{}` |
| oye, vuelve a cero la cartera | `paraphrase_synonym` | `{}` |
| mire, limpia los gastos de hoy gracias ¿me colaboras? | `paraphrase_polite` | `{}` |

Held-out: `reinicia la billetera para hoy`

ASR: `limpia los gastos de oy por favor`


### `math`

_Suma, resta, multiplica o divide._

| Texto | Fuente | Slots |
|---|---|---|
| ¿me ayudas con una cuenta? 54 restado de 23 | `clean` | `{"left": 54, "right": 23, "operator": "sub"}` |
| ¿qué cantidad da cincuenta y ocho y 91? | `paraphrase_synonym` | `{"left": 58, "right": 91, "operator": "add"}` |
| me ayudas con una cuenta treinta sumado a trescientos mil | `paraphrase_numbers` | `{"left": 30, "right": 300000, "operator": "add"}` |

Held-out: `resta ochenta menos veinticinco`

ASR: `cuanto da quinientos mil y 12 pues`


### `percent`

_Porcentaje de un monto._

| Texto | Fuente | Slots |
|---|---|---|
| el 5 por ciento de trescientos mil | `clean` | `{"base": 300000, "rate": 5}` |
| me dices el 75 por ciento de 35000 | `paraphrase_synonym` | `{"base": 35000, "rate": 75}` |
| sacale el quince por ciento a veinticinco mil | `paraphrase_numbers` | `{"base": 25000, "rate": 15}` |

Held-out: `calcula el diez por ciento de mi saldo`

ASR: `calcula el 75 por ciento de 1 mil`


### `change`

_Vueltas entre lo pagado y el precio._

| Texto | Fuente | Slots |
|---|---|---|
| tengo 2.000 y vale 200 mil cuánto me queda | `clean` | `{"paid": 2000, "price": 200000}` |
| aboné con 15000 y vale 30.000 | `paraphrase_synonym` | `{"paid": 15000, "price": 30000}` |
| mire tengo treinta y cinco mil y vale treinta mil cuanto me queda | `paraphrase_numbers` | `{"paid": 35000, "price": 30000}` |

Held-out: `me devuelven algo si pago con treinta mil y vale veinticinco mil`

ASR: `mire me devuelven algo si pago 40000 y vale 12k`


### `memory`

_Recuerda la conversación o la última respuesta._

| Texto | Fuente | Slots |
|---|---|---|
| por favor, resumen de la conversación | `clean` | `{"field": "summary"}` |
| cuál fue la última respuesta mil gracias | `paraphrase_synonym` | `{"field": "last_answer"}` |
| cuál fue mi último mensaje ¿sí gracias? | `paraphrase_polite` | `{"field": "last_user"}` |

Held-out: `¿qué fue lo último que hablamos?`

ASR: `agame el favor cual fue mi ultima orden`


### `chat`

_Charla general._

| Texto | Fuente | Slots |
|---|---|---|
| disculpa, buenas tardes | `clean` | `{}` |
| qué haces si eres tan amable | `paraphrase_synonym` | `{}` |
| por favor, buenas, me puedes acompañar pues | `paraphrase_polite` | `{}` |

Held-out: `¿cómo te va hoy?`

ASR: `buenas como te va oy`


### `unknown`

_Fuera de las tools de Eco._

| Texto | Fuente | Slots |
|---|---|---|
| qué hora es en tokio | `clean` | `{}` |
| abrir whatsapp rápido | `paraphrase_synonym` | `{}` |
| si eres tan amable, disculpe, entra a la aplicación del banco | `paraphrase_polite` | `{}` |

Held-out: `pide un domicilio de pizza`

ASR: `sube una istoria a instagram`


## Variantes de una misma frase

Base: `por favor, temporizador de cuarenta y cinco minutos ¿me entiende?`

| Variante | Tipo |
|---|---|
| por favor, temporizador de cuarenta y cinco minutos ¿me entiende? | `clean` |
| disculpe, por favor, temporizador de cuarenta y cinco minutos ¿me entiende? | `paraphrase_polite` |
| mire, por favor, temporizador de cuarenta y cinco minutos ¿me entiende? | `paraphrase_polite_2` |
| si eres tan amable, temporizador de cuarenta y cinco minutos ¿me entiende? | `paraphrase_synonym` |
| por favor temporizador de cuarenta y cinco minutos me entiende | `paraphrase_numbers` |
| temporizador de cuarenta y cinco minutos ¿me entiende, por favor? | `paraphrase_reorder` |
| mire, le cuento que por favor temporizador de cuarenta y cinco minutos me entiende ¿me colabora? | `long_natural` |
| por favor temporisador de cuarenta y sinco minutos me entiende | `asr_phonetic` |
| por favor temporizador cuarenta y cinco minutos me entiende | `asr_drop` |
| por favor temporizador e cuarenta y cinco minutos me entiende | `typo` |
| digamos por favor temporisador de cuarenta sinco minuo me entiende | `asr_heavy` |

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
