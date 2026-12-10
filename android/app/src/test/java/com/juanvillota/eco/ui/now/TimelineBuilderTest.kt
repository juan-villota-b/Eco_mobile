package com.juanvillota.eco.ui.now

import com.juanvillota.eco.contract.EcoStatus
import com.juanvillota.eco.contract.MessageRole
import com.juanvillota.eco.contract.MessageUi
import com.juanvillota.eco.contract.UiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure timeline and amount-span tests; no Compose or Android runtime. */
class TimelineBuilderTest {

    @Test
    fun healsTranscriptAndAnswerWhenMessagesAreMissing() {
        val state = UiState(
            status = EcoStatus.READY,
            transcript = "cuanto es 50 mil",
            answer = "Son setenta mil pesos.",
        )

        val timeline = buildTimeline(state, now = 1_000L)

        assertEquals(2, timeline.size)
        assertEquals(MessageRole.PERSON, timeline[0].role)
        assertEquals("cuanto es 50 mil", timeline[0].text)
        assertEquals(MessageRole.ECO, timeline[1].role)
        assertEquals("Son setenta mil pesos.", timeline[1].text)
    }

    @Test
    fun doesNotDuplicateMessagesThatAlreadyExist() {
        val state = UiState(
            transcript = "recuerdame tomar agua",
            answer = "Listo. Te recuerdo tomar agua.",
            messages = listOf(
                MessageUi(1, MessageRole.PERSON, "recuerdame tomar agua"),
                MessageUi(2, MessageRole.ECO, "Listo. Te recuerdo tomar agua."),
            ),
        )

        val timeline = buildTimeline(state, now = 2_000L)

        assertEquals(2, timeline.size)
    }

    @Test
    fun keepsTwoIdenticalVisionNotes() {
        val state = UiState(
            messages = listOf(
                MessageUi(1, MessageRole.VISION, "Billete de veinte mil pesos", denomination = 20_000),
                MessageUi(2, MessageRole.VISION, "Billete de veinte mil pesos", denomination = 20_000),
            ),
        )

        val timeline = buildTimeline(state, now = 3_000L)

        assertEquals(2, timeline.size)
        assertTrue(timeline.all { it.role == MessageRole.VISION })
    }

    @Test
    fun addsDraftOnlyWhileListening() {
        val listening = UiState(
            status = EcoStatus.LISTENING,
            transcript = "cuanto es",
        )
        val ready = listening.copy(status = EcoStatus.READY)

        assertEquals(true, buildTimeline(listening, now = 4_000L).last().draft)
        assertEquals(1, buildTimeline(ready, now = 4_000L).size)
    }

    @Test
    fun findsMoneySpansButNotBareNumbers() {
        val text = "Son $ 60.000 y 20.000 pesos, no 3 ni 50."
        val ranges = amountRanges(text).map { text.substring(it) }

        assertEquals(listOf("$ 60.000", "20.000"), ranges)
    }
}
