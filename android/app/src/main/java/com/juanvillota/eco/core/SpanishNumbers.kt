package com.juanvillota.eco.core

/**
 * Deterministic Spanish cardinal parsing and rendering for Colombian pesos.
 *
 * Parsing is strict on purpose: a phrase is either a complete cardinal or it is
 * rejected, because a partial interpretation of money is worse than asking the
 * user again. Folding removes accents, so both "veintiún mil" and "veintiun
 * mil" are accepted.
 */
object SpanishNumbers {
    private val small: Map<String, Long> = mapOf(
        "cero" to 0L,
        "un" to 1L,
        "uno" to 1L,
        "una" to 1L,
        "dos" to 2L,
        "tres" to 3L,
        "cuatro" to 4L,
        "cinco" to 5L,
        "seis" to 6L,
        "siete" to 7L,
        "ocho" to 8L,
        "nueve" to 9L,
        "diez" to 10L,
        "once" to 11L,
        "doce" to 12L,
        "trece" to 13L,
        "catorce" to 14L,
        "quince" to 15L,
        "dieciseis" to 16L,
        "diecisiete" to 17L,
        "dieciocho" to 18L,
        "diecinueve" to 19L,
        "veinte" to 20L,
        "veintiun" to 21L,
        "veintiuno" to 21L,
        "veintiuna" to 21L,
        "veintidos" to 22L,
        "veintitres" to 23L,
        "veinticuatro" to 24L,
        "veinticinco" to 25L,
        "veintiseis" to 26L,
        "veintisiete" to 27L,
        "veintiocho" to 28L,
        "veintinueve" to 29L,
        "treinta" to 30L,
        "cuarenta" to 40L,
        "cincuenta" to 50L,
        "sesenta" to 60L,
        "setenta" to 70L,
        "ochenta" to 80L,
        "noventa" to 90L,
        "cien" to 100L,
        "ciento" to 100L,
        "doscientos" to 200L,
        "doscientas" to 200L,
        "trescientos" to 300L,
        "trescientas" to 300L,
        "cuatrocientos" to 400L,
        "cuatrocientas" to 400L,
        "quinientos" to 500L,
        "quinientas" to 500L,
        "seiscientos" to 600L,
        "seiscientas" to 600L,
        "setecientos" to 700L,
        "setecientas" to 700L,
        "ochocientos" to 800L,
        "ochocientas" to 800L,
        "novecientos" to 900L,
        "novecientas" to 900L,
    )

    private val currencyWords = setOf("pesos", "cop", "colombianos")
    private val numericPattern = Regex("""\d{1,3}(?:\.\d{3})+|\d+""")
    private val trailingCurrency = Regex("""\s+de\s+(?:pesos|cop|colombianos)\s*$""")
    private val tokenSplit = Regex("""[^a-z0-9.]+""")
    private val amountToken = Regex("""[A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+|\d[\d.]*""")
    private val expectedToken = Regex("""[A-Za-zÁÉÍÓÚÜÑáéíóúüñ0-9.]+""")
    private val dotsNumber = Regex("""\d{1,3}(?:\.\d{3})*""")
    private val betweenDe = Regex("""\s*(?:billetes?\s+)?de\s*""", RegexOption.IGNORE_CASE)

    private val units = mapOf(
        0 to "cero", 1 to "uno", 2 to "dos", 3 to "tres", 4 to "cuatro", 5 to "cinco",
        6 to "seis", 7 to "siete", 8 to "ocho", 9 to "nueve", 10 to "diez", 11 to "once",
        12 to "doce", 13 to "trece", 14 to "catorce", 15 to "quince", 16 to "dieciséis",
        17 to "diecisiete", 18 to "dieciocho", 19 to "diecinueve",
    )
    private val tens = mapOf(
        20 to "veinte", 30 to "treinta", 40 to "cuarenta", 50 to "cincuenta",
        60 to "sesenta", 70 to "setenta", 80 to "ochenta", 90 to "noventa",
    )
    private val twenties = mapOf(
        21 to "veintiuno", 22 to "veintidós", 23 to "veintitrés", 24 to "veinticuatro",
        25 to "veinticinco", 26 to "veintiséis", 27 to "veintisiete", 28 to "veintiocho",
        29 to "veintinueve",
    )
    private val hundreds = mapOf(
        100 to "cien", 200 to "doscientos", 300 to "trescientos", 400 to "cuatrocientos",
        500 to "quinientos", 600 to "seiscientos", 700 to "setecientos",
        800 to "ochocientos", 900 to "novecientos",
    )

    private val denominations = setOf(1_000, 2_000, 5_000, 10_000, 20_000, 50_000, 100_000)
    private val denominationPhrases = mapOf(
        1_000 to "mil",
        2_000 to "dos mil",
        5_000 to "cinco mil",
        10_000 to "diez mil",
        20_000 to "veinte mil",
        50_000 to "cincuenta mil",
        100_000 to "cien mil",
    )

    /** One amount phrase found inside a sentence. */
    data class AmountSpan(
        val value: Long,
        val start: Int,
        val end: Int,
        val text: String,
    )

    /**
     * Parses a complete Spanish cardinal phrase.
     *
     * @throws IllegalArgumentException when the phrase is empty, partial or
     * contains an unknown word. Callers must treat rejection as "ask again".
     */
    fun parse(raw: String): Long {
        var folded = TextSupport.foldLower(raw)
        folded = trailingCurrency.replace(folded, "")
        if (numericPattern.matches(folded)) {
            return folded.replace(".", "").toLong()
        }
        val tokens = tokenSplit.split(folded)
            .filter { it.isNotEmpty() && it !in currencyWords }
        require(tokens.isNotEmpty()) { "Monto vacío" }

        var total = 0L
        var group = 0L
        var previousScale = Long.MAX_VALUE
        var expectingNumber = true
        for (token in tokens) {
            if (token == "y") {
                require(!expectingNumber) { "Conjunción inesperada en '$raw'" }
                expectingNumber = true
                continue
            }
            var scale = 1L
            if (token == "mil" || token == "miles") {
                scale = 1_000L
                if (group == 0L) group = 1L
            } else if (token == "millon" || token == "millones") {
                scale = 1_000_000L
                if (token == "millon" && group == 0L) group = 1L
            }
            if (scale > 1L) {
                require(scale < previousScale && group > 0L) { "Multiplicador inválido en '$raw'" }
                total += group * scale
                group = 0L
                previousScale = scale
                expectingNumber = false
                continue
            }
            val value = small[token]
                ?: throw IllegalArgumentException("Número desconocido '$token' en '$raw'")
            group += value
            expectingNumber = false
        }
        require(!expectingNumber) { "Número incompleto en '$raw'" }
        return total + group
    }

    fun parseOrNull(raw: String): Long? = try {
        parse(raw)
    } catch (_: IllegalArgumentException) {
        null
    }

    /** Spanish cardinal for values from 0 to 999.999.999. */
    fun cardinalToWords(value: Long): String {
        require(value >= 0L) { "El monto no puede ser negativo" }
        if (value < 1_000L) return belowThousand(value.toInt())
        if (value < 1_000_000L) {
            val thousands = (value / 1_000L).toInt()
            val rest = (value % 1_000L).toInt()
            val words = if (thousands == 1) "mil" else "${apocopate(belowThousand(thousands))} mil"
            return if (rest == 0) words else "$words ${belowThousand(rest)}"
        }
        if (value < 1_000_000_000L) {
            val millions = (value / 1_000_000L).toInt()
            val rest = (value % 1_000_000L).toInt()
            val words = if (millions == 1) {
                "un millón"
            } else {
                "${apocopate(belowThousand(millions))} millones"
            }
            return if (rest == 0) words else "$words ${cardinalToWords(rest.toLong())}"
        }
        throw IllegalArgumentException("Monto demasiado grande")
    }

    /** Natural spoken amount, e.g. 60000 -> "sesenta mil pesos". */
    fun amountToWords(value: Long, includeCurrency: Boolean = true): String {
        val words = cardinalToWords(value)
        if (!includeCurrency) return words
        if (value == 1L) return "un peso"
        if (value != 0L && value % 1_000_000L == 0L) return "$words de pesos"
        return "$words pesos"
    }

    fun denominationToWords(value: Int, includeCurrency: Boolean = true): String {
        val phrase = denominationPhrases[value]
            ?: throw IllegalArgumentException("Denominación no soportada: $value")
        return if (includeCurrency) "$phrase pesos" else phrase
    }

    fun isDenomination(value: Int): Boolean = value in denominations

    fun denominations(): Set<Int> = denominations

    /**
     * Locates amount phrases with their character spans, merging everyday
     * expressions such as "dos billetes de veinte mil".
     */
    fun amountSpans(text: String): List<AmountSpan> {
        val tokens = amountToken.findAll(text).map { match ->
            Triple(match.value, match.range.first, match.range.last + 1)
        }.toList()
        if (tokens.isEmpty()) return emptyList()

        val spans = ArrayList<AmountSpan>()
        var index = 0
        while (index < tokens.size) {
            val token = tokens[index].first
            if (dotsNumber.matches(token) && index + 1 < tokens.size) {
                val next = TextSupport.foldLower(tokens[index + 1].first)
                if (next == "mil" || next == "millon" || next == "millones") {
                    val scale = if (next == "mil") 1_000L else 1_000_000L
                    val value = token.replace(".", "").toLong() * scale
                    spans += AmountSpan(
                        value = value,
                        start = tokens[index].second,
                        end = tokens[index + 1].third,
                        text = text.substring(tokens[index].second, tokens[index + 1].third),
                    )
                    index += 2
                    continue
                }
            }
            var best: AmountSpan? = null
            var end = tokens.size
            while (end > index) {
                val phrase = text.substring(tokens[index].second, tokens[end - 1].third)
                val value = parseOrNull(phrase)
                if (value != null && value >= 1L) {
                    best = AmountSpan(value, tokens[index].second, tokens[end - 1].third, phrase)
                    break
                }
                end--
            }
            if (best != null) {
                spans += best
                index = end
            } else {
                index++
            }
        }

        val merged = ArrayList<AmountSpan>(spans.size)
        index = 0
        while (index < spans.size) {
            val current = spans[index]
            if (index + 1 < spans.size && current.value in 1L..20L) {
                val between = text.substring(current.end, spans[index + 1].start)
                if (betweenDe.matches(between)) {
                    val next = spans[index + 1]
                    merged += AmountSpan(
                        value = current.value * next.value,
                        start = current.start,
                        end = next.end,
                        text = text.substring(current.start, next.end),
                    )
                    index += 2
                    continue
                }
            }
            merged += current
            index++
        }
        return merged
    }

    fun amounts(text: String, minimum: Long = 1_000L): List<Long> =
        amountSpans(text).map { it.value }.filter { it >= minimum }

    /** Longest complete amount phrase at or above 1.000, or an empty string. */
    fun expectedAmountPhrase(text: String): String {
        val tokens = expectedToken.findAll(text).map { it.value }.toList()
        var best = ""
        var bestLength = 0
        for (start in tokens.indices) {
            val limit = minOf(tokens.size, start + 9)
            for (end in (start + 1)..limit) {
                val candidate = tokens.subList(start, end).joinToString(" ")
                val value = parseOrNull(candidate) ?: continue
                if (value >= 1_000L && end - start >= bestLength) {
                    best = candidate
                    bestLength = end - start
                }
            }
        }
        return best
    }

    fun firstNumber(text: String): Long? {
        val spans = amountSpans(text)
        if (spans.isNotEmpty()) return spans.first().value
        return parseOrNull(text)
    }

    private fun apocopate(words: String): String = when {
        words.endsWith("veintiuno") -> words.dropLast("veintiuno".length) + "veintiún"
        words.endsWith("uno") -> words.dropLast("uno".length) + "un"
        else -> words
    }

    private fun belowHundred(value: Int): String {
        if (value < 20) return units.getValue(value)
        twenties[value]?.let { return it }
        val base = tens.getValue((value / 10) * 10)
        val unit = value % 10
        return if (unit == 0) base else "$base y ${units.getValue(unit)}"
    }

    private fun belowThousand(value: Int): String {
        if (value < 100) return belowHundred(value)
        if (value == 100) return "cien"
        val hundredsValue = value / 100
        val rest = value % 100
        val base = if (hundredsValue == 1) "ciento" else hundreds.getValue(hundredsValue * 100)
        return if (rest == 0) base else "$base ${belowHundred(rest)}"
    }
}
