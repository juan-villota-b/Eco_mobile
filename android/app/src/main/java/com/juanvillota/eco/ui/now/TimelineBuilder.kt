package com.juanvillota.eco.ui.now

import com.juanvillota.eco.contract.EcoStatus
import com.juanvillota.eco.contract.MessageRole
import com.juanvillota.eco.contract.MessageUi
import com.juanvillota.eco.contract.UiState

/**
 * One rendered line of the conversation. Built from [MessageUi] and healed
 * from `state.answer` / `state.transcript` while the ViewModel and the UI can
 * still land independently.
 */
internal data class TimelineEntry(
    val id: Long,
    val role: MessageRole,
    val text: String,
    val timestamp: Long,
    val denomination: Int? = null,
    val confidence: Float? = null,
    val counting: Boolean = false,
    val draft: Boolean = false,
    val tool: String? = null,
) {
    companion object {
        fun from(message: MessageUi): TimelineEntry = TimelineEntry(
            id = message.id,
            role = message.role,
            text = message.text,
            timestamp = message.timestamp,
            denomination = message.denomination,
            confidence = message.confidence,
            counting = message.counting,
            tool = message.tool,
        )

        fun synthetic(
            role: MessageRole,
            text: String,
            now: Long,
            draft: Boolean = false,
        ): TimelineEntry = TimelineEntry(
            id = -now - role.ordinal,
            role = role,
            text = text,
            timestamp = now,
            draft = draft,
        )
    }
}

/**
 * The record shown by the "Ahora" screen.
 *
 * `state.messages` is the source of truth. Two self-healing rules keep the
 * timeline useful while producers are still landing: a final transcript that
 * never became a PERSON message and an answer that never became an ECO
 * message are appended. Adjacent duplicates are collapsed for words, never for
 * vision rows (two identical notes are two real notes).
 */
internal fun buildTimeline(
    state: UiState,
    now: Long = System.currentTimeMillis(),
): List<TimelineEntry> {
    val out = state.messages.map(TimelineEntry::from).toMutableList()

    // The ViewModel is the producer of record now. Only fall back to the
    // legacy answer/transcript fields on a completely empty timeline, so a
    // live voice turn cannot appear twice while the state settles.
    if (out.isEmpty() && state.status != EcoStatus.LISTENING) {
        if (state.transcript.isNotBlank()) {
            out += TimelineEntry.synthetic(MessageRole.PERSON, state.transcript.trim(), now)
        }
        if (state.answer.isNotBlank()) {
            out += TimelineEntry.synthetic(MessageRole.ECO, state.answer.trim(), now)
        }
    }

    val deduped = dedupeAdjacentWords(out)

    // Draft: the live transcript while listening, only if the final person
    // message is not already present.
    val listening = state.status == EcoStatus.LISTENING
    val transcript = state.transcript.trim()
    if (listening && transcript.isNotBlank() && deduped.lastTextFor(MessageRole.PERSON) != transcript) {
        return deduped + TimelineEntry.synthetic(
            role = MessageRole.PERSON,
            text = transcript,
            now = now,
            draft = true,
        )
    }
    return deduped
}

internal fun List<TimelineEntry>.lastEcoIndex(): Int =
    indexOfLast { it.role == MessageRole.ECO }

private fun List<TimelineEntry>.lastTextFor(role: MessageRole): String? =
    lastOrNull { it.role == role }?.text

private fun dedupeAdjacentWords(entries: List<TimelineEntry>): List<TimelineEntry> {
    val out = ArrayList<TimelineEntry>(entries.size)
    for (entry in entries) {
        val previous = out.lastOrNull()
        val sameWords = entry.role != MessageRole.VISION &&
            previous != null &&
            previous.role == entry.role &&
            previous.text == entry.text
        if (!sameWords) out += entry
    }
    return out
}

/** Matches "$ 20.000" and "20.000" but never a bare "3" or "50". */
internal val AmountRegex = Regex("""(?:\$\s?)?\d{1,3}(?:\.\d{3})+""")

/**
 * Ranges of money inside an Eco sentence. The composable layer styles these
 * spans with the serif amount style; parsing never fails visibly: no matches
 * means plain text.
 */
internal fun amountRanges(text: String): List<IntRange> =
    AmountRegex.findAll(text)
        .map { it.range }
        .filter { it.first >= 0 && it.last < text.length }
        .toList()
