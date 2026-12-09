package com.juanvillota.eco.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReminderStoreTest {
    private val dirs = mutableListOf<File>()

    private fun dir(): File = newTempDir().also { dirs += it }

    @After
    fun tearDown() {
        dirs.forEach { cleanup(it) }
    }

    @Test
    fun deliversEachReminderOnce() {
        val store = ReminderStore(File(dir(), "reminders.json"))
        store.addDelay("tomar agua", 60L, now = 1_000L)
        assertEquals("tomar agua", store.pending().first().text)
        assertTrue(store.due(now = 30_000L).isEmpty())
        val ready = store.due(now = 61_061L)
        assertEquals(listOf("tomar agua"), ready.map { it.text })
        assertTrue(store.due(now = 61_062L).isEmpty())
    }

    @Test
    fun persistsRemindersAndKeepsStableIds() {
        val path = File(dir(), "reminders.json")
        val store = ReminderStore(path)
        val first = store.addDelay("llamar", 120L, now = 1_000L)
        val reloaded = ReminderStore(path)
        assertEquals(listOf("llamar"), reloaded.pending().map { it.text })
        assertEquals(first.id, reloaded.pending().first().id)
        val second = reloaded.addAt("comer", 5_000L)
        assertEquals(first.id + 1, second.id)
        assertEquals(2, reloaded.clear())
        assertTrue(reloaded.pending().isEmpty())
    }

    @Test
    fun rescheduleMatchingFiltersByKind() {
        val store = ReminderStore(null as File?)
        store.addAt("tomar agua", 1_000L, kind = ReminderStore.KIND_REMINDER)
        store.addAt("llamar", 1_000L, kind = ReminderStore.KIND_ALARM)
        val moved = store.rescheduleMatching("", 2_000L, ReminderStore.KIND_ALARM)
        assertEquals(1, moved.size)
        assertEquals(ReminderStore.KIND_ALARM, moved[0].kind)
        assertEquals(2_000L, moved[0].dueAt)
        assertEquals(2_000L, store.pending().first { it.kind == ReminderStore.KIND_ALARM }.dueAt)
    }

    @Test
    fun cancelsByTextAndById() {
        val store = ReminderStore(null as File?)
        val water = store.addAt("tomar agua", 1_000L)
        val call = store.addAt("llamar a mamá", 2_000L)
        val removed = store.cancelMatching("agua")
        assertEquals(listOf("tomar agua"), removed.map { it.text })
        assertEquals(listOf("llamar a mamá"), store.pending().map { it.text })
        val byId = store.cancelId(call.id)
        assertEquals(call.id, byId?.id)
        assertEquals(null, store.cancelId(water.id))
        assertTrue(store.pending().isEmpty())
    }

    @Test
    fun invalidKindFallsBackToReminder() {
        val store = ReminderStore(null as File?)
        val item = store.addAt("algo", 1_000L, kind = "otro")
        assertEquals(ReminderStore.KIND_REMINDER, item.kind)
    }

    @Test
    fun pendingIsSortedByDueDate() {
        val store = ReminderStore(null as File?)
        store.addAt("tercero", 3_000L)
        store.addAt("primero", 1_000L)
        store.addAt("segundo", 2_000L)
        assertEquals(listOf("primero", "segundo", "tercero"), store.pending().map { it.text })
    }

    @Test
    fun corruptFileFallsBackToEmptyStore() {
        val path = File(dir(), "reminders.json")
        path.writeText("no-json", Charsets.UTF_8)
        val store = ReminderStore(path)
        assertTrue(store.pending().isEmpty())
        assertEquals(1, store.addAt("algo", 1_000L).id)
    }
}
