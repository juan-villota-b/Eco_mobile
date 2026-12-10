package com.juanvillota.eco.nlu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextFeaturesTest {
    @Test
    fun normalizesSpanishAccentsAndPunctuation() {
        assertEquals("que hora es", TextFeatures.normalize("¿Qué hora es?"))
        assertEquals("recuerdame tomar agua en 10 minutos", TextFeatures.normalize("Recuérdame tomar agua en 10 minutos"))
    }

    @Test
    fun emitsWordAndCharacterFeatures() {
        val features = TextFeatures.features("¿Qué hora es?")
        assertTrue(features.contains("w:que"))
        assertTrue(features.contains("w:hora"))
        assertTrue(features.contains("w:es"))
        assertTrue(features.any { it == "que" })
        assertTrue(features.any { it == "ora" })
    }
}
