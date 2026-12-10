package com.juanvillota.eco.speech

/**
 * Accumulates the segments Vosk closes while a push-to-talk button is held.
 *
 * Vosk emits an endpoint when it hears a pause, even if the user has not
 * released the button. In hold-to-talk mode those segments must not become a
 * turn on their own: they are kept here and joined with the final hypothesis
 * when [VoskAsr.finish] is called. Hands-free mode bypasses this class and
 * keeps Vosk's endpoint behaviour.
 */
internal class TranscriptAccumulator {
    private val segments = ArrayList<String>(4)

    fun add(segment: String?) {
        val clean = segment?.trim().orEmpty()
        if (clean.isEmpty()) return
        if (segments.lastOrNull() == clean) return
        segments += clean
    }

    fun combine(final: String?): String {
        val tail = final?.trim().orEmpty()
        val all = ArrayList<String>(segments.size + 1)
        all += segments
        if (tail.isNotEmpty() && all.lastOrNull() != tail) all += tail
        return all.joinToString(" ").replace(Regex("\\s+"), " ").trim()
    }

    fun reset() {
        segments.clear()
    }
}
