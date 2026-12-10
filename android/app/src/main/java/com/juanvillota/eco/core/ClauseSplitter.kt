package com.juanvillota.eco.core

/**
 * Splits concatenated Spanish orders without breaking numbers or clock phrases.
 *
 * Examples:
 *   "prende la linterna y apaga la luz" -> 2 clauses
 *   "avísame en una hora y media"       -> 1 clause
 *   "treinta y un mil"                  -> 1 clause
 */
internal object ClauseSplitter {
    private const val PLACEHOLDER = " § "

    private val strong = Regex(
        """\s+(?:y\s+)?(?:luego|después\s+de\s+eso|despues\s+de\s+eso|después|despues|también|tambien)\s+""",
        RegexOption.IGNORE_CASE,
    )
    private val ySplit = Regex("""\s+y\s+""", RegexOption.IGNORE_CASE)

    private val numberLeft = "treinta|cuarenta|cincuenta|sesenta|setenta|ochenta|noventa|" +
        "veinte|veintiuno|ciento|doscientos|trescientos|cuatrocientos|quinientos|" +
        "seiscientos|setecientos|ochocientos|novecientos"
    private val numberRight = "uno|un|dos|tres|cuatro|cinco|seis|siete|ocho|nueve"
    private val clock = "(?:una|uno|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|once|doce|\\d{1,2})"
    private val clockPart = "(?:media|cuarto|diez|veinte|veinticinco|treinta|cuarenta|cincuenta)"

    private val cues = listOf(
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
        "sal", "oye", "vea", "mire", "disculpe", "quiero", "ir a", "limpia",
        "limpiar", "repetir", "terminó", "termino", "sigue", "seguir", "micrófono",
        "microfono", "subtotal", "resumen", "respuesta", "anterior", "hasta aquí",
        "hasta aqui", "suficiente", "no alcancé", "no alcance", "no escuché",
        "no escuche", "temperatura", "entra", "empieza", "ya cargó", "ya cargo",
        "cargó", "cargo", "operativo", "tengo", "alumbra", "mira", "llover",
        "visión", "vision", "funciona", "funcionando", "añade", "cuáles", "cuales",
        "nublado", "escucha", "permanente",
    )

    fun split(text: String): List<String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        val protected = protectTimes(protectNumbers(trimmed))
        val strongParts = strong.split(protected)
        if (strongParts.size <= 1 && !ySplit.containsMatchIn(protected)) {
            return listOf(trimmed)
        }
        val clauses = ArrayList<String>()
        for (partRaw in strongParts) {
            val part = partRaw.trim().trim(' ', ',', ';', '.')
            if (part.isEmpty()) continue
            val yParts = ySplit.split(part)
            var current = yParts.first()
            for (candidatePart in yParts.drop(1)) {
                val candidate = (current + " y " + candidatePart).trim()
                if (hasCue(current) && hasCue(candidatePart)) {
                    clauses += current.trim(' ', ',', ';', '.')
                    current = candidatePart
                } else {
                    current = candidate
                }
            }
            clauses += current.trim(' ', ',', ';', '.')
        }
        return clauses
            .map { it.replace(PLACEHOLDER, " y ").trim() }
            .filter { it.isNotEmpty() }
    }

    private fun protectNumbers(text: String): String {
        var out = Regex(
            """\b($numberLeft)\s+y\s+($numberRight)\b""",
            RegexOption.IGNORE_CASE,
        ).replace(text, "$1$PLACEHOLDER$2")
        out = Regex("""\b(\d+)\s+y\s+(\d+)\b""", RegexOption.IGNORE_CASE)
            .replace(out, "$1$PLACEHOLDER$2")
        out = Regex(
            """\b(\d+)\s+y\s+(un|uno|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|mil)\b""",
            RegexOption.IGNORE_CASE,
        ).replace(out, "$1$PLACEHOLDER$2")
        return out
    }

    private fun protectTimes(text: String): String {
        var out = Regex(
            """\b(a\s+las?\s+$clock)\s+y\s+($clockPart)\b""",
            RegexOption.IGNORE_CASE,
        ).replace(text, "$1$PLACEHOLDER$2")
        out = Regex(
            """\b($clock\s+(?:horas?|minutos?))\s+y\s+($clockPart)\b""",
            RegexOption.IGNORE_CASE,
        ).replace(out, "$1$PLACEHOLDER$2")
        return out
    }

    private fun hasCue(text: String): Boolean {
        val folded = TextSupport.foldLower(text)
        if ("por ciento" in folded) return true
        if (cues.any { cue ->
                Regex("""\b${Regex.escape(cue)}\b""", RegexOption.IGNORE_CASE)
                    .containsMatchIn(folded)
            }
        ) {
            return true
        }
        if (Regex("""\d""").containsMatchIn(folded) &&
            Regex(
                """\d\s*(por(?!\s+favor)|entre|mas|más|menos)\b|""" +
                    """\b(por(?!\s+favor)|entre|mas|más|menos)\s*\d""",
                RegexOption.IGNORE_CASE,
            ).containsMatchIn(folded)
        ) {
            return true
        }
        return Regex("""^[\d\s.,]+$""").containsMatchIn(folded.trim())
    }
}
