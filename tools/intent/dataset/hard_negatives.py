"""Minimal-pair hard negatives for the confusable Eco tools."""
from __future__ import annotations

import random

from .common import (
    EXPENSE_CONCEPTS,
    MONEY_AMOUNTS,
    PERCENT_RATES,
    REMINDER_TEXTS,
    SCREENS,
    Sample,
    amount_variants,
    clock_words,
    duration_phrase,
)

PAIRS = [
    ("expense_add", "expense_total", [
        "gasté {a} en {c}", "pagué {a} de {c}", "compré {c} por {a}", "anota {a} en {c}",
    ], [
        "cuánto he gastado", "total de gastos", "cuánto llevo gastado", "cuánto gasté hoy",
    ]),
    ("expense_total", "wallet_summary", [
        "cuánto he gastado", "total de gastos", "cuánto llevo gastado",
    ], [
        "cuánto me queda", "saldo de la billetera", "cuánto me queda de efectivo",
    ]),
    ("expense_list", "expense_total", [
        "qué compré hoy", "lista de gastos", "muéstrame las compras",
    ], [
        "cuánto he gastado", "total de gastos", "cuánto gasté hoy",
    ]),
    ("wallet_open", "wallet_summary", [
        "abre la billetera con {a}", "empecé el día con {a}", "tengo {a} en el bolsillo",
    ], [
        "cuánto me queda", "saldo de la billetera", "cuánta plata tengo",
    ]),
    ("count_total", "wallet_summary", [
        "cuánta plata salió", "cuánto llevo contado", "total del conteo",
    ], [
        "cuánta plata me queda", "cuánto me queda de efectivo", "saldo de la billetera",
    ]),
    ("reminder", "reminder_clock", [
        "recuérdame {t} en {d}", "avísame en {d} que {t}", "temporizador de {d}",
    ], [
        "recuérdame a las {clock} {t}", "pon una alarma a las {clock}", "despiértame a las {clock}",
    ]),
    ("reminder_list", "reminder_cancel", [
        "qué recordatorios tengo", "lista de alarmas", "qué tengo pendiente",
    ], [
        "cancela el recordatorio de {t}", "borra la alarma", "quita todos los recordatorios",
    ]),
    ("math", "percent", [
        "cuánto es {a} por {b}", "suma {a} y {b}", "divide {a} entre {b}", "resta {a} menos {b}",
    ], [
        "el {rate} por ciento de {base}", "sácame el {rate}% de {base}",
        "calcula el {rate} por ciento de {base}",
    ]),
    ("math", "change", [
        "cuánto es {a} menos {b}", "resta {a} menos {b}", "suma {a} y {b}",
    ], [
        "pagué con {a} y vale {b}", "me devuelven de {a} si vale {b}",
        "si le doy {a} por algo de {b} cuánto sobra",
    ]),
    ("percent", "change", [
        "el {rate} por ciento de {base}", "sácame el {rate}% de {base}",
    ], [
        "pagué con {a} y vale {b}", "me devuelven de {a} si vale {b}",
    ]),
    ("open", "repeat_last", [
        "abre {screen}", "ve a {screen}", "llévame a {screen}",
    ], [
        "repite", "otra vez", "qué dijiste", "repítelo",
    ]),
    ("help", "chat", [
        "qué puedes hacer", "ayuda", "para qué sirves",
    ], [
        "hola, cómo estás", "cuéntame un chiste", "buenos días",
    ]),
    ("memory", "repeat_last", [
        "qué me dijiste", "cuál fue tu última respuesta", "qué te pregunté antes",
    ], [
        "repite", "otra vez", "repítelo",
    ]),
    ("weather", "news", [
        "cómo está el clima", "va a llover", "qué temperatura hace",
    ], [
        "dime las noticias", "noticias de Colombia", "qué pasó hoy",
    ]),
    ("torch", "unknown", [
        "prende la linterna", "apaga el flash", "necesito luz",
    ], [
        "prende la cámara", "abre whatsapp", "pon música",
    ]),
    ("count_start", "count_add", [
        "vamos a contar billetes", "inicia el conteo", "empieza a contar",
    ], [
        "agrega este billete", "sigue contando", "deshaz el último",
    ]),
    ("count_stop", "count_total", [
        "termina el conteo", "para de contar", "ya terminé",
    ], [
        "cuánto llevo contado", "cuánta plata salió", "total del conteo",
    ]),
    ("time_now", "reminder_clock", [
        "qué hora es", "dime la hora", "qué día es hoy",
    ], [
        "recuérdame a las {clock}", "pon una alarma a las {clock}", "despiértame a las {clock}",
    ]),
    ("battery_status", "system_status", [
        "cuánta batería tengo", "está cargando", "nivel de batería",
    ], [
        "cómo está el sistema", "todo funciona", "estado del sistema",
    ]),
    ("volume_control", "hands_free", [
        "sube el volumen", "baja el volumen", "silencia",
    ], [
        "activa manos libres", "deja de escuchar", "escucha continua",
    ]),
]


def _fill(template: str, rng: random.Random) -> str:
    amount = rng.choice(MONEY_AMOUNTS)
    base = rng.choice(MONEY_AMOUNTS)
    second = rng.choice(MONEY_AMOUNTS)
    hour = rng.choice([5, 6, 7, 8, 9, 10, 16, 17, 18, 19, 20])
    minute = rng.choice([0, 15, 30, 45])
    values = {
        "a": rng.choice(amount_variants(amount)),
        "b": rng.choice(amount_variants(second)),
        "base": rng.choice(amount_variants(base)),
        "c": rng.choice(EXPENSE_CONCEPTS),
        "d": duration_phrase(rng.choice([5, 10, 15, 30, 60]), rng),
        "t": rng.choice(REMINDER_TEXTS),
        "clock": clock_words(hour, minute, rng),
        "rate": rng.choice([str(x) for x in PERCENT_RATES]),
        "screen": rng.choice(list(SCREENS)),
    }
    return template.format(**values)


def make_hard(rng: random.Random, per_template: int = 8) -> list[Sample]:
    out: list[Sample] = []
    for label_a, label_b, templates_a, templates_b in PAIRS:
        for label, templates in ((label_a, templates_a), (label_b, templates_b)):
            for _ in range(per_template):
                template = rng.choice(templates)
                out.append(Sample(_fill(template, rng), label))
    return out
