package com.juanvillota.eco.core

import android.content.Context

data class ChatRecord(
    val id: String,
    val createdAt: Long,
    val updatedAt: Long,
    val title: String,
    val source: String,
    val action: String,
    val status: String,
    val messages: List<ChatMessage>,
)

data class ChatMessage(val role: String, val content: String, val at: Long)

class ChatStore(context: Context) {
    private val items = mutableListOf<ChatRecord>()

    fun create(
        userText: String,
        answer: String,
        action: String = "none",
        source: String = "text",
        status: String = "ok",
    ): ChatRecord {
        val now = System.currentTimeMillis()
        val record = ChatRecord(
            id = java.util.UUID.randomUUID().toString().take(12),
            createdAt = now,
            updatedAt = now,
            title = userText.take(90),
            source = source,
            action = action,
            status = status,
            messages = listOf(
                ChatMessage("user", userText, now),
                ChatMessage("assistant", answer, now),
            ),
        )
        items += record
        return record
    }

    fun list(limit: Int = 100): List<ChatRecord> = items.reversed().take(limit)
    fun get(id: String): ChatRecord? = items.firstOrNull { it.id == id }
    fun lastAssistant(): String =
        items.lastOrNull()?.messages?.lastOrNull { it.role == "assistant" }?.content.orEmpty()
}
