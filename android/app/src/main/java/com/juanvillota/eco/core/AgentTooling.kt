package com.juanvillota.eco.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** The three shapes an agentic LLM turn can produce. */
internal sealed interface AgentAttempt {
    data class Tool(val name: String, val arguments: Map<String, Any>) : AgentAttempt
    data class Answer(val text: String) : AgentAttempt
    data class Plain(val text: String) : AgentAttempt
    data object None : AgentAttempt
}

/**
 * Prompt and parser for the tiny local model. The model is asked for a single
 * JSON object: either a tool call or a conversational answer. Plain text is
 * still accepted as an answer so a weaker model never breaks the app.
 */
internal object AgentTooling {

    fun prompt(text: String, nowIso: String): String = """
        Eres Eco, un asistente de voz en español colombiano.
        Tienes estas herramientas (nombre y argumentos):
        ${AgentToolCatalog.prompt()}
        Fecha y hora actuales: $nowIso.
        Usa una herramienta cuando la respuesta dependa de un dato exacto.
        Si es conversación, responde tú.
        Devuelve SOLO un objeto JSON, sin markdown:
        {"tool":"nombre","args":{...}} o {"answer":"frase corta"}.
        No inventes horas, montos, recordatorios ni conteos.
        Usuario: $text
    """.trimIndent()

    fun parse(raw: String?): AgentAttempt {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return AgentAttempt.None
        val objectText = extractObject(clean)
        if (objectText == null) {
            return if (clean.startsWith("{") || clean.startsWith("```")) {
                AgentAttempt.None
            } else {
                AgentAttempt.Plain(clean)
            }
        }
        val json = JsonSupport.parseObject(objectText) ?: return AgentAttempt.None
        val tool = json.string("tool")?.trim().orEmpty()
        if (tool.isNotEmpty()) {
            val args = json.obj("args")?.toKotlinMap().orEmpty()
            return AgentAttempt.Tool(tool, args)
        }
        val answer = json.string("answer")?.trim().orEmpty()
        if (answer.isNotEmpty()) return AgentAttempt.Answer(answer)
        return AgentAttempt.None
    }

    private fun extractObject(text: String): String? {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return text.substring(start, end + 1)
    }

    private fun JsonObject.toKotlinMap(): Map<String, Any> =
        entries.mapNotNull { (key, value) ->
            value.toKotlin()?.let { key to it }
        }.toMap()

    private fun JsonElement.toKotlin(): Any? = when (this) {
        is JsonPrimitive -> when {
            isString -> contentOrNull
            booleanOrNull != null -> booleanOrNull
            longOrNull != null -> longOrNull
            doubleOrNull != null -> doubleOrNull
            else -> contentOrNull
        }
        is JsonObject -> toKotlinMap()
        is JsonArray -> mapNotNull { it.toKotlin() }
        else -> null
    }
}
