package com.juanvillota.eco.core

import android.content.Context
import com.juanvillota.eco.contract.AgentResult
import com.juanvillota.eco.contract.CountUpdate
import com.juanvillota.eco.contract.LlmPort
import com.juanvillota.eco.contract.VisionPort

/**
 * Baseline stub replaced by the android-core lane. Preserve this constructor
 * shape so AppContainer keeps compiling in every worktree.
 */
class AgentEngine(
    context: Context,
    private val settings: SettingsStore,
    private val metrics: MetricsStore,
    private val chats: ChatStore,
    private val ledger: Ledger,
    private val reminders: ReminderStore,
    private val expenses: ExpenseStore,
    private val vision: VisionPort? = null,
    private val llm: LlmPort? = null,
) {
    suspend fun handle(text: String, source: String = "text"): AgentResult {
        val answer = when {
            text.contains("hora", ignoreCase = true) -> "Función en construcción."
            else -> "Todavía no puedo procesar esa orden."
        }
        chats.create(text, answer, action = "none", source = source)
        return AgentResult(action = "none", spoken = answer)
    }

    fun countSnapshot(): CountUpdate = ledger.snapshot()
    fun pendingReminders(): List<Reminder> = reminders.pending()
}
