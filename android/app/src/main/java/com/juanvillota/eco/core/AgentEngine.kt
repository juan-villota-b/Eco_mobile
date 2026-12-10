package com.juanvillota.eco.core

import android.content.Context
import com.juanvillota.eco.contract.AgentResult
import com.juanvillota.eco.contract.CountUpdate
import com.juanvillota.eco.contract.Destination
import com.juanvillota.eco.contract.VisionPort
import com.juanvillota.eco.contract.VisionResult
import com.juanvillota.eco.nlu.IntentRouter
import com.juanvillota.eco.platform.OllamaChat
import com.juanvillota.eco.platform.OnlineTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToLong

/**
 * Deterministic Spanish agent for Eco.
 *
 * The local text intent router selects the tool; money, time, counting,
 * reminders, change and navigation are executed by the deterministic methods
 * in this class. There is no LLM in the agent path.
 */
private data class PendingIntent(
    val tool: String,
    val question: String,
    val originalText: String,
    val awaiting: String,
    val createdAt: Long,
    val slots: Map<String, Any> = emptyMap(),
    val confidence: Float? = null,
)

/** A wallet opening built from a bill count that still needs confirmation. */
private data class WalletCountFlow(
    val expected: Long?,
    val startedAt: Long,
)

class AgentEngine(
    private val appContext: Context?,
    private val settings: SettingsStore,
    private val metrics: MetricsStore,
    private val chats: ChatStore,
    private val ledger: Ledger,
    private val reminders: ReminderStore,
    private val expenses: ExpenseStore,
    private val vision: VisionPort? = null,
    private val intentRouter: IntentRouter? = null,
    @Suppress("UNUSED_PARAMETER") private val tts: Any? = null,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    /** Constructor without an Android Context, used by JVM tests. */
    constructor(
        settings: SettingsStore,
        metrics: MetricsStore,
        chats: ChatStore,
        ledger: Ledger,
        reminders: ReminderStore,
        expenses: ExpenseStore,
        vision: VisionPort? = null,
        intentRouter: IntentRouter? = null,
        clock: () -> Long = { System.currentTimeMillis() },
    ) : this(
        null,
        settings,
        metrics,
        chats,
        ledger,
        reminders,
        expenses,
        vision,
        intentRouter,
        null,
        clock,
    )

    private var traceTool: String? = null
    private var traceInput: String = ""
    private var traceConfidence: Float? = null
    private var traceRoute: String = ""
    private var traceArguments: Map<String, String> = emptyMap()
    private var pending: PendingIntent? = null
    private var walletCount: WalletCountFlow? = null
    private val deliveredNews = LinkedHashSet<String>()
    private val ollama = OllamaChat()

    suspend fun handle(text: String, source: String = "text"): AgentResult {
        val started = System.nanoTime()
        val clean = text.trim()
        val now = clock()
        resetTrace()
        val pendingResult = if (clean.isEmpty()) {
            null
        } else {
            try {
                resolvePending(clean, now)
            } catch (_: Exception) {
                null
            }
        }
        val result = try {
            when {
                clean.isEmpty() -> AgentResult(
                    action = "none",
                    spoken = "No escuché una orden. Dime, por ejemplo: ¿qué hora es?",
                )
                pendingResult != null -> finalizeTrace(pendingResult, now)
                else -> {
                    val clauses = ClauseSplitter.split(clean)
                    if (clauses.size > 1) {
                        val results = ArrayList<AgentResult>(clauses.size)
                        for (clause in clauses) {
                            val one = executeTurn(clause, source, now)
                            results += one
                            if (one.action == "clarify" || one.status == "error") break
                        }
                        combineMulti(results, clauses, now)
                    } else {
                        executeTurn(clean, source, now)
                    }
                }
            }
        } catch (_: Exception) {
            AgentResult.error(
                "No pude completar esa orden. Intenta de nuevo con una frase corta.",
            )
        }
        val elapsed = (System.nanoTime() - started) / 1_000_000.0
        record(result, clean, source, elapsed)
        return result
    }

    private fun resetTrace() {
        traceTool = null
        traceInput = ""
        traceConfidence = null
        traceRoute = ""
        traceArguments = emptyMap()
    }

    private suspend fun executeTurn(clean: String, source: String, now: Long): AgentResult {
        resetTrace()
        val result = try {
            resolvePending(clean, now) ?: dispatch(clean, source, now)
        } catch (_: Exception) {
            AgentResult.error(
                "No pude completar esa orden. Intenta de nuevo con una frase corta.",
            )
        }
        return finalizeTrace(result, now)
    }

    private fun finalizeTrace(result: AgentResult, now: Long): AgentResult {
        var finalResult = result.withToolName()
        val tool = traceTool ?: return finalResult
        finalResult = finalResult.copy(meta = finalResult.meta + ("tool" to tool))
        ToolTraceStore.record(
            ToolTrace(
                tool = tool,
                input = traceInput,
                output = finalResult.spoken,
                confidence = traceConfidence,
                route = traceRoute,
                arguments = traceArguments,
                at = now,
            ),
        )
        return finalResult
    }

    private fun combineMulti(
        results: List<AgentResult>,
        clauses: List<String>,
        now: Long,
    ): AgentResult {
        val spoken = results
            .map { it.spoken }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")
            .ifBlank { "No pude completar las órdenes." }
        val tools = results
            .mapNotNull { it.meta["tool"] ?: it.action.takeIf { action -> action !in setOf("none", "chat", "clarify") } }
            .distinct()
        val meta = mapOf(
            "tool" to "multi",
            "tools" to tools.joinToString("+"),
        )
        ToolTraceStore.record(
            ToolTrace(
                tool = "multi",
                input = clauses.joinToString(" | "),
                output = spoken,
                confidence = null,
                route = "multi",
                arguments = mapOf("tools" to tools.joinToString("+")),
                at = now,
            ),
        )
        return AgentResult(
            action = "multi",
            spoken = spoken,
            status = if (results.any { it.status == "error" }) "error" else "ok",
            meta = meta,
        )
    }

    fun countSnapshot(): CountUpdate = ledger.snapshot()

    /** True while a bill count will become a wallet opening. */
    fun walletCountActive(): Boolean = walletCount != null

    fun pendingReminders(): List<Reminder> = reminders.pending()

    private suspend fun resolvePending(text: String, now: Long): AgentResult? {
        val p = pending ?: return null
        val timeout = if (p.awaiting == "wallet_confirm") 600_000L else 180_000L
        if (now - p.createdAt > timeout) {
            pending = null
            if (p.awaiting == "wallet_confirm") walletCount = null
            return null
        }
        val folded = TextSupport.foldLower(text)
        if (p.awaiting == "wallet_confirm") {
            if (isWalletRetry(folded)) {
                pending = null
                return walletRecount(now)
            }
            if (isAffirmative(folded)) {
                pending = null
                return walletConfirm(now)
            }
            if (isNegative(folded)) {
                pending = null
                walletCount = null
                return AgentResult(
                    "wallet_confirm",
                    "Listo, no abro la billetera. El conteo queda guardado; " +
                        "di reintenta para volver a contar.",
                )
            }
            pending = null
            return null
        }
        if (p.awaiting == "confirm") {
            if (isAffirmative(folded)) {
                pending = null
                return performPending(p, "", now)
            }
            if (isNegative(folded)) {
                pending = null
                return AgentResult("chat", "Listo, no lo hago.")
            }
            pending = null
            return null
        }
        val parsed = parsePendingSlot(p.awaiting, text, now)
        if (parsed != null) {
            pending = null
            return performPending(p.copy(slots = p.slots + parsed), text, now)
        }
        pending = null
        return null
    }

    private fun isAffirmative(folded: String): Boolean =
        Regex("""\b(si|claro|dale|hazlo|correcto|afirmativo|ok|okay|bueno|listo)\b""")
            .containsMatchIn(folded) && !Regex("""\bno\b""").containsMatchIn(folded)

    private fun isNegative(folded: String): Boolean =
        Regex("""\b(no|nop|nel|dejalo|cancela|olvidalo|olvidalo)\b""").containsMatchIn(folded)

    private fun isWalletRetry(folded: String): Boolean =
        Regex(
            """\b(reintenta|reintentar|repite|repetir|vuelve a contar|otra vez|de nuevo""" +
                """|reinicia|reiniciar)\b""",
        ).containsMatchIn(folded)

    private suspend fun performPending(
        p: PendingIntent,
        answerText: String,
        now: Long,
    ): AgentResult? {
        traceTool = p.tool
        traceConfidence = p.confidence
        traceArguments = p.slots.mapValues { it.value.toString() }
        traceInput = "texto: " + p.originalText +
            if (answerText.isBlank()) "" else "\nrespuesta: " + answerText
        traceRoute = p.tool
        val combined = (p.originalText + " " + answerText).trim()
        if (p.awaiting == "confirm") {
            val route = resolveRoute(p.originalText, now)
            if (route != null && route.action in actionsFor(p.tool)) {
                traceArguments = route.arguments.mapValues { it.value.toString() }
                traceRoute = route.action
                return execute(route, p.originalText, "router", now)
            }
            return executeTool(p.tool, p.slots, p.originalText, now)
        }
        return when (p.awaiting) {
            "city" -> weatherAnswer("clima en $answerText")
            "news" -> newsAnswer("noticias de $answerText")
            "action" -> volumeControl(answerText)
            "screen" -> executeTool(
                "open",
                mapOf("screen" to (screenFromText(answerText) ?: "now")),
                combined,
                now,
            )
            "time" -> executeTool(
                "reminder",
                p.slots + mapOf("text" to cleanPendingReminderText(p.originalText)),
                combined,
                now,
            )
            else -> executeTool(p.tool, p.slots, combined, now)
        }
    }

    private fun cleanPendingReminderText(text: String): String {
        var clean = text.replace(
            Regex(
                """\b(recuérdame|recuerdame|recuérdamelo|recuerdamelo|avísame|avisame""" +
                    """|recordatorio|alarma|temporizador|ponme|pon|por favor)\b""",
                RegexOption.IGNORE_CASE,
            ),
            " ",
        )
        clean = clean.replace(
            Regex("""\b(en|dentro de)\s+\d+\s*(minutos?|horas?)\b""", RegexOption.IGNORE_CASE),
            " ",
        )
        return TextSupport.trimPunctuation(TextSupport.collapse(clean)).ifBlank { "Recordatorio" }
    }

    private fun parsePendingSlot(awaiting: String, text: String, now: Long): Map<String, Any>? {
        val folded = TextSupport.foldLower(text)
        return when (awaiting) {
            "amount" -> SpanishNumbers.amounts(text, 1L).firstOrNull()
                ?.let { mapOf("amount" to it) }
            "cash" -> SpanishNumbers.amounts(text, 1L).firstOrNull()
                ?.let { mapOf("cash" to it) }
            "time" -> {
                val minutes = Regex("""(\d+)\s*(minuto|minutos)""")
                    .find(folded)?.groupValues?.get(1)?.toLongOrNull()
                if (minutes != null) {
                    mapOf("minutes" to minutes)
                } else {
                    SpanishTime.parseWhen(text, now)?.let { mapOf("at" to it.dueAt) }
                }
            }
            "change" -> {
                val values = SpanishNumbers.amounts(text, 1L)
                if (values.size >= 2) mapOf("paid" to values[0], "price" to values[1]) else null
            }
            "city" -> text.trim().takeIf { it.length in 3..30 }?.let { mapOf("city" to it) }
            "screen" -> screenFromText(text)?.let { mapOf("screen" to it) }
            "memory_field" -> mapOf("field" to memoryField(text))
            "action" -> volumeAction(text)?.let { mapOf("action" to it) }
            "on" -> onOff(emptyMap(), text)?.let { mapOf("on" to it) }
            else -> null
        }
    }

    private fun screenFromText(text: String): String? {
        val folded = TextSupport.foldLower(text)
        return when {
            "avanzado" in folded || "avanzada" in folded -> "advanced"
            "chat" in folded || "historial" in folded -> "chats"
            "metrica" in folded -> "metrics"
            "ajuste" in folded || "configuracion" in folded -> "settings"
            "ayuda" in folded -> "help"
            "inicio" in folded || "ahora" in folded -> "now"
            else -> null
        }
    }

    private fun awaitingFor(tool: String): String = when (tool) {
        "expense_add" -> "amount"
        "wallet_open" -> "cash"
        "reminder", "reminder_clock" -> "time"
        "change" -> "change"
        "weather" -> "city"
        "news" -> "news"
        "open" -> "screen"
        "memory" -> "memory_field"
        "volume_control" -> "action"
        "torch", "hands_free" -> "on"
        else -> "confirm"
    }

    private suspend fun dispatch(text: String, source: String, now: Long): AgentResult {
        val decision = intentRouter?.route(text)
        val walletRoute = resolveRoute(text, now)
        if (walletRoute != null && walletRoute.action in DIRECT_ROUTE_ACTIONS) {
            traceTool = toolNameForAction(walletRoute.action)
            traceArguments = walletRoute.arguments.mapValues { it.value.toString() }
            traceInput = "texto: " + text + "\nargs: " + traceArguments
            traceRoute = walletRoute.action
            return execute(walletRoute, text, "router", now)
        }
        if (decision != null) {
            if (shouldUseLlm(text) && walletRoute == null &&
                (decision.chat || (decision.tool == null && decision.needsClarification))
            ) {
                return llmAnswer(text)
            }
            if (decision.tool != null && !decision.needsClarification) {
                val route = walletRoute
                traceTool = decision.tool
                traceConfidence = decision.confidence
                traceArguments = (route?.arguments ?: emptyMap())
                    .mapValues { it.value.toString() }
                traceInput = "texto: " + text + "\nargs: " + traceArguments
                traceRoute = route?.action ?: decision.tool
                if (route != null && route.action in actionsFor(decision.tool)) {
                    return execute(route, text, "router", now)
                }
                traceArguments = detectedArguments(decision.tool, text)
                traceInput = "texto: " + text + "\nargs: " + traceArguments
                val result = executeTool(decision.tool, emptyMap(), text, now)
                if (result != null) {
                    if (result.action == "none") {
                        pending = PendingIntent(
                            tool = decision.tool,
                            question = result.spoken,
                            originalText = text,
                            awaiting = awaitingFor(decision.tool),
                            createdAt = now,
                            confidence = decision.confidence,
                        )
                    }
                    return result
                }
                pending = PendingIntent(
                    tool = decision.tool,
                    question = clarificationFor(decision.tool),
                    originalText = text,
                    awaiting = awaitingFor(decision.tool),
                    createdAt = now,
                    confidence = decision.confidence,
                )
                return AgentResult("clarify", clarificationFor(decision.tool))
            }
            if (decision.chat) return conversation(text)
            if (decision.needsClarification) {
                val tool = decision.tool ?: decision.top.firstOrNull()?.first
                    ?.takeIf { it != "chat" && it != "unknown" }
                val question = clarificationFor(decision.top.firstOrNull()?.first)
                if (tool != null) {
                    pending = PendingIntent(
                        tool = tool,
                        question = question,
                        originalText = text,
                        awaiting = awaitingFor(tool),
                        createdAt = now,
                        confidence = decision.confidence,
                    )
                }
                return AgentResult("clarify", question)
            }
        }
        val route = walletRoute
        if (route != null) {
            traceTool = toolNameForAction(route.action)
            traceArguments = route.arguments.mapValues { it.value.toString() }
            traceInput = "texto: " + text + "\nargs: " + traceArguments
            traceRoute = route.action
            return execute(route, text, "router", now)
        }
        if (shouldUseLlm(text)) return llmAnswer(text)
        return conversation(text)
    }

    private fun shouldUseLlm(text: String): Boolean {
        val current = settings.snapshot()
        if (!current.llmEnabled) return false
        if (current.llmBaseUrl.isBlank() || current.llmModel.isBlank()) return false
        return Regex("""\beco\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)
    }

    private suspend fun llmAnswer(text: String): AgentResult {
        val current = settings.snapshot()
        val history = chats.list(limit = 1)
            .firstOrNull()
            ?.let { chat ->
                chats.messages(chat.id)
                    .takeLast(6)
                    .map { it.role to it.content }
            }
            .orEmpty()
        val messages = buildList {
            add(
                "system" to (
                    "Eres Eco, un asistente local para una persona con baja visión. " +
                        "Responde en español colombiano, en máximo dos frases, sin Markdown. " +
                        "No inventes datos de dinero, hora, conteo ni recordatorios."
                    ),
            )
            addAll(history)
            add("user" to text)
        }
        val answer = ollama.chat(current.llmBaseUrl, current.llmModel, messages)
            ?.trim()
            .orEmpty()
        return if (answer.isEmpty()) {
            conversation(text)
        } else {
            AgentResult("chat", answer, meta = mapOf("tool" to "ollama"))
        }
    }

    private fun memoryField(text: String): String {
        val folded = TextSupport.foldLower(text)
        return when {
            "gast" in folded || "compra" in folded || "compr" in folded -> "last_expense"
            "respuesta" in folded || "respondiste" in folded ||
                "contestaste" in folded || "dijiste" in folded -> "last_answer"
            "resumen" in folded || "hablamos" in folded || "quedamos" in folded ||
                "conversacion" in folded -> "summary"
            else -> "last_user"
        }
    }

    private fun memoryAnswer(
        arguments: Map<String, Any>,
        text: String,
        now: Long,
    ): AgentResult {
        val field = (arguments["field"] as? String) ?: memoryField(text)
        val answer = when (field) {
            "last_answer" -> {
                val previous = chats.lastAssistant().trim()
                if (previous.isEmpty()) {
                    "Todavía no tengo una respuesta anterior para recordar."
                } else {
                    "Mi última respuesta fue: $previous"
                }
            }
            "last_expense" -> {
                val expense = expenses.today(now).lastOrNull()
                if (expense == null) {
                    "Hoy no has anotado ningún gasto."
                } else {
                    "El último gasto fue ${SpanishNumbers.amountToWords(expense.amount)} en ${expense.concept}."
                }
            }
            "summary" -> {
                val recent = chats.list(limit = 3)
                if (recent.isEmpty()) {
                    "Todavía no tenemos una conversación para resumir."
                } else {
                    "Esto es lo último que hablamos: " +
                        recent.joinToString("; ") { it.title } + "."
                }
            }
            else -> {
                val chat = chats.list(limit = 1).firstOrNull()
                val question = chat?.messages?.lastOrNull { it.role == "user" }?.content
                if (question.isNullOrBlank()) {
                    "Todavía no me has preguntado nada."
                } else {
                    "Lo último que me preguntaste fue: $question"
                }
            }
        }
        return AgentResult("memory", answer, meta = mapOf("field" to field))
    }

    private fun detectedArguments(tool: String, text: String): Map<String, String> {
        val folded = TextSupport.foldLower(text)
        return when (tool) {
            "weather" -> weatherCity(text)?.let { mapOf("ciudad" to it) } ?: emptyMap()
            "news" -> buildMap {
                newsTopic(text)?.let { put("tema", it) }
                put("cantidad", newsCount(text).toString())
            }
            "volume_control" -> volumeAction(text)?.let { mapOf("accion" to it) } ?: emptyMap()
            "torch", "hands_free" -> onOff(emptyMap(), text)
                ?.let { mapOf("on" to it.toString()) } ?: emptyMap()
            "memory" -> mapOf("field" to memoryField(text))
            "open" -> when {
                "avanzado" in folded || "avanzada" in folded -> mapOf("screen" to "advanced")
                "chats" in folded || "historial" in folded -> mapOf("screen" to "chats")
                "metricas" in folded -> mapOf("screen" to "metrics")
                "ajustes" in folded || "configuracion" in folded -> mapOf("screen" to "settings")
                "ayuda" in folded -> mapOf("screen" to "help")
                else -> mapOf("screen" to "now")
            }
            else -> emptyMap()
        }
    }

    private fun weatherCity(text: String): String? =
        Regex("""\ben\s+([a-záéíóúñ ]{3,30})$""", RegexOption.IGNORE_CASE)
            .find(text.trim())?.groupValues?.get(1)?.trim()

    private fun newsTopic(text: String): String? {
        val folded = TextSupport.foldLower(text)
        return when {
            "deporte" in folded -> "deportes"
            "tecnolog" in folded -> "tecnología"
            "colombia" in folded -> "colombia"
            else -> null
        }
    }

    private fun volumeAction(text: String): String? {
        val folded = TextSupport.foldLower(text)
        return when {
            "quita el silencio" in folded || "desactiva el silencio" in folded -> "unmute"
            "silencio" in folded || "silencia" in folded -> "mute"
            "sube" in folded || "mas volumen" in folded || "más volumen" in folded -> "up"
            "baja" in folded || "menos volumen" in folded -> "down"
            else -> null
        }
    }

    private fun clarificationFor(tool: String?): String = when (tool) {
        "time_now" -> "¿Quieres la hora o la fecha?"
        "help" -> "¿Quieres que te diga qué puedo hacer?"
        "memory" -> "¿Qué quieres recordar: la última pregunta, la última respuesta, el último gasto o un resumen?"
        "open" -> "¿A qué pantalla quieres ir?"
        "repeat_last" -> "¿Quieres que repita la última respuesta?"
        "volume_control" -> "¿Subo, bajo o silencio el volumen?"
        "battery_status" -> "¿Quieres saber la batería?"
        "system_status" -> "¿Quieres el estado del sistema?"
        "weather" -> "¿Para qué ciudad quieres el clima?"
        "news" -> "¿Cuántas noticias quieres y de qué tema?"
        "reminder" -> "¿Qué quieres recordar y en cuánto tiempo?"
        "reminder_clock" -> "¿A qué hora quieres el recordatorio?"
        "reminder_list" -> "¿Quieres ver tus recordatorios?"
        "reminder_cancel" -> "¿Cuál recordatorio quieres cancelar?"
        "torch" -> "¿Prendo o apago la linterna?"
        "hands_free" -> "¿Activo o desactivo manos libres?"
        "inspect_money" -> "¿Quieres que identifique el billete?"
        "count_start" -> "¿Quieres empezar a contar billetes?"
        "count_add" -> "¿Agrego este billete al conteo?"
        "count_stop" -> "¿Termino el conteo?"
        "count_total" -> "¿Quieres el total del conteo?"
        "wallet_open" -> "¿Con cuánto efectivo empiezas, o quieres contar los billetes?"
        "expense_add" -> "¿Cuánto gastaste y en qué?"
        "expense_total" -> "¿Quieres el total de gastos de hoy?"
        "expense_list" -> "¿Quieres la lista de compras de hoy?"
        "wallet_summary" -> "¿Quieres saber cuánto te queda?"
        "wallet_reset" -> "¿Seguro que borro la billetera de hoy?"
        "math" -> "¿Qué operación quieres hacer?"
        "percent" -> "¿Qué porcentaje quieres calcular?"
        "change" -> "¿Con cuánto pagaste y cuánto vale?"
        else -> "No entendí. ¿Puedes decirlo de otra forma?"
    }

    private fun toolNameForAction(action: String): String = when {
        action == "time" || action == "time_until" -> "time_now"
        action == "calc_sum" || action == "calc_math" -> "math"
        action == "calc_percent" -> "percent"
        action == "calc_change" -> "change"
        action == "reminder_set" -> "reminder"
        action == "reminder_list" -> "reminder_list"
        action == "reminder_cancel" || action == "reminder_cancel_last" ||
            action == "reminder_clear" || action == "reminder_reschedule" -> "reminder_cancel"
        action == "expense_add" -> "expense_add"
        action == "expense_total" -> "expense_total"
        action == "expense_list" -> "expense_list"
        action == "wallet_history" -> "wallet_summary"
        action == "wallet_count" || action == "wallet_add" ||
            action == "wallet_recount" || action == "wallet_confirm" -> "wallet_open"
        action.startsWith("wallet_") -> action
        action == "count_start" || action == "ledger_reset" -> "count_start"
        action == "count_add" || action == "count_continue" ||
            action == "ledger_undo" -> "count_add"
        action == "count_stop" -> "count_stop"
        action == "count_total" -> "count_total"
        action == "inspect_money" -> "inspect_money"
        action == "torch_on" || action == "torch_off" -> "torch"
        action == "camera_start" || action == "camera_stop" -> "camera"
        action.startsWith("hands_free_") -> "hands_free"
        action.startsWith("view_") -> "open"
        action == "help" -> "help"
        action == "memory" -> "memory"
        action == "repeat_last" -> "repeat_last"
        action == "system_status" -> "system_status"
        else -> action
    }

    private fun actionsFor(tool: String): Set<String> = when (tool) {
        "time_now" -> setOf("time", "time_until")
        "math" -> setOf("calc_sum", "calc_math")
        "percent" -> setOf("calc_percent")
        "change" -> setOf("calc_change")
        "reminder", "reminder_clock" -> setOf("reminder_set")
        "reminder_list" -> setOf("reminder_list")
        "reminder_cancel" -> setOf(
            "reminder_cancel", "reminder_cancel_last", "reminder_clear", "reminder_reschedule",
        )
        "expense_add" -> setOf("expense_add")
        "expense_total" -> setOf("expense_total")
        "expense_list" -> setOf("expense_list")
        "wallet_open" -> setOf(
            "wallet_open", "wallet_add", "wallet_count", "wallet_recount", "wallet_history",
        )
        "wallet_summary" -> setOf("wallet_summary", "wallet_history")
        "wallet_reset" -> setOf("wallet_reset")
        "count_start" -> setOf("count_start", "ledger_reset")
        "count_add" -> setOf("count_add", "count_continue", "ledger_undo")
        "count_stop" -> setOf("count_stop")
        "count_total" -> setOf("count_total")
        "inspect_money" -> setOf("inspect_money")
        "system_status" -> setOf("system_status")
        "torch" -> setOf("torch_on", "torch_off")
        "hands_free" -> setOf("hands_free_start", "hands_free_stop")
        "open" -> setOf(
            "view_now", "view_advanced", "view_chats",
            "view_metrics", "view_settings", "view_help",
        )
        "help" -> setOf("help")
        "memory" -> setOf("memory")
        "repeat_last" -> setOf("repeat_last")
        "battery_status", "volume_control", "weather", "news" -> emptySet()
        else -> emptySet()
    }



    private suspend fun executeTool(
        name: String,
        arguments: Map<String, Any>,
        text: String,
        now: Long,
    ): AgentResult? {
        val tool = name.trim().lowercase()
        val route = when (tool) {
            "time_now", "time" -> AgentRoute(
                "time",
                mapOf("scope" to ((arguments["scope"] as? String) ?: "time")),
            )
            "math" -> mathRoute(arguments) ?: return null
            "percent" -> AgentRoute(
                "calc_percent",
                mapOf(
                    "base" to (number(arguments["base"]) ?: return null),
                    "rate" to (number(arguments["rate"]) ?: return null),
                ),
            )
            "change" -> AgentRoute(
                "calc_change",
                mapOf(
                    "paid" to (number(arguments["paid"]) ?: return null),
                    "price" to (number(arguments["price"]) ?: return null),
                ),
            )
            "reminder" -> reminderRoute(arguments, now) ?: return null
            "reminder_clock" -> reminderClockRoute(arguments, now) ?: return null
            "reminder_list" -> AgentRoute("reminder_list")
            "reminder_cancel" -> AgentRoute(
                "reminder_cancel",
                mapOf("query" to ((arguments["query"] as? String).orEmpty())),
            )
            "expense_add" -> {
                val amount = number(arguments["amount"]) ?: return null
                AgentRoute(
                    "expense_add",
                    mapOf(
                        "amount" to amount,
                        "concept" to ((arguments["concept"] as? String) ?: "gasto"),
                    ),
                )
            }
            "expense_total" -> AgentRoute("expense_total")
            "wallet_open" -> {
                val cash = number(arguments["cash"]) ?: return null
                AgentRoute("wallet_open", mapOf("cash" to cash))
            }
            "wallet_summary" -> AgentRoute("wallet_summary")
            "wallet_reset" -> AgentRoute("wallet_reset")
            "count_start" -> AgentRoute("count_start")
            "count_stop" -> AgentRoute("count_stop")
            "count_total" -> AgentRoute("count_total")
            "count_add" -> AgentRoute("count_add")
            "inspect_money" -> AgentRoute(
                "inspect_money",
                mapOf("expected" to ((arguments["expected"] as? String).orEmpty())),
            )
            "system_status" -> AgentRoute("system_status")
            "torch" -> {
                val on = onOff(arguments, text)
                    ?: return AgentResult("none", "¿Prendo o apago la linterna?")
                AgentRoute(if (on) "torch_on" else "torch_off")
            }
            "hands_free" -> {
                val on = onOff(arguments, text)
                    ?: return AgentResult("none", "¿Activo o desactivo manos libres?")
                AgentRoute(if (on) "hands_free_start" else "hands_free_stop")
            }
            "open" -> when ((arguments["screen"] as? String)?.lowercase()) {
                "advanced" -> AgentRoute("view_advanced")
                "now" -> AgentRoute("view_now")
                "chats" -> AgentRoute("view_chats")
                "metrics" -> AgentRoute("view_metrics")
                "settings" -> AgentRoute("view_settings")
                "help" -> AgentRoute("view_help")
                else -> return null
            }
            "help" -> AgentRoute("help")
            "expense_list" -> AgentRoute("expense_list")
            "repeat_last" -> return repeatLast()
            "battery_status" -> return batteryStatus()
            "volume_control" -> return volumeControl(text)
            "weather" -> return weatherAnswer(text)
            "news" -> return newsAnswer(text)
            "memory" -> return memoryAnswer(emptyMap(), text, now)
            else -> return null
        }
        val result = execute(route, text, "router", now)
        return result.copy(meta = result.meta + ("tool" to name))
    }

    private fun onOff(arguments: Map<String, Any>, text: String): Boolean? {
        (arguments["on"] as? Boolean)?.let { return it }
        val folded = TextSupport.foldLower(text)
        return when {
            Regex("""\b(prende|prender|enciende|encender|activa|activar|abre|abrir)\b""")
                .containsMatchIn(folded) -> true
            Regex("""\b(apaga|apagar|desactiva|desactivar|quita|quitar|cierra|cerrar|deten|detener)\b""")
                .containsMatchIn(folded) -> false
            else -> null
        }
    }

    private fun mathRoute(arguments: Map<String, Any>): AgentRoute? {
        val left = number(arguments["left"]) ?: return null
        val right = number(arguments["right"]) ?: return null
        val operator = (arguments["operator"] as? String)?.lowercase() ?: "add"
        return when (operator) {
            "add", "sum", "plus" -> AgentRoute("calc_sum", mapOf("amounts" to listOf(left, right)))
            "sub", "minus", "rest" -> AgentRoute(
                "calc_math",
                mapOf("left" to left, "right" to right, "operator" to "sub"),
            )
            "mul", "times", "por" -> AgentRoute(
                "calc_math",
                mapOf("left" to left, "right" to right, "operator" to "mul"),
            )
            "div", "entre" -> AgentRoute(
                "calc_math",
                mapOf("left" to left, "right" to right, "operator" to "div"),
            )
            else -> null
        }
    }

    private fun reminderRoute(arguments: Map<String, Any>, now: Long): AgentRoute? {
        val dueAt = number(arguments["at"])
            ?: number(arguments["minutes"])?.takeIf { it > 0 }?.let { minutes ->
                now + minutes * 60_000L
            }
            ?: return null
        val text = (arguments["text"] as? String)?.trim().orEmpty().ifEmpty { "Recordatorio" }
        val kind = (arguments["kind"] as? String) ?: ReminderStore.KIND_REMINDER
        return AgentRoute(
            "reminder_set",
            mapOf("due_at" to dueAt, "text" to text, "kind" to kind),
        )
    }

    private fun reminderClockRoute(arguments: Map<String, Any>, now: Long): AgentRoute? {
        val hour = number(arguments["hour"])?.toInt() ?: return null
        val minute = number(arguments["minute"])?.toInt() ?: 0
        if (hour !in 0..23 || minute !in 0..59) return null
        val offset = number(arguments["day_offset"])?.toInt() ?: 0
        val zone = java.time.ZoneId.systemDefault()
        var due = java.time.Instant.ofEpochMilli(now)
            .atZone(zone)
            .toLocalDate()
            .plusDays(offset.toLong())
            .atTime(java.time.LocalTime.of(hour, minute))
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
        if (due <= now) due += 86_400_000L
        val text = (arguments["text"] as? String)?.trim().orEmpty().ifEmpty { "Recordatorio" }
        val kind = (arguments["kind"] as? String) ?: ReminderStore.KIND_REMINDER
        return AgentRoute(
            "reminder_set",
            mapOf("due_at" to due, "text" to text, "kind" to kind),
        )
    }

    private fun number(value: Any?): Long? = when (value) {
        is Number -> value.toLong()
        is String -> value.trim().replace(".", "").replace(",", "").toLongOrNull()
            ?: value.trim().replace(",", ".").toDoubleOrNull()?.toLong()
        else -> null
    }

    private fun AgentResult.withToolName(): AgentResult {
        if (meta["tool"] != null) return this
        val tool = when {
            action == "time" || action == "time_until" -> "system_time"
            action.startsWith("calc_") -> "calculator"
            action.startsWith("reminder_") -> "reminder"
            action.startsWith("expense_") -> "wallet"
            action.startsWith("wallet_") -> "wallet"
            action.startsWith("count_") || action.startsWith("ledger_") -> "counter"
            action == "inspect_money" -> "vision"
            action.startsWith("torch_") -> "torch"
            action == "camera_start" || action == "camera_stop" -> "camera"
            action == "system_status" -> "system_status"
            else -> null
        } ?: return this
        return copy(meta = meta + ("tool" to tool))
    }

    private fun resolveRoute(text: String, now: Long): AgentRoute? {
        var route = AgentRouter.route(text, now)
        if (!ledger.snapshot().counting) return route

        if (route?.action == "count_stop" && AgentRouter.isCountQuestion(text)) {
            route = null
        }
        if (route != null && route.action in COUNT_KEEP_ACTIONS) return route

        when (AgentRouter.classifyCountIntent(text)) {
            "stop" -> return AgentRoute("count_stop")
            "continue" -> return AgentRoute("count_continue")
        }
        return route
    }

    private suspend fun execute(
        route: AgentRoute,
        text: String,
        source: String,
        now: Long,
    ): AgentResult {
        val arguments = route.arguments
        return when (route.action) {
            "memory" -> memoryAnswer(arguments, text, now)
            "repeat_last" -> repeatLast()
            "count_start" -> {
                ledger.start()
                AgentResult(
                    "count_start",
                    "Modo conteo activado. Conteo en cero. Muestra un billete a la vez y te diré el total. Di termina de contar cuando termines.",
                )
            }
            "count_add" -> countAdd()
            "count_continue" -> AgentResult(
                "count_continue",
                "Sigo contando. ${countSummary(ledger.snapshot(), detail = false)}",
            )
            "count_stop" -> {
                ledger.stop()
                val snapshot = ledger.snapshot()
                if (walletCount != null) {
                    val question = walletConfirmText(snapshot, walletCount?.expected)
                    pending = PendingIntent(
                        tool = "wallet_open",
                        question = question,
                        originalText = "Termina de contar",
                        awaiting = "wallet_confirm",
                        createdAt = now,
                        slots = mapOf("source" to ExpenseStore.SOURCE_COUNT),
                    )
                    AgentResult("wallet_confirm", question)
                } else {
                    AgentResult(
                        "count_stop",
                        "Conteo terminado. ${countSummary(snapshot, detail = true)}",
                    )
                }
            }
            "count_total" -> AgentResult(
                "count_total",
                countSummary(ledger.snapshot(), detail = false),
            )
            "ledger_undo" -> {
                val before = ledger.snapshot()
                ledger.undo()
                val answer = if (before.count == 0) {
                    "No había nada que deshacer."
                } else {
                    "Quité el último billete. ${countSummary(ledger.snapshot(), detail = false)}"
                }
                AgentResult("ledger_undo", answer)
            }
            "ledger_reset" -> {
                ledger.reset()
                AgentResult("ledger_reset", "Conteo reiniciado. Llevas cero pesos.")
            }
            "inspect_money" -> inspectMoney(arguments["expected"] as? String ?: "", now)
            "expense_add" -> expenseAdd(arguments, now)
            "expense_total" -> expenseTotal(now)
            "expense_list" -> expenseList(now)
            "wallet_open" -> walletOpen(arguments, now)
            "wallet_add" -> walletAdd(arguments, now)
            "wallet_count" -> walletCountStart(arguments, now)
            "wallet_recount" -> walletRecount(now)
            "wallet_history" -> walletHistory(arguments, now)
            "wallet_confirm" -> walletConfirm(now)
            "wallet_summary" -> walletSummary(now)
            "wallet_reset" -> walletReset(now)
            "camera_start" -> AgentResult("camera_start", "Enciendo la cámara.")
            "camera_stop" -> AgentResult("camera_stop", "Apago la cámara.")
            "torch_on" -> AgentResult("torch_on", "Enciendo el flash.")
            "torch_off" -> AgentResult("torch_off", "Apago el flash.")
            "reminder_set" -> reminderSet(arguments, now)
            "reminder_list" -> reminderList(now)
            "reminder_cancel" -> reminderCancel(arguments)
            "reminder_cancel_last" -> reminderCancelLast(arguments)
            "reminder_clear" -> reminderClear()
            "reminder_reschedule" -> reminderReschedule(arguments, now)
            "calc_sum" -> calcSum(arguments)
            "calc_percent" -> calcPercent(arguments)
            "calc_math" -> calcMath(arguments)
            "calc_change" -> calcChange(arguments)
            "help" -> AgentResult("help", HELP_TEXT, navigate = Destination.HELP)
            "time" -> timeAnswer(arguments, now)
            "time_until" -> timeUntil(arguments, now)
            "hands_free_start" -> AgentResult(
                "hands_free_start",
                "Activo manos libres. Di ${settings.snapshot().wakeWord} y luego tu orden.",
            )
            "hands_free_stop" -> AgentResult("hands_free_stop", "Desactivo manos libres.")
            "view_now" -> AgentResult("view_now", "Vuelvo al inicio.", navigate = Destination.NOW)
            "view_advanced" -> AgentResult(
                "view_advanced",
                "Abro la pantalla avanzada.",
                navigate = Destination.ADVANCED,
            )
            "view_chats" -> AgentResult("view_chats", "Abro los chats.", navigate = Destination.CHATS)
            "view_metrics" -> AgentResult(
                "view_metrics",
                "Abro las métricas.",
                navigate = Destination.METRICS,
            )
            "view_settings" -> AgentResult(
                "view_settings",
                "Abro los ajustes.",
                navigate = Destination.SETTINGS,
            )
            "view_help" -> AgentResult("view_help", "Abro la ayuda.", navigate = Destination.HELP)
            "system_status" -> systemStatus()
            "none" -> AgentResult(
                "none",
                route.content.ifBlank { COMMAND_HINT },
            )
            else -> conversation(text)
        }
    }

    private suspend fun weatherAnswer(text: String): AgentResult {
        val city = Regex("""\ben\s+([a-záéíóúñ ]{3,30})$""", RegexOption.IGNORE_CASE)
            .find(text.trim())?.groupValues?.get(1)?.trim()
        val answer = withContext(Dispatchers.IO) {
            appContext?.let { OnlineTools.weather(it, city) }
                ?: "No puedo consultar el clima en este dispositivo."
        }
        return AgentResult("weather", answer)
    }

    private suspend fun newsAnswer(text: String): AgentResult {
        val topic = newsTopic(text)
        val count = newsCount(text)
        val items = withContext(Dispatchers.IO) {
            appContext?.let { OnlineTools.newsItems(it, topic) }
        }
        if (items == null) {
            val connected = withContext(Dispatchers.IO) {
                appContext?.let { OnlineTools.hasConnection(it) } == true
            }
            return AgentResult(
                "news",
                if (connected) {
                    "No pude consultar las noticias. Intenta de nuevo."
                } else {
                    OnlineTools.NO_CONNECTION
                },
            )
        }
        val fresh = items.filter { it.isNotBlank() && it !in deliveredNews }
        if (fresh.isEmpty()) {
            return AgentResult(
                "news",
                "Ya te leí las noticias disponibles. Intenta de nuevo más tarde.",
            )
        }
        val selected = fresh.take(count)
        deliveredNews += selected
        val body = if (selected.size == 1) {
            selected.first()
        } else {
            selected.mapIndexed { index, title -> "${index + 1}) $title" }.joinToString(" ")
        }
        val prefix = if (selected.size == 1) "Titular: " else "Titulares: "
        val suffix = if (selected.size < count) {
            " No tengo más noticias nuevas por ahora."
        } else {
            ""
        }
        return AgentResult("news", prefix + body + suffix)
    }

    private fun newsCount(text: String): Int {
        val folded = TextSupport.foldLower(text)
        val match = Regex("""\b(una|un|dos|tres|cuatro|cinco|[1-5])\b""").find(folded)
            ?: return 1
        return when (match.groupValues[1]) {
            "una", "un" -> 1
            "dos" -> 2
            "tres" -> 3
            "cuatro" -> 4
            "cinco" -> 5
            else -> match.groupValues[1].toIntOrNull() ?: 1
        }
    }

    private fun batteryStatus(): AgentResult {
        val context = appContext
            ?: return AgentResult("battery_status", "No puedo leer la batería.")
        val manager = context.getSystemService(Context.BATTERY_SERVICE) as? android.os.BatteryManager
        val level = manager?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val charging = manager?.isCharging == true
        if (level < 0) return AgentResult("battery_status", "No pude leer la batería.")
        val state = if (charging) "y está cargando" else "y no está cargando"
        return AgentResult(
            "battery_status",
            "La batería está al $level por ciento $state.",
        )
    }

    private fun volumeControl(text: String): AgentResult {
        val context = appContext
            ?: return AgentResult("volume_control", "No puedo cambiar el volumen.")
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
            ?: return AgentResult("volume_control", "No puedo cambiar el volumen.")
        val folded = TextSupport.foldLower(text)
        return when {
            "quita el silencio" in folded || "desactiva el silencio" in folded -> {
                audio.adjustStreamVolume(
                    android.media.AudioManager.STREAM_MUSIC,
                    android.media.AudioManager.ADJUST_UNMUTE,
                    0,
                )
                AgentResult("volume_control", "Quito el silencio.")
            }
            "silencio" in folded || "silencia" in folded -> {
                audio.adjustStreamVolume(
                    android.media.AudioManager.STREAM_MUSIC,
                    android.media.AudioManager.ADJUST_MUTE,
                    0,
                )
                AgentResult("volume_control", "Silencio el teléfono.")
            }
            "sube" in folded || "mas volumen" in folded || "más volumen" in folded -> {
                audio.adjustStreamVolume(
                    android.media.AudioManager.STREAM_MUSIC,
                    android.media.AudioManager.ADJUST_RAISE,
                    0,
                )
                AgentResult("volume_control", "Subo el volumen.")
            }
            "baja" in folded || "menos volumen" in folded -> {
                audio.adjustStreamVolume(
                    android.media.AudioManager.STREAM_MUSIC,
                    android.media.AudioManager.ADJUST_LOWER,
                    0,
                )
                AgentResult("volume_control", "Bajo el volumen.")
            }
            else -> AgentResult("volume_control", "¿Subo, bajo o silencio el volumen?")
        }
    }

    private fun repeatLast(): AgentResult {
        val previous = chats.lastAssistant().trim()
        return if (previous.isEmpty()) {
            AgentResult("repeat_last", "Todavía no tengo una respuesta anterior para repetir.")
        } else {
            AgentResult("repeat_last", previous)
        }
    }

    private suspend fun countAdd(): AgentResult {
        if (!ledger.snapshot().counting) {
            return AgentResult("count_add", "Primero activa el modo contar. Di empieza a contar.")
        }
        val result = inspectVision()
        val detection = result?.detections?.singleOrNull()
        if (detection == null) {
            val message = when {
                result == null ->
                    "La visión no está disponible ahora. No puedo contar este billete."
                result.detections.size > 1 ->
                    "Veo más de un billete. Para no equivocarnos, preséntalos de a uno."
                else ->
                    "No veo un solo billete estable. Acércalo, mejora la luz y vuelve a intentar."
            }
            return AgentResult("count_add", message)
        }
        val update = ledger.addManual(detection.denomination)
        return AgentResult(
            "count_add",
            "Conté ${SpanishNumbers.denominationToWords(detection.denomination)}. " +
                countSummary(update, detail = false),
        )
    }

    private suspend fun inspectMoney(expectedText: String, now: Long): AgentResult {
        val result = inspectVision()
        val detection = result?.detections?.firstOrNull()
        val meta = if (detection != null) {
            mapOf(
                "denomination" to detection.denomination.toString(),
                "confidence" to detection.confidence.toString(),
            )
        } else {
            emptyMap()
        }
        val answer = moneyResponse(result, expectedText)
        return AgentResult("inspect_money", answer, meta = meta)
    }

    private fun moneyResponse(result: VisionResult?, expectedText: String): String {
        if (result == null) {
            return "La cámara y los modelos de visión no están disponibles ahora. " +
                "Puedo ayudarte con conteo, gastos, vueltas, recordatorios y la hora."
        }
        if (result.detections.isEmpty()) {
            return "Todavía no veo un billete con suficiente confianza. Acerca uno solo a la cámara."
        }
        if (result.detections.size > 1) {
            return "Veo más de un billete. Para no equivocarnos, preséntalos de a uno."
        }
        val detection = result.detections.first()
        val value = detection.denomination
        if (expectedText.isNotBlank()) {
            val expected = SpanishNumbers.parseOrNull(expectedText)
            if (expected == null) {
                return "Veo un billete de ${SpanishNumbers.denominationToWords(value)}, " +
                    "pero no entendí el valor que quieres comparar."
            }
            if (expected != value.toLong()) {
                val label = if (SpanishNumbers.isDenomination(expected.toInt())) {
                    SpanishNumbers.denominationToWords(expected.toInt())
                } else {
                    "${SpanishNumbers.amountToWords(expected)}"
                }
                return "No. Veo un billete de ${SpanishNumbers.denominationToWords(value)}, no de $label."
            }
            return "Sí. El billete visible es de ${SpanishNumbers.denominationToWords(value)}."
        }
        val confidence = (detection.confidence * 100f).roundToLong()
        return "Veo un billete de ${SpanishNumbers.denominationToWords(value)}, " +
            "con $confidence por ciento de confianza."
    }

    private suspend fun inspectVision(): VisionResult? {
        val port = vision ?: return null
        return try {
            if (!port.ensureReady()) return null
            port.inspect()
        } catch (_: Exception) {
            null
        }
    }

    private fun expenseAdd(arguments: Map<String, Any>, now: Long): AgentResult {
        val amount = (arguments["amount"] as? Number)?.toLong() ?: 0L
        val concept = arguments["concept"] as? String ?: "gasto"
        val expense = expenses.add(amount, concept, now)
        val total = expenses.totalToday(now)
        val answer = if (expense.concept == "gasto") {
            "Anoté un gasto de ${SpanishNumbers.amountToWords(expense.amount)}. " +
                "Hoy llevas ${SpanishNumbers.amountToWords(total)} en gastos."
        } else {
            "Anoté ${SpanishNumbers.amountToWords(expense.amount)} en ${expense.concept}. " +
                "Hoy llevas ${SpanishNumbers.amountToWords(total)} en gastos."
        }
        val summary = expenses.cashSummary(now)
        val cashLine = if (summary.openedAt > 0L) {
            if (summary.remaining >= 0L) {
                " Te quedan ${SpanishNumbers.amountToWords(summary.remaining)}."
            } else {
                " Te faltan ${SpanishNumbers.amountToWords(-summary.remaining)}."
            }
        } else {
            ""
        }
        return AgentResult("expense_add", answer + cashLine)
    }

    private fun expenseTotal(now: Long): AgentResult {
        val today = expenses.today(now)
        if (today.isEmpty()) return AgentResult("expense_total", "Hoy no has anotado gastos.")
        val total = today.sumOf { it.amount }
        val label = if (today.size == 1) "gasto" else "gastos"
        return AgentResult(
            "expense_total",
            "Hoy has gastado ${SpanishNumbers.amountToWords(total)} en ${today.size} $label.",
        )
    }

    private fun expenseList(now: Long): AgentResult {
        val today = expenses.today(now)
        if (today.isEmpty()) return AgentResult("expense_list", "Hoy no has anotado gastos.")
        val parts = today.takeLast(5).joinToString("; ") {
            "${it.concept}, ${SpanishNumbers.amountToWords(it.amount)}"
        }
        return AgentResult("expense_list", "Hoy: $parts.")
    }

    private fun walletOpen(arguments: Map<String, Any>, now: Long): AgentResult {
        val counted = arguments["from_count"] == true
        if (counted) {
            val snapshot = ledger.snapshot()
            if (snapshot.count <= 0) {
                return startWalletCount(null, now)
            }
            return openFromCount(snapshot, now)
        }
        val cash = (arguments["cash"] as? Number)?.toLong()
        if (cash == null || cash <= 0L) {
            return walletCountStart(emptyMap(), now)
        }
        walletCount = null
        val summary = expenses.openCash(cash, now, source = ExpenseStore.SOURCE_MANUAL)
        return AgentResult("wallet_open", walletOpenedText(summary, countedBills = false))
    }

    private fun walletCountStart(arguments: Map<String, Any>, now: Long): AgentResult {
        val expected = (arguments["expected"] as? Number)?.toLong()
            ?: (arguments["cash"] as? Number)?.toLong()
        val snapshot = ledger.snapshot()
        if (snapshot.counting) {
            walletCount = WalletCountFlow(expected ?: walletCount?.expected, now)
            return AgentResult(
                "count_start",
                "Sigo contando el efectivo de la billetera. " +
                    countSummary(snapshot, detail = false) +
                    " Cuando termines, di listo o termina de contar.",
            )
        }
        if (snapshot.count > 0) {
            walletCount = WalletCountFlow(expected ?: walletCount?.expected, now)
            val question = walletConfirmText(snapshot, walletCount?.expected)
            pending = PendingIntent(
                tool = "wallet_open",
                question = question,
                originalText = "Abre la billetera",
                awaiting = "wallet_confirm",
                createdAt = now,
                slots = mapOf("source" to ExpenseStore.SOURCE_COUNT),
            )
            return AgentResult("wallet_confirm", question)
        }
        return startWalletCount(expected, now)
    }

    private fun startWalletCount(expected: Long?, now: Long, retry: Boolean = false): AgentResult {
        ledger.start()
        walletCount = WalletCountFlow(expected, now)
        val target = expected?.takeIf { it > 0L }?.let {
            " Espero ${SpanishNumbers.amountToWords(it)}."
        }.orEmpty()
        val lead = if (retry) {
            "Conteo reiniciado."
        } else {
            "Vamos a contar el efectivo de la billetera."
        }
        return AgentResult(
            "count_start",
            "$lead Muestra un billete a la vez.$target Cuando termines, di listo o " +
                "termina de contar. Si te equivocas, di deshaz el último billete.",
        )
    }

    private fun walletRecount(now: Long): AgentResult {
        val expected = walletCount?.expected
        return startWalletCount(expected, now, retry = true)
    }

    private fun walletConfirmText(
        snapshot: CountUpdate,
        expected: Long?,
    ): String {
        if (snapshot.count == 0) {
            return "No conté ningún billete. ¿Reintentas el conteo o lo cancelas?"
        }
        val base = "Conteo terminado. ${countSummary(snapshot, detail = true)}"
        val target = expected?.takeIf { it > 0L && it != snapshot.total }?.let { value ->
            val difference = if (value > snapshot.total) value - snapshot.total else snapshot.total - value
            " Esperabas ${SpanishNumbers.amountToWords(value)}; hay una diferencia de " +
                "${SpanishNumbers.amountToWords(difference)}."
        }.orEmpty()
        return "$base$target ¿Confirmas que ese efectivo entra a la billetera? " +
            "Di sí, no, o reintenta el conteo."
    }

    private fun walletConfirm(now: Long): AgentResult {
        val snapshot = ledger.snapshot()
        walletCount = null
        ledger.stop()
        if (snapshot.count <= 0) {
            return AgentResult(
                "wallet_open",
                "No hay billetes contados. Di reintenta el conteo para volver a empezar.",
            )
        }
        return openFromCount(snapshot, now)
    }

    private fun openFromCount(snapshot: CountUpdate, now: Long): AgentResult {
        walletCount = null
        val previous = expenses.cashSummary(now)
        val adding = previous.openedAt > 0L
        val summary = if (adding) {
            expenses.addCash(
                snapshot.total,
                now,
                source = ExpenseStore.SOURCE_COUNT,
                bills = snapshot.byDenomination,
            )
        } else {
            expenses.openCash(
                snapshot.total,
                now,
                source = ExpenseStore.SOURCE_COUNT,
                bills = snapshot.byDenomination,
            )
        }
        val detail = countSummary(snapshot, detail = true)
        val lead = if (adding) {
            "Agregué el conteo a la billetera. $detail"
        } else {
            "Billetera abierta con el conteo. $detail"
        }
        return AgentResult("wallet_open", walletOpenedText(summary, countedBills = true, lead = lead))
    }

    private fun walletAdd(arguments: Map<String, Any>, now: Long): AgentResult {
        val cash = (arguments["cash"] as? Number)?.toLong() ?: 0L
        if (cash <= 0L) return walletCountStart(emptyMap(), now)
        walletCount = null
        val summary = expenses.addCash(cash, now, source = ExpenseStore.SOURCE_MANUAL)
        return AgentResult(
            "wallet_open",
            "Agregué ${SpanishNumbers.amountToWords(cash)} a la billetera. " +
                walletBalanceText(summary),
        )
    }

    private fun walletOpenedText(
        summary: CashSummary,
        countedBills: Boolean,
        lead: String = "",
    ): String {
        val opening = if (lead.isNotBlank()) {
            lead
        } else if (countedBills) {
            "Billetera abierta con ${SpanishNumbers.amountToWords(summary.openingCash)}."
        } else {
            "Billetera abierta con ${SpanishNumbers.amountToWords(summary.openingCash)}. " +
                "Cada compra que anotes se descontará de ese efectivo."
        }
        return "$opening ${walletBalanceText(summary)}"
    }

    private fun walletBalanceText(summary: CashSummary): String {
        val remaining = if (summary.remaining >= 0L) {
            "te quedan ${SpanishNumbers.amountToWords(summary.remaining)}"
        } else {
            "te faltan ${SpanishNumbers.amountToWords(-summary.remaining)}"
        }
        return "Tienes ${SpanishNumbers.amountToWords(summary.openingCash)} y $remaining."
    }

    private fun walletSummary(now: Long): AgentResult {
        val summary = expenses.cashSummary(now)
        if (summary.openedAt <= 0L) {
            val snapshot = ledger.snapshot()
            val pendingCount = if (snapshot.count > 0) {
                " Tienes ${countSummary(snapshot, detail = false)} sin abrir; " +
                    "di abre la billetera con el conteo."
            } else {
                " Di: pon plata en la billetera, y la contamos."
            }
            return AgentResult(
                "wallet_summary",
                "Todavía no has abierto la billetera hoy.$pendingCount",
            )
        }
        val purchases = if (summary.purchases == 1) "1 compra" else "${summary.purchases} compras"
        val remaining = if (summary.remaining >= 0L) {
            "Te quedan ${SpanishNumbers.amountToWords(summary.remaining)}"
        } else {
            "Te faltan ${SpanishNumbers.amountToWords(-summary.remaining)}"
        }
        return AgentResult(
            "wallet_summary",
            "Tenías ${SpanishNumbers.amountToWords(summary.openingCash)}, " +
                "has gastado ${SpanishNumbers.amountToWords(summary.spent)} en $purchases. " +
                "$remaining. Di historial de la billetera para ver cómo la abrí.",
        )
    }

    private fun walletHistory(arguments: Map<String, Any>, now: Long): AgentResult {
        val field = (arguments["field"] as? String) ?: "history"
        val movements = expenses.walletHistory(limit = if (field == "history") 4 else 20)
        if (movements.isEmpty()) {
            val snapshot = ledger.snapshot()
            if (snapshot.count > 0) {
                return AgentResult(
                    "wallet_history",
                    "Todavía no hay una apertura registrada. Tienes " +
                        countSummary(snapshot, detail = false) +
                        " Di abre la billetera con el conteo.",
                )
            }
            return AgentResult(
                "wallet_history",
                "Todavía no hay movimientos de billetera.",
            )
        }
        val selected = when (field) {
            "last_open" -> movements.lastOrNull { it.kind == "open" }
            "last_count" -> movements.lastOrNull { it.bills.isNotEmpty() }
            else -> null
        }
        if (field != "history") {
            if (selected == null) {
                return AgentResult(
                    "wallet_history",
                    if (field == "last_count") {
                        "Todavía no hay un conteo guardado en la billetera."
                    } else {
                        "Todavía no hay una apertura guardada en la billetera."
                    },
                )
            }
            val prefix = if (field == "last_count") "En el último conteo: " else ""
            return AgentResult(
                "wallet_history",
                prefix + walletMovementText(selected, now) + walletCurrentBalance(now),
            )
        }
        val text = movements.asReversed().joinToString(" ") { walletMovementText(it, now) }
        return AgentResult(
            "wallet_history",
            "Esto es lo último de la billetera: $text" + walletCurrentBalance(now),
        )
    }

    private fun walletMovementText(movement: WalletMovement, now: Long): String {
        val whenText = SpanishTime.spokenDateTime(movement.at, now)
        val bills = walletBillsText(movement.bills)
        return when (movement.kind) {
            "open" -> "Abrí la billetera $whenText con " +
                "${SpanishNumbers.amountToWords(movement.balanceAfter)}.$bills"
            "add" -> "Agregué ${SpanishNumbers.amountToWords(movement.amount)} $whenText; " +
                "la billetera quedó en ${SpanishNumbers.amountToWords(movement.balanceAfter)}.$bills"
            "reset" -> "Reinicié la billetera $whenText."
            else -> "Movimiento de ${SpanishNumbers.amountToWords(movement.amount)} $whenText."
        }
    }

    private fun walletBillsText(bills: Map<Int, Int>): String {
        if (bills.isEmpty()) return ""
        val parts = bills.entries.sortedByDescending { it.key }.joinToString(" y ") {
            "${it.value} de ${SpanishNumbers.denominationToWords(it.key, includeCurrency = false)}"
        }
        return " Conté $parts."
    }

    private fun walletCurrentBalance(now: Long): String {
        val summary = expenses.cashSummary(now)
        return if (summary.openedAt > 0L) " ${walletBalanceText(summary)}" else ""
    }

    private fun walletReset(now: Long): AgentResult {
        walletCount = null
        expenses.resetCash(now)
        return AgentResult(
            "wallet_reset",
            "Billetera y compras de hoy reiniciadas. El historial de aperturas queda guardado.",
        )
    }

    private fun reminderSet(arguments: Map<String, Any>, now: Long): AgentResult {
        val dueAt = (arguments["due_at"] as? Number)?.toLong()
            ?: return AgentResult(
                "reminder_set",
                "Dime cuándo te lo recuerdo. Por ejemplo: recuérdame mañana a las cuatro y media de la mañana tomar agua.",
            )
        val text = arguments["text"] as? String ?: "Recordatorio"
        val kind = arguments["kind"] as? String ?: ReminderStore.KIND_REMINDER
        val reminder = reminders.addAt(text, dueAt, kind)
        val whenText = SpanishTime.spokenDateTime(reminder.dueAt, now)
        val answer = if (reminder.text.lowercase() in ReminderStore.REMINDER_KINDS) {
            "Listo. ${kind.replaceFirstChar { it.uppercase() }} para $whenText."
        } else {
            val label = when (kind) {
                ReminderStore.KIND_ALARM -> "Alarma para"
                ReminderStore.KIND_TIMER -> "Temporizador para"
                else -> "Te recuerdo"
            }
            "Listo. $label ${reminder.text}, $whenText."
        }
        return AgentResult(
            "reminder_set",
            answer,
            meta = mapOf(
                "reminder_id" to reminder.id.toString(),
                "due_at" to reminder.dueAt.toString(),
                "kind" to reminder.kind,
            ),
        )
    }

    private fun reminderList(now: Long): AgentResult {
        val pending = reminders.pending()
        if (pending.isEmpty()) {
            return AgentResult("reminder_list", "No tienes recordatorios pendientes.")
        }
        val next = pending.minBy { it.dueAt }
        val label = if (pending.size == 1) "un recordatorio pendiente" else "${pending.size} recordatorios pendientes"
        val kind = when (next.kind) {
            ReminderStore.KIND_ALARM -> "una alarma"
            ReminderStore.KIND_TIMER -> "un temporizador"
            else -> "un recordatorio"
        }
        val text = TextSupport.collapse(next.text).take(42).trimEnd()
        val suffix = if (next.text.length > 42) "…" else ""
        val whenText = SpanishTime.spokenDateTime(next.dueAt, now)
        return AgentResult(
            "reminder_list",
            "Tienes $label. El próximo es $kind de $text$suffix, $whenText.",
        )
    }

    private fun reminderCancel(arguments: Map<String, Any>): AgentResult {
        val query = (arguments["query"] as? String).orEmpty().trim()
        if (query.lowercase() in CLEAR_ALL_WORDS) {
            return reminderClear()
        }
        val removed = reminders.cancelMatching(query)
        val answer = when {
            removed.isEmpty() && query.isNotEmpty() ->
                "No encontré un recordatorio que coincida con $query."
            removed.isEmpty() -> "No había recordatorios que cancelar."
            removed.size == 1 -> "Cancelé el ${removed[0].kind} de ${removed[0].text}."
            else -> "Cancelé ${removed.size} recordatorios que coincidían."
        }
        return AgentResult("reminder_cancel", answer)
    }

    private fun reminderCancelLast(arguments: Map<String, Any>): AgentResult {
        val kind = arguments["kind"] as? String
        val pending = reminders.pending().let { items ->
            if (kind == null) items else items.filter { it.kind == kind }
        }
        if (pending.isEmpty()) {
            return AgentResult("reminder_cancel_last", "No tienes recordatorios pendientes.")
        }
        val last = pending.last()
        reminders.cancelId(last.id)
        return AgentResult(
            "reminder_cancel_last",
            "Cancelé el último: ${last.kind} de ${last.text}.",
        )
    }

    private fun reminderClear(): AgentResult {
        val removed = reminders.clear()
        val answer = when (removed) {
            0 -> "No había recordatorios."
            1 -> "Borré un recordatorio."
            else -> "Borré $removed recordatorios."
        }
        return AgentResult("reminder_clear", answer)
    }

    private fun reminderReschedule(arguments: Map<String, Any>, now: Long): AgentResult {
        val dueAt = (arguments["due_at"] as? Number)?.toLong()
            ?: return AgentResult("reminder_reschedule", "Dime la nueva hora del recordatorio.")
        val query = (arguments["query"] as? String).orEmpty().trim()
        val kind = if (query.isEmpty()) arguments["kind"] as? String else null
        val matches = reminders.rescheduleMatching(query, dueAt, kind)
        val whenText = SpanishTime.spokenDateTime(dueAt, now)
        val answer = when {
            matches.isEmpty() -> "No encontré ese recordatorio."
            matches.size == 1 -> "Moví el ${matches[0].kind} de ${matches[0].text} para $whenText."
            else -> "Moví ${matches.size} recordatorios para $whenText."
        }
        val meta = LinkedHashMap<String, String>()
        meta["due_at"] = dueAt.toString()
        matches.firstOrNull()?.let {
            meta["reminder_id"] = it.id.toString()
            meta["kind"] = it.kind
        }
        return AgentResult("reminder_reschedule", answer, meta = meta)
    }

    private fun calcSum(arguments: Map<String, Any>): AgentResult {
        @Suppress("UNCHECKED_CAST")
        val amounts = (arguments["amounts"] as? List<Long>).orEmpty()
        if (amounts.size < 2) {
            return AgentResult(
                "calc_sum",
                "Dime al menos dos montos. Por ejemplo: cuánto es cinco mil más veinte mil.",
            )
        }
        return AgentResult(
            "calc_sum",
            "La suma es ${SpanishNumbers.amountToWords(amounts.sum())}.",
        )
    }

    private fun calcPercent(arguments: Map<String, Any>): AgentResult {
        val rate = (arguments["rate"] as? Number)?.toLong() ?: 0L
        val base = (arguments["base"] as? Number)?.toLong() ?: 0L
        val result = (base * rate / 100.0).roundToLong()
        return AgentResult(
            "calc_percent",
            "El $rate por ciento de ${SpanishNumbers.amountToWords(base)} es " +
                "${SpanishNumbers.amountToWords(result)}.",
        )
    }

    private fun calcMath(arguments: Map<String, Any>): AgentResult {
        val left = (arguments["left"] as? Number)?.toDouble() ?: 0.0
        val right = (arguments["right"] as? Number)?.toDouble() ?: 0.0
        val operator = arguments["operator"] as? String ?: "mul"
        val result = when (operator) {
            "mul" -> left * right
            "div" -> if (right != 0.0) left / right else 0.0
            else -> left - right
        }.roundToLong()
        val answer = if (result < 0L) {
            "El resultado es menos ${SpanishNumbers.amountToWords(-result)}."
        } else {
            "El resultado es ${SpanishNumbers.amountToWords(result)}."
        }
        return AgentResult("calc_math", answer)
    }

    private fun calcChange(arguments: Map<String, Any>): AgentResult {
        val paid = (arguments["paid"] as? Number)?.toLong()
        val price = (arguments["price"] as? Number)?.toLong()
        if (paid == null || price == null) {
            return AgentResult(
                "calc_change",
                "Dime con cuánto pagaste y cuánto vale. Por ejemplo: pagué con cincuenta mil y vale treinta y dos mil.",
            )
        }
        val change = paid - price
        val answer = if (change >= 0L) {
            "Te devuelven ${SpanishNumbers.amountToWords(change)}."
        } else {
            "Faltan ${SpanishNumbers.amountToWords(-change)}."
        }
        return AgentResult("calc_change", answer)
    }

    private fun timeAnswer(arguments: Map<String, Any>, now: Long): AgentResult {
        val value = SpanishTime.zoned(now)
        val scope = arguments["scope"] as? String ?: "time"
        val answer = if (scope == "date") {
            SpanishTime.dateSentence(value)
        } else {
            SpanishTime.timeSentence(value)
        }
        val spoken = if (scope == "date") SpanishTime.dateSentence(value) else SpanishTime.timeSentence(value)
        return AgentResult(
            "time",
            answer,
            meta = mapOf(
                "tool" to "system_time",
                "iso" to value.toInstant().toString(),
                "spoken" to spoken,
            ),
        )
    }

    private fun timeUntil(arguments: Map<String, Any>, now: Long): AgentResult {
        val dueAt = (arguments["due_at"] as? Number)?.toLong()
            ?: return AgentResult(
                "time_until",
                "Dime para qué hora. Por ejemplo: ¿cuánto falta para las cinco de la tarde?",
            )
        return AgentResult("time_until", SpanishTime.untilSentence(dueAt, now))
    }

    private fun systemStatus(): AgentResult {
        val visionState = if (vision?.ready == true) "visión lista" else "visión no disponible"
        val routerState = "router local listo"
        val countState = if (ledger.snapshot().counting) "conteo activo" else "conteo detenido"
        return AgentResult(
            "system_status",
            "Estado: $visionState; $routerState; $countState.",
        )
    }

    private suspend fun conversation(text: String): AgentResult {
        return AgentResult(
            "chat",
            "No entendí esa orden. Puedo ayudarte con la hora, recordatorios, " +
                "billetera, billetes, linterna, volumen o batería.",
        )
    }

    private fun countSummary(update: CountUpdate, detail: Boolean): String {
        if (update.count == 0) return "Todavía no has contado billetes."
        val label = if (update.count == 1) "billete" else "billetes"
        if (update.count == 1) {
            return "Llevas ${SpanishNumbers.amountToWords(update.total)} en 1 $label."
        }
        if (!detail) {
            return "Llevas ${SpanishNumbers.amountToWords(update.total)} en ${update.count} $label."
        }
        val detailText = update.byDenomination.entries
            .sortedByDescending { it.key }
            .joinToString(" y ") { (value, count) ->
                "$count de ${SpanishNumbers.denominationToWords(value, includeCurrency = false)}"
            }
        return "Llevas ${SpanishNumbers.amountToWords(update.total)} en ${update.count} $label: " +
            "$detailText."
    }

    private fun record(
        result: AgentResult,
        text: String,
        source: String,
        elapsedMs: Double,
    ) {
        val meta = LinkedHashMap<String, String>(result.meta)
        meta["latency_ms"] = elapsedMs.toString()
        meta["fallback"] = (result.status == "fallback").toString()
        try {
            chats.create(
                userText = text,
                answer = result.spoken.ifBlank { result.display },
                action = result.action,
                source = source,
                status = result.status,
                meta = meta,
            )
        } catch (_: Exception) {
            // A chat history failure must not lose the spoken answer.
        }
        try {
            val data = LinkedHashMap<String, Any?>()
            data["ms"] = elapsedMs
            data["action"] = result.action
            data["source"] = source
            data["ok"] = result.status == "ok"
            data["fallback"] = result.status == "fallback"
            result.meta["denomination"]?.let { data["denomination"] = it }
            metrics.record("agent", data)
        } catch (_: Exception) {
            // Metrics are diagnostic only.
        }
    }

    companion object {
        private val COUNT_KEEP_ACTIONS = setOf("count_start", "count_total", "count_add")
        private val DIRECT_ROUTE_ACTIONS = setOf(
            "wallet_count", "wallet_add", "wallet_recount", "wallet_history",
            "camera_start", "camera_stop",
        )
        private val CLEAR_ALL_WORDS = setOf(
            "todo",
            "todos",
            "toda",
            "todas",
            "los",
            "las",
            "todo lo",
        )



        const val HELP_TEXT: String =
            "Puedo identificar un billete, contar billetes y llevar el total, anotar gastos, " +
                "calcular vueltas, poner recordatorios, alarmas y temporizadores, decirte la hora " +
                "y cuánto falta para una hora. También puedes decir: abre la cámara, activa manos " +
                "libres, abre los chats, abre las métricas, abre los ajustes, abre la pantalla " +
                "avanzada o estado del sistema. Prueba: recuérdame mañana a las cuatro y media de " +
                "la mañana tomar agua."

        const val COMMAND_HINT: String =
            "Dime la orden con una hora o un monto. Por ejemplo: recuérdame a las cuatro tomar agua."
    }
}
