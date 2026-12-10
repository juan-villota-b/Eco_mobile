"""Combinatorial Spanish generators for Eco's 30 tools + chat/unknown."""
from __future__ import annotations

import random

from .common import (
    CHAT_TEXTS,
    CITIES,
    DAY_WORDS,
    DENOMINATIONS,
    EXPENSE_CONCEPTS,
    FILLERS,
    MONEY_AMOUNTS,
    NEWS_TOPICS,
    PERCENT_RATES,
    POLITE_PREFIX,
    POLITE_SUFFIX,
    REMINDER_TEXTS,
    SCREENS,
    SMALL_NUMBERS,
    TODAY_WORDS,
    UNKNOWN_TEXTS,
    Sample,
    amount_variants,
    amount_words,
    clock_words,
    duration_phrase,
    spanish_number,
)


def _decorate(text: str, rng: random.Random) -> str:
    if rng.random() < 0.22:
        text = rng.choice(POLITE_PREFIX) + text
    if rng.random() < 0.14:
        base = text.rstrip("?¡!.")
        punct = "?" if text.endswith("?") else ""
        text = base + rng.choice(POLITE_SUFFIX) + punct
    return text


def _amount(rng: random.Random) -> int:
    return rng.choice(MONEY_AMOUNTS)


def _small(rng: random.Random) -> int:
    return rng.choice(SMALL_NUMBERS)


def _amount_text(n: int, rng: random.Random) -> str:
    return rng.choice(amount_variants(n))


def gen_time(rng: random.Random) -> Sample:
    frames = [
        "¿qué hora es?",
        "dime la hora",
        "me dice la hora",
        "hora actual",
        "qué horas son",
        "dime qué hora es",
        "¿me regalas la hora?",
        "¿qué hora tienes?",
        "¿qué día es hoy?",
        "dime la fecha de hoy",
        "en qué fecha estamos",
        "qué día estamos",
        "hoy qué fecha es",
        "dime el día de hoy",
        "¿cuánto falta para las {hour}?",
        "¿cuánto tiempo falta para las {hour}?",
        "¿cuánto falta para la {hour}?",
    ]
    frame = rng.choice(frames)
    text = frame.format(hour=rng.choice(["cinco", "seis", "siete", "ocho", "nueve", "diez", "doce", "tres", "cuatro"
        "¿tienes la hora exacta?", "¿qué fecha trae el celular?", "¿en qué día de la semana estamos?", "¿cuánto falta para la medianoche?",]))
    scope = "date" if any(w in text for w in ("día", "fecha")) else "time"
    if "falta" in text:
        scope = "until"
    return Sample(_decorate(text, rng), "time_now", {"scope": scope})


def gen_help(rng: random.Random) -> Sample:
    frames = [
        "qué puedes hacer", "ayuda", "dame ejemplos", "para qué sirves",
        "cómo te uso", "qué sabes hacer", "muéstrame lo que puedes hacer",
        "necesito ayuda", "cómo funciona eco", "qué comandos entiendes",
        "qué herramientas tienes", "en qué me puedes ayudar", "dime tus funciones",
        "cuáles son tus capacidades", "qué puedo decirte",
    
        "¿para qué estás capacitado?", "¿en qué eres capaz de ayudarme?", "dime tus capacidades", "¿qué estás capacitado para hacer?",]
    return Sample(_decorate(rng.choice(frames), rng), "help")


def gen_open(rng: random.Random) -> Sample:
    screens = list(SCREENS)
    screen = rng.choice(screens)
    frames = [
        "abre {s}", "abrir {s}", "ve a {s}", "ir a {s}", "llévame a {s}",
        "muéstrame {s}", "muestra {s}", "abre la pantalla de {s}",
        "quiero ver {s}", "pásame a {s}", "entra a {s}", "vamos a {s}",
    
        "abre el panel avanzado", "pásame a la sección de ayuda", "muéstrame el historial de conversaciones", "llévame a la pantalla de estadísticas",]
    text = rng.choice(frames).format(s=screen)
    return Sample(_decorate(text, rng), "open", {"screen": SCREENS[screen]})


def gen_repeat(rng: random.Random) -> Sample:
    frames = [
        "repite", "otra vez", "qué dijiste", "repítelo", "puedes repetir",
        "dilo otra vez", "no escuché", "repite la última respuesta",
        "cómo dijiste", "vuelve a decir eso", "dime otra vez", "no te oí",
        "puedes decirlo de nuevo", "repite por favor", "otra vez lo mismo",
    
        "dime nuevamente la última frase", "repíteme la última frase", "no alcancé a oírte", "no me quedó claro, dilo de nuevo",
        "vuelve a decir la respuesta anterior", "dime la respuesta anterior", "la respuesta anterior",]
    return Sample(_decorate(rng.choice(frames), rng), "repeat_last")


def gen_volume(rng: random.Random) -> Sample:
    frames = [
        "sube el volumen", "baja el volumen", "silencia el teléfono",
        "quita el silencio", "pon el volumen al máximo", "baja el sonido",
        "sube el sonido", "activa el silencio", "desactiva el silencio",
        "volumen al mínimo", "más volumen", "menos volumen", "súbele",
        "bájale", "ponlo en silencio", "quita el mute", "activa el mute",
        "volumen al tope", "un poco más de volumen", "un poco menos de volumen",
    
        "pon el audio más alto", "sube el audio", "baja el audio", "audio al máximo", "quita el audio",]
    text = rng.choice(frames)
    folded = text.lower()
    action = (
        "unmute" if "quita el silencio" in folded or "desactiva el silencio" in folded
        or "quita el mute" in folded
        else "mute" if "silencio" in folded or "silencia" in folded or "mute" in folded
        else "up" if "sube" in folded or "más" in folded or "tope" in folded
        or "súbele" in folded or "alto" in folded
        else "down"
    )
    return Sample(_decorate(text, rng), "volume_control", {"action": action})


def gen_battery(rng: random.Random) -> Sample:
    frames = [
        "cuánta batería tengo", "cómo está la batería", "está cargando",
        "cuánto queda de batería", "dime el nivel de batería", "se está cargando",
        "batería baja", "cuánta pila queda", "estado de la batería",
        "está enchufado", "qué porcentaje de batería hay", "me queda batería",
        "cuánto le queda a la pila", "sigue cargando", "ya cargó",
    
        "revisa el estado de la pila", "cómo está la pila", "estado de carga", "¿me aguanta hasta la noche?",
        "¿está conectado al cargador?", "conectado a la corriente", "está enchufado a la luz",
        "¿ya terminó de cargar?", "terminó de cargar", "ya cargó del todo",]
    return Sample(_decorate(rng.choice(frames), rng), "battery_status")


def gen_system(rng: random.Random) -> Sample:
    frames = [
        "cómo está el sistema", "estado del sistema", "todo está listo",
        "cómo va todo", "diagnóstico del sistema", "está funcionando la visión",
        "está lista la voz", "estado de eco", "todo funciona bien",
        "cómo está la aplicación", "revisa el sistema", "está todo bien",
        "funciona la cámara", "está listo el conteo", "cómo va el asistente",
    
        "¿están cargados los modelos?", "¿cómo va el rendimiento?", "¿el conteo está disponible?", "¿está operativo el asistente?", "¿hay algún problema?",]
    return Sample(_decorate(rng.choice(frames), rng), "system_status")


def gen_weather(rng: random.Random) -> Sample:
    if rng.random() < 0.55:
        city = rng.choice(CITIES)
        frames = [
            "cómo está el clima en {c}", "qué temperatura hace en {c}",
            "va a llover en {c}", "clima en {c}", "cómo está el tiempo en {c}",
            "hace frío en {c}", "hace calor en {c}", "pronóstico en {c}",
            "qué clima hay en {c}", "va a hacer sol en {c}", "temperatura en {c}",
            "cómo está el día en {c}", "llueve en {c}", "qué tanto frío hace en {c}",
            "necesito sombrilla en {c}", "va a llover si salgo en {c}", "qué tan caluroso está en {c}", "temperatura de {c}",
        ]
        text = rng.choice(frames).format(c=city)
        return Sample(_decorate(text, rng), "weather", {"city": city})
    frames = [
        "cómo está el clima", "va a llover", "qué temperatura hace",
        "cómo está el tiempo", "hace frío o calor", "va a hacer sol",
        "pronóstico del clima", "qué clima hay hoy", "temperatura actual",
        "va a llover hoy", "está nublado", "hace mucho calor", "hace mucho frío",
        "necesito saber el clima", "cómo estará el día", "necesito sombrilla",
        "va a llover si salgo", "qué tan caluroso está", "me va a llover",
    ]
    return Sample(_decorate(rng.choice(frames), rng), "weather")


def gen_news(rng: random.Random) -> Sample:
    if rng.random() < 0.5:
        topic = rng.choice(NEWS_TOPICS)
        frames = [
            "dime las noticias de {t}", "noticias de {t}", "qué pasó en {t}",
            "cuéntame las noticias de {t}", "titulares de {t}",
            "qué hay de nuevo en {t}", "últimas noticias de {t}",
            "resumen de noticias de {t}", "qué está pasando en {t}",
            "dame los titulares de {t}", "ponme al día con {t}", "léeme las noticias de {t}",
        ]
        text = rng.choice(frames).format(t=topic)
        return Sample(_decorate(text, rng), "news", {"topic": topic})
    frames = [
        "dime las noticias", "qué pasó hoy", "últimas noticias",
        "cuéntame las noticias", "qué hay de nuevo", "titulares de hoy",
        "qué está pasando", "dame los titulares", "resumen de noticias",
        "qué noticias hay", "lee las noticias", "noticias del día", "ponme al día",
        "léeme los titulares", "resumen de lo que pasó", "qué está pasando en el país",
    ]
    return Sample(_decorate(rng.choice(frames), rng), "news")


def gen_reminder(rng: random.Random) -> Sample:
    minutes = rng.choice([2, 3, 5, 10, 15, 20, 30, 45, 60, 90, 120])
    text = rng.choice(REMINDER_TEXTS)
    kind = rng.choice(["reminder", "reminder", "reminder", "timer", "alarm"])
    frames = [
        "recuérdame {t} en {d}", "avísame en {d} que {t}",
        "pon un recordatorio en {d} para {t}", "recuérdame en {d} {t}",
        "temporizador de {d}", "recuérdame {t} dentro de {d}",
        "avísame en {d} para {t}", "ponme un recordatorio en {d}",
        "recuérdame en {d} que tengo que {t}", "aviso para {t} en {d}",
        "recuérdame {t} en {d} por favor", "en {d} recuérdame {t}",
    ]
    frame = rng.choice(frames)
    if "{t}" not in frame:
        text = rng.choice(REMINDER_TEXTS)
    duration = duration_phrase(minutes, rng)
    slots = {"minutes": minutes, "kind": kind}
    if "{t}" in frame:
        slots["text"] = text
    return Sample(_decorate(frame.format(t=text, d=duration), rng), "reminder", slots)


def gen_reminder_clock(rng: random.Random) -> Sample:
    hour = rng.choice([5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21])
    minute = rng.choice([0, 0, 15, 30, 30, 45])
    clock = clock_words(hour, minute, rng)
    text = rng.choice(REMINDER_TEXTS)
    day = rng.choices(["hoy", "mañana"], weights=[0.6, 0.4])[0]
    frames = [
        "recuérdame a las {c} {t}", "pon una alarma a las {c}",
        "despiértame a las {c}", "avísame {d} a las {c}",
        "recordatorio para las {c}", "alarma a las {c} para {t}",
        "recuérdame {d} a las {c} {t}", "ponme una alarma {d} a las {c}",
        "despiértame {d} a las {c}", "avísame a las {c} que {t}",
        "recuérdame a las {c} que tengo que {t}", "alarma {d} a las {c}",
    ]
    frame = rng.choice(frames)
    if "{t}" not in frame:
        text = rng.choice(REMINDER_TEXTS)
    has_day = "{d}" in frame
    slots = {"hour": hour, "minute": minute, "day_offset": 1 if has_day and day == "mañana" else 0}
    if "{t}" in frame:
        slots["text"] = text
    return Sample(_decorate(frame.format(c=clock, t=text, d=day), rng), "reminder_clock", slots)


def gen_reminder_list(rng: random.Random) -> Sample:
    frames = [
        "qué recordatorios tengo", "mis recordatorios", "qué alarmas tengo",
        "lista de recordatorios", "qué tengo pendiente", "muéstrame los recordatorios",
        "qué alarmas hay", "tengo alarmas", "cuáles son mis recordatorios",
        "dime los recordatorios", "qué temporizadores tengo", "lista de alarmas",
        "qué tengo para hoy", "mi agenda", "qué me falta por hacer",
    
        "¿qué avisos tengo programados?", "qué avisos tengo", "qué tengo programado",]
    return Sample(_decorate(rng.choice(frames), rng), "reminder_list")


def gen_reminder_cancel(rng: random.Random) -> Sample:
    text = rng.choice(REMINDER_TEXTS)
    frames = [
        "cancela la alarma", "borra ese recordatorio", "quita el recordatorio de {t}",
        "elimina la alarma de las {h}", "cancela todos los recordatorios",
        "borra la alarma", "quita eso que me ibas a recordar", "cancela el recordatorio",
        "elimina ese recordatorio", "borra los recordatorios de hoy", "quita la alarma",
        "cancela el recordatorio de {t}", "borra el último recordatorio",
        "quita todos los recordatorios", "cambia el recordatorio de {t} a las {h}",
        "mueve la alarma a las {h}", "reprograma el recordatorio de {t}",
        "ya no me avises de eso", "no me avises más", "quita ese aviso",
        "borra ese aviso", "cancela el aviso",
    ]
    frame = rng.choice(frames)
    text_out = frame.format(
        t=text,
        h=rng.choice(["cinco", "seis", "siete", "ocho", "nueve", "diez", "once"]),
    )
    return Sample(_decorate(text_out, rng), "reminder_cancel")


def gen_torch(rng: random.Random) -> Sample:
    frames = [
        "prende la linterna", "apaga el flash", "alumbra", "enciende la linterna",
        "quita la linterna", "necesito luz", "prende el flash", "apaga la linterna",
        "pon la linterna", "apaga la luz", "enciende el flash", "alumbra el camino",
        "prende la luz", "apaga el flash por favor", "dame luz", "quita el flash",
    ]
    return Sample(_decorate(rng.choice(frames), rng), "torch")


def gen_hands_free(rng: random.Random) -> Sample:
    frames = [
        "activa manos libres", "desactiva manos libres", "modo manos libres",
        "escucha continua", "deja de escuchar", "activa la escucha continua",
        "desactiva la escucha", "manos libres", "escucha sin apretar",
        "modo escucha", "deja el modo manos libres", "pon manos libres",
        "quita manos libres", "activa el modo manos libres",
    
        "quiero hablar sin oprimir el botón", "ya no me escuches", "activa el micrófono permanente", "micrófono abierto", "escucha permanente", "deja de escucharme",]
    return Sample(_decorate(rng.choice(frames), rng), "hands_free")


def gen_inspect(rng: random.Random) -> Sample:
    denom = rng.choice(DENOMINATIONS)
    frames = [
        "qué billete es este", "reconoce este billete", "cuánto vale este billete",
        "mira este billete", "identifica el billete", "este billete cuánto es",
        "qué billete tengo", "de qué es este billete", "este billete es de {d}",
        "es de {d}", "dime qué billete es", "revisa este billete",
        "qué denominación es", "cuánto es este billete", "me dice qué billete es",
    
        "¿qué billete estoy mostrando?", "¿qué billete tengo en la mano?", "mira este papel", "¿de cuánto es?", "dime la denominación",]
    frame = rng.choice(frames)
    text = frame.format(d=denom) if "{d}" in frame else frame
    return Sample(_decorate(text, rng), "inspect_money", {"expected": denom})


def _count_start(rng: random.Random) -> Sample:
    frames = [
        "vamos a contar billetes", "inicia el conteo", "empieza a contar",
        "quiero contar plata", "abre la cámara para contar", "modo conteo",
        "empecemos a contar", "cuenta billetes", "activa el conteo",
        "vamos a contar", "inicia el conteo de billetes", "arranca el conteo",
        "pon el modo contar", "quiero contar mis billetes", "empezar de cero el conteo",
        "reinicia el conteo", "borra el conteo y empieza", "nuevo conteo",
    ]
    return Sample(_decorate(rng.choice(frames), rng), "count_start")


def _count_add(rng: random.Random) -> Sample:
    frames = [
        "agrega este billete", "suma este billete", "cuenta este billete",
        "añade el billete", "toma este billete", "agrega el billete",
        "suma el billete", "cuenta este", "añade este billete",
        "agrega otro billete", "cuenta el billete", "sigue contando",
        "otro billete", "deshaz el último", "quita el último billete",
        "borra el último billete", "deshaz ese billete", "suma otro",
    
        "súmalo al conteo", "cuenta el que está en la mesa", "este billete también va", "agrégalo", "súmalo", "quita el último", "deshaz ese",
        "agrega el billete que te estoy mostrando", "el billete que estoy mostrando", "el que te muestro",]
    return Sample(_decorate(rng.choice(frames), rng), "count_add")


def _count_stop(rng: random.Random) -> Sample:
    frames = [
        "termina el conteo", "cierra el conteo", "para de contar",
        "finaliza el conteo", "ya no cuentes más", "termina de contar",
        "cierra el modo conteo", "ya terminé de contar", "para el conteo",
        "acaba el conteo", "sal del conteo", "hasta aquí el conteo",
        "termina y dime el total", "suficiente, termina el conteo",
    
        "dame el resultado y sal", "ya están todos los billetes", "ya no hay más billetes", "hasta aquí", "suficiente", "no más", "cierra",]
    return Sample(_decorate(rng.choice(frames), rng), "count_stop")


def _count_total(rng: random.Random) -> Sample:
    frames = [
        "cuánto llevo contado", "total del conteo", "cuántos billetes llevo",
        "cuánta plata conté", "dame el total contado", "cuánto hay en el conteo",
        "cuánta plata salió", "total contado", "cuánto llevo en total",
        "cuántos billetes hay", "resumen del conteo", "cómo va el conteo",
        "cuánto es el total", "cuánta plata llevo",
    
        "dime el acumulado", "¿cómo va la suma?", "¿cuánto hay en la cuenta?", "dime lo que llevamos", "subtotal", "total parcial",]
    return Sample(_decorate(rng.choice(frames), rng), "count_total")


def gen_wallet_open(rng: random.Random) -> Sample:
    amount = _amount(rng)
    frames = [
        "abre la billetera con {a}", "empecé el día con {a}", "tengo {a} en el bolsillo",
        "abre caja con {a}", "registra {a} de efectivo", "hoy empecé con {a}",
        "abre la billetera", "tengo {a} en efectivo", "abre la caja",
        "inicia la billetera con {a}", "registra el efectivo inicial",
        "empieza el día con {a}", "cargo {a} en la billetera",
        "pon {a} en la billetera", "abre la billetera con el conteo",
        "usa el total del conteo", "abre la caja con lo contado",
    
        "toma el total del conteo como base", "usa el conteo como base", "base del conteo",]
    frame = rng.choice(frames)
    text = frame.format(a=_amount_text(amount, rng))
    slots = {"cash": amount} if "{a}" in frame else {}
    if "conteo" in frame or "contado" in frame:
        slots = {"from_count": True}
    return Sample(_decorate(text, rng), "wallet_open", slots)


def gen_expense_add(rng: random.Random) -> Sample:
    amount = _amount(rng)
    concept = rng.choice(EXPENSE_CONCEPTS)
    frames = [
        "gasté {a} en {c}", "anota una compra de {a}", "pagué {a} de {c}",
        "compré {c} por {a}", "registra {a} en {c}", "gasté {a}",
        "anota que gasté {a} en {c}", "me gasté {a} en {c}",
        "pagué {a} en {c}", "compré {c} y me costó {a}",
        "registra un gasto de {a} en {c}", "apunta {a} de {c}",
        "gasté {a} en {c} hoy", "anota {a} para {c}",
    ]
    frame = rng.choice(frames)
    slots = {"amount": amount}
    if "{c}" in frame:
        slots["concept"] = concept
    return Sample(
        _decorate(frame.format(a=_amount_text(amount, rng), c=concept), rng),
        "expense_add",
        slots,
    )


def gen_expense_total(rng: random.Random) -> Sample:
    frames = [
        "cuánto he gastado", "total de gastos", "gastos de hoy",
        "cuánto llevo gastado", "suma de compras del día", "cuánto gasté hoy",
        "total gastado", "cuánta plata he gastado", "cuánto se me fue hoy",
        "gastos del día", "cuánto llevo en gastos", "dime el total de gastos",
        "cuánto gasté en total", "suma los gastos de hoy",
    
        "¿cuál es el acumulado de gastos?", "¿cuánta plata se me ha ido?", "total del día",]
    return Sample(_decorate(rng.choice(frames), rng), "expense_total")


def gen_expense_list(rng: random.Random) -> Sample:
    frames = [
        "qué compré hoy", "lista de gastos", "muéstrame las compras de hoy",
        "qué gastos tengo", "dime las compras del día", "lista de compras de hoy",
        "qué anoté hoy", "muéstrame los gastos", "cuáles son los gastos de hoy",
        "detalle de gastos", "qué pagué hoy", "qué gastos anoté",
        "dime en qué gasté", "lista de compras", "mis compras de hoy",
    
        "¿en qué se me fue la plata?", "detalle de lo que compré", "¿qué pagos anoté?",
        "dime en qué he gastado", "en qué he gastado", "en qué se me fue la plata",]
    return Sample(_decorate(rng.choice(frames), rng), "expense_list")


def gen_wallet_summary(rng: random.Random) -> Sample:
    frames = [
        "cuánto me queda", "saldo de la billetera", "cuánta plata tengo",
        "resumen del efectivo", "cuánto dinero me queda hoy", "cómo va la billetera",
        "cuánto me queda de efectivo", "cuánta plata me queda", "saldo del día",
        "cuánto tengo en la billetera", "resumen de la billetera",
        "cuánto hay en la billetera", "cómo está la billetera",
        "cuánto me sobra", "qué saldo tengo", "cuánto efectivo me queda",
    
        "¿cuánto tengo disponible?", "¿me alcanza para el resto del día?", "¿cómo va el saldo?",]
    return Sample(_decorate(rng.choice(frames), rng), "wallet_summary")


def gen_wallet_reset(rng: random.Random) -> Sample:
    frames = [
        "reinicia la billetera", "borra los gastos de hoy", "empieza de cero la billetera",
        "limpia la caja", "resetea el efectivo", "borra todo lo de la billetera",
        "reinicia el día", "borra la billetera de hoy", "vuelve a cero la billetera",
        "limpia los gastos de hoy", "borra las compras de hoy",
        "reinicia la caja", "quita el efectivo de hoy", "borra el saldo de hoy",
    
        "vuelve a empezar la billetera", "vuelve a empezar", "empieza otra vez la billetera",]
    return Sample(_decorate(rng.choice(frames), rng), "wallet_reset")


def gen_math(rng: random.Random) -> Sample:
    op = rng.choices(
        ["add", "sub", "mul", "div"],
        weights=[0.25, 0.2, 0.4, 0.15],
    )[0]
    if op == "mul":
        left = rng.choice(MONEY_AMOUNTS + SMALL_NUMBERS)
        right = rng.choice([2, 3, 4, 5, 6, 7, 8, 9, 10, 12])
    elif op == "div":
        right = rng.choice([2, 3, 4, 5, 10])
        left = right * rng.choice(SMALL_NUMBERS)
    else:
        left = rng.choice(MONEY_AMOUNTS + SMALL_NUMBERS)
        right = rng.choice(MONEY_AMOUNTS + SMALL_NUMBERS)
    a = _amount_text(left, rng)
    b = _amount_text(right, rng)
    symbols = {
        "add": ["más", "sumado a", "y"],
        "sub": ["menos", "restado de"],
        "mul": ["por", "multiplicado por", "veces"],
        "div": ["entre", "dividido entre", "dividido por"],
    }
    op_word = rng.choice(symbols[op])
    frames = [
        "cuánto es {a} {op} {b}", "calcula {a} {op} {b}",
        "dime cuánto es {a} {op} {b}", "haz la cuenta de {a} {op} {b}",
        "suma {a} y {b}", "resta {a} menos {b}",
        "multiplica {a} por {b}", "divide {a} entre {b}",
        "{a} {op} {b}", "resultado de {a} {op} {b}",
        "cuánto da {a} {op} {b}", "quiero saber {a} {op} {b}",
        "¿me ayudas con una cuenta? {a} {op} {b}", "haz la suma de {a} más {b}",
        "¿cuánto da {a} {op} {b}?", "suma {a} con {b}", "sumar {a} con {b}",
    ]
    if op == "add":
        frame = rng.choice([f for f in frames if "suma" in f or "cuánto" in f or "{a} {op}" in f])
    elif op == "sub":
        frame = rng.choice([f for f in frames if "resta" in f or "cuánto" in f or "{a} {op}" in f])
    elif op == "mul":
        frame = rng.choice([f for f in frames if "multiplica" in f or "cuánto" in f or "{a} {op}" in f])
    else:
        frame = rng.choice([f for f in frames if "divide" in f or "cuánto" in f or "{a} {op}" in f])
    return Sample(
        _decorate(frame.format(a=a, b=b, op=op_word), rng),
        "math",
        {"left": left, "right": right, "operator": op},
    )


def gen_percent(rng: random.Random) -> Sample:
    base = _amount(rng)
    rate = rng.choice(PERCENT_RATES)
    a = _amount_text(base, rng)
    r = rng.choice([str(rate), spanish_number(rate)])
    frames = [
        "el {r} por ciento de {a}", "cuánto es el {r} por ciento de {a}",
        "sácame el {r} por ciento de {a}", "calcula el {r}% de {a}",
        "el {r}% de {a}", "porcentaje de {a} al {r} por ciento",
        "cuánto es el {r} por ciento", "calcula el porcentaje de {a}",
        "qué es el {r} por ciento de {a}", "dime el {r} por ciento de {a}",
    
        "sácale el {r} por ciento a {a}", "necesito el {r} por ciento de {a}", "dime el {r} por ciento de {a}",]
    frame = rng.choice(frames)
    return Sample(
        _decorate(frame.format(r=r, a=a), rng),
        "percent",
        {"base": base, "rate": rate},
    )


def gen_change(rng: random.Random) -> Sample:
    paid = _amount(rng)
    price = _amount(rng)
    if paid == price:
        price = max(1000, price - 5000)
    a = _amount_text(paid, rng)
    b = _amount_text(price, rng)
    frames = [
        "cuánto me devuelven", "pagué con {a} y vale {b}", "vueltas de una compra",
        "cuánto es el cambio", "si pago con {a} cuánto me devuelven",
        "me devuelven de {a} si vale {b}", "si le doy {a} por algo de {b} cuánto sobra",
        "cuánto me dan de vueltas", "pagué con {a} y vale {b}", "cuál es el cambio",
        "si pago {a} y vale {b} cuánto me devuelven", "cambio de {a} menos {b}",
        "tengo {a} y vale {b} cuánto me queda", "me sobra algo si pago {a} y vale {b}",
        "cuánto falta si tengo {a} y vale {b}",
    
        "si el producto vale {b} y pago con {a}, ¿cuánto me devuelven?", "necesito las vueltas de {a} menos {b}", "me devuelven algo si pago {a} y vale {b}",
        "¿cuánto queda si entrego {a} y cuesta {b}?", "entrego {a} y cuesta {b}",]
    frame = rng.choice(frames)
    slots = {"paid": paid, "price": price} if "{a}" in frame and "{b}" in frame else {}
    return Sample(_decorate(frame.format(a=a, b=b), rng), "change", slots)


def gen_memory(rng: random.Random) -> Sample:
    fields = {
        "last_user": [
            "qué te pregunté antes", "qué te dije", "cuál fue mi última orden",
            "qué fue lo último que te pedí", "recuérdame lo que te dije",
            "qué te dije hace un momento", "cuál fue mi último mensaje",
        ],
        "last_answer": [
            "qué me dijiste", "cuál fue tu última respuesta", "qué me respondiste",
            "qué dijiste antes", "cuál fue la última respuesta", "repíteme lo que respondiste",
            "qué me contestaste", "dime tu última respuesta",
        ],
        "last_expense": [
            "cuál fue mi último gasto", "qué compré al final", "cuánto fue el último gasto",
            "qué fue lo último que gasté", "cuál fue la última compra",
        ],
        "summary": [
            "qué estábamos hablando", "resumen de la conversación", "de qué hablamos",
            "qué hemos hablado", "dime de qué trataba", "en qué quedamos",
            "qué llevamos hablando", "hazme un resumen de lo anterior",
            "resume lo que hemos hablado",
        ],
    }
    fields["last_user"] += ["¿qué te acabo de preguntar?", "qué te acabo de decir"]
    fields["last_answer"] += [
        "¿me recuerdas la respuesta anterior?", "me recuerdas la respuesta",
        "recuérdame la respuesta anterior", "memoria de la última respuesta",
    ]
    field = rng.choice(list(fields))
    return Sample(_decorate(rng.choice(fields[field]), rng), "memory", {"field": field})


def gen_chat(rng: random.Random) -> Sample:
    extra = [
        "¿cómo te va hoy?", "¿qué opinas del día de hoy?", "dime algo para animarme",
        "quiero charlar un rato", "necesito compañía", "conversemos",
    ]
    text = rng.choice(CHAT_TEXTS + extra)
    if rng.random() < 0.5:
        text = rng.choice(["oye, ", "hola, ", "buenas, ", "disculpa, ", "vecino, "]) + text
    if rng.random() < 0.25:
        text = text + rng.choice([" ¿sabes?", " ¿no?", " amigo", " por favor", " pues"])
    return Sample(text, "chat")


def gen_unknown(rng: random.Random) -> Sample:
    extra = ["abre la app del banco", "entra a la aplicación del banco"]
    text = rng.choice(UNKNOWN_TEXTS + extra)
    if rng.random() < 0.5:
        text = rng.choice([
            "por favor, ", "oye, ", "disculpe, ", "vea, ", "mire, ",
        ]) + text
    if rng.random() < 0.2:
        text = text + rng.choice([" por favor", " ahora", " rápido", " ¿sí?"])
    return Sample(text, "unknown")


GENERATORS = {
    "time_now": gen_time,
    "help": gen_help,
    "open": gen_open,
    "repeat_last": gen_repeat,
    "volume_control": gen_volume,
    "battery_status": gen_battery,
    "system_status": gen_system,
    "weather": gen_weather,
    "news": gen_news,
    "reminder": gen_reminder,
    "reminder_clock": gen_reminder_clock,
    "reminder_list": gen_reminder_list,
    "reminder_cancel": gen_reminder_cancel,
    "torch": gen_torch,
    "hands_free": gen_hands_free,
    "inspect_money": gen_inspect,
    "count_start": _count_start,
    "count_add": _count_add,
    "count_stop": _count_stop,
    "count_total": _count_total,
    "wallet_open": gen_wallet_open,
    "expense_add": gen_expense_add,
    "expense_total": gen_expense_total,
    "expense_list": gen_expense_list,
    "wallet_summary": gen_wallet_summary,
    "wallet_reset": gen_wallet_reset,
    "math": gen_math,
    "percent": gen_percent,
    "change": gen_change,
    "memory": gen_memory,
    "chat": gen_chat,
    "unknown": gen_unknown,
}

TOOL_TARGETS = {
    "math": 900,
    "percent": 600,
    "change": 700,
    "reminder": 900,
    "reminder_clock": 800,
    "expense_add": 700,
    "wallet_open": 500,
    "open": 600,
    "weather": 500,
    "news": 500,
    "memory": 500,
    "chat": 180,
    "unknown": 260,
    "inspect_money": 400,
    "help": 150,
    "repeat_last": 150,
    "battery_status": 150,
    "system_status": 150,
    "reminder_list": 150,
    "torch": 200,
    "hands_free": 160,
    "count_start": 200,
    "count_add": 200,
    "count_stop": 180,
    "count_total": 200,
    "wallet_reset": 200,
    "expense_total": 250,
    "expense_list": 250,
    "wallet_summary": 300,
}
DEFAULT_TARGET = 220
