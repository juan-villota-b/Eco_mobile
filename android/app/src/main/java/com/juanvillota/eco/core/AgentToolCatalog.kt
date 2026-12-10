package com.juanvillota.eco.core

/** One parameter of a tool, shown by the Advanced screen and the trace inspector. */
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

/** A skill groups tools and explains when the agent should call the group. */
data class SkillSpec(
    val id: String,
    val name: String,
    val whenToUse: String,
    val tools: List<ToolSpec>,
)

/**
 * Tools exposed by Eco. The catalog feeds the Advanced screen and the trace
 * inspector. Selection is done by the local text intent router; execution is
 * deterministic Kotlin. There are no LLM tools.
 */
object AgentToolCatalog {

    val all: List<ToolSpec> = listOf(
        ToolSpec(
            name = "time_now",
            title = "Hora y fecha",
            description = "Consulta la hora, la fecha o cuánto falta para una hora. No usa internet.",
            parameters = listOf(
                ToolParameter("scope", "time|date", false, "Qué dato pedir; por defecto time."),
            ),
            query = """{"tool":"time_now","args":{"scope":"time"}}""",
            implementation = """AgentRoute("time", {"scope": scope}) → SpanishTime""",
        ),
        ToolSpec(
            name = "help",
            title = "Ayuda",
            description = "Explica qué puede hacer Eco y da ejemplos cortos.",
            query = """{"tool":"help","args":{}}""",
            implementation = """AgentRoute("help") → HELP_TEXT""",
        ),
        ToolSpec(
            name = "memory",
            title = "Memoria",
            description = "Recuerda la última pregunta, la última respuesta, el último gasto o resume la conversación.",
            parameters = listOf(
                ToolParameter("field", "last_user|last_answer|last_expense|summary", false, "Qué recordar."),
            ),
            query = """{"tool":"memory","args":{"field":"last_answer"}}""",
            implementation = """ChatStore + ExpenseStore → respuesta corta""",
        ),
        ToolSpec(
            name = "open",
            title = "Navegación",
            description = "Abre una pantalla de Eco: inicio, avanzado, chats, métricas, ajustes o ayuda.",
            parameters = listOf(
                ToolParameter("screen", "now|advanced|chats|metrics|settings|help", true, "Pantalla."),
            ),
            query = """{"tool":"open","args":{"screen":"settings"}}""",
            implementation = """AgentRoute("view_*") → Destination""",
        ),
        ToolSpec(
            name = "multi",
            title = "Varias órdenes",
            description = "Ejecuta dos o más órdenes separadas por y, luego, después o también.",
            query = """{"tool":"multi","args":{}}""",
            implementation = """ClauseSplitter → una ejecución por cláusula""",
        ),
        ToolSpec(
            name = "repeat_last",
            title = "Repetir respuesta",
            description = "Vuelve a decir en voz alta la última respuesta de Eco.",
            query = """{"tool":"repeat_last","args":{}}""",
            implementation = """AgentRoute("repeat_last") → ChatStore.lastAssistant()""",
        ),
        ToolSpec(
            name = "volume_control",
            title = "Volumen",
            description = "Sube, baja, silencia o quita el silencio del audio del teléfono.",
            parameters = listOf(
                ToolParameter("action", "up|down|mute|unmute", true, "Acción de volumen."),
                ToolParameter("level", "0-100", false, "Nivel exacto, opcional."),
            ),
            query = """{"tool":"volume_control","args":{"action":"up"}}""",
            implementation = """AudioManager.adjustStreamVolume(STREAM_MUSIC, …)""",
        ),
        ToolSpec(
            name = "battery_status",
            title = "Batería",
            description = "Dice el nivel de batería y si el teléfono está cargando.",
            query = """{"tool":"battery_status","args":{}}""",
            implementation = """BatteryManager.BATTERY_PROPERTY_CAPACITY + isCharging""",
        ),
        ToolSpec(
            name = "system_status",
            title = "Estado del sistema",
            description = "Informa si visión, voz, conteo y router están listos.",
            query = """{"tool":"system_status","args":{}}""",
            implementation = """vision.ready, asr.ready, ledger.snapshot()""",
        ),
        ToolSpec(
            name = "weather",
            title = "Clima",
            description = "Consulta el clima actual y el pronóstico de hoy. Requiere internet.",
            parameters = listOf(
                ToolParameter("city", "texto", false, "Ciudad; por defecto Bogotá."),
            ),
            query = """{"tool":"weather","args":{"city":"Bogotá"}}""",
            implementation = """ConnectivityManager → Open-Meteo → resumen en español""",
        ),
        ToolSpec(
            name = "news",
            title = "Noticias",
            description = "Lee una noticia por defecto; si pides dos o tres, las lee. No repite las ya leídas. Requiere internet.",
            parameters = listOf(
                ToolParameter("topic", "general|colombia|deportes|tecnología", false, "Tema."),
            ),
            query = """{"tool":"news","args":{"topic":"general"}}""",
            implementation = """ConnectivityManager → Google News RSS → 3 títulos""",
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
            implementation = """ReminderRoute → ReminderStore.addAt(text, dueAt, kind)""",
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
            implementation = """SpanishTime.parseWhen → ReminderStore.addAt""",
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
            description = "Cancela uno, el último, todos, o cambia la hora de un recordatorio.",
            parameters = listOf(
                ToolParameter("query", "texto", false, "Texto o nombre a cancelar; vacío para el último o todos."),
            ),
            query = """{"tool":"reminder_cancel","args":{"query":"tomar agua"}}""",
            implementation = """AgentRoute("reminder_cancel") → ReminderStore.cancelMatching(query)""",
        ),
        ToolSpec(
            name = "torch",
            title = "Linterna",
            description = "Enciende o apaga el flash del teléfono.",
            parameters = listOf(
                ToolParameter("on", "true|false", true, "Encender o apagar."),
            ),
            query = """{"tool":"torch","args":{"on":true}}""",
            implementation = """AgentRoute("torch_on" | "torch_off") → UiState.torchOn""",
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
            name = "inspect_money",
            title = "Leer un billete",
            description = "Detecta y clasifica el billete visible con ONNX; no hay OCR.",
            parameters = listOf(
                ToolParameter("expected", "texto", false, "Denominación esperada, si se conoce."),
            ),
            query = """{"tool":"inspect_money","args":{"expected":"veinte mil"}}""",
            implementation = """VisionPort.inspect() → denominación""",
        ),
        ToolSpec(
            name = "count_start",
            title = "Iniciar conteo",
            description = "Inicia o reinicia el conteo de billetes y enciende la cámara.",
            query = """{"tool":"count_start","args":{}}""",
            implementation = """Ledger.start() + cámara""",
        ),
        ToolSpec(
            name = "count_add",
            title = "Contar un billete",
            description = "Agrega el billete visible, sigue contando o deshace el último billete.",
            query = """{"tool":"count_add","args":{}}""",
            implementation = """VisionPort.inspect() → Ledger.addManual()""",
        ),
        ToolSpec(
            name = "count_stop",
            title = "Terminar conteo",
            description = "Cierra el conteo y, si viene de la billetera, pide confirmación.",
            query = """{"tool":"count_stop","args":{}}""",
            implementation = """Ledger.stop() → resumen""",
        ),
        ToolSpec(
            name = "count_total",
            title = "Total del conteo",
            description = "Consulta cuántos billetes y cuánto dinero llevas contado.",
            query = """{"tool":"count_total","args":{}}""",
            implementation = """Ledger.snapshot()""",
        ),
        ToolSpec(
            name = "wallet_open",
            title = "Abrir billetera del día",
            description = "Inicia un conteo para abrir o aumentar la billetera; también registra un monto dicho.",
            parameters = listOf(
                ToolParameter("cash", "número", false, "Efectivo inicial en pesos."),
                ToolParameter("expected", "número", false, "Monto esperado al contar."),
                ToolParameter("from_count", "true|false", false, "Usar el total del conteo."),
            ),
            query = """{"tool":"wallet_open","args":{}}""",
            implementation = """Ledger → confirmación → ExpenseStore.openCash/addCash""",
        ),
        ToolSpec(
            name = "expense_add",
            title = "Anotar compra",
            description = "Anota una compra o gasto del día y lo descuenta del efectivo.",
            parameters = listOf(
                ToolParameter("amount", "número", true, "Monto en pesos."),
                ToolParameter("concept", "texto", false, "Concepto; por defecto gasto."),
            ),
            query = """{"tool":"expense_add","args":{"amount":12000,"concept":"almuerzo"}}""",
            implementation = """ExpenseStore.add(amount, concept, now)""",
        ),
        ToolSpec(
            name = "expense_total",
            title = "Total de gastos",
            description = "Suma los gastos anotados hoy.",
            query = """{"tool":"expense_total","args":{}}""",
            implementation = """ExpenseStore.totalToday(now)""",
        ),
        ToolSpec(
            name = "expense_list",
            title = "Lista de compras",
            description = "Lista las compras anotadas hoy con su concepto y monto.",
            query = """{"tool":"expense_list","args":{}}""",
            implementation = """ExpenseStore.today(now) → últimos 5""",
        ),
        ToolSpec(
            name = "wallet_summary",
            title = "Resumen de la billetera",
            description = "Dice cuánto tenías, cuánto has gastado, cuánto queda y cómo se abrió la billetera.",
            query = """{"tool":"wallet_summary","args":{}}""",
            implementation = """ExpenseStore.cashSummary(now) + walletHistory()""",
        ),
        ToolSpec(
            name = "wallet_reset",
            title = "Reiniciar billetera",
            description = "Borra el efectivo inicial y las compras de hoy.",
            query = """{"tool":"wallet_reset","args":{}}""",
            implementation = """ExpenseStore.resetCash(now)""",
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
            implementation = """mathRoute → AgentRoute("calc_sum" | "calc_math")""",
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
            implementation = """base * rate / 100 → amountToWords()""",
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
            implementation = """paid - price → amountToWords()""",
        ),
    )

    val skills: List<SkillSpec> = listOf(
        SkillSpec(
            id = "asistente",
            name = "Asistente general",
            whenToUse = "Hora, fecha, ayuda y navegación básica.",
            tools = listOfNotNull(
                byName("time_now"), byName("help"), byName("open"),
                byName("memory"), byName("multi"),
            ),
        ),
        SkillSpec(
            id = "accesibilidad",
            name = "Voz y accesibilidad",
            whenToUse = "Repetir la última respuesta y controlar el volumen.",
            tools = listOfNotNull(byName("repeat_last"), byName("volume_control")),
        ),
        SkillSpec(
            id = "telefono",
            name = "Teléfono",
            whenToUse = "Batería y estado de la app.",
            tools = listOfNotNull(byName("battery_status"), byName("system_status")),
        ),
        SkillSpec(
            id = "online",
            name = "Clima y noticias",
            whenToUse = "Consultas que requieren internet. Si no hay red, responden sin conexión.",
            tools = listOfNotNull(byName("weather"), byName("news")),
        ),
        SkillSpec(
            id = "recordatorios",
            name = "Recordatorios y alarmas",
            whenToUse = "Cuando el usuario pide recordar algo, una alarma o un temporizador.",
            tools = listOfNotNull(
                byName("reminder"),
                byName("reminder_clock"),
                byName("reminder_list"),
                byName("reminder_cancel"),
            ),
        ),
        SkillSpec(
            id = "camara",
            name = "Linterna y manos libres",
            whenToUse = "Linterna del teléfono y escucha continua.",
            tools = listOfNotNull(byName("torch"), byName("hands_free")),
        ),
        SkillSpec(
            id = "billetes",
            name = "Billetes y conteo",
            whenToUse = "Cuando pregunta qué billete ve, quiere contar billetes o consultar el conteo.",
            tools = listOfNotNull(
                byName("inspect_money"),
                byName("count_start"),
                byName("count_add"),
                byName("count_stop"),
                byName("count_total"),
            ),
        ),
        SkillSpec(
            id = "billetera",
            name = "Billetera y compras",
            whenToUse = "Al empezar el día con efectivo, en cada compra y al consultar cuánto queda.",
            tools = listOfNotNull(
                byName("wallet_open"),
                byName("expense_add"),
                byName("expense_total"),
                byName("expense_list"),
                byName("wallet_summary"),
                byName("wallet_reset"),
            ),
        ),
        SkillSpec(
            id = "calculadora",
            name = "Calculadora",
            whenToUse = "Para sumar, restar, multiplicar, dividir, porcentajes o vueltas.",
            tools = listOfNotNull(byName("math"), byName("percent"), byName("change")),
        ),
    )

    /** One-line "most important" summary shown when a tool is expanded. */
    fun hint(name: String): String = when (name) {
        "time_now" -> "Hora, fecha o cuánto falta para una hora; no usa internet."
        "help" -> "Lista lo que Eco puede hacer y da ejemplos cortos."
        "open" -> "Navega a una pantalla de Eco; no enciende la cámara."
        "memory" -> "Recuerda la última pregunta, respuesta, gasto o la conversación."
        "multi" -> "Ejecuta varias órdenes en secuencia; no es una tool de datos."
        "repeat_last" -> "Repite la última respuesta sin volver a interpretar la orden."
        "volume_control" -> "Sube, baja, silencia o quita el silencio del audio."
        "battery_status" -> "Nivel de batería y si está cargando."
        "system_status" -> "Estado de visión, voz, conteo y router."
        "weather" -> "Clima de Bogotá o de otra ciudad; requiere internet."
        "news" -> "Una noticia por defecto, o las que pidas; no repite las ya leídas."
        "reminder" -> "Recordatorio relativo en minutos; pide el tiempo si falta."
        "reminder_clock" -> "Recordatorio a una hora; entiende 'a las 6 y media'."
        "reminder_list" -> "Lista los pendientes sin leer textos largos."
        "reminder_cancel" -> "Cancela uno, el último, todos, o cambia la hora de un recordatorio."
        "torch" -> "Enciende o apaga la linterna; no es la cámara."
        "hands_free" -> "Activa o desactiva la escucha continua."
        "inspect_money" -> "Reconoce el billete visible; no hay OCR."
        "count_start" -> "Inicia o reinicia el conteo; enciende la cámara."
        "count_add" -> "Agrega, sigue o deshace el último billete del conteo."
        "count_stop" -> "Cierra el conteo; si es de billetera, pide confirmación."
        "count_total" -> "Total parcial sin cerrar el conteo."
        "wallet_open" -> "Cuenta billetes para abrir o aumentar la billetera; confirma y guarda el historial."
        "expense_add" -> "Anota una compra y la descuenta del efectivo."
        "expense_total" -> "Suma de los gastos anotados hoy."
        "expense_list" -> "Lista las compras anotadas hoy."
        "wallet_summary" -> "Saldo actual e historial de aperturas y conteos."
        "wallet_reset" -> "Borra efectivo y compras de hoy; pide confirmación."
        "math" -> "Dos números y un operador; resultado en pesos."
        "percent" -> "Calcula el porcentaje de un monto."
        "change" -> "Vueltas entre lo pagado y el precio."
        else -> ""
    }

    fun byName(name: String): ToolSpec? = all.firstOrNull {
        it.name.equals(name, ignoreCase = true)
    }
}
