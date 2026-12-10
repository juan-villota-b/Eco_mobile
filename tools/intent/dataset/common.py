"""Shared labels, Spanish lexicons and number-to-words for the Eco dataset."""
from __future__ import annotations

from dataclasses import dataclass, field
from typing import Any

LABELS = [
    "time_now",
    "help",
    "open",
    "repeat_last",
    "volume_control",
    "battery_status",
    "system_status",
    "weather",
    "news",
    "reminder",
    "reminder_clock",
    "reminder_list",
    "reminder_cancel",
    "torch",
    "hands_free",
    "inspect_money",
    "count_start",
    "count_add",
    "count_stop",
    "count_total",
    "wallet_open",
    "expense_add",
    "expense_total",
    "expense_list",
    "wallet_summary",
    "wallet_reset",
    "math",
    "percent",
    "change",
    "memory",
    "chat",
    "unknown",
]

CRITICAL = {
    "reminder",
    "reminder_clock",
    "reminder_list",
    "reminder_cancel",
    "inspect_money",
    "count_start",
    "count_add",
    "count_stop",
    "count_total",
    "wallet_open",
    "expense_add",
    "expense_total",
    "expense_list",
    "wallet_summary",
    "wallet_reset",
    "math",
    "percent",
    "change",
}

TOOL_DESCRIPTIONS = {
    "time_now": "Hora, fecha o cuánto falta para una hora.",
    "help": "Explica qué puede hacer Eco.",
    "open": "Abre una pantalla de Eco.",
    "repeat_last": "Repite la última respuesta.",
    "volume_control": "Sube, baja, silencia o quita el silencio.",
    "battery_status": "Nivel de batería y carga.",
    "system_status": "Estado de visión, voz, conteo y router.",
    "weather": "Clima actual y pronóstico.",
    "news": "Titulares de noticias.",
    "reminder": "Recordatorio dentro de N minutos.",
    "reminder_clock": "Recordatorio a una hora del día.",
    "reminder_list": "Lista recordatorios pendientes.",
    "reminder_cancel": "Cancela, borra o cambia un recordatorio.",
    "torch": "Enciende o apaga la linterna.",
    "hands_free": "Activa o desactiva la escucha continua.",
    "inspect_money": "Identifica el billete visible.",
    "count_start": "Inicia o reinicia el conteo.",
    "count_add": "Agrega, sigue o deshace un billete.",
    "count_stop": "Termina el conteo.",
    "count_total": "Total parcial del conteo.",
    "wallet_open": "Registra el efectivo inicial.",
    "expense_add": "Anota una compra.",
    "expense_total": "Total de gastos de hoy.",
    "expense_list": "Lista las compras de hoy.",
    "wallet_summary": "Cuánto queda en la billetera.",
    "wallet_reset": "Borra la billetera de hoy.",
    "math": "Suma, resta, multiplica o divide.",
    "percent": "Porcentaje de un monto.",
    "change": "Vueltas entre lo pagado y el precio.",
    "memory": "Recuerda la conversación o la última respuesta.",
    "chat": "Charla general.",
    "unknown": "Fuera de las tools de Eco.",
}

# ---------------------------------------------------------------------------
# Lexicon
# ---------------------------------------------------------------------------

FILLERS = ["eh", "bueno", "o sea", "pues", "vea", "mire", "digamos", "este"]
POLITE_PREFIX = ["", "por favor, ", "oye, ", "vea, ", "mire, ", "hágame el favor, ", "disculpe, "]
POLITE_SUFFIX = ["", " por favor", " gracias", " ¿me entiende?", " ¿sí?", " pues"]
TODAY_WORDS = ["hoy", "en este momento", "ahora", "en este día"]
DAY_WORDS = ["mañana", "pasado mañana", "hoy"]
PERIOD_WORDS = ["de la mañana", "de la tarde", "de la noche", "del mediodía", "de la madrugada"]

CITIES = ["Bogotá", "Medellín", "Cali", "Barranquilla", "Cartagena", "Bucaramanga", "Pereira", "Manizales", "Santa Marta", "Cúcuta"]
SCREENS = {
    "ajustes": "settings",
    "configuración": "settings",
    "opciones": "settings",
    "avanzado": "advanced",
    "avanzada": "advanced",
    "pantalla avanzada": "advanced",
    "chats": "chats",
    "historial": "chats",
    "conversaciones": "chats",
    "métricas": "metrics",
    "estadísticas": "metrics",
    "rendimiento": "metrics",
    "ayuda": "help",
    "instrucciones": "help",
    "inicio": "now",
    "principal": "now",
    "ahora": "now",
}
EXPENSE_CONCEPTS = [
    "el bus", "el taxi", "el almuerzo", "la comida", "el mercado", "las papas",
    "la leche", "el arriendo", "la luz", "el agua", "el internet", "la farmacia",
    "los pañales", "el transporte", "una gaseosa", "un café", "el pan", "la carne",
    "el recibo", "la recarga", "el cine", "una empanada", "el domicilio",
]
REMINDER_TEXTS = [
    "tomar agua", "tomar la pastilla", "comprar pan", "llamar a mamá",
    "llamar al banco", "sacar la basura", "ir al mercado", "pagar el recibo",
    "regar las plantas", "caminar", "descansar", "comer", "dormir",
    "recoger a los niños", "hacer la comida", "lavar la ropa",
]
NEWS_TOPICS = ["general", "Colombia", "deportes", "tecnología", "economía", "salud", "mundo"]
MONEY_AMOUNTS = [
    1_000, 2_000, 3_000, 5_000, 8_000, 10_000, 12_000, 15_000, 20_000, 25_000,
    30_000, 35_000, 40_000, 50_000, 60_000, 80_000, 100_000, 150_000, 200_000,
    300_000, 500_000,
]
SMALL_NUMBERS = list(range(1, 101))
PERCENT_RATES = [5, 10, 15, 20, 25, 30, 40, 50, 75]
DENOMINATIONS = ["mil", "dos mil", "cinco mil", "diez mil", "veinte mil", "cincuenta mil", "cien mil"]
CHAT_TEXTS = [
    "hola", "buenos días", "buenas tardes", "buenas noches", "cómo estás",
    "qué tal", "gracias", "muchas gracias", "eres un buen asistente", "qué haces",
    "cómo te llamas", "cuéntame un chiste", "dime algo bonito", "qué opinas de la vida",
    "estoy cansado", "me siento solo", "tengo miedo", "estoy feliz", "qué día tan bonito",
    "me puedes acompañar", "háblame", "conversemos", "qué tal tu día", "cómo amaneciste",
]
UNKNOWN_TEXTS = [
    "abre whatsapp", "pon música", "llama a mi mamá", "envía un mensaje",
    "cuál es la capital de francia", "cuánto cuesta un carro", "dónde está la farmacia",
    "traduce esto al inglés", "busca en internet", "cuéntame la historia de colombia",
    "pon una película", "sube una foto", "cómo se hace una arepa", "dónde queda el baño",
    "prende la cámara", "apaga la cámara", "abre la cámara", "pon el aire acondicionado",
    "sube una historia a instagram", "manda un correo", "agenda una cita en el médico",
    "pide un taxi", "compra un tiquete", "cuánto está el dólar", "qué hora es en tokio",
    "dime el clima de marte", "cuántos habitantes hay en china", "quién ganó el partido",
    "pon la radio", "pausa la música", "siguiente canción", "sube el brillo de la pantalla",
    "conecta el bluetooth", "activa el wifi", "desactiva los datos", "modo avión",
    "haz una llamada", "manda un whatsapp", "lee mis mensajes", "lee mis notificaciones",
]

# ---------------------------------------------------------------------------
# Spanish numbers
# ---------------------------------------------------------------------------

_UNITS = [
    "cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho",
    "nueve", "diez", "once", "doce", "trece", "catorce", "quince",
]
_TEENS = {
    16: "dieciséis", 17: "diecisiete", 18: "dieciocho", 19: "diecinueve",
}
_TWENTIES = {
    20: "veinte", 21: "veintiuno", 22: "veintidós", 23: "veintitrés",
    24: "veinticuatro", 25: "veinticinco", 26: "veintiséis", 27: "veintisiete",
    28: "veintiocho", 29: "veintinueve",
}
_TENS = {
    30: "treinta", 40: "cuarenta", 50: "cincuenta", 60: "sesenta",
    70: "setenta", 80: "ochenta", 90: "noventa",
}
_HUNDREDS = {
    100: "cien", 200: "doscientos", 300: "trescientos", 400: "cuatrocientos",
    500: "quinientos", 600: "seiscientos", 700: "setecientos",
    800: "ochocientos", 900: "novecientos",
}


def _below_100(n: int) -> str:
    if n < 16:
        return _UNITS[n]
    if n < 20:
        return _TEENS[n]
    if n < 30:
        return _TWENTIES[n]
    tens = (n // 10) * 10
    unit = n % 10
    return _TENS[tens] if unit == 0 else f"{_TENS[tens]} y {_UNITS[unit]}"


def _below_1000(n: int) -> str:
    if n < 100:
        return _below_100(n)
    hundreds = (n // 100) * 100
    rest = n % 100
    if hundreds == 100 and rest == 0:
        return "cien"
    prefix = "ciento" if hundreds == 100 else _HUNDREDS[hundreds]
    return prefix if rest == 0 else f"{prefix} {_below_100(rest)}"


def _apocopate(words: str) -> str:
    if words.endswith("veintiuno"):
        return words[:-9] + "veintiún"
    if words.endswith(" uno"):
        return words[:-4] + " un"
    if words == "uno":
        return "un"
    return words


def spanish_number(n: int) -> str:
    if n < 0:
        return "menos " + spanish_number(-n)
    if n < 1000:
        return _below_1000(n)
    if n < 1_000_000:
        thousands = n // 1000
        rest = n % 1000
        prefix = "mil" if thousands == 1 else _apocopate(_below_1000(thousands)) + " mil"
        return prefix if rest == 0 else f"{prefix} {_below_1000(rest)}"
    millions = n // 1_000_000
    rest = n % 1_000_000
    prefix = "un millón" if millions == 1 else f"{_apocopate(_below_1000(millions))} millones"
    return prefix if rest == 0 else f"{prefix} {spanish_number(rest)}"


def amount_words(n: int) -> str:
    return spanish_number(n)


def amount_variants(n: int) -> list[str]:
    variants = [str(n), f"{n:,}".replace(",", "."), spanish_number(n)]
    if n >= 1000 and n % 1000 == 0:
        variants.append(f"{n // 1000} mil")
        variants.append(f"{n // 1000}k")
    return list(dict.fromkeys(variants))


def duration_phrase(minutes: int, rng) -> str:
    if minutes == 30:
        return rng.choice(["media hora", "treinta minutos", "30 minutos"])
    if minutes == 60:
        return rng.choice(["una hora", "sesenta minutos", "1 hora"])
    if minutes == 90:
        return rng.choice(["una hora y media", "noventa minutos"])
    if minutes == 120:
        return rng.choice(["dos horas", "120 minutos"])
    if minutes % 60 == 0:
        return f"{spanish_number(minutes // 60)} horas"
    return f"{spanish_number(minutes)} minutos"


def clock_words(hour: int, minute: int, rng) -> str:
    """Return a Colombian clock phrase such as 'seis y media de la tarde'."""
    period = (
        "de la mañana" if 0 <= hour < 12
        else "del mediodía" if hour == 12
        else "de la tarde" if hour < 19
        else "de la noche"
    )
    display = hour if 1 <= hour <= 12 else (hour - 12 if hour > 12 else 12)
    base = spanish_number(display)
    if minute == 0:
        clock = f"{base} en punto"
    elif minute == 15:
        clock = f"{base} y cuarto"
    elif minute == 30:
        clock = f"{base} y media"
    elif minute == 45:
        nxt = display + 1 if display < 12 else 1
        clock = f"{spanish_number(nxt)} menos cuarto"
    elif minute < 30:
        clock = f"{base} y {spanish_number(minute)}"
    else:
        nxt = display + 1 if display < 12 else 1
        clock = f"{spanish_number(nxt)} menos {spanish_number(60 - minute)}"
    return f"{clock} {period}"


@dataclass
class Sample:
    text: str
    label: str
    slots: dict[str, Any] = field(default_factory=dict)
