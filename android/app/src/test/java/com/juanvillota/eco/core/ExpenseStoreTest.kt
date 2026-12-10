package com.juanvillota.eco.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExpenseStoreTest {
    private val dirs = mutableListOf<File>()

    private fun dir(): File = newTempDir().also { dirs += it }

    @After
    fun tearDown() {
        dirs.forEach { cleanup(it) }
    }

    private val dayOne = localMillis(2026, 12, 8, 10, 0)
    private val dayTwo = localMillis(2026, 12, 9, 9, 0)

    @Test
    fun tracksTodayAndTotal() {
        val store = ExpenseStore(File(dir(), "expenses.json"))
        store.add(20_000L, "taxi", now = dayOne)
        store.add(15_000L, "almuerzo", now = dayOne)
        store.add(5_000L, "café", now = dayTwo)
        assertEquals(listOf("taxi", "almuerzo"), store.today(dayOne).map { it.concept })
        assertEquals(35_000L, store.totalToday(dayOne))
        assertEquals(5_000L, store.totalToday(dayTwo))
        assertEquals(40_000L, store.total())
    }

    @Test
    fun persistsExpensesAndIds() {
        val path = File(dir(), "expenses.json")
        val store = ExpenseStore(path)
        val first = store.add(12_000L, "mercado", now = dayOne)
        val reloaded = ExpenseStore(path)
        assertEquals(1, reloaded.all().size)
        assertEquals(first.id, reloaded.all().first().id)
        val second = reloaded.add(8_000L, "pan", now = dayOne)
        assertEquals(first.id + 1, second.id)
    }

    @Test
    fun emptyConceptBecomesGastoAndClearRemovesAll() {
        val store = ExpenseStore(null as File?)
        val item = store.add(1_000L, "   ", now = dayOne)
        assertEquals("gasto", item.concept)
        assertEquals(1, store.clear())
        assertTrue(store.all().isEmpty())
        assertEquals(0L, store.total())
    }

    @Test
    fun corruptFileFallsBackToEmptyStore() {
        val path = File(dir(), "expenses.json")
        path.writeText("[", Charsets.UTF_8)
        val store = ExpenseStore(path)
        assertTrue(store.all().isEmpty())
        assertEquals(1, store.add(1_000L, "algo", now = dayOne).id)
    }

    @Test
    fun walletTracksOpeningCashSpentAndRemaining() {
        val path = File(dir(), "expenses.json")
        val store = ExpenseStore(path)
        assertEquals(0L, store.cashSummary(dayOne).openingCash)
        store.openCash(100_000L, now = dayOne)
        store.add(20_000L, "taxi", now = dayOne)
        store.add(15_000L, "almuerzo", now = dayOne)
        val summary = store.cashSummary(dayOne)
        assertEquals(100_000L, summary.openingCash)
        assertEquals(35_000L, summary.spent)
        assertEquals(65_000L, summary.remaining)
        assertEquals(2, summary.purchases)

        val reloaded = ExpenseStore(path)
        assertEquals(65_000L, reloaded.cashSummary(dayOne).remaining)
        reloaded.resetCash(dayOne)
        val reset = reloaded.cashSummary(dayOne)
        assertEquals(0L, reset.openingCash)
        assertEquals(0L, reset.spent)
        assertTrue(reloaded.today(dayOne).isEmpty())
    }

    @Test
    fun oldOpeningDoesNotLeakIntoTheNextDay() {
        val store = ExpenseStore(null as File?)
        store.openCash(50_000L, now = dayOne)
        store.add(10_000L, "pan", now = dayOne)
        val nextDay = store.cashSummary(dayTwo)
        assertEquals(0L, nextDay.openingCash)
        assertEquals(0L, nextDay.remaining)
        assertEquals(0L, nextDay.spent)
    }

    @Test
    fun recordsWalletMovementsWithCountedBills() {
        val path = File(dir(), "expenses.json")
        val store = ExpenseStore(path)
        store.openCash(
            100_000L,
            now = dayOne,
            source = ExpenseStore.SOURCE_COUNT,
            bills = mapOf(50_000 to 2),
        )
        store.addCash(
            20_000L,
            now = dayOne,
            source = ExpenseStore.SOURCE_COUNT,
            bills = mapOf(20_000 to 1),
        )
        val history = store.walletHistory()
        assertEquals(listOf("open", "add"), history.map { it.kind })
        assertEquals(100_000L, history[0].balanceAfter)
        assertEquals(120_000L, history[1].balanceAfter)
        assertEquals(mapOf(50_000 to 2), history[0].bills)
        assertEquals(120_000L, store.cashSummary(dayOne).openingCash)

        val reloaded = ExpenseStore(path)
        assertEquals(2, reloaded.walletHistory().size)
        assertEquals(120_000L, reloaded.cashSummary(dayOne).openingCash)
    }

    @Test
    fun resetKeepsTheWalletHistory() {
        val store = ExpenseStore(null as File?)
        store.openCash(50_000L, now = dayOne)
        store.resetCash(dayOne)
        val last = store.walletHistory().last()
        assertEquals("reset", last.kind)
        assertEquals(0L, last.balanceAfter)
    }
}
