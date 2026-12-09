package com.juanvillota.eco.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ChatStoreTest {
    private val dirs = mutableListOf<File>()

    private fun dir(): File = newTempDir().also { dirs += it }

    @After
    fun tearDown() {
        dirs.forEach { cleanup(it) }
    }

    @Test
    fun everyCallIsItsOwnChatAndListIsNewestFirst() {
        val store = ChatStore(File(dir(), "chats.json"))
        val first = store.create("¿Qué hora es?", "Son las dos.", action = "time", source = "voice")
        val second = store.create("¿Qué billete tengo?", "Veinte mil.", action = "inspect_money")
        assertTrue(first.id != second.id)
        assertEquals(2, store.list().size)
        assertEquals(second.id, store.list().first().id)
        assertEquals("inspect_money", store.list().first().action)
        assertEquals("Son las dos.", store.get(first.id)?.messages?.last()?.content)
    }

    @Test
    fun appendContinuesTheSameChat() {
        val store = ChatStore(File(dir(), "chats.json"))
        val chat = store.create("¿Qué hora es?", "Son las dos.", action = "time")
        val same = store.append(chat.id, "¿Y la fecha?", "Hoy es martes.", action = "time")
        assertEquals(chat.id, same.id)
        assertEquals(4, same.messages.size)
        assertEquals(listOf("user", "assistant", "user", "assistant"), same.messages.map { it.role })
        assertEquals(4, store.get(chat.id)?.messages?.size)
    }

    @Test
    fun historyIsBoundedToFortyMessages() {
        val store = ChatStore(null as File?)
        val chat = store.create("inicio", "respuesta")
        repeat(24) { index ->
            store.append(chat.id, "pregunta $index", "respuesta $index")
        }
        val messages = store.get(chat.id)?.messages.orEmpty()
        assertEquals(ChatStore.MAX_MESSAGES, messages.size)
        assertEquals("respuesta 23", messages.last().content)
        assertEquals(1, store.count())
    }

    @Test
    fun findsTheLastAssistantAnswer() {
        val store = ChatStore(null as File?)
        assertTrue(store.lastAssistant().isEmpty())
        store.create("uno", "primera")
        store.create("dos", "segunda")
        assertEquals("segunda", store.lastAssistant())
    }

    @Test
    fun searchAndDeleteWork() {
        val store = ChatStore(File(dir(), "chats.json"))
        val taxi = store.create("Busca el taxi", "Anotado.", action = "expense_add")
        store.create("Pon una alarma", "Listo.", action = "reminder_set")
        assertEquals(1, store.list(query = "taxi").size)
        assertEquals(taxi.id, store.list(query = "taxi").first().id)
        assertTrue(store.delete(taxi.id))
        assertTrue(!store.delete(taxi.id))
        assertNull(store.get(taxi.id))
    }

    @Test
    fun persistsAcrossInstancesIncludingMeta() {
        val path = File(dir(), "chats.json")
        val store = ChatStore(path)
        val chat = store.create(
            "Pregunta",
            "Respuesta",
            action = "help",
            source = "text",
            meta = mapOf("latency_ms" to "12.5", "kind" to "recordatorio"),
        )
        val reloaded = ChatStore(path)
        assertEquals(1, reloaded.count())
        val loaded = reloaded.get(chat.id)
        assertNotNull(loaded)
        assertEquals("Pregunta", loaded?.title)
        assertEquals("12.5", loaded?.meta?.get("latency_ms"))
        assertEquals("recordatorio", loaded?.meta?.get("kind"))
        assertTrue(reloaded.exportJson().contains("Pregunta"))
        assertTrue(reloaded.exportCsv().contains("latency_ms") || reloaded.exportCsv().contains("Pregunta"))
    }

    @Test
    fun textIsBoundedAndWhitespaceCollapsed() {
        val store = ChatStore(null as File?)
        val chat = store.create("  hola \n mundo  ", " respuesta\n larga ", action = "x".repeat(200))
        assertEquals("hola mundo", chat.title)
        assertEquals("hola mundo", chat.messages[0].content)
        assertEquals(60, chat.action.length)
    }

    @Test
    fun corruptFileFallsBackToEmptyStore() {
        val path = File(dir(), "chats.json")
        path.writeText("{no es json", Charsets.UTF_8)
        val store = ChatStore(path)
        assertEquals(0, store.count())
        assertEquals(1, store.create("hola", "mundo").messages.size / 2)
    }
}
