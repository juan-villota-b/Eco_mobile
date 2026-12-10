package com.juanvillota.eco.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * Spanish clock and calendar parsing for local reminders and time answers.
 *
 * Everything is computed from the device clock; no network or language model is involved.
 * Dates are expressed as epoch milliseconds so reminder alarms can consume them
 * directly.
 */
object SpanishTime {
    private val weekdays = mapOf(
        "lunes" to 0, "martes" to 1, "miercoles" to 2, "jueves" to 3,
        "viernes" to 4, "sabado" to 5, "domingo" to 6,
    )
    private val weekdayNames = mapOf(
        0 to "lunes", 1 to "martes", 2 to "miércoles", 3 to "jueves",
        4 to "viernes", 5 to "sábado", 6 to "domingo",
    )
    private val months = mapOf(
        "enero" to 1, "febrero" to 2, "marzo" to 3, "abril" to 4, "mayo" to 5,
        "junio" to 6, "julio" to 7, "agosto" to 8, "septiembre" to 9,
        "octubre" to 10, "noviembre" to 11, "diciembre" to 12,
    )
    private val monthNames = months.entries.associate { (name, number) -> number to name }

    private val relativePattern = Regex(
        """\b(?:en|dentro\s+de|de)\s+([a-zñ]+(?:\s+y\s+[a-zñ]+)?|\d{1,3})""" +
            """\s*(segundos?|minutos?|horas?|dias?)\b""",
    )
    private val colonClock = Regex(
        """(?<!\d)(\d{1,2}):(\d{2})\s*(a\.?m\.?|p\.?m\.?)?""" +
            """(?:\s*(?:de\s+la\s+(manana|tarde|noche)|del\s+(mediodia)|de\s+la\s+(medianoche)))?""",
    )
    private val wordClock = Regex(
        """(?:\ba\s+)?\blas?\s+([a-zñ]+|\d{1,2})""" +
            """(?:\s+y\s+(media|cuarto|[a-zñ]+|\d{1,2}))?""" +
            """(?:\s+(de\s+la\s+(manana|tarde|noche)|del\s+(mediodia)|de\s+la\s+(medianoche)""" +
            """|a\.?m\.?|p\.?m\.?))?""",
    )
    private val minusClock = Regex(
        """(?:\ba\s+)?\blas?\s+([a-zñ]+|\d{1,2})\s+menos\s+(cuarto|[a-zñ]+|\d{1,2})""" +
            """(?:\s+(de\s+la\s+(manana|tarde|noche)|del\s+(mediodia)|a\.?m\.?|p\.?m\.?))?""",
    )
    private val weekdayPattern = Regex("""\b(lunes|martes|miercoles|jueves|viernes|sabado|domingo)\b""")
    private val datePattern = Regex(
        """\b(\d{1,2})\s+de\s+(enero|febrero|marzo|abril|mayo|junio|julio|agosto""" +
            """|septiembre|octubre|noviembre|diciembre)\b""",
    )

    /** Result of parsing a date/time expression. */
    data class When(
        val dueAt: Long,
        val matched: String,
        val dayExplicit: Boolean = false,
        val start: Int = 0,
        val end: Int = 0,
    )

    private data class ClockCandidate(
        val hour: Int,
        val minute: Int,
        val matched: String,
        val start: Int,
        val end: Int,
    )

    fun zone(zoneId: ZoneId = ZoneId.systemDefault()): ZoneId = zoneId

    fun zoned(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): ZonedDateTime =
        ZonedDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), zoneId)

    fun parseWhen(
        text: String,
        now: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): When? {
        val folded = TextSupport.foldLower(text)
        val nowValue = zoned(now, zoneId)

        val relative = relativePattern.find(folded)
        if (relative != null) {
            val raw = relative.groupValues[1]
            val unit = relative.groupValues[2]
            val quantity = when {
                raw == "un" || raw == "una" -> 1.0
                raw == "medio" || raw == "media" -> 0.5
                raw.matches(Regex("""\d{1,3}""")) -> raw.toDouble()
                else -> SpanishNumbers.parseOrNull(raw)?.toDouble()
            }
            if (quantity != null) {
                val factor = when {
                    unit.startsWith("segundo") -> 1L
                    unit.startsWith("minuto") -> 60L
                    unit.startsWith("d") -> 86_400L
                    else -> 3_600L
                }
                val due = now + (quantity * factor * 1_000.0).toLong()
                return When(due, relative.value, false, relative.range.first, relative.range.last + 1)
            }
        }

        val clocks = clockCandidates(text)
        if (clocks.isEmpty()) return null
        val clock = clocks.first()
        val day = dayOffset(folded, nowValue)
        val due: ZonedDateTime
        val explicit: Boolean
        if (day != null) {
            due = day.first.toLocalDate().atTime(clock.hour, clock.minute).atZone(zoneId)
            explicit = true
        } else {
            due = nowValue
                .withHour(clock.hour)
                .withMinute(clock.minute)
                .withSecond(0)
                .withNano(0)
            explicit = false
            if (due.toInstant().toEpochMilli() <= now + 30_000L) {
                return When(
                    due.plusDays(1).toInstant().toEpochMilli(),
                    clock.matched,
                    explicit,
                    clock.start,
                    clock.end,
                )
            }
        }
        return When(due.toInstant().toEpochMilli(), clock.matched, explicit, clock.start, clock.end)
    }

    fun clockWords(value: ZonedDateTime): String {
        val hour = value.hour
        val minute = value.minute
        val hour12 = if (hour % 12 == 0) 12 else hour % 12
        val period = when {
            hour == 12 -> "del mediodía"
            hour == 0 -> "de la medianoche"
            hour < 12 -> "de la mañana"
            hour < 19 -> "de la tarde"
            else -> "de la noche"
        }
        val minutes = when (minute) {
            0 -> "en punto"
            15 -> "y cuarto"
            30 -> "y media"
            else -> "y ${SpanishNumbers.cardinalToWords(minute.toLong())}"
        }
        val article = if (hour12 == 1) "la" else "las"
        val hourWords = if (hour12 == 1) "una" else SpanishNumbers.cardinalToWords(hour12.toLong())
        return "$article $hourWords $minutes $period"
    }

    fun timeSentence(value: ZonedDateTime = ZonedDateTime.now()): String {
        val verb = if (value.hour % 12 == 1) "Es" else "Son"
        return "$verb ${clockWords(value)}."
    }

    fun dateSentence(value: ZonedDateTime = ZonedDateTime.now()): String {
        val weekday = weekdayNames.getValue(value.dayOfWeek.value - 1)
        val month = monthNames.getValue(value.monthValue)
        return "Hoy es $weekday, ${value.dayOfMonth} de $month de ${value.year}."
    }

    fun spokenDateTime(
        target: ZonedDateTime,
        now: ZonedDateTime = ZonedDateTime.now(),
    ): String {
        val days = ChronoUnit.DAYS.between(now.toLocalDate(), target.toLocalDate())
        val prefix = when (days) {
            0L -> "hoy"
            1L -> "mañana"
            2L -> "pasado mañana"
            else -> {
                val weekday = weekdayNames.getValue(target.dayOfWeek.value - 1)
                val month = monthNames.getValue(target.monthValue)
                "el $weekday ${target.dayOfMonth} de $month"
            }
        }
        return "$prefix a ${clockWords(target)}"
    }

    fun durationWords(seconds: Double): String {
        val total = maxOf(0L, Math.round(seconds))
        if (total < 60L) {
            return if (total == 1L) "un segundo" else "${SpanishNumbers.cardinalToWords(total)} segundos"
        }
        var minutes = total / 60L
        val rest = total % 60L
        if (minutes < 60L) {
            var text = if (minutes == 1L) "un minuto" else "${SpanishNumbers.cardinalToWords(minutes)} minutos"
            if (rest > 0L) {
                text += " y " + if (rest == 1L) "un segundo" else "${SpanishNumbers.cardinalToWords(rest)} segundos"
            }
            return text
        }
        val hours = minutes / 60L
        minutes %= 60L
        var text = if (hours == 1L) "una hora" else "${SpanishNumbers.cardinalToWords(hours)} horas"
        if (minutes == 1L) {
            text += " y un minuto"
        } else if (minutes > 0L) {
            text += " y ${SpanishNumbers.cardinalToWords(minutes)} minutos"
        }
        return text
    }

    fun untilSentence(
        target: ZonedDateTime,
        now: ZonedDateTime = ZonedDateTime.now(),
    ): String {
        var due = target
        if (!due.toInstant().isAfter(now.toInstant())) due = due.plusDays(1)
        val seconds = Duration.between(now, due).toMillis() / 1_000.0
        return "Faltan ${durationWords(seconds)} para ${clockWords(due)}."
    }

    fun untilSentence(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): String =
        untilSentence(zoned(targetMillis), zoned(nowMillis))

    fun spokenDateTime(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): String =
        spokenDateTime(zoned(targetMillis), zoned(nowMillis))

    private fun periodHour(hour: Int, rawPeriod: String?): Int {
        if (rawPeriod.isNullOrBlank()) return hour
        val period = rawPeriod.lowercase().replace(".", " ")
            .replace(Regex("""\s+"""), " ").trim()
        return when {
            period == "am" || period == "a m" -> if (hour == 12) 0 else hour
            period == "pm" || period == "p m" -> if (hour < 12) hour + 12 else hour
            period.contains("medianoche") -> 0
            period.contains("mediodia") -> if (hour == 12) 12 else if (hour < 12) hour + 12 else hour
            period.contains("manana") -> hour
            period.contains("tarde") -> if (hour < 12) hour + 12 else hour
            period.contains("noche") -> if (hour == 12) 0 else if (hour < 12) hour + 12 else hour
            else -> hour
        }
    }

    private fun numberOrNull(token: String): Int? =
        SpanishNumbers.parseOrNull(token)?.takeIf { it in 0L..59L }?.toInt()

    private fun clockCandidates(text: String): List<ClockCandidate> {
        val folded = TextSupport.foldLower(text)
        val candidates = ArrayList<ClockCandidate>()

        for (match in colonClock.findAll(folded)) {
            val hour = match.groupValues[1].toIntOrNull() ?: continue
            val minute = match.groupValues[2].toIntOrNull() ?: continue
            if (hour !in 0..23 || minute !in 0..59) continue
            val period = sequenceOf(
                match.groupValues.getOrNull(3),
                match.groupValues.getOrNull(4),
                match.groupValues.getOrNull(5),
                match.groupValues.getOrNull(6),
            ).firstOrNull { !it.isNullOrBlank() }
            candidates += ClockCandidate(
                periodHour(hour, period),
                minute,
                match.value,
                match.range.first,
                match.range.last + 1,
            )
        }

        for (match in wordClock.findAll(folded)) {
            val hour = numberOrNull(match.groupValues[1]) ?: continue
            if (hour !in 0..23) continue
            val minuteToken = match.groupValues.getOrNull(2).orEmpty()
            val minute = when {
                minuteToken.isBlank() -> 0
                minuteToken == "media" -> 30
                minuteToken == "cuarto" -> 15
                else -> numberOrNull(minuteToken) ?: 0
            }
            if (minute !in 0..59) continue
            val period = sequenceOf(
                match.groupValues.getOrNull(3),
                match.groupValues.getOrNull(4),
                match.groupValues.getOrNull(5),
                match.groupValues.getOrNull(6),
            ).firstOrNull { !it.isNullOrBlank() }
            candidates += ClockCandidate(
                periodHour(hour, period),
                minute,
                match.value,
                match.range.first,
                match.range.last + 1,
            )
        }

        for (match in minusClock.findAll(folded)) {
            val hour = numberOrNull(match.groupValues[1]) ?: continue
            if (hour !in 0..23) continue
            val amount = if (match.groupValues[2] == "cuarto") {
                15
            } else {
                numberOrNull(match.groupValues[2]) ?: continue
            }
            if (amount !in 1..59) continue
            val period = sequenceOf(
                match.groupValues.getOrNull(3),
                match.groupValues.getOrNull(4),
            ).firstOrNull { !it.isNullOrBlank() }
            val baseHour = periodHour(hour, period)
            candidates += ClockCandidate(
                Math.floorMod(baseHour - 1, 24),
                60 - amount,
                match.value,
                match.range.first,
                match.range.last + 1,
            )
        }

        return candidates.sortedWith(
            compareBy<ClockCandidate> { if (it.matched.contains(":")) 1 else 0 }
                .thenBy { it.matched.length }
                .reversed(),
        )
    }

    /** Returns the start of the explicit day plus a flag, or null when none is present. */
    private fun dayOffset(
        folded: String,
        now: ZonedDateTime,
    ): Pair<ZonedDateTime, Boolean>? {
        if (Regex("""\bpasado\s+manana\b""").containsMatchIn(folded)) {
            return now.toLocalDate().plusDays(2).atStartOfDay(now.zone) to true
        }
        for (match in Regex("""\bmanana\b""").findAll(folded)) {
            val prefix = folded.substring(maxOf(0, match.range.first - 7), match.range.first)
            if (!prefix.endsWith("de la ")) {
                return now.toLocalDate().plusDays(1).atStartOfDay(now.zone) to true
            }
        }
        if (Regex("""\bhoy\b""").containsMatchIn(folded)) {
            return now.toLocalDate().atStartOfDay(now.zone) to true
        }
        val weekday = weekdayPattern.find(folded)
        if (weekday != null) {
            val target = weekdays.getValue(weekday.groupValues[1])
            val current = now.dayOfWeek.value - 1
            val delta = Math.floorMod(target - current, 7)
            return now.toLocalDate().plusDays(delta.toLong()).atStartOfDay(now.zone) to true
        }
        val date = datePattern.find(folded)
        if (date != null) {
            val day = date.groupValues[1].toIntOrNull() ?: return null
            val month = months[date.groupValues[2]] ?: return null
            var localDate = try {
                LocalDate.of(now.year, month, day)
            } catch (_: Exception) {
                return null
            }
            if (localDate.isBefore(now.toLocalDate())) {
                localDate = try {
                    LocalDate.of(now.year + 1, month, day)
                } catch (_: Exception) {
                    return null
                }
            }
            return localDate.atStartOfDay(now.zone) to true
        }
        return null
    }
}
