package com.juanvillota.eco.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** The shapes an agentic LLM turn can produce. */
internal sealed interface AgentAttempt {
    data class Skill(val id: String) : AgentAttempt
    data class Tool(val name: String, val arguments: Map<String, Any>) : AgentAttempt
    data class Answer(val text: String) : AgentAttempt
    data class Plain(val text: String) : AgentAttempt
    data object None : AgentAttempt
}

/**
 * Two-stage prompt and parser for the local model: first choose a skill, then
 * choose a tool inside it. The split keeps each prompt short enough for a small
 * on-device model and mirrors the skills shown in the Advanced screen.
 */
internal object AgentTooling {

    fun skillPrompt(text: String, nowIso: String): String = """
        Eres Eco, un agente de voz en español colombiano.
        Elige la skill correcta. Hora o fecha: asistente. Recordar, alarma o
        temporizador: recordatorios. Encender, apagar o flash: camara. Billetes
        o conteo: billetes. Efectivo, compras o saldo: billetera. Cuentas:
        calculadora. Ajustes o estado: sistema. Charla general: conversacion.
        Skills:
        ${AgentToolCatalog.skills.joinToString("\n") { "- ${it.id}: ${it.whenToUse}" }}
        Fecha y hora actuales: $nowIso.
        Devuelve SOLO JSON, sin markdown: {"skill":"id"}.
        Usuario: $text
    """.trimIndent()

    fun toolPrompt(text: String, skill: SkillSpec, nowIso: String): String {
        val tools = skill.tools.joinToString("\n") { tool ->
            val params = tool.parameters.joinToString(", ") { p ->
                "${p.name}:${p.type}" + if (p.required) "" else "?"
            }
            if (params.isEmpty()) {
                "- ${tool.name}: ${tool.description}"
            } else {
                "- ${tool.name} {$params}: ${tool.description}"
            }
        }
        return """
            Eres Eco. Skill ${skill.id}: ${skill.whenToUse}
            Herramientas:
            $tools
            Fecha y hora actuales: $nowIso.
            Elige una herramienta. Devuelve SOLO JSON, sin markdown:
            {"tool":"nombre","args":{...}}.
            No inventes datos.
            Usuario: $text
        """.trimIndent()
    }

    fun singleGrammar(): String {
        val choices = AgentToolCatalog.all.joinToString(" | ") { gbnfLiteral(it.name) }
        return """
            root ::= toolcall | answer
            toolcall ::= "{\"tool\":" space tool "," space "\"args\":" space object "}" space
            answer ::= "{\"answer\":" space string "}" space
            tool ::= $choices
            $JSON_GRAMMAR
        """.trimIndent()
    }

    fun skillGrammar(): String {
        val choices = AgentToolCatalog.skills.joinToString(" | ") { gbnfLiteral(it.id) }
        return """
            root ::= "{\"skill\":" space skill "}" space
            skill ::= $choices
            $JSON_GRAMMAR
        """.trimIndent()
    }

    fun toolGrammar(skill: SkillSpec): String {
        val choices = skill.tools.joinToString(" | ") { gbnfLiteral(it.name) }
        return """
            root ::= "{\"tool\":" space tool "," space "\"args\":" space object "}" space
            tool ::= $choices
            $JSON_GRAMMAR
        """.trimIndent()
    }

    private fun gbnfLiteral(value: String): String = "\"\\\"$value\\\"\""

    private val JSON_GRAMMAR = """
        value ::= object | array | string | number | ("true" | "false" | "null") space
        object ::= "{" space (string ":" space value ("," space string ":" space value)*)? "}" space
        array ::= "[" space (value ("," space value)*)? "]" space
        string ::= "\"" ([^"\\\x7F\x00-\x1F] | "\\" (["\\bfnrt] | "u" [0-9a-fA-F]{4}))* "\"" space
        number ::= ("-"? ([0-9] | [1-9] [0-9]{0,15})) ("." [0-9]+)? ([eE] [-+]? [0-9] [1-9]{0,15})? space
        space ::= | " " | "\n" [ \t]{0,20}
    """.trimIndent()

    fun parse(raw: String?): AgentAttempt {        val clean = raw?.trim().orEmpty()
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
        val skill = json.string("skill")?.trim().orEmpty()
        if (skill.isNotEmpty()) return AgentAttempt.Skill(skill)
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
