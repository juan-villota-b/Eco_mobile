package com.juanvillota.eco.core

import android.content.Context
import kotlinx.serialization.json.JsonObject
import java.io.File

/** One pending reminder, alarm or timer. */
data class Reminder(
    val id: Int,
    val text: String,
    val dueAt: Long,
    val kind: String,
)

/**
 * Persistent reminders, alarms and timers.
 *
 * Deadlines are epoch milliseconds so the ViewModel can schedule an
 * AlarmManager immediately. [due] delivers and removes in one atomic step, so a
 * reminder is never spoken twice.
 */
class ReminderStore(path: File?) {
    constructor(context: Context) : this(File(context.filesDir, "eco/reminders.json"))

    private val lock = Any()
    private val items = ArrayList<Reminder>()
    private var nextId = 1
    private val path: File? = path

    init {
        load()
    }

    fun addAt(text: String, dueAt: Long, kind: String = KIND_REMINDER): Reminder =
        synchronized(lock) {
            val reminder = Reminder(
                id = nextId++,
                text = TextSupport.collapse(text).ifEmpty { "Recordatorio" },
                dueAt = dueAt,
                kind = sanitizeKind(kind),
            )
            items += reminder
            save()
            reminder
        }

    fun addDelay(
        text: String,
        delaySeconds: Long,
        kind: String = KIND_REMINDER,
        now: Long = System.currentTimeMillis(),
    ): Reminder = addDelay(text, delaySeconds.toDouble(), kind, now)

    fun addDelay(
        text: String,
        delaySeconds: Double,
        kind: String = KIND_REMINDER,
        now: Long = System.currentTimeMillis(),
    ): Reminder = addAt(text, now + (maxOf(1.0, delaySeconds) * 1_000.0).toLong(), kind)

    fun due(now: Long = System.currentTimeMillis(), limit: Int = 5): List<Reminder> =
        synchronized(lock) {
            val ready = items
                .filter { it.dueAt <= now }
                .sortedBy { it.dueAt }
                .take(limit)
            if (ready.isNotEmpty()) {
                val delivered = ready.map { it.id }.toSet()
                items.removeAll { it.id in delivered }
                save()
            }
            ready
        }

    fun pending(): List<Reminder> = synchronized(lock) {
        items.sortedWith(compareBy({ it.dueAt }, { it.id }))
    }

    fun cancelMatching(query: String): List<Reminder> = synchronized(lock) {
        val needle = TextSupport.collapse(query.lowercase())
        if (needle.isEmpty()) return@synchronized emptyList()
        val matches = items.filter { needle in it.text.lowercase() }
        if (matches.isNotEmpty()) {
            val removed = matches.map { it.id }.toSet()
            items.removeAll { it.id in removed }
            save()
        }
        matches
    }

    fun cancelId(reminderId: Int): Reminder? = synchronized(lock) {
        val found = items.firstOrNull { it.id == reminderId } ?: return@synchronized null
        items.removeAll { it.id == reminderId }
        save()
        found
    }

    fun rescheduleMatching(
        query: String,
        dueAt: Long,
        kind: String? = null,
    ): List<Reminder> = synchronized(lock) {
        val needle = TextSupport.collapse(query.lowercase())
        val matches = items.filter {
            (needle.isEmpty() || needle in it.text.lowercase()) &&
                (kind == null || it.kind == kind)
        }
        if (matches.isEmpty()) return@synchronized emptyList()
        val matchedIds = matches.map { it.id }.toSet()
        val updated = ArrayList<Reminder>(items.size)
        val moved = ArrayList<Reminder>(matches.size)
        for (item in items) {
            if (item.id in matchedIds) {
                val copy = item.copy(dueAt = dueAt)
                updated += copy
                moved += copy
            } else {
                updated += item
            }
        }
        items.clear()
        items.addAll(updated)
        save()
        moved
    }

    fun clear(): Int = synchronized(lock) {
        val count = items.size
        items.clear()
        save()
        count
    }

    private fun sanitizeKind(kind: String): String =
        if (kind in REMINDER_KINDS) kind else KIND_REMINDER

    private fun load() {
        val payload = JsonSupport.parseObject(JsonSupport.readText(path)) ?: return
        val raw = payload.array("reminders") ?: return
        val loaded = ArrayList<Reminder>()
        for (element in raw) {
            val item = element as? JsonObject ?: continue
            val id = item.int("id") ?: continue
            val text = item.string("text")?.trim().orEmpty()
            val dueAt = item.long("due_at") ?: continue
            if (id <= 0 || text.isEmpty()) continue
            loaded += Reminder(
                id = id,
                text = text.take(500),
                dueAt = dueAt,
                kind = sanitizeKind(item.string("kind") ?: KIND_REMINDER),
            )
        }
        items.clear()
        items.addAll(loaded.sortedBy { it.id })
        nextId = (items.maxOfOrNull { it.id } ?: 0) + 1
    }

    private fun save() {
        if (path == null) return
        val payload = JsonSupport.objOf(
            "reminders" to items.map {
                JsonSupport.objOf(
                    "id" to it.id,
                    "text" to it.text,
                    "due_at" to it.dueAt,
                    "kind" to it.kind,
                )
            },
        )
        JsonSupport.writeText(path, JsonSupport.encode(payload))
    }

    companion object {
        const val KIND_REMINDER: String = "recordatorio"
        const val KIND_ALARM: String = "alarma"
        const val KIND_TIMER: String = "temporizador"
        val REMINDER_KINDS: Set<String> = setOf(KIND_REMINDER, KIND_ALARM, KIND_TIMER)
    }
}
