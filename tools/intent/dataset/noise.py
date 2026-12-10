"""ASR-style noise for Eco's Spanish intent dataset.

The phone runs Vosk small Spanish, which returns lowercase, unaccented text
without punctuation and usually writes numbers as words. These functions
approximate that distribution and add controlled word/character noise.
"""
from __future__ import annotations

import random
import re
import unicodedata

from .common import FILLERS, Sample, clock_words, spanish_number

_PHONETIC_WORDS = {
    "seis": ["seis", "seiz", "seis"],
    "siete": ["siete", "siete", "siete"],
    "mil": ["mil", "miel", "mil"],
    "cien": ["cien", "sien", "cien"],
    "veinte": ["veinte", "viente", "veinte"],
    "cincuenta": ["cincuenta", "sincuenta", "cincuenta"],
    "pesos": ["pesos", "peces", "pesos"],
    "billete": ["billete", "bilete", "billete"],
    "billetera": ["billetera", "billetera", "billetera"],
    "recordar": ["recordar", "recodar", "recordar"],
    "recordatorio": ["recordatorio", "recodatorio", "recordatorio"],
    "gasté": ["gaste", "gaste", "gaste"],
    "pagué": ["pague", "pague", "pague"],
    "compré": ["compre", "compre", "compre"],
    "dónde": ["donde", "donde", "donde"],
    "qué": ["que", "que", "que"],
}


def strip_accents(text: str) -> str:
    text = unicodedata.normalize("NFD", text)
    return "".join(ch for ch in text if not unicodedata.combining(ch))


def normalize_asr(text: str) -> str:
    text = strip_accents(text).lower()
    text = text.replace("%", " por ciento ")
    text = re.sub(r"[^a-z0-9ñ ]+", " ", text)
    text = re.sub(r"\s+", " ", text).strip()
    return text


def _safe_int(value: str) -> int | None:
    digits = re.sub(r"[^0-9]", "", value)
    if not digits:
        return None
    try:
        return int(digits)
    except ValueError:
        return None


def numbers_to_words(text: str) -> str:
    # 6:30 -> seis y media de la ...
    def time_repl(match: re.Match) -> str:
        hour = int(match.group(1))
        minute = int(match.group(2))
        if hour > 23 or minute > 59:
            return match.group(0)
        return clock_words(hour, minute, random)

    text = re.sub(r"\b(\d{1,2}):(\d{2})\b", time_repl, text)

    # 20% -> veinte por ciento
    def percent_repl(match: re.Match) -> str:
        value = _safe_int(match.group(1))
        return f"{spanish_number(value)} por ciento" if value is not None else match.group(0)

    text = re.sub(r"\b(\d{1,3})\s*%", percent_repl, text)

    # 20k -> veinte mil
    def k_repl(match: re.Match) -> str:
        value = _safe_int(match.group(1))
        return f"{spanish_number(value * 1000)}" if value is not None else match.group(0)

    text = re.sub(r"\b(\d{1,3})\s*k\b", k_repl, text, flags=re.IGNORECASE)

    # 20 mil, 20.000 -> veinte mil / veinte mil
    def amount_repl(match: re.Match) -> str:
        value = _safe_int(match.group(1))
        if value is None:
            return match.group(0)
        scale = match.group(2).lower()
        if scale.startswith("millon"):
            value *= 1_000_000
        elif scale in ("mil",):
            value *= 1000
        return spanish_number(value)

    text = re.sub(
        r"\b(\d{1,3}(?:[.,]\d{3})+|\d+)\s*(mil|millones?)\b",
        amount_repl,
        text,
        flags=re.IGNORECASE,
    )

    # 20.000 / 20,000 without the word "mil"
    def dotted_repl(match: re.Match) -> str:
        value = _safe_int(match.group(0))
        return spanish_number(value) if value is not None and value < 1_000_000 else match.group(0)

    text = re.sub(r"\b\d{1,3}(?:[.,]\d{3})+\b", dotted_repl, text)

    # plain integer (small or amount)
    def int_repl(match: re.Match) -> str:
        value = _safe_int(match.group(0))
        if value is None:
            return match.group(0)
        return spanish_number(value) if value < 1_000_000 else match.group(0)

    text = re.sub(r"\b\d+\b", int_repl, text)
    return text


def phonetic(text: str) -> str:
    words = normalize_asr(text).split()
    out = []
    for word in words:
        if word in _PHONETIC_WORDS:
            word = random.choice(_PHONETIC_WORDS[word])
        if "qu" in word:
            word = word.replace("qu", "k")
        if "ll" in word:
            word = word.replace("ll", "y")
        if word.startswith("h"):
            word = word[1:]
        if "z" in word:
            word = word.replace("z", "s")
        if "ce" in word or "ci" in word:
            word = word.replace("ce", "se").replace("ci", "si")
        if "j" in word:
            word = word.replace("j", "g")
        if word.endswith("s") and len(word) > 3 and random.random() < 0.45:
            word = word[:-1]
        out.append(word)
    return " ".join(out)


def drop_word(text: str) -> str:
    words = text.split()
    candidates = [i for i, w in enumerate(words) if not any(c.isdigit() for c in w)]
    if len(words) <= 2 or not candidates:
        return text
    index = random.choice(candidates)
    return " ".join(words[:index] + words[index + 1:])


def swap_words(text: str) -> str:
    words = text.split()
    if len(words) < 2:
        return text
    index = random.randrange(len(words) - 1)
    words[index], words[index + 1] = words[index + 1], words[index]
    return " ".join(words)


def insert_filler(text: str) -> str:
    words = text.split()
    index = random.randrange(len(words) + 1)
    return " ".join(words[:index] + [random.choice(FILLERS)] + words[index:])


def typo(text: str) -> str:
    if len(text) < 4:
        return text
    candidates = [i for i in range(1, len(text) - 1) if text[i].isalpha()]
    if not candidates:
        return text
    index = random.choice(candidates)
    kind = random.choice(["drop", "dup", "sub"])
    if kind == "drop":
        return text[:index] + text[index + 1:]
    if kind == "dup":
        return text[:index] + text[index] + text[index:]
    replacement = random.choice("abcdefghijklmnopqrstuvwxyz")
    return text[:index] + replacement + text[index + 1:]


def light_asr(text: str) -> str:
    return normalize_asr(text)


def number_asr(text: str) -> str:
    return normalize_asr(numbers_to_words(text))


def phonetic_asr(text: str) -> str:
    return phonetic(numbers_to_words(text))


_LONG_PREFIX = [
    "hágame el favor, ", "disculpe, necesito que ", "vea, una cosa, ",
    "oiga, ", "mire, le cuento que ", "perdone, ",
]
_LONG_SUFFIX = [
    " si puede, por favor", " cuando pueda", " muchas gracias",
    " ¿me colabora?", " ¿sí?", " por favor",
]


def long_natural(text: str) -> str:
    text = normalize_asr(text)
    if random.random() < 0.8:
        text = random.choice(_LONG_PREFIX) + text
    if random.random() < 0.7:
        text = text + random.choice(_LONG_SUFFIX)
    if random.random() < 0.35:
        text = insert_filler(text)
    if random.random() < 0.2:
        text = insert_filler(text)
    return text


def heavy_asr(text: str) -> str:
    text = phonetic(numbers_to_words(text))
    text = drop_word(text) if random.random() < 0.6 else text
    text = insert_filler(text) if random.random() < 0.5 else text
    return typo(text) if random.random() < 0.3 else text


_SYNONYMS = [
    ("dime", "indícame"), ("dime", "me dices"), ("abre", "abrir"),
    ("abre", "muéstrame"), ("prende", "enciende"), ("apaga", "desactiva"),
    ("plata", "dinero"), ("linterna", "flash"), ("billetera", "cartera"),
    ("recordatorio", "aviso"), ("clima", "tiempo"), ("noticias", "información"),
    ("gasté", "me gasté"), ("compré", "adquirí"), ("pagué", "aboné"),
    ("cuánto", "qué cantidad"), ("por favor", "si eres tan amable"),
    ("gracias", "mil gracias"), ("hola", "buenas"),
]


def clean_synonym(text: str) -> str:
    pairs = list(_SYNONYMS)
    random.shuffle(pairs)
    for source, replacement in pairs:
        pattern = re.compile(rf"\b{re.escape(source)}\b", re.IGNORECASE)
        if pattern.search(text):
            return pattern.sub(replacement, text, count=1)
    return text


def clean_polite(text: str) -> str:
    if random.random() < 0.6:
        text = random.choice([
            "por favor, ", "disculpe, ", "oye, ", "vea, ", "mire, ",
            "si eres tan amable, ", "me colaboras con ",
        ]) + text
    if random.random() < 0.5:
        base = text.rstrip("?¡!.")
        punct = "?" if text.endswith("?") else ""
        text = base + random.choice([" por favor", " gracias", " si puede", " ¿me colaboras?"]) + punct
    return text


def clean_reorder(text: str) -> str:
    for prefix in ("por favor, ", "disculpe, ", "oye, ", "vea, ", "mire, "):
        if text.lower().startswith(prefix):
            rest = text[len(prefix):].rstrip("?¡!.")
            punct = "?" if text.endswith("?") else ""
            return rest + ", " + prefix.rstrip(", ") + punct
    return text


def clean_numbers(text: str) -> str:
    return normalize_asr(numbers_to_words(text))


def augment(sample: Sample, n: int = 8) -> list[tuple[str, str]]:
    """Return (text, source) variants; labels/slots stay from the base sample."""
    base = sample.text
    variants: list[tuple[str, str]] = [
        (base, "clean"),
        (clean_polite(base), "paraphrase_polite"),
        (clean_polite(base), "paraphrase_polite_2"),
        (clean_synonym(base), "paraphrase_synonym"),
        (clean_synonym(base), "paraphrase_synonym_2"),
        (clean_numbers(base), "paraphrase_numbers"),
        (clean_reorder(base), "paraphrase_reorder"),
        (long_natural(base), "long_natural"),
        (light_asr(base), "asr_light"),
        (number_asr(base), "asr_numbers"),
        (phonetic_asr(base), "asr_phonetic"),
        (drop_word(light_asr(base)), "asr_drop"),
        (typo(light_asr(base)), "typo"),
        (heavy_asr(base), "asr_heavy"),
    ]
    # Additional random variants up to n.
    while len(variants) < n:
        choice = random.choice(
            [light_asr, number_asr, phonetic_asr, heavy_asr, typo]
        )
        variants.append((choice(base), "asr_random"))
    seen = set()
    out = []
    for text, source in variants:
        text = re.sub(r"\s+", " ", text).strip()
        if not text or text in seen:
            continue
        seen.add(text)
        out.append((text, source))
    return out
