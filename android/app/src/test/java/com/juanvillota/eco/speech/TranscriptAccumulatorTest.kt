package com.juanvillota.eco.speech

import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptAccumulatorTest {

    @Test
    fun joinsEndpointSegmentsWithTheFinalHypothesis() {
        val buffer = TranscriptAccumulator()
        buffer.add("quiero")
        buffer.add("un recordatorio")
        assertEquals(
            "quiero un recordatorio para las cinco",
            buffer.combine(" para las cinco "),
        )
    }

    @Test
    fun ignoresBlankAndRepeatedSegments() {
        val buffer = TranscriptAccumulator()
        buffer.add("hola")
        buffer.add("hola")
        buffer.add("  ")
        assertEquals("hola", buffer.combine(null))
    }

    @Test
    fun finalHypothesisCanStandAlone() {
        val buffer = TranscriptAccumulator()
        assertEquals("cuanto es veinte mil", buffer.combine("cuanto es veinte mil"))
    }
}
