package com.juanvillota.eco.core

/** One deterministic route decision produced without any LLM. */
internal data class AgentRoute(
    val action: String,
    val arguments: Map<String, Any> = emptyMap(),
    val content: String = "",
)

/**
 * Spanish command router for the deterministic agent.
 *
 * The router recognizes clear, self-contained orders and extracts their
 * arguments. Anything ambiguous falls through to a local clarification.
 */
internal object AgentRouter {
    private const val AMOUNT_MIN = 100L

    private val repeatPattern = Regex(
        """\b(repet\w*|repit\w*|otra vez|de nuevo|que dijiste|como dijiste""" +
            """|no escuche|no te oi|dilo otra vez)\b""",
    )
    private val memoryPattern = Regex(
        """\b(ultima pregunta|última pregunta|ultimo mensaje|último mensaje""" +
            """|que te pregunte|qué te pregunté|que me dijiste|qué me dijiste""" +
            """|ultima respuesta|última respuesta|que me respondiste|qué me respondiste""" +
            """|ultimo gasto|último gasto|ultima compra|última compra""" +
            """|resumen de la conversacion|resumen de la conversación""" +
            """|que estabamos hablando|qué estábamos hablando|en que quedamos|en qué quedamos""" +
            """|memoria)\b""",
    )
    private val walletHistoryPattern = Regex(
        """\b(historial|movimientos?|aperturas?)\b[^.?!]*\b(billetera|caja|efectivo)\b""" +
            """|\b(como|cuando|con cuanto)\b[^.?!]*\b(abri|abrir|empece|empezar|puse|meti|ingrese)\b""" +
            """[^.?!]*\b(billetera|caja|efectivo)\b""" +
            """|\b(con cuanto|cuanto)\b[^.?!]*\b(abri|empece|puse|meti)\b""" +
            """|\bcuanto (conte|meti|puse|ingrese|agregue)\b""" +
            """|\bque billetes (conte|contados|tenia)\b""" +
            """|\b(ultima apertura|ultimo movimiento)\b""",
    )
    private val walletRecountPattern = Regex(
        """\b(reintenta|reintentar|repite|repetir|vuelve a contar|otra vez|de nuevo)\b""" +
            """[^.?!]*\b(conteo|contar|contado|billetes|billetera)\b""",
    )
    private val walletAddCue = Regex("""\b(agrega|agregar|anade|anadir|suma|sumar)\b""")
    private val walletCountCue = Regex(
        """\b(pon|poner|mete|meter|carga|cargar|echo|echar|contar|conteo|cuenta|billetes)\b""",
    )
    private val countStartPattern = Regex(
        """\b(empieza|empezar|inicia|iniciar|activa|activar|modo|quiero|vamos a)\b""" +
            """[^.?!]*\b(contar|conteo)\b""" +
            """|\b(contar|cuenta)\s+(billetes|plata)\b""" +
            """|\babre\s+la\s+camara\s+para\s+contar\b""",
    )
    private val countAddPattern = Regex(
        """\b(cuenta|contar|suma|sumar|anota|anotar|agrega|agregar|añade|anade|anadir|toma|tomar)\b""" +
            """[^.?!]*\b(este\s+billete|esta\s+plata|el\s+billete|billete\s+actual|el\s+que\s+tengo)\b""",
    )
    private val countStopPattern = Regex(
        """\b(termina|terminar|termine|termino|para|parar|deten|detener|salir|finaliza|finalizar""" +
            """|acabe|acabar|cierra|cerrar)\b[^.?!]*\b(contar|conteo)\b""" +
            """|\bya\s+no\s+cuentes\b|\bya\s+termine\b""",
    )
    private val cameraOnPattern = Regex(
        """\b(activa|active|activar|prende|prenda|prender|enciende|encienda|encender""" +
            """|abre|abra|abrir|inicia|inicie|iniciar)\b[^.?!]*\b(camara)\b""",
    )
    private val cameraOffPattern = Regex(
        """\b(apaga|apague|apagar|desactiva|desactive|desactivar|deten|detenga|detener""" +
            """|cierra|cierre|cerrar|para|pare|parar)\b[^.?!]*\b(camara)\b""",
    )
    private val torchOnPattern = Regex(
        """\b(prende|prender|enciende|encender|activa|activar)\b[^.?!]*\b(flash|linterna)\b""",
    )
    private val torchOffPattern = Regex(
        """\b(apaga|apagar|desactiva|desactivar|quita|quitar|deten|detener)\b[^.?!]*""" +
            """\b(flash|linterna|luz)\b""",
    )
    private val walletOpenPattern = Regex(
        """\b(empece|empezar|iniciar|abre|abrir|tengo|traigo|cargo|pon|poner|mete|meter""" +
            """|agrega|agregar|anade|anadir|suma|sumar|echo|echar|carga|cargar)\b""" +
            """[^.?!]*\b(dia|bolsillo|billetera|efectivo|caja)\b""",
    )
    private val walletSummaryPattern = Regex(
        """\b(cuanto (dinero )?(tenia|habia)|cuanto me queda|cuanta plata me queda""" +
            """|cuanto dinero me queda|cuanto hay en la billetera|cuanto tengo en la billetera""" +
            """|cuanta plata tengo|balance|resumen (de la )?billetera|como va la billetera""" +
            """|estado de la billetera)\b""",
    )
    private val walletResetPattern = Regex(
        """\b(reinicia|reiniciar|borra|borrar|cierra|cerrar|limpia|limpiar)\b""" +
            """[^.?!]*\b(billetera|caja|dia|gastos de hoy|compras de hoy)\b""",
    )
    private val handsFreeStartPattern = Regex(
        """\b(activa|activar|modo|enciende|encender)\b[^.?!]*""" +
            """\b(manos\s+libres|escucha\s+continua)\b""",
    )
    private val handsFreeStopPattern = Regex(
        """\b(desactiva|desactivar|apaga|apagar|termina|terminar|deten|detener)\b""" +
            """[^.?!]*\b(manos\s+libres|escucha\s+continua)\b""" +
            """|\bdeja\s+de\s+escuchar\b""",
    )
    private val navigationPrefix = """\b(abre|abrir|muestra|mostrar|ve a|ir a|lleva a|vamos a)\b"""

    private val viewChatsPattern = Regex("""$navigationPrefix[^.?!]*\b(chats|historial|conversaciones)\b""")
    private val viewMetricsPattern = Regex(
        """$navigationPrefix[^.?!]*\b(metricas|estadisticas|evaluacion|rendimiento)\b""",
    )
    private val viewSettingsPattern = Regex(
        """$navigationPrefix[^.?!]*\b(ajustes|configuracion|opciones|preferencias)\b""",
    )
    private val viewHelpPattern = Regex("""$navigationPrefix[^.?!]*\b(ayuda|instrucciones)\b""")
    private val viewAdvancedPattern = Regex(
        """$navigationPrefix[^.?!]*\b(avanzada|avanzado|pantalla avanzada)\b""",
    )
    private val viewNowPattern = Regex(
        """\b(vuelve|volver|regresa|regresar|ir|ve)\b[^.?!]*\b(inicio|principal|ahora|casa)\b""" +
            """|^\s*(inicio|principal)\s*$""",
    )
    private val systemStatusPattern = Regex(
        """\b(estado|diagnostico)\b[^.?!]*\b(sistema|modelos|equipo|servicios|todo)\b""" +
            """|\b(como\s+esta|como\s+va)\s+el\s+sistema\b""" +
            """|\btodo\s+funciona\b""" +
            """|\b(que|cuales)\s+modelos\b[^.?!]*\b(listos|disponibles|cargados|funcionan|tienes)\b""",
    )

    private val expenseTotalEarlyPattern = Regex("""\b(cuanto llevo gastado)\b""")
    private val countTotalPattern = Regex(
        """\b(cuanto llevo|cuantos? (billetes )?(llevo|tengo)|cuanto es el total""" +
            """|total (del|de el) conteo|dame el total|que total""" +
            """|cuanta plata conte|cuanto hay en el conteo|cuanta plata salio)\b""",
    )

    private val reschedulePattern = Regex(
        """\b(cambia|cambiar|mueve|mover|reprograma|reprogramar|corrige|corregir)\b""",
    )
    private val reminderWordsPattern = Regex("""\b(recordatorio|recordatorios|alarma|alarmas|temporizador)\b""")
    private val cancelPattern = Regex("""\b(cancela|cancelar|borra|borrar|elimina|eliminar|quita|quitar)\b""")
    private val clearRemindersPattern = Regex(
        """\b(cancela|cancelar|borra|borrar|elimina|eliminar|quita|quitar|limpia|limpiar)\b""" +
            """[^.?!]*\b(todos|todas|todo|toda|los|las)\b[^.?!]*""" +
            """\b(recordatorios?|alarmas?|temporizadores?)\b""",
    )
    private val lastPattern = Regex("""\b(ultimo|ultima)\b""")
    private val undoPattern = Regex(
        """\b(deshaz|deshacer|quita|quitar|borra|borrar|elimina|eliminar)\b[^.?!]*\b(ultimo|ultima)\b""",
    )
    private val resetCountPattern = Regex(
        """\b(reinicia|reiniciar|borra|borrar|limpia|limpiar|resetea|resetear)\b""" +
            """[^.?!]*\b(conteo|cuenta)\b""",
    )

    private val expenseTotalPattern = Regex(
        """\b(cuanto (he |habiamos )?gastado|cuanto llevo gastado|cuanto gaste""" +
            """|total de gastos|gastos de hoy)\b""",
    )
    private val expenseListPattern = Regex(
        """\b(que gastos|mis gastos|en que he gastado|lista de gastos""" +
            """|que compre|compras de hoy|que pague|detalle de gastos|que anote)\b""",
    )
    private val expenseAddPattern = Regex(
        """\b(gaste|gasto|anota|anotar|registra|registrar|compre|comprar""" +
            """|pague|pagar|agrega|agregar|apunta|apuntar|descuenta|descontar)\b""",
    )

    private val reminderTriggerPattern = Regex(
        """\b(recuerdame|recordatorio|recordatorios|alarma|alarmas|temporizador(es)?""" +
            """|aviso|avisame|avisar|programa(r)?|agenda(r)?|configura(r)?""" +
            """|despiertame|despertar)\b""",
    )
    private val reminderListPattern = Regex(
        """\b(que recordatorios|mis recordatorios|recordatorios (tengo|pendientes)""" +
            """|que alarma|mis alarmas|alarmas (tengo|pendientes)""" +
            """|que temporizadores tengo|temporizadores tengo""" +
            """|que tengo pendiente|que tengo para|lista de recordatorios""" +
            """|lista de alarmas|mi agenda|mi dia""" +
            """|a que hora (es|tengo) (el|la|mi|los|las)?\s*""" +
            """(recordatorio|alarma|temporizador)|cuando (es|tengo))\b""",
    )

    private val helpPattern = Regex(
        """\b(ayuda|que puedes hacer|que sabes hacer|comandos|capacidades|para que sirves""" +
            """|dame ejemplos|como te uso|que comandos)\b""",
    )
    private val timePattern = Regex(
        """\b(que hora|a que hora|hora es|dime la hora|me dice la hora|hora actual""" +
            """|que dia|que dia estamos|dia es hoy|fecha de hoy|que fecha|reloj""" +
            """|marca el reloj|hora del sistema)\b""",
    )
    private val timeUntilPattern = Regex("""\b(cuanto falta|cuanto tiempo falta|falta mucho)\b""")
    private val percentPattern = Regex(
        """(\d{1,3}|[a-zñ]+)\s*(?:por\s*ciento|%)\s*(?:de\s+)?(.+)""",
    )
    private val fractionPattern = Regex("""\b(la mitad|el doble|el triple)\s+de\s+(.+)""")
    private val arithmeticPattern = Regex(
        """(.+?)\s+(por|entre|dividido\s+entre|multiplicado\s+por|menos)\s+(.+)""",
    )
    private val changePattern = Regex(
        """\b(pagu|pago|pagar|pare|paro)[^.?!]*\b(con|vale|bale|iba|va|cuesta|precio)\b""" +
            """|\b(cuanto me devuelven|vuelto|cambio)\b""",
    )
    private val paidWordPattern = Regex("""\b(pagu|pago|pagar|pare|paro)""")
    private val priceWordPattern = Regex("""\b(vale|bale|iba|cuesta|precio)\b""")
    private val sumPattern = Regex("""\b(cuanto es|cuanto suman|suma|sumar|total de)\b""")
    private val moneyPattern = Regex(
        """\b(billete|billetes|plata|dinero|denominacion|pesos|cuanto vale|cuanta plata)\b""",
    )
    private val reminderTextFiller = Regex(
        """\b(recuerdame|configura(r)?|programa(r)?|agenda(r)?|crea(r)?|agrega(r)?""" +
            """|anota(r)?|pon(er)?|tengo|que|para|un|una|este|esta|estos|estas""" +
            """|recordatorio|recordatorios|alarma|alarmas|temporizador)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val reminderTextTime = Regex(
        """\b(pasado\s+mañana|mañana|hoy|de\s+la\s+mañana|de\s+la\s+tarde|de\s+la\s+noche""" +
            """|del\s+mediodía|de\s+la\s+medianoche|a\s+las?|en)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val rescheduleQueryNoise = Regex(
        """\b(cambia(r)?|mueve(r)?|reprograma(r)?|corrige|corregir|el|la|los|las|mi|mis""" +
            """|recordatorio|recordatorios|alarma|alarmas|temporizador|a|para|hasta""" +
            """|mañana|hoy|pasado)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val cancelQueryNoise = Regex(
        """\b(cancela(r)?|borra(r)?|elimina(r)?|quita(r)?|el|la|los|las|mi|mis""" +
            """|recordatorio|recordatorios|alarma|alarmas|temporizador)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val leadingArticle = Regex("""^\s*(de|del|la|el|los|las)\s+""", RegexOption.IGNORE_CASE)

    private val countContinuePattern = Regex(
        """\b(sigue|seguir|continua|continuar|no\s+termines|no\s+terminar""" +
            """|todavia\s+no|espera|esperae|un\s+momento|otro\s+billete""" +
            """|siguiente\s+billete|cuenta\s+este|cuenta\s+el)\b""",
    )
    private val countStopIntentPattern = Regex(
        """\b(termin\w*|finaliz\w*|acab\w*|suficiente|basta""" +
            """|deja\s+de\s+contar|deje\s+de\s+contar|hasta\s+aqui""" +
            """|cierra\s+el\s+conteo|cerrar\s+el\s+conteo|fin\s+del\s+conteo)\b""" +
            """|^\s*(ya\s+esta|listo|fin|silencio|ya)\s*[.!]*\s*$""",
    )
    private val countQuestionPattern = Regex(
        """^\s*(cuando|cuanto|que|como|donde|por\s+que|quien)\b|\?\s*$""",
    )

    fun route(text: String, now: Long): AgentRoute? {
        val folded = TextSupport.foldLower(text)
        if (walletRecountPattern.containsMatchIn(folded)) return AgentRoute("wallet_recount")
        if (repeatPattern.containsMatchIn(folded)) return AgentRoute("repeat_last")
        if (memoryPattern.containsMatchIn(folded)) return AgentRoute("memory")
        if (walletHistoryPattern.containsMatchIn(folded)) {
            return AgentRoute("wallet_history", mapOf("field" to walletHistoryField(folded)))
        }
        if (countStartPattern.containsMatchIn(folded)) {
            return if ("billetera" in folded) AgentRoute("wallet_count") else AgentRoute("count_start")
        }
        if (countAddPattern.containsMatchIn(folded)) return AgentRoute("count_add")
        if (countStopPattern.containsMatchIn(folded)) return AgentRoute("count_stop")
        if (cameraOnPattern.containsMatchIn(folded)) return AgentRoute("camera_start")
        if (cameraOffPattern.containsMatchIn(folded)) return AgentRoute("camera_stop")
        if (torchOnPattern.containsMatchIn(folded)) return AgentRoute("torch_on")
        if (torchOffPattern.containsMatchIn(folded)) return AgentRoute("torch_off")
        if (handsFreeStartPattern.containsMatchIn(folded)) return AgentRoute("hands_free_start")
        if (handsFreeStopPattern.containsMatchIn(folded)) return AgentRoute("hands_free_stop")

        if (viewChatsPattern.containsMatchIn(folded)) return AgentRoute("view_chats")
        if (viewMetricsPattern.containsMatchIn(folded)) return AgentRoute("view_metrics")
        if (viewSettingsPattern.containsMatchIn(folded)) return AgentRoute("view_settings")
        if (viewHelpPattern.containsMatchIn(folded)) return AgentRoute("view_help")
        if (viewAdvancedPattern.containsMatchIn(folded)) return AgentRoute("view_advanced")
        if (viewNowPattern.containsMatchIn(folded)) return AgentRoute("view_now")
        if (systemStatusPattern.containsMatchIn(folded)) return AgentRoute("system_status")

        if (walletSummaryPattern.containsMatchIn(folded)) return AgentRoute("wallet_summary")
        if (walletResetPattern.containsMatchIn(folded)) return AgentRoute("wallet_reset")
        if (walletOpenPattern.containsMatchIn(folded)) {
            val amounts = SpanishNumbers.amounts(text, AMOUNT_MIN)
            val addMode = walletAddCue.containsMatchIn(folded)
            val countMode = walletCountCue.containsMatchIn(folded)
            if (amounts.isNotEmpty()) {
                val cash = amounts.first()
                return when {
                    addMode -> AgentRoute("wallet_add", mapOf("cash" to cash))
                    countMode -> AgentRoute("wallet_count", mapOf("expected" to cash))
                    else -> AgentRoute("wallet_open", mapOf("cash" to cash))
                }
            }
            if (Regex("""\b(conteo|contado|contados)\b""").containsMatchIn(folded)) {
                return AgentRoute("wallet_open", mapOf("from_count" to true))
            }
            return AgentRoute("wallet_count")
        }

        if (expenseTotalEarlyPattern.containsMatchIn(folded)) return AgentRoute("expense_total")
        if (countTotalPattern.containsMatchIn(folded)) return AgentRoute("count_total")

        if (reschedulePattern.containsMatchIn(folded) &&
            reminderWordsPattern.containsMatchIn(folded)
        ) {
            val whenValue = SpanishTime.parseWhen(text, now)
            if (whenValue != null) {
                val base = text.substring(0, whenValue.start) + " " + text.substring(whenValue.end)
                var query = rescheduleQueryNoise.replace(base, " ")
                query = leadingArticle.replace(query.trim(), "")
                return AgentRoute(
                    "reminder_reschedule",
                    mapOf(
                        "due_at" to whenValue.dueAt,
                        "query" to TextSupport.trimPunctuation(query),
                        "kind" to reminderKind(text),
                    ),
                )
            }
            return AgentRoute(
                "none",
                content = "Dime la nueva hora. Por ejemplo: cambia el recordatorio de tomar agua a las cinco de la tarde.",
            )
        }

        if (cancelPattern.containsMatchIn(folded) && reminderWordsPattern.containsMatchIn(folded)) {
            if (clearRemindersPattern.containsMatchIn(folded)) return AgentRoute("reminder_clear")
            if (lastPattern.containsMatchIn(folded)) return AgentRoute("reminder_cancel_last")
            var query = cancelQueryNoise.replace(text, " ")
            query = leadingArticle.replace(query.trim(), "")
            query = TextSupport.trimPunctuation(query)
            if (query.isEmpty()) {
                return AgentRoute("reminder_cancel_last", mapOf("kind" to reminderKind(text)))
            }
            return AgentRoute("reminder_cancel", mapOf("query" to query))
        }

        if (undoPattern.containsMatchIn(folded)) return AgentRoute("ledger_undo")
        if (resetCountPattern.containsMatchIn(folded)) return AgentRoute("ledger_reset")

        if (expenseTotalPattern.containsMatchIn(folded)) return AgentRoute("expense_total")
        if (expenseListPattern.containsMatchIn(folded)) return AgentRoute("expense_list")
        if (!changePattern.containsMatchIn(folded) && expenseAddPattern.containsMatchIn(folded)) {
            val amounts = SpanishNumbers.amounts(text, AMOUNT_MIN)
            if (amounts.isNotEmpty()) {
                return AgentRoute(
                    "expense_add",
                    mapOf("amount" to amounts.first(), "concept" to expenseConcept(text)),
                )
            }
            if (Regex("""\b(gasto|gaste|compra|compre|pague|pago)\b""").containsMatchIn(folded)) {
                return AgentRoute(
                    "none",
                    content = "Dime cuánto gastaste y en qué. Por ejemplo: gasté veinte mil en taxi.",
                )
            }
        }

        val reminderLike = reminderTriggerPattern.containsMatchIn(folded) ||
            Regex("""\btengo\b[^.?!]*\ba\s+las?\b""").containsMatchIn(folded) ||
            Regex(
                """\b(que tengo pendiente|que tengo para|mi agenda|mi dia""" +
                    """|cuando (es|tengo))\b""",
            ).containsMatchIn(folded)
        if (reminderLike) {
            if (reminderListPattern.containsMatchIn(folded)) return AgentRoute("reminder_list")
            if (Regex(
                    """\b(cancela|cancelar|borra|borrar|elimina|eliminar)\s+""" +
                        """(los|las|todos|todas)?\s*(recordatorios|alarmas)\b""",
                ).containsMatchIn(folded)
            ) {
                return AgentRoute("reminder_clear")
            }
            val kind = reminderKind(text)
            val whenValue = SpanishTime.parseWhen(text, now)
            if (whenValue != null) {
                return AgentRoute(
                    "reminder_set",
                    mapOf(
                        "due_at" to whenValue.dueAt,
                        "text" to reminderText(
                            text,
                            whenValue,
                            kind.replaceFirstChar { it.uppercase() },
                        ),
                        "kind" to kind,
                    ),
                )
            }
            return AgentRoute(
                "none",
                content = "Dime cuándo te lo recuerdo. Por ejemplo: recuérdame mañana a las cuatro y media de la mañana tomar agua.",
            )
        }

        if (helpPattern.containsMatchIn(folded)) return AgentRoute("help")
        if (timePattern.containsMatchIn(folded)) {
            val scope = if (Regex("""\b(dia|fecha)\b""").containsMatchIn(folded)) "date" else "time"
            return AgentRoute("time", mapOf("scope" to scope))
        }
        if (timeUntilPattern.containsMatchIn(folded)) {
            val whenValue = SpanishTime.parseWhen(text, now)
            return if (whenValue == null) {
                AgentRoute("time_until")
            } else {
                AgentRoute("time_until", mapOf("due_at" to whenValue.dueAt))
            }
        }

        val percent = percentPattern.find(folded)
        if (percent != null) {
            val rate = SpanishNumbers.firstNumber(percent.groupValues[1])
            val base = SpanishNumbers.firstNumber(percent.groupValues[2])
            if (rate != null && base != null) {
                return AgentRoute("calc_percent", mapOf("rate" to rate, "base" to base))
            }
        }

        val fraction = fractionPattern.find(folded)
        if (fraction != null) {
            val base = SpanishNumbers.firstNumber(fraction.groupValues[2])
            if (base != null) {
                val factor = when {
                    fraction.groupValues[1].contains("mitad") -> 0.5
                    fraction.groupValues[1].contains("doble") -> 2.0
                    else -> 3.0
                }
                return AgentRoute(
                    "calc_math",
                    mapOf("left" to base, "right" to factor, "operator" to "mul"),
                )
            }
        }

        val arithmetic = arithmeticPattern.find(folded)
        if (arithmetic != null && "por ciento" !in folded) {
            val left = SpanishNumbers.firstNumber(arithmetic.groupValues[1])
            val right = SpanishNumbers.firstNumber(arithmetic.groupValues[3])
            if (left != null && right != null) {
                val operator = when (arithmetic.groupValues[2].replace(Regex("""\s+"""), " ")) {
                    "por", "multiplicado por" -> "mul"
                    "entre", "dividido entre" -> "div"
                    else -> "sub"
                }
                if (operator != "div" || right != 0L) {
                    return AgentRoute(
                        "calc_math",
                        mapOf("left" to left, "right" to right, "operator" to operator),
                    )
                }
            }
        }

        val spans = SpanishNumbers.amountSpans(text)
        val changeLike = changePattern.containsMatchIn(folded) ||
            (spans.size >= 2 && (paidWordPattern.containsMatchIn(folded) ||
                priceWordPattern.containsMatchIn(folded)))
        if (changeLike) {
            val (paid, price) = changeAmounts(text)
            val arguments = LinkedHashMap<String, Any>()
            if (paid != null) arguments["paid"] = paid
            if (price != null) arguments["price"] = price
            return AgentRoute("calc_change", arguments)
        }

        if (sumPattern.containsMatchIn(folded) ||
            ("mas" in folded && SpanishNumbers.amounts(text).size >= 2)
        ) {
            return AgentRoute("calc_sum", mapOf("amounts" to SpanishNumbers.amounts(text, minimum = 1L)))
        }

        if (moneyPattern.containsMatchIn(folded)) {
            return AgentRoute(
                "inspect_money",
                mapOf("expected" to SpanishNumbers.expectedAmountPhrase(text)),
            )
        }
        return null
    }

    fun isCountQuestion(text: String): Boolean =
        countQuestionPattern.containsMatchIn(TextSupport.foldLower(text))

    fun classifyCountIntent(text: String): String? {
        val folded = TextSupport.foldLower(text)
        if (folded.isEmpty() || countQuestionPattern.containsMatchIn(folded)) return null
        if (countContinuePattern.containsMatchIn(folded)) return "continue"
        if (countStopIntentPattern.containsMatchIn(folded)) return "stop"
        return null
    }

    private fun walletHistoryField(folded: String): String = when {
        Regex("""\b(conte|contados|billetes)\b""").containsMatchIn(folded) -> "last_count"
        Regex("""\b(abri|abrir|apertura|empece)\b""").containsMatchIn(folded) -> "last_open"
        else -> "history"
    }

    private fun reminderKind(text: String): String {
        val folded = TextSupport.foldLower(text)
        return when {
            "alarma" in folded -> ReminderStore.KIND_ALARM
            "temporizador" in folded -> ReminderStore.KIND_TIMER
            else -> ReminderStore.KIND_REMINDER
        }
    }

    private fun reminderText(
        text: String,
        whenValue: SpanishTime.When,
        default: String,
    ): String {
        var cleaned = text
        if (whenValue.end > whenValue.start && whenValue.end <= cleaned.length) {
            cleaned = cleaned.substring(0, whenValue.start) + " " + cleaned.substring(whenValue.end)
        }
        cleaned = reminderTextFiller.replace(cleaned, " ")
        cleaned = reminderTextTime.replace(cleaned, " ")
        return TextSupport.trimPunctuation(TextSupport.collapse(cleaned)).ifEmpty { default }
    }

    private fun expenseConcept(text: String): String {
        val match = Regex("""\ben\s+([^.;]+)$""", RegexOption.IGNORE_CASE).find(text)
            ?: Regex("""\bpara\s+([^.;]+)$""", RegexOption.IGNORE_CASE).find(text)
        return match?.groupValues?.get(1)?.let { TextSupport.trimPunctuation(it) } ?: "gasto"
    }

    private fun changeAmounts(text: String): Pair<Long?, Long?> {
        var spans = SpanishNumbers.amountSpans(text)
        if (spans.size >= 2 && spans[0].value < 1_000L && spans[1].value < 1_000L) {
            // In everyday Colombian speech "pagué con 50" means 50.000.
            spans = spans.map { it.copy(value = it.value * 1_000L) }
        }
        if (spans.size >= 2) {
            if (spans[0].value < 1_000L && spans[1].value >= 1_000L) {
                spans = listOf(spans[0].copy(value = spans[0].value * 1_000L)) + spans.drop(1)
            } else if (spans[1].value < 1_000L && spans[0].value >= 1_000L) {
                spans = spans.dropLast(1) + spans.last().copy(value = spans.last().value * 1_000L)
            }
        }
        val amounts = spans.filter { it.value >= 1_000L }
        if (amounts.size < 2) return (amounts.firstOrNull()?.value) to null

        val folded = TextSupport.foldLower(text)
        val paidAt = paidWordPattern.find(folded)
        val priceAt = priceWordPattern.find(folded)
        val paid = amounts.firstOrNull { paidAt != null && it.start > paidAt.range.first }?.value
        val price = amounts.firstOrNull { priceAt != null && it.start > priceAt.range.first }?.value
        if (paid != null && price != null && paid != price) return paid to price
        if (paid != null && price == null && paidAt != null) {
            val after = amounts.filter { it.start > paidAt.range.first }
            if (after.size >= 2) return after[0].value to after[1].value
        }
        if (priceAt != null && paidAt == null && amounts.size >= 2) {
            val price = amounts.firstOrNull { it.start > priceAt.range.first } ?: amounts.last()
            val paid = amounts.firstOrNull { it.start < price.start } ?: amounts.first()
            return paid.value to price.value
        }
        return amounts[0].value to amounts[1].value
    }
}
