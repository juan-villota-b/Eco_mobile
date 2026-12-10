package com.juanvillota.eco.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ClauseSplitterTest {

    @Test
    fun splitsTwoCommands() {
        assertEquals(
            listOf("prende la linterna", "apaga la luz"),
            ClauseSplitter.split("prende la linterna y apaga la luz"),
        )
    }

    @Test
    fun keepsClockPhrasesTogether() {
        assertEquals(1, ClauseSplitter.split("avísame en una hora y media que hacer la comida").size)
        assertEquals(1, ClauseSplitter.split("recuérdame a las seis y media de la mañana").size)
        assertEquals(1, ClauseSplitter.split("a las nueve y cuarto de la mañana").size)
    }

    @Test
    fun keepsNumberPhrasesTogether() {
        assertEquals(1, ClauseSplitter.split("treinta y un mil").size)
        assertEquals(1, ClauseSplitter.split("suma 10 y 6").size)
        assertEquals(1, ClauseSplitter.split("el precio es 39 y doce mil").size)
    }

    @Test
    fun keepsChangePhraseTogether() {
        assertEquals(1, ClauseSplitter.split("si pago con 50 y vale 32").size)
        assertEquals(1, ClauseSplitter.split("me devuelven de 50 mil si vale 32 mil").size)
    }

    @Test
    fun splitsPercentFromNextCommand() {
        assertEquals(
            2,
            ClauseSplitter.split("el 50 por ciento de 60 mil y qué temporizadores tengo").size,
        )
    }

    @Test
    fun splitsFromWeakCue() {
        assertEquals(2, ClauseSplitter.split("hasta aquí y cuánto he gastado").size)
        assertEquals(2, ClauseSplitter.split("cancela el recordatorio y entra a estadísticas").size)
    }
}
