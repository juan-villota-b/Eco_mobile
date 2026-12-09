package com.juanvillota.eco.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class SpanishTimeTest {
    private val zone: ZoneId = ZoneId.systemDefault()
    private val nowMillis: Long = localMillis(2026, 12, 8, 10, 0)

    private fun due(text: String): SpanishTime.When {
        val parsed = SpanishTime.parseWhen(text, nowMillis, zone)
        assertNotNull("expected a time in '$text'", parsed)
        return parsed!!
    }

    @Test
    fun parsesAbsoluteTimeAsNextOccurrence() {
        val whenValue = due("tengo a las 4 y media de la mañana tomar agua")
        val local = localZoned(whenValue.dueAt)
        assertEquals(4, local.hour)
        assertEquals(30, local.minute)
        assertEquals(9, local.dayOfMonth)
    }

    @Test
    fun parsesColonTimeAndAfternoonPeriod() {
        val local = localZoned(due("a las 4:30 de la tarde").dueAt)
        assertEquals(16, local.hour)
        assertEquals(30, local.minute)
        assertEquals(8, local.dayOfMonth)
    }

    @Test
    fun parsesSubtractionClockExpression() {
        val local = localZoned(due("a las 3 menos cuarto de la tarde").dueAt)
        assertEquals(14, local.hour)
        assertEquals(45, local.minute)
        assertEquals(8, local.dayOfMonth)
    }

    @Test
    fun parsesTomorrowAndPastTomorrow() {
        val tomorrow = localZoned(due("mañana a las 8 de la tarde llamar a mamá").dueAt)
        assertEquals(9, tomorrow.dayOfMonth)
        assertEquals(20, tomorrow.hour)
        val later = localZoned(due("pasado mañana a las 6").dueAt)
        assertEquals(10, later.dayOfMonth)
        assertEquals(6, later.hour)
    }

    @Test
    fun parsesRelativeDurations() {
        val whenValue = due("en 10 minutos tomar agua")
        assertEquals(nowMillis + 10 * 60_000L, whenValue.dueAt)
        assertEquals(nowMillis + 2 * 3_600_000L, due("en dos horas").dueAt)
        assertEquals(nowMillis + 30_000L, due("en medio minuto").dueAt)
    }

    @Test
    fun parsesWeekdaysAsTheirNextOccurrence() {
        val local = localZoned(due("el lunes a las 7").dueAt)
        assertEquals(DayOfWeek.MONDAY, local.dayOfWeek)
        assertEquals(14, local.dayOfMonth)
        assertEquals(7, local.hour)
    }

    @Test
    fun parsesNoonAndMidnight() {
        val noon = localZoned(due("a las 12 del mediodía").dueAt)
        assertEquals(8, noon.dayOfMonth)
        assertEquals(12, noon.hour)
        val midnight = localZoned(due("a las 12 de la noche").dueAt)
        assertEquals(9, midnight.dayOfMonth)
        assertEquals(0, midnight.hour)
    }

    @Test
    fun parsesExplicitCalendarDate() {
        val local = localZoned(due("el 12 de diciembre a las 9").dueAt)
        assertEquals(12, local.dayOfMonth)
        assertEquals(12, local.monthValue)
        assertEquals(9, local.hour)
    }

    @Test
    fun formatsClockInColombianSpanish() {
        assertEquals(
            "las cuatro y media de la mañana",
            SpanishTime.clockWords(ZonedDateTime.of(2026, 12, 8, 4, 30, 0, 0, zone)),
        )
        assertEquals(
            "las cuatro y cuarto de la tarde",
            SpanishTime.clockWords(ZonedDateTime.of(2026, 12, 8, 16, 15, 0, 0, zone)),
        )
        assertEquals(
            "la una y media de la tarde",
            SpanishTime.clockWords(ZonedDateTime.of(2026, 12, 8, 13, 30, 0, 0, zone)),
        )
        assertEquals(
            "las cinco en punto de la tarde",
            SpanishTime.clockWords(ZonedDateTime.of(2026, 12, 8, 17, 0, 0, 0, zone)),
        )
    }

    @Test
    fun buildsTimeSentences() {
        assertEquals(
            "Son las cuatro y media de la mañana.",
            SpanishTime.timeSentence(ZonedDateTime.of(2026, 12, 8, 4, 30, 0, 0, zone)),
        )
        assertEquals(
            "Es la una en punto de la mañana.",
            SpanishTime.timeSentence(ZonedDateTime.of(2026, 12, 8, 1, 0, 0, 0, zone)),
        )
    }

    @Test
    fun buildsDateSentence() {
        assertEquals(
            "Hoy es martes, 8 de diciembre de 2026.",
            SpanishTime.dateSentence(ZonedDateTime.of(2026, 12, 8, 10, 0, 0, 0, zone)),
        )
    }

    @Test
    fun buildsSpokenDateTimeWithRelativeDay() {
        val target = ZonedDateTime.of(2026, 12, 9, 4, 30, 0, 0, zone)
        assertTrue(
            SpanishTime.spokenDateTime(target, localZoned(nowMillis))
                .contains("mañana a las cuatro y media"),
        )
    }

    @Test
    fun buildsUntilSentence() {
        val target = ZonedDateTime.of(2026, 12, 8, 17, 0, 0, 0, zone)
        assertEquals(
            "Faltan siete horas para las cinco en punto de la tarde.",
            SpanishTime.untilSentence(target, localZoned(nowMillis)),
        )
    }

    @Test
    fun formatsDurations() {
        assertEquals("un segundo", SpanishTime.durationWords(1.0))
        assertEquals("treinta segundos", SpanishTime.durationWords(30.0))
        assertEquals("un minuto", SpanishTime.durationWords(60.0))
        assertEquals("un minuto y treinta segundos", SpanishTime.durationWords(90.0))
        assertEquals("una hora y un minuto", SpanishTime.durationWords(3_661.0))
    }

    @Test
    fun rejectsTextWithoutTime() {
        assertEquals(null, SpanishTime.parseWhen("hola, cuéntame algo", nowMillis, zone))
    }
}
