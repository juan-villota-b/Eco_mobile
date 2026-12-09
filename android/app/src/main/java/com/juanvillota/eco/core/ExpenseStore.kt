package com.juanvillota.eco.core

import android.content.Context

data class Expense(
    val id: Int,
    val amount: Long,
    val concept: String,
    val at: Long,
)

class ExpenseStore(context: Context) {
    private val items = mutableListOf<Expense>()
    private var nextId = 1

    fun add(amount: Long, concept: String, now: Long = System.currentTimeMillis()): Expense {
        val expense = Expense(nextId++, amount, concept.trim().ifEmpty { "gasto" }, now)
        items += expense
        return expense
    }

    fun today(now: Long = System.currentTimeMillis()): List<Expense> =
        items.filter { sameDay(it.at, now) }

    fun all(): List<Expense> = items.toList()

    fun totalToday(now: Long = System.currentTimeMillis()): Long = today(now).sumOf { it.amount }

    fun total(): Long = items.sumOf { it.amount }

    fun clear(): Int {
        val count = items.size
        items.clear()
        return count
    }

    private fun sameDay(a: Long, b: Long): Boolean {
        val ca = java.util.Calendar.getInstance().apply { timeInMillis = a }
        val cb = java.util.Calendar.getInstance().apply { timeInMillis = b }
        return ca.get(java.util.Calendar.YEAR) == cb.get(java.util.Calendar.YEAR) &&
            ca.get(java.util.Calendar.DAY_OF_YEAR) == cb.get(java.util.Calendar.DAY_OF_YEAR)
    }
}
