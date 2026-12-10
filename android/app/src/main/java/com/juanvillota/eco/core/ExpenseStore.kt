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

/** Cash-on-hand picture for the current day. */
data class CashSummary(
    val openingCash: Long,
    val spent: Long,
    val remaining: Long,
    val purchases: Int,
    val openedAt: Long,
)

/** One movement that changed the cash kept in the wallet. */
data class WalletMovement(
    val id: Int,
    val at: Long,
    val kind: String,
    val amount: Long,
    val balanceAfter: Long,
    val source: String,
    val bills: Map<Int, Int> = emptyMap(),
)

/** Persistent expense log used by the deterministic agent. */
class ExpenseStore(path: File?) {
    constructor(context: Context) : this(File(context.filesDir, "eco/expenses.json"))

    private val lock = Any()
    private val items = ArrayList<Expense>()
    private val walletMovements = ArrayList<WalletMovement>()
    private var nextId = 1
    private var nextWalletId = 1
    private var openingCash = 0L
    private var openingAt = 0L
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

    /** Opens the day with the cash the person has in their pocket. */
    fun openCash(
        cash: Long,
        now: Long = System.currentTimeMillis(),
        source: String = SOURCE_MANUAL,
        bills: Map<Int, Int> = emptyMap(),
    ): CashSummary = synchronized(lock) {
        val previous = openingCash
        openingCash = cash.coerceAtLeast(0L)
        openingAt = now
        if (openingCash > 0L) {
            recordMovement("open", openingCash - previous, source, bills, now)
        }
        save()
        summaryLocked(now)
    }

    /** Adds cash to the wallet, opening it first when needed. */
    fun addCash(
        amount: Long,
        now: Long = System.currentTimeMillis(),
        source: String = SOURCE_MANUAL,
        bills: Map<Int, Int> = emptyMap(),
    ): CashSummary = synchronized(lock) {
        val value = amount.coerceAtLeast(0L)
        if (value == 0L) return@synchronized summaryLocked(now)
        val openedToday = openingAt > 0L && sameDay(openingAt, now)
        if (openedToday) {
            openingCash += value
            recordMovement("add", value, source, bills, now)
        } else {
            openingCash = value
            openingAt = now
            recordMovement("open", value, source, bills, now)
        }
        save()
        summaryLocked(now)
    }

    fun cashSummary(now: Long = System.currentTimeMillis()): CashSummary = synchronized(lock) {
        summaryLocked(now)
    }

    /** Recent wallet openings, additions and resets, oldest first. */
    fun walletHistory(limit: Int = 20): List<WalletMovement> = synchronized(lock) {
        if (limit <= 0) emptyList() else walletMovements.takeLast(limit)
    }

    fun resetCash(now: Long = System.currentTimeMillis()): CashSummary = synchronized(lock) {
        val previous = openingCash
        val wasOpen = openingAt > 0L
        openingCash = 0L
        openingAt = 0L
        items.removeAll { sameDay(it.at, now) }
        if (wasOpen) {
            recordMovement("reset", -previous, SOURCE_MANUAL, emptyMap(), now)
        }
        save()
        summaryLocked(now)
    }

    private fun summaryLocked(now: Long): CashSummary {
        val spent = items.filter { sameDay(it.at, now) }.sumOf { it.amount }
        val openedToday = openingAt > 0L && sameDay(openingAt, now)
        val cash = if (openedToday) openingCash else 0L
        return CashSummary(
            openingCash = cash,
            spent = spent,
            remaining = if (openedToday) cash - spent else 0L,
            purchases = items.count { sameDay(it.at, now) },
            openedAt = if (openedToday) openingAt else 0L,
        )
    }

    private fun sameDay(at: Long, now: Long): Boolean {
        val zone = ZoneId.systemDefault()
        return Instant.ofEpochMilli(at).atZone(zone).toLocalDate() ==
            Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    }

    fun clear(): Int = synchronized(lock) {
        val count = items.size
        items.clear()
        walletMovements.clear()
        save()
        count
    }

    private fun recordMovement(
        kind: String,
        amount: Long,
        source: String,
        bills: Map<Int, Int>,
        now: Long,
    ) {
        val cleanBills = bills
            .filterValues { it > 0 }
            .toSortedMap(compareByDescending { it })
        walletMovements += WalletMovement(
            id = nextWalletId++,
            at = now,
            kind = kind,
            amount = amount,
            balanceAfter = openingCash,
            source = source,
            bills = cleanBills,
        )
        if (walletMovements.size > MAX_WALLET_MOVEMENTS) {
            val trimmed = walletMovements.takeLast(MAX_WALLET_MOVEMENTS)
            walletMovements.clear()
            walletMovements.addAll(trimmed)
        }
    }

    private fun load() {
        val payload = JsonSupport.parseObject(JsonSupport.readText(path)) ?: return
        openingCash = payload.long("opening_cash") ?: 0L
        openingAt = payload.long("opening_at") ?: 0L
        val raw = payload.array("expenses")
        if (raw != null) {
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
        val rawMovements = payload.array("wallet_movements")
        if (rawMovements != null) {
            val loaded = ArrayList<WalletMovement>()
            for (element in rawMovements) {
                val item = element as? JsonObject ?: continue
                val id = item.int("id") ?: continue
                val at = item.long("at") ?: continue
                val kind = item.string("kind") ?: "open"
                val amount = item.long("amount") ?: 0L
                val balance = item.long("balance_after") ?: 0L
                val source = item.string("source") ?: SOURCE_MANUAL
                val bills = LinkedHashMap<Int, Int>()
                item.obj("bills")?.forEach { (key, value) ->
                    val denomination = key.toIntOrNull() ?: return@forEach
                    val count = JsonSupport.toAny(value)?.toString()?.toIntOrNull() ?: 0
                    if (denomination > 0 && count > 0) bills[denomination] = count
                }
                loaded += WalletMovement(id, at, kind, amount, balance, source, bills)
            }
            walletMovements.clear()
            walletMovements.addAll(loaded.sortedBy { it.id })
            nextWalletId = (walletMovements.maxOfOrNull { it.id } ?: 0) + 1
        }
    }

    private fun save() {
        if (path == null) return
        val payload = JsonSupport.objOf(
            "opening_cash" to openingCash,
            "opening_at" to openingAt,
            "expenses" to items.map {
                JsonSupport.objOf(
                    "id" to it.id,
                    "amount" to it.amount,
                    "concept" to it.concept,
                    "at" to it.at,
                )
            },
            "wallet_movements" to walletMovements.map {
                JsonSupport.objOf(
                    "id" to it.id,
                    "at" to it.at,
                    "kind" to it.kind,
                    "amount" to it.amount,
                    "balance_after" to it.balanceAfter,
                    "source" to it.source,
                    "bills" to it.bills,
                )
            },
        )
        JsonSupport.writeText(path, JsonSupport.encode(payload))
    }

    companion object {
        const val MAX_ITEMS: Int = 5_000
        const val MAX_WALLET_MOVEMENTS: Int = 200
        const val SOURCE_MANUAL: String = "manual"
        const val SOURCE_COUNT: String = "count"
    }
}
