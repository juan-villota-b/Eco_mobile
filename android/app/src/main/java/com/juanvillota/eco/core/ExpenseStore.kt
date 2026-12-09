package com.juanvillota.eco.core

import android.content.Context
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.time.Instant
import java.time.ZoneId

/** One expense in Colombian pesos. */
data class Expense(
    val id: Int,
    val amount: Long,
    val concept: String,
    val at: Long,
)

/** Persistent expense log used by the deterministic agent. */
class ExpenseStore(path: File?) {
    constructor(context: Context) : this(File(context.filesDir, "eco/expenses.json"))

    private val lock = Any()
    private val items = ArrayList<Expense>()
    private var nextId = 1
    private val path: File? = path

    init {
        load()
    }

    fun add(
        amount: Long,
        concept: String,
        now: Long = System.currentTimeMillis(),
    ): Expense = synchronized(lock) {
        val expense = Expense(
            id = nextId++,
            amount = amount,
            concept = TextSupport.collapse(concept).ifEmpty { "gasto" }.take(120),
            at = now,
        )
        items += expense
        if (items.size > MAX_ITEMS) {
            val trimmed = items.takeLast(MAX_ITEMS)
            items.clear()
            items.addAll(trimmed)
        }
        save()
        expense
    }

    fun today(now: Long = System.currentTimeMillis()): List<Expense> = synchronized(lock) {
        val day = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
        items.filter {
            Instant.ofEpochMilli(it.at).atZone(ZoneId.systemDefault()).toLocalDate() == day
        }
    }

    fun all(): List<Expense> = synchronized(lock) { items.toList() }

    fun totalToday(now: Long = System.currentTimeMillis()): Long = today(now).sumOf { it.amount }

    fun total(): Long = synchronized(lock) { items.sumOf { it.amount } }

    fun clear(): Int = synchronized(lock) {
        val count = items.size
        items.clear()
        save()
        count
    }

    private fun load() {
        val payload = JsonSupport.parseObject(JsonSupport.readText(path)) ?: return
        val raw = payload.array("expenses") ?: return
        val loaded = ArrayList<Expense>()
        for (element in raw) {
            val item = element as? JsonObject ?: continue
            val id = item.int("id") ?: continue
            val amount = item.long("amount") ?: continue
            val concept = item.string("concept")?.trim().orEmpty()
            val at = item.long("at") ?: 0L
            if (id <= 0 || concept.isEmpty()) continue
            loaded += Expense(id, amount, concept.take(120), at)
        }
        items.clear()
        items.addAll(loaded.sortedBy { it.id })
        nextId = (items.maxOfOrNull { it.id } ?: 0) + 1
    }

    private fun save() {
        if (path == null) return
        val payload = JsonSupport.objOf(
            "expenses" to items.map {
                JsonSupport.objOf(
                    "id" to it.id,
                    "amount" to it.amount,
                    "concept" to it.concept,
                    "at" to it.at,
                )
            },
        )
        JsonSupport.writeText(path, JsonSupport.encode(payload))
    }

    companion object {
        const val MAX_ITEMS: Int = 5_000
    }
}
