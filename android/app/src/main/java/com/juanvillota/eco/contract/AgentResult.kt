package com.juanvillota.eco.contract

/** Destination requested by the deterministic agent. */
enum class Destination {
    NOW,
    ADVANCED,
    CHATS,
    METRICS,
    SETTINGS,
    HELP,
}

/**
 * Result of one agent turn.
 *
 * [spoken] is what the TTS must say; [display] is the large on-screen answer.
 * Critical actions (money, time, counting, reminders, change) are computed by
 * deterministic code, never by a language model.
 */
data class AgentResult(
    val action: String,
    val spoken: String,
    val display: String = spoken,
    val status: String = "ok",
    val navigate: Destination? = null,
    val meta: Map<String, String> = emptyMap(),
) {
    fun withDisplay(text: String): AgentResult = copy(display = text)

    companion object {
        fun error(message: String, action: String = "error"): AgentResult =
            AgentResult(action = action, spoken = message, display = message, status = "error")
    }
}
