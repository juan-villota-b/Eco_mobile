package com.juanvillota.eco.core

import android.content.Context
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.util.UUID

data class ChatMessage(
    val role: String,
    val content: String,
    val at: Long,
)

data class ChatRecord(
    val id: String,
    val createdAt: Long,
    val updatedAt: Long,
    val title: String,
    val source: String,
    val action: String,
    val status: String,
    val messages: List<ChatMessage>,
    val meta: Map<String, String> = emptyMap(),
) {
    fun preview(limit: Int = 160): String =
        TextSupport.preview(messages.lastOrNull()?.content.orEmpty(), limit)
}

/**
 * One chat per agent call, stored locally for review and evaluation.
 *
 * Every call creates its own chat with the user's question and the assistant's
 * answer. A chat can be continued explicitly through [append], but nothing is
 * merged silently. History is bounded so the JSON file stays small.
 */
class ChatStore(path: File?) {
    constructor(context: Context) : this(File(context.filesDir, "eco/chats.json"))

    private val lock = Any()
    private val chats = ArrayList<ChatRecord>()
    private val path: File? = path

    init {
        load()
    }

    fun create(
        userText: String,
        answer: String,
        action: String = "none",
        source: String = "text",
        status: String = "ok",
        meta: Map<String, String> = emptyMap(),
        now: Long = System.currentTimeMillis(),
    ): ChatRecord = synchronized(lock) {
        val question = TextSupport.clean(userText, MAX_TEXT)
        val response = TextSupport.clean(answer, MAX_TEXT)
        val record = ChatRecord(
            id = UUID.randomUUID().toString().replace("-", "").take(12),
            createdAt = now,
            updatedAt = now,
            title = TextSupport.preview(question, 90).ifEmpty { "Llamada" },
            source = TextSupport.clean(source, 40).ifEmpty { "text" },
            action = TextSupport.clean(action, 60).ifEmpty { "none" },
            status = TextSupport.clean(status, 20).ifEmpty { "ok" },
            messages = listOf(
                ChatMessage("user", question, now),
                ChatMessage("assistant", response, now),
            ),
            meta = sanitizeMeta(meta),
        )
        chats += record
        if (chats.size > MAX_CHATS) {
            val trimmed = chats.takeLast(MAX_CHATS)
            chats.clear()
            chats.addAll(trimmed)
        }
        save()
        record
    }

    fun append(
        chatId: String?,
        userText: String,
        answer: String,
        action: String = "none",
        source: String = "text",
        status: String = "ok",
        meta: Map<String, String> = emptyMap(),
        now: Long = System.currentTimeMillis(),
    ): ChatRecord {
        if (chatId.isNullOrBlank()) {
            return create(userText, answer, action, source, status, meta, now)
        }
        synchronized(lock) {
            val index = chats.indexOfFirst { it.id == chatId }
            if (index < 0) {
                // Cannot call create() while holding the lock; fall through after.
            } else {
                val existing = chats[index]
                val question = ChatMessage("user", TextSupport.clean(userText, MAX_TEXT), now)
                val response = ChatMessage("assistant", TextSupport.clean(answer, MAX_TEXT), now)
                val messages = (existing.messages + question + response).takeLast(MAX_MESSAGES)
                val updated = existing.copy(
                    updatedAt = now,
                    action = TextSupport.clean(action, 60).ifEmpty { existing.action },
                    status = TextSupport.clean(status, 20).ifEmpty { existing.status },
                    messages = messages,
                    meta = existing.meta + sanitizeMeta(meta),
                )
                chats[index] = updated
                save()
                return updated
            }
        }
        return create(userText, answer, action, source, status, meta, now)
    }

    fun list(
        query: String = "",
        limit: Int = 100,
        offset: Int = 0,
    ): List<ChatRecord> = synchronized(lock) {
        val needle = TextSupport.collapse(query.lowercase())
        val safeLimit = limit.coerceIn(1, 500)
        val safeOffset = offset.coerceAtLeast(0)
        var items = chats.asReversed().toList()
        if (needle.isNotEmpty()) {
            items = items.filter { chat ->
                needle in chat.title.lowercase() ||
                    needle in chat.messages.joinToString(" ") { it.content.lowercase() }
            }
        }
        items.drop(safeOffset).take(safeLimit)
    }

    fun get(id: String): ChatRecord? = synchronized(lock) {
        chats.firstOrNull { it.id == id }
    }

    fun messages(id: String): List<ChatMessage> = synchronized(lock) {
        chats.firstOrNull { it.id == id }?.messages?.toList() ?: emptyList()
    }

    fun lastAssistant(): String = synchronized(lock) {
        chats.lastOrNull()?.messages?.lastOrNull { it.role == "assistant" }?.content.orEmpty()
    }

    fun delete(id: String): Boolean = synchronized(lock) {
        val removed = chats.removeAll { it.id == id }
        if (removed) save()
        removed
    }

    fun clear(): Int = synchronized(lock) {
        val count = chats.size
        chats.clear()
        save()
        count
    }

    fun count(): Int = synchronized(lock) { chats.size }

    fun exportJson(): String = synchronized(lock) {
        JsonSupport.encode(
            JsonSupport.objOf("chats" to chats.asReversed().map { recordToJson(it) }),
            prettyPrint = true,
        )
    }

    fun exportCsv(): String = synchronized(lock) {
        val builder = StringBuilder()
        builder.append(
            "id,created_at,source,action,status,title,user_text,assistant_text\n",
        )
        for (chat in chats.asReversed()) {
            val user = chat.messages.firstOrNull { it.role == "user" }?.content.orEmpty()
            val answer = chat.messages.firstOrNull { it.role == "assistant" }?.content.orEmpty()
            builder.append(
                listOf(
                    chat.id,
                    chat.createdAt.toString(),
                    chat.source,
                    chat.action,
                    chat.status,
                    chat.title,
                    user,
                    answer,
                ).joinToString(",") { csvField(it) },
            )
            builder.append('\n')
        }
        builder.toString()
    }

    private fun recordToJson(chat: ChatRecord): JsonObject = JsonSupport.objOf(
        "id" to chat.id,
        "created_at" to chat.createdAt,
        "updated_at" to chat.updatedAt,
        "title" to chat.title,
        "source" to chat.source,
        "action" to chat.action,
        "status" to chat.status,
        "meta" to chat.meta,
        "messages" to chat.messages.map {
            JsonSupport.objOf("role" to it.role, "content" to it.content, "at" to it.at)
        },
    )

    private fun sanitizeMeta(meta: Map<String, String>): Map<String, String> {
        if (meta.isEmpty()) return emptyMap()
        val clean = LinkedHashMap<String, String>()
        for ((key, value) in meta) {
            if (key.isBlank() || key.length > 40) continue
            clean[key] = value.take(500)
            if (clean.size >= 30) break
        }
        return clean
    }

    private fun csvField(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }

    private fun load() {
        val payload = JsonSupport.parseObject(JsonSupport.readText(path)) ?: return
        val raw = payload.array("chats") ?: return
        val loaded = ArrayList<ChatRecord>()
        for (element in raw) {
            val item = element as? JsonObject ?: continue
            val id = item.string("id")?.take(40).orEmpty()
            if (id.isEmpty()) continue
            val rawMessages = item.array("messages") ?: continue
            val messages = ArrayList<ChatMessage>()
            for (messageElement in rawMessages) {
                val message = messageElement as? JsonObject ?: continue
                val role = if (message.string("role") == "user") "user" else "assistant"
                val content = TextSupport.clean(message.string("content").orEmpty(), MAX_TEXT)
                val at = message.long("at") ?: item.long("created_at") ?: 0L
                messages += ChatMessage(role, content, at)
            }
            if (messages.isEmpty()) continue
            val createdAt = item.long("created_at") ?: 0L
            loaded += ChatRecord(
                id = id,
                createdAt = createdAt,
                updatedAt = item.long("updated_at") ?: createdAt,
                title = TextSupport.clean(item.string("title") ?: "Llamada", 120),
                source = TextSupport.clean(item.string("source") ?: "text", 40),
                action = TextSupport.clean(item.string("action") ?: "none", 60),
                status = TextSupport.clean(item.string("status") ?: "ok", 20),
                messages = messages.takeLast(MAX_MESSAGES),
                meta = loadMeta(item.obj("meta")),
            )
        }
        chats.clear()
        chats.addAll(loaded.takeLast(MAX_CHATS))
    }

    private fun loadMeta(meta: JsonObject?): Map<String, String> {
        if (meta == null) return emptyMap()
        val clean = LinkedHashMap<String, String>()
        for ((key, element) in meta) {
            if (key.length > 40) continue
            val value = JsonSupport.toAny(element)?.toString()?.take(500) ?: continue
            clean[key] = value
            if (clean.size >= 30) break
        }
        return clean
    }

    private fun save() {
        if (path == null) return
        val payload = JsonSupport.objOf(
            "chats" to chats.map { recordToJson(it) },
            "updated_at" to System.currentTimeMillis(),
        )
        JsonSupport.writeText(path, JsonSupport.encode(payload))
    }

    companion object {
        const val MAX_CHATS: Int = 1_000
        const val MAX_MESSAGES: Int = 40
        const val MAX_TEXT: Int = 8_000
    }
}
