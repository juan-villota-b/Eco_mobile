package com.juanvillota.eco.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SpanishNumbersTest {
    @Test
    fun parsesCompleteCardinalPhrases() {
        val cases = listOf(
            "cero" to 0L,
            "mil" to 1_000L,
            "dos mil" to 2_000L,
            "veinte mil" to 20_000L,
            "veintiún mil" to 21_000L,
            "cien mil" to 100_000L,
            "ciento veinte mil" to 120_000L,
            "un millón" to 1_000_000L,
            "dos millones" to 2_000_000L,
            "dos millones quinientos mil" to 2_500_000L,
            "mil quinientos" to 1_500L,
            "treinta y dos" to 32L,
            "quinientos mil" to 500_000L,
            "veinte mil pesos" to 20_000L,
            "veinte mil de pesos" to 20_000L,
        )
        for ((text, expected) in cases) {
            assertEquals("parsing '$text'", expected, SpanishNumbers.parse(text))
        }
    }

    @Test
    fun parsesNumericFormatsWithDots() {
        assertEquals(20_000L, SpanishNumbers.parse("20.000"))
        assertEquals(20_000L, SpanishNumbers.parse("20000"))
        assertEquals(1_250_000L, SpanishNumbers.parse("1.250.000"))
        assertEquals(0L, SpanishNumbers.parse("0"))
    }

    @Test
    fun rejectsPartialOrUnknownPhrases() {
        val invalid = listOf(
            "", "veinte patos", "mil mil", "millones", "y veinte", "veinte y", "dos de tres",
            "veinte mil millones de millones",
        )
        for (text in invalid) {
            assertThrows("'$text' must be rejected", IllegalArgumentException::class.java) {
                SpanishNumbers.parse(text)
            }
        }
    }

    @Test
    fun formatsAmountsInNaturalColombianSpanish() {
        assertEquals("veintiún mil pesos", SpanishNumbers.amountToWords(21_000L))
        assertEquals("veinticinco mil pesos", SpanishNumbers.amountToWords(25_000L))
        assertEquals("sesenta mil pesos", SpanishNumbers.amountToWords(60_000L))
        assertEquals("cien mil pesos", SpanishNumbers.amountToWords(100_000L))
        assertEquals("ciento veinte mil pesos", SpanishNumbers.amountToWords(120_000L))
        assertEquals("un millón de pesos", SpanishNumbers.amountToWords(1_000_000L))
        assertEquals("dos millones de pesos", SpanishNumbers.amountToWords(2_000_000L))
        assertEquals("un peso", SpanishNumbers.amountToWords(1L))
        assertEquals("cero pesos", SpanishNumbers.amountToWords(0L))
    }

    @Test
    fun cardinalRoundTripForCommonTotals() {
        for (value in listOf(1_000L, 5_000L, 18_000L, 32_000L, 75_000L, 100_000L, 250_000L)) {
            assertEquals(value, SpanishNumbers.parse(SpanishNumbers.cardinalToWords(value)))
        }
    }

    @Test
    fun denominationSpeechCoversTheSevenBills() {
        assertEquals("mil pesos", SpanishNumbers.denominationToWords(1_000))
        assertEquals("veinte mil pesos", SpanishNumbers.denominationToWords(20_000))
        assertEquals("cien mil pesos", SpanishNumbers.denominationToWords(100_000))
        assertEquals("cien mil", SpanishNumbers.denominationToWords(100_000, includeCurrency = false))
        assertThrows(IllegalArgumentException::class.java) {
            SpanishNumbers.denominationToWords(50)
        }
    }

    @Test
    fun mergesQuantityOfBills() {
        val spans = SpanishNumbers.amountSpans("tengo dos billetes de veinte mil")
        assertEquals(1, spans.size)
        assertEquals(40_000L, spans[0].value)
        assertEquals("dos billetes de veinte mil", spans[0].text)
    }

    @Test
    fun findsSeveralAmountsInOneSentence() {
        val values = SpanishNumbers.amounts("pagué con cincuenta mil y vale treinta y dos mil")
        assertEquals(listOf(50_000L, 32_000L), values)
    }

    @Test
    fun respectsTheMinimumAmount() {
        assertTrue(SpanishNumbers.amounts("gasté quinientos en el pan").isEmpty())
        assertEquals(listOf(500L), SpanishNumbers.amounts("gasté quinientos en el pan", 100L))
    }

    @Test
    fun extractsTheExpectedComparisonAmount() {
        assertEquals(
            "veinte mil pesos",
            SpanishNumbers.expectedAmountPhrase("¿Este billete es de veinte mil pesos?"),
        )
        assertEquals(
            "cien mil",
            SpanishNumbers.expectedAmountPhrase("¿Este billete es de cien mil?"),
        )
        assertEquals("", SpanishNumbers.expectedAmountPhrase("¿Qué billete es este?"))
    }

    @Test
    fun readsTheFirstNumber() {
        assertEquals(50_000L, SpanishNumbers.firstNumber("cuánto es 50 mil"))
        assertEquals(3L, SpanishNumbers.firstNumber("tres"))
        assertEquals(null, SpanishNumbers.firstNumber("hola"))
    }

    @Test
    fun rejectsOutOfRangeCardinals() {
        assertThrows(IllegalArgumentException::class.java) { SpanishNumbers.cardinalToWords(-1L) }
        assertThrows(IllegalArgumentException::class.java) {
            SpanishNumbers.cardinalToWords(1_000_000_000L)
        }
    }
}
