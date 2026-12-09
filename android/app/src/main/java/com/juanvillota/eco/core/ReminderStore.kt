package com.juanvillota.eco.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Reminder(
    val id: Int,
    val text: String,
    val dueAt: Long,
    val kind: String,
)

class ReminderStore(context: Context) {
    private var nextId = 1
    private val items = MutableStateFlow<List<Reminder>>(emptyList())

    fun addAt(text: String, dueAt: Long, kind: String = "recordatorio"): Reminder {
        val reminder = Reminder(nextId++, text.trim().ifEmpty { "Recordatorio" }, dueAt, kind)
        items.value = items.value + reminder
        return reminder
    }

    fun addDelay(text: String, delaySeconds: Long, kind: String = "recordatorio"): Reminder =
        addAt(text, System.currentTimeMillis() + delaySeconds * 1_000, kind)

    fun due(now: Long = System.currentTimeMillis(), limit: Int = 5): List<Reminder> {
        val ready = items.value.filter { it.dueAt <= now }.sortedBy { it.dueAt }.take(limit)
        if (ready.isNotEmpty()) items.value = items.value - ready.toSet()
        return ready
    }

    fun pending(): List<Reminder> = items.value.sortedBy { it.dueAt }

    fun cancelMatching(query: String): List<Reminder> {
        val needle = query.lowercase().trim()
        if (needle.isEmpty()) return emptyList()
        val matches = items.value.filter { needle in it.text.lowercase() }
        items.value = items.value - matches.toSet()
        return matches
    }

    fun cancelId(reminderId: Int): Reminder? {
        val item = items.value.firstOrNull { it.id == reminderId } ?: return null
        items.value = items.value - item
        return item
    }

    fun rescheduleMatching(query: String, dueAt: Long): List<Reminder> {
        val needle = query.lowercase().trim()
        val matches = items.value.filter { needle.isEmpty() || needle in it.text.lowercase() }
        items.value = items.value.map {
            if (it in matches) it.copy(dueAt = dueAt) else it
        }
        return matches.map { it.copy(dueAt = dueAt) }
    }

    fun clear(): Int {
        val count = items.value.size
        items.value = emptyList()
        return count
    }
}
