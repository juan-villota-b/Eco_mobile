package com.juanvillota.eco.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LedgerTest {
    private val dirs = mutableListOf<File>()

    private fun dir(): File = newTempDir().also { dirs += it }

    @After
    fun tearDown() {
        dirs.forEach { cleanup(it) }
    }

    @Test
    fun countsOneBillPerPresentation() {
        val ledger = Ledger(null as File?)
        ledger.start()
        val first = ledger.observe(listOf(20_000), 100.0)
        assertEquals(20_000, first.added)
        assertEquals(20_000L, first.total)
        assertEquals(1, first.count)

        val same = ledger.observe(listOf(20_000), 100.4)
        assertNull(same.added)
        assertEquals(1, same.count)
    }

    @Test
    fun countsAgainAfterTheBillLeaves() {
        val ledger = Ledger(null as File?)
        ledger.start()
        ledger.observe(listOf(20_000), 100.0)
        ledger.observe(emptyList(), 101.2)
        val again = ledger.observe(listOf(20_000), 102.0)
        assertEquals(20_000, again.added)
        assertEquals(40_000L, again.total)
    }

    @Test
    fun countsDifferentBillWithoutLeaving() {
        val ledger = Ledger(null as File?)
        ledger.start()
        ledger.observe(listOf(20_000), 100.0)
        val change = ledger.observe(listOf(5_000), 101.5)
        assertEquals(5_000, change.added)
        assertEquals(25_000L, change.total)
        assertEquals(mapOf(20_000 to 1, 5_000 to 1), change.byDenomination)
    }

    @Test
    fun doesNotCountMultipleBillsAtOnce() {
        val ledger = Ledger(null as File?)
        ledger.start()
        val result = ledger.observe(listOf(5_000, 20_000), 100.0)
        assertNull(result.added)
        assertEquals(0, result.count)
    }

    @Test
    fun ignoresUnknownDenominations() {
        val ledger = Ledger(null as File?)
        ledger.start()
        val result = ledger.observe(listOf(3_000), 100.0)
        assertNull(result.added)
        assertEquals(0, result.count)
    }

    @Test
    fun undoResetAndPersistence() {
        val path = File(dir(), "ledger.json")
        val ledger = Ledger(path)
        ledger.start()
        ledger.observe(listOf(10_000), 100.0)
        ledger.observe(emptyList(), 401.0)
        ledger.observe(listOf(10_000), 402.0)
        assertEquals(20_000L, ledger.snapshot().total)

        val reloaded = Ledger(path)
        assertEquals(20_000L, reloaded.snapshot().total)

        val undo = reloaded.undo()
        assertEquals(10_000L, undo.total)
        val reset = reloaded.reset()
        assertEquals(0L, reset.total)
        assertEquals(0, reset.count)
    }

    @Test
    fun equalBillsCountAfterShortAbsence() {
        val ledger = Ledger(null as File?)
        ledger.start()
        ledger.observe(listOf(20_000), 100.0)
        ledger.observe(emptyList(), 100.7)
        val again = ledger.observe(listOf(20_000), 101.2)
        assertEquals(20_000, again.added)
        assertEquals(40_000L, again.total)
        assertEquals(2, again.count)
    }

    @Test
    fun manualCountAcceptsTheSameBillTwice() {
        val ledger = Ledger(null as File?)
        ledger.start()
        ledger.observe(listOf(10_000), 100.0)
        val first = ledger.addManual(10_000)
        assertEquals(10_000, first.added)
        assertEquals(20_000L, first.total)
        val second = ledger.addManual(10_000)
        assertEquals(30_000L, second.total)
        assertEquals(mapOf(10_000 to 3), second.byDenomination)
        ledger.stop()
        assertNull(ledger.addManual(10_000).added)
    }

    @Test
    fun observingOutsideCountingDoesNothing() {
        val ledger = Ledger(null as File?)
        val result = ledger.observe(listOf(20_000), 100.0)
        assertNull(result.added)
        assertEquals(0, result.count)
        assertTrue(!result.counting)
    }

    @Test
    fun corruptFileFallsBackToEmptyLedger() {
        val path = File(dir(), "ledger.json")
        path.writeText("{esto no es json", Charsets.UTF_8)
        val ledger = Ledger(path)
        assertEquals(0, ledger.snapshot().count)
        ledger.start()
        assertEquals(0L, ledger.snapshot().total)
    }
}
