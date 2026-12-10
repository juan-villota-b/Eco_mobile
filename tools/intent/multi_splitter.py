"""Heuristic Spanish splitter for concatenated Eco commands.

The app will use the same rules in Kotlin. It avoids splitting number phrases
such as "treinta y uno" and only splits " y " when both sides look like commands.
"""
from __future__ import annotations

import re

_STRONG_PATTERN = re.compile(
    r"\s+(?:y\s+)?(?:luego|después\s+de\s+eso|despues\s+de\s+eso|"
    r"después|despues|también|tambien)\s+",
    re.IGNORECASE,
)

_CUES = [
    "qué", "que", "cuánto", "cuanto", "cuánta", "cuanta", "cómo", "como",
    "dónde", "donde", "dime", "diga", "pon", "ponme", "abre", "abrir",
    "cierra", "cerrar", "gasté", "gaste", "pagué", "pague", "compré", "compre",
    "recuérdame", "recuerdame", "avísame", "avisame", "prende", "apaga",
    "activa", "desactiva", "sube", "baja", "silencia", "anota", "registra",
    "suma", "resta", "multiplica", "divide", "vamos", "inicia", "termina",
    "agrega", "cuenta", "borra", "cancela", "muestra", "muéstrame", "muestrame",
    "llévame", "llevame", "ve a", "repite", "repítelo", "repitelo", "lista",
    "saldo", "total", "clima", "noticias", "batería", "bateria", "sistema",
    "linterna", "manos libres", "alarma", "recordatorio", "temporizador",
    "cambia", "mueve", "reprograma", "despiértame", "despiertame", "ayuda",
    "estado", "volumen", "silencio", "flash", "billete", "conteo", "billetera",
    "gasto", "gastos", "compra", "compras", "hora", "fecha", "día", "dia",
    "súbele", "subele", "bájale", "bajale", "repíteme", "repiteme", "apunta",
    "quita", "necesito", "listo", "lista", "disponible", "conectado", "cargando",
    "cargador", "resetea", "reinicia", "ya no", "sombrilla", "dame", "resultado",
    "sal", "oye", "vea", "mire", "disculpe",
]

_NUMBER_LEFT = (
    "treinta|cuarenta|cincuenta|sesenta|setenta|ochenta|noventa|veinte|veintiuno|"
    "ciento|doscientos|trescientos|cuatrocientos|quinientos|seiscientos|"
    "setecientos|ochocientos|novecientos"
)
_NUMBER_RIGHT = "uno|un|dos|tres|cuatro|cinco|seis|siete|ocho|nueve"


def _has_cue(text: str) -> bool:
    lowered = text.lower()
    return any(
        re.search(rf"\b{re.escape(cue)}\b", lowered)
        for cue in _CUES
    )


def _protect_numbers(text: str) -> str:
    pattern = re.compile(
        rf"\b({_NUMBER_LEFT})\s+y\s+({_NUMBER_RIGHT})\b",
        re.IGNORECASE,
    )
    return pattern.sub(r"\1 § \2", text)


def split_multi(text: str) -> list[str]:
    text = text.strip()
    if not text:
        return []
    protected = _protect_numbers(text)
    # Explicit connectors always split: "luego", "después", "también", "y luego".
    strong_parts = _STRONG_PATTERN.split(protected)
    clauses: list[str] = []
    for part in strong_parts:
        part = part.strip(" ,.;")
        if not part:
            continue
        # Within each strong part, split " y " only if both sides look like commands.
        y_parts = re.split(r"\s+y\s+", part, flags=re.IGNORECASE)
        current = y_parts[0]
        for candidate_part in y_parts[1:]:
            candidate = (current + " y " + candidate_part).strip()
            if _has_cue(current) and _has_cue(candidate_part):
                clauses.append(current.strip(" ,.;"))
                current = candidate_part
            else:
                current = candidate
        clauses.append(current.strip(" ,.;"))
    return [clause.replace(" § ", " y ") for clause in clauses if clause]
