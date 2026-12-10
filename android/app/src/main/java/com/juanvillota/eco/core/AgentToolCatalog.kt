package com.juanvillota.eco.core

/** One parameter of a tool, shown by the Advanced screen and by the prompt. */
data class ToolParameter(
    val name: String,
    val type: String,
    val required: Boolean,
    val description: String,
)

/** A callable agent tool. The catalog is the single source of truth. */
data class ToolSpec(
    val name: String,
    val title: String,
    val description: String,
    val parameters: List<ToolParameter> = emptyList(),
    val query: String = "{}",
    val implementation: String,
)

/**
 * Tools exposed by Eco. The same catalog feeds the local agent prompt and the
 * developer view in "Avanzado", so what the user reads is what the agent sees.
 * Critical data is executed by deterministic Kotlin; a larger model may pick
 * the tool through the JSON protocol.
 */
object AgentToolCatalog {

    val all: List<ToolSpec> = listOf(
        ToolSpec(
            name = "time_now",
            title = "Hora y fecha",
            description = "Consulta la hora o la fecha del reloj del teléfono. No usa internet.",
            parameters = listOf(
                ToolParameter("scope", "time|date", false, "Qué dato pedir; por defecto time."),
            ),
            query = """{"tool":"time_now","args":{"scope":"time"}}""",
            implementation = """
                AgentRoute("time", mapOf("scope" to scope))
                timeAnswer(args, now) → SpanishTime.timeSentence(now)
            """.trimIndent(),
        ),
        ToolSpec(
            name = "math",
            title = "Calculadora",
            description = "Suma, resta, multiplica o divide dos montos; el resultado se dice en pesos.",
            parameters = listOf(
                ToolParameter("left", "número", true, "Primer operando."),
                ToolParameter("right", "número", true, "Segundo operando."),
                ToolParameter("operator", "add|sub|mul|div", false, "Operación; por defecto add."),
            ),
            query = """{"tool":"math","args":{"left":20000,"right":3,"operator":"mul"}}""",
            implementation = """
                mathRoute(args)
                → AgentRoute("calc_sum" | "calc_math")
                → SpanishNumbers.amountToWords(resultado)
            """.trimIndent(),
        ),
        ToolSpec(
            name = "percent",
            title = "Porcentaje",
            description = "Calcula el porcentaje de un monto.",
            parameters = listOf(
                ToolParameter("base", "número", true, "Monto base."),
                ToolParameter("rate", "número", true, "Porcentaje 0-100."),
            ),
            query = """{"tool":"percent","args":{"base":50000,"rate":20}}""",
            implementation = """
                AgentRoute("calc_percent", args)
                base * rate / 100 → amountToWords()
            """.trimIndent(),
        ),
        ToolSpec(
            name = "change",
            title = "Vueltas",
            description = "Calcula cuánto devuelven o cuánto falta entre lo pagado y el precio.",
            parameters = listOf(
                ToolParameter("paid", "número", true, "Con cuánto se pagó."),
                ToolParameter("price", "número", true, "Precio del producto."),
            ),
            query = """{"tool":"change","args":{"paid":50000,"price":32000}}""",
            implementation = """
                AgentRoute("calc_change", args)
                change = paid - price → amountToWords()
            """.trimIndent(),
        ),
        ToolSpec(
            name = "reminder",
            title = "Recordatorio relativo",
            description = "Crea un recordatorio dentro de N minutos. También acepta alarma o temporizador.",
            parameters = listOf(
                ToolParameter("text", "texto", true, "Qué recordar."),
                ToolParameter("minutes", "número", true, "Minutos desde ahora."),
                ToolParameter("kind", "reminder|alarm|timer", false, "Tipo; por defecto reminder."),
            ),
            query = """{"tool":"reminder","args":{"text":"tomar agua","minutes":10}}""",
            implementation = """
                dueAt = now + minutes * 60_000
                AgentRoute("reminder_set", mapOf("due_at" to dueAt, ...))
                → ReminderStore.addAt(text, dueAt, kind)
            """.trimIndent(),
        ),
        ToolSpec(
            name = "reminder_clock",
            title = "Recordatorio con hora",
            description = "Crea un recordatorio a una hora del día, hoy o mañana.",
            parameters = listOf(
                ToolParameter("text", "texto", true, "Qué recordar."),
                ToolParameter("hour", "0-23", true, "Hora local."),
                ToolParameter("minute", "0-59", true, "Minuto local."),
                ToolParameter("day_offset", "0|1", false, "0 hoy, 1 mañana."),
            ),
            query = """{"tool":"reminder_clock","args":{"text":"tomar agua","hour":16,"minute":30}}""",
            implementation = """
                LocalDate.now().plusDays(day_offset)
                    .atTime(hour, minute).atZone(zone)
                AgentRoute("reminder_set", ...)
            """.trimIndent(),
        ),
        ToolSpec(
            name = "reminder_list",
            title = "Listar recordatorios",
            description = "Devuelve los recordatorios, alarmas y temporizadores pendientes.",
            query = """{"tool":"reminder_list","args":{}}""",
            implementation = """AgentRoute("reminder_list") → ReminderStore.pending()""",
        ),
        ToolSpec(
            name = "reminder_cancel",
            title = "Cancelar recordatorio",
            description = "Cancela los recordatorios que coincidan con una búsqueda.",
            parameters = listOf(
                ToolParameter("query", "texto", true, "Texto o nombre a cancelar."),
            ),
            query = """{"tool":"reminder_cancel","args":{"query":"tomar agua"}}""",
            implementation = """AgentRoute("reminder_cancel") → ReminderStore.cancelMatching(query)""",
        ),
        ToolSpec(
            name = "expense_add",
            title = "Anotar gasto",
            description = "Registra un gasto del día con monto y concepto.",
            parameters = listOf(
                ToolParameter("amount", "número", true, "Monto en pesos."),
                ToolParameter("concept", "texto", false, "Concepto; por defecto gasto."),
            ),
            query = """{"tool":"expense_add","args":{"amount":12000,"concept":"almuerzo"}}""",
            implementation = """AgentRoute("expense_add") → ExpenseStore.add(amount, concept, now)""",
        ),
        ToolSpec(
            name = "expense_total",
            title = "Total de gastos",
            description = "Suma los gastos anotados hoy.",
            query = """{"tool":"expense_total","args":{}}""",
            implementation = """AgentRoute("expense_total") → ExpenseStore.totalToday(now)""",
        ),
        ToolSpec(
            name = "count_start",
            title = "Iniciar conteo",
            description = "Activa el conteo de billetes y enciende la cámara.",
            query = """{"tool":"count_start","args":{}}""",
            implementation = """AgentRoute("count_start") → Ledger.start() + cámara""",
        ),
        ToolSpec(
            name = "count_add",
            title = "Contar un billete",
            description = "Analiza el billete visible y lo agrega al conteo.",
            query = """{"tool":"count_add","args":{}}""",
            implementation = """AgentRoute("count_add") → VisionPort.inspect() → Ledger.addManual()""",
        ),
        ToolSpec(
            name = "count_stop",
            title = "Terminar conteo",
            description = "Cierra el conteo y entrega el total.",
            query = """{"tool":"count_stop","args":{}}""",
            implementation = """AgentRoute("count_stop") → Ledger.stop()""",
        ),
        ToolSpec(
            name = "count_total",
            title = "Total del conteo",
            description = "Consulta cuántos billetes y cuánto dinero llevas contado.",
            query = """{"tool":"count_total","args":{}}""",
            implementation = """AgentRoute("count_total") → Ledger.snapshot()""",
        ),
        ToolSpec(
            name = "inspect_money",
            title = "Leer un billete",
            description = "Detecta y clasifica el billete visible con ONNX; no hay OCR.",
            parameters = listOf(
                ToolParameter("expected", "texto", false, "Denominación esperada, si se conoce."),
            ),
            query = """{"tool":"inspect_money","args":{"expected":"veinte mil"}}""",
            implementation = """AgentRoute("inspect_money") → VisionPort.inspect() → denominación""",
        ),
        ToolSpec(
            name = "system_status",
            title = "Estado del sistema",
            description = "Informa si visión, voz, conteo y conversación están listos.",
            query = """{"tool":"system_status","args":{}}""",
            implementation = """AgentRoute("system_status") → vision.ready, llm.ready, ledger.snapshot()""",
        ),
        ToolSpec(
            name = "camera",
            title = "Cámara",
            description = "Enciende o apaga la cámara.",
            parameters = listOf(
                ToolParameter("on", "true|false", true, "Encender o apagar."),
            ),
            query = """{"tool":"camera","args":{"on":true}}""",
            implementation = """AgentRoute("camera_start" | "camera_stop")""",
        ),
        ToolSpec(
            name = "hands_free",
            title = "Manos libres",
            description = "Activa o desactiva la escucha continua.",
            parameters = listOf(
                ToolParameter("on", "true|false", true, "Activar o desactivar."),
            ),
            query = """{"tool":"hands_free","args":{"on":true}}""",
            implementation = """AgentRoute("hands_free_start" | "hands_free_stop")""",
        ),
        ToolSpec(
            name = "open",
            title = "Navegación",
            description = "Abre una parte de Eco: inicio, avanzado, chats, métricas, ajustes o ayuda.",
            parameters = listOf(
                ToolParameter("screen", "advanced|now|chats|metrics|settings|help", true, "Pantalla."),
            ),
            query = """{"tool":"open","args":{"screen":"advanced"}}""",
            implementation = """AgentRoute("view_advanced" | "view_now" | ...)""",
        ),
        ToolSpec(
            name = "help",
            title = "Ayuda",
            description = "Explica qué puede hacer Eco y da ejemplos cortos.",
            query = """{"tool":"help","args":{}}""",
            implementation = """AgentRoute("help") → HELP_TEXT""",
        ),
    )

    fun byName(name: String): ToolSpec? = all.firstOrNull {
        it.name.equals(name, ignoreCase = true)
    }

    /** Compact schema used by the local model's JSON protocol. */
    fun prompt(): String = all.joinToString("\n") { tool ->
        val params = tool.parameters.joinToString(", ") { p ->
            "${p.name}:${p.type}" + if (p.required) "" else "?"
        }
        if (params.isEmpty()) tool.name else "${tool.name} {$params}"
    }
}
