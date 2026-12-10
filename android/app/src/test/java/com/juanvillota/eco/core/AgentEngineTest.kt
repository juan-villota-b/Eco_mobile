package com.juanvillota.eco.core

import com.juanvillota.eco.contract.Destination
import com.juanvillota.eco.contract.VisionPort
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AgentEngineTest {
    private val dirs = mutableListOf<File>()

    private fun newDir(): File = newTempDir().also { dirs += it }

    @After
    fun tearDown() {
        dirs.forEach { cleanup(it) }
    }

    private class Harness(
        root: File,
        val now: Long,
        vision: VisionPort?,
    ) {
        val settings = SettingsStore(File(root, "settings.json"))
        val metrics = MetricsStore(File(root, "metrics.jsonl"))
        val chats = ChatStore(File(root, "chats.json"))
        val ledger = Ledger(File(root, "ledger.json"))
        val reminders = ReminderStore(File(root, "reminders.json"))
        val expenses = ExpenseStore(File(root, "expenses.json"))
        val engine = AgentEngine(
            settings,
            metrics,
            chats,
            ledger,
            reminders,
            expenses,
            vision,
        ) { now }
    }

    private fun harness(
        vision: VisionPort? = null,
    ): Harness = Harness(newDir(), localMillis(2026, 12, 8, 10, 0), vision)

    @Test
    fun answersTimeFromTheDeterministicClock() = runTest {
        val h = harness()
        val result = h.engine.handle("¿Qué hora es?")
        assertEquals("time", result.action)
        assertTrue(result.spoken.contains("diez"))
        assertTrue(result.spoken.contains("mañana"))
    }

    @Test
    fun answersDateFromTheDeterministicCalendar() = runTest {
        val h = harness()
        val result = h.engine.handle("¿Qué día es hoy?")
        assertEquals("time", result.action)
        assertTrue(result.spoken.contains("martes"))
        assertTrue(result.spoken.contains("diciembre"))
    }

    @Test
    fun countsBillsStartAddTotalAndStop() = runTest {
        val h = harness(vision = FakeVisionPort(visionOf(20_000)))
        assertEquals("count_start", h.engine.handle("Empieza a contar").action)

        val added = h.engine.handle("Cuenta este billete")
        assertEquals("count_add", added.action)
        assertTrue(added.spoken.contains("veinte mil pesos"))
        assertEquals(20_000L, h.ledger.snapshot().total)

        val total = h.engine.handle("¿Cuánto llevo?")
        assertEquals("count_total", total.action)
        assertTrue(total.spoken.contains("veinte mil pesos"))

        val stopped = h.engine.handle("Termina de contar")
        assertEquals("count_stop", stopped.action)
        assertTrue(stopped.spoken.contains("Conteo terminado"))
    }

    @Test
    fun manualCountAcceptsTheSameBillTwice() = runTest {
        val h = harness(vision = FakeVisionPort(visionOf(20_000)))
        h.engine.handle("Empieza a contar")
        h.engine.handle("Cuenta este billete")
        h.engine.handle("Cuenta este billete")
        assertEquals(40_000L, h.ledger.snapshot().total)
        assertEquals(2, h.ledger.snapshot().count)
    }

    @Test
    fun continuesCountingWithShortPhrase() = runTest {
        val h = harness(vision = FakeVisionPort(visionOf(10_000)))
        h.engine.handle("Empieza a contar")
        val result = h.engine.handle("Sigue contando")
        assertEquals("count_continue", result.action)
        assertTrue(result.spoken.contains("Sigo contando"))
    }

    @Test
    fun tracksExpensesAndAnswersTotal() = runTest {
        val h = harness()
        val added = h.engine.handle("Gasté veinte mil en taxi")
        assertEquals("expense_add", added.action)
        assertTrue(added.spoken.contains("Anoté veinte mil pesos en taxi"))

        val total = h.engine.handle("¿Cuánto llevo gastado?")
        assertEquals("expense_total", total.action)
        assertTrue(total.spoken.contains("veinte mil pesos"))

        val list = h.engine.handle("¿Qué gastos tengo?")
        assertEquals("expense_list", list.action)
        assertTrue(list.spoken.contains("taxi"))
    }

    @Test
    fun tracksWalletCashPurchasesAndRemaining() = runTest {
        val h = harness()
        val opened = h.engine.handle("Empecé el día con cien mil pesos")
        assertEquals("wallet_open", opened.action)
        assertTrue(opened.spoken.contains("cien mil pesos"))

        val purchase = h.engine.handle("Gasté veinte mil en taxi")
        assertEquals("expense_add", purchase.action)
        assertTrue(purchase.spoken.contains("Te quedan ochenta mil pesos"))

        val summary = h.engine.handle("¿Cuánto me queda?")
        assertEquals("wallet_summary", summary.action)
        assertTrue(summary.spoken.contains("cien mil pesos"))
        assertTrue(summary.spoken.contains("veinte mil pesos"))
        assertTrue(summary.spoken.contains("ochenta mil pesos"))
    }

    @Test
    fun controlsTheTorch() = runTest {
        val h = harness()
        assertEquals("torch_on", h.engine.handle("Prende el flash").action)
        assertEquals("torch_off", h.engine.handle("Apaga la linterna").action)
    }

    @Test
    fun opensTheWalletFromTheCountedCash() = runTest {
        val h = harness(vision = FakeVisionPort(visionOf(20_000)))
        h.engine.handle("Empieza a contar")
        h.engine.handle("Cuenta este billete")
        h.engine.handle("Termina de contar")
        val opened = h.engine.handle("Abre la billetera con el conteo")
        assertEquals("wallet_open", opened.action)
        assertTrue(opened.spoken.contains("veinte mil pesos"))
        assertEquals(20_000L, h.expenses.cashSummary(h.now).openingCash)
    }

    @Test
    fun createsReminderWithAlarmMetadataAndListsIt() = runTest {
        val h = harness()
        val created = h.engine.handle("Recuérdame a las 4 y media de la mañana tomar agua")
        assertEquals("reminder_set", created.action)
        assertNotNull(created.meta["reminder_id"])
        assertNotNull(created.meta["due_at"])
        assertEquals(ReminderStore.KIND_REMINDER, created.meta["kind"])
        assertTrue(created.spoken.contains("tomar agua"))
        assertTrue(created.spoken.contains("mañana"))

        val due = SpanishTime.zoned(created.meta.getValue("due_at").toLong())
        assertEquals(9, due.dayOfMonth)
        assertEquals(4, due.hour)
        assertEquals(30, due.minute)

        val list = h.engine.handle("¿Qué recordatorios tengo?")
        assertEquals("reminder_list", list.action)
        assertTrue(list.spoken.contains("tomar agua"))

        val cancelled = h.engine.handle("Cancela el recordatorio de tomar agua")
        assertEquals("reminder_cancel", cancelled.action)
        assertTrue(h.reminders.pending().isEmpty())
    }

    @Test
    fun clearsEveryReminderWithNaturalPhrases() = runTest {
        val h = harness()
        h.engine.handle("Recuérdame a las 4 y media de la mañana tomar agua")
        h.engine.handle("Recuérdame a las 5 de la tarde llamar a mamá")
        assertEquals(2, h.engine.pendingReminders().size)

        val cleared = h.engine.handle("quita todo recordatorios")
        assertEquals("reminder_clear", cleared.action)
        assertTrue(h.engine.pendingReminders().isEmpty())
    }

    @Test
    fun reminderListSummarizesInsteadOfReadingGarbage() = runTest {
        val h = harness()
        val noisy = "ponme debo de ver el capitulo uno de juan pis ocho de la noche " +
            "mañana a las ocho en punto de la mañana activa y quiero tienes que ver " +
            "capitulo puta capitulo de la serie guam pis ver capitulo"
        h.reminders.addAt(noisy, h.now + 60_000, ReminderStore.KIND_REMINDER)
        val result = h.engine.handle("¿Qué recordatorios hay?")
        assertEquals("reminder_list", result.action)
        assertTrue(result.spoken.contains("un recordatorio pendiente"))
        assertTrue(result.spoken.contains("próximo"))
        assertTrue(result.spoken.length < 220)
        assertFalse(result.spoken.contains(noisy))
    }

    @Test
    fun createsAlarmAndTimerKinds() = runTest {
        val h = harness()
        val alarm = h.engine.handle("Pon una alarma a las cinco de la tarde para llamar a mamá")
        assertEquals("reminder_set", alarm.action)
        assertEquals(ReminderStore.KIND_ALARM, alarm.meta["kind"])
        val timer = h.engine.handle("Programa un temporizador de 10 minutos")
        assertEquals("reminder_set", timer.action)
        assertEquals(ReminderStore.KIND_TIMER, timer.meta["kind"])
        assertEquals(2, h.reminders.pending().size)
    }

    @Test
    fun computesChangeBetweenFiftyThousandAndThirtyTwoThousand() = runTest {
        val h = harness()
        val result = h.engine.handle("Pagué con cincuenta mil y vale treinta y dos mil")
        assertEquals("calc_change", result.action)
        assertTrue(result.spoken.contains("dieciocho mil pesos"))
    }

    @Test
    fun sumsTwoAmounts() = runTest {
        val h = harness()
        val result = h.engine.handle("¿Cuánto es cinco mil más veinte mil?")
        assertEquals("calc_sum", result.action)
        assertTrue(result.spoken.contains("veinticinco mil pesos"))
    }

    @Test
    fun computesPercentAndMultiplication() = runTest {
        val h = harness()
        val percent = h.engine.handle("¿Cuánto es el 10 por ciento de 50 mil?")
        assertEquals("calc_percent", percent.action)
        assertTrue(percent.spoken.contains("cinco mil pesos"))

        val product = h.engine.handle("¿Cuánto es veinte mil por tres?")
        assertEquals("calc_math", product.action)
        assertTrue(product.spoken.contains("sesenta mil pesos"))
    }

    @Test
    fun repeatsTheLastAssistantAnswer() = runTest {
        val h = harness()
        val first = h.engine.handle("¿Qué hora es?")
        val repeated = h.engine.handle("Repite, por favor")
        assertEquals("repeat_last", repeated.action)
        assertEquals(first.spoken, repeated.spoken)
    }

    @Test
    fun openConversationUsesCannedFallback() = runTest {
        val h = harness()
        val result = h.engine.handle("Cuéntame algo sobre Bogotá")
        assertEquals("chat", result.action)
        assertTrue(result.spoken.contains("No entendí"))
    }

    @Test
    fun explainsMoneyInspectionWithoutVision() = runTest {
        val h = harness()
        val result = h.engine.handle("¿Qué billete tengo?")
        assertEquals("inspect_money", result.action)
        assertTrue(result.spoken.contains("visión") || result.spoken.contains("cámara"))
    }

    @Test
    fun inspectsASingleBillWithConfidence() = runTest {
        val h = harness(vision = FakeVisionPort(visionOf(20_000)))
        val result = h.engine.handle("¿Qué billete tengo?")
        assertEquals("inspect_money", result.action)
        assertTrue(result.spoken.contains("veinte mil pesos"))
        assertTrue(result.spoken.contains("97 por ciento"))
        assertEquals("20000", result.meta["denomination"])
    }

    @Test
    fun comparesTheExpectedBillDenomination() = runTest {
        val h = harness(vision = FakeVisionPort(visionOf(20_000)))
        val result = h.engine.handle("¿Este billete es de cincuenta mil?")
        assertEquals("inspect_money", result.action)
        assertTrue(result.spoken.contains("No."))
        assertTrue(result.spoken.contains("cincuenta mil pesos"))
    }

    @Test
    fun asksForOneBillAtATimeWhenSeveralAreVisible() = runTest {
        val h = harness(vision = FakeVisionPort(visionOf(20_000, 5_000, status = "multiple")))
        val result = h.engine.handle("¿Qué billetes tengo?")
        assertEquals("inspect_money", result.action)
        assertTrue(result.spoken.contains("más de un billete"))
    }

    @Test
    fun navigatesThroughDestinations() = runTest {
        val h = harness()
        assertEquals(Destination.CHATS, h.engine.handle("Abre los chats").navigate)
        assertEquals(Destination.METRICS, h.engine.handle("Abre las métricas").navigate)
        assertEquals(Destination.SETTINGS, h.engine.handle("Abre los ajustes").navigate)
        assertEquals(Destination.HELP, h.engine.handle("Abre la ayuda").navigate)
        assertEquals(Destination.ADVANCED, h.engine.handle("Abre la pantalla avanzada").navigate)
        assertEquals(Destination.NOW, h.engine.handle("Vuelve al inicio").navigate)
    }

    @Test
    fun controlsHandsFreeAndAudio() = runTest {
        val h = harness()
        assertEquals("hands_free_start", h.engine.handle("Activa manos libres").action)
        assertEquals("hands_free_stop", h.engine.handle("Desactiva manos libres").action)
    }

    @Test
    fun reportsSystemStatusFromThePorts() = runTest {
        val h = harness(vision = FakeVisionPort(visionOf(10_000)))
        val result = h.engine.handle("Estado del sistema")
        assertEquals("system_status", result.action)
        assertTrue(result.spoken.contains("visión"))
        assertTrue(result.spoken.contains("conteo"))
    }

    @Test
    fun recordsChatsAndMetricsForEachTurn() = runTest {
        val h = harness()
        h.engine.handle("¿Qué hora es?")
        assertEquals(1, h.chats.count())
        assertTrue(h.chats.lastAssistant().contains("diez"))
        val agent = h.metrics.section("agent")
        assertEquals(1, agent.eventCount)
        assertEquals(1, agent.counts["time"])
    }

    @Test
    fun emptyTextReturnsAUsefulPrompt() = runTest {
        val h = harness()
        val result = h.engine.handle("   ")
        assertEquals("none", result.action)
        assertTrue(result.spoken.isNotBlank())
        assertEquals(1, h.chats.count())
    }

    @Test
    fun undoesAndResetsTheLedgerByVoice() = runTest {
        val h = harness(vision = FakeVisionPort(visionOf(10_000)))
        h.engine.handle("Empieza a contar")
        h.engine.handle("Cuenta este billete")
        val undone = h.engine.handle("Deshaz el último")
        assertEquals("ledger_undo", undone.action)
        assertEquals(0L, h.ledger.snapshot().total)
        h.engine.handle("Cuenta este billete")
        val reset = h.engine.handle("Reinicia el conteo")
        assertEquals("ledger_reset", reset.action)
        assertEquals(0L, h.ledger.snapshot().total)
    }

    @Test
    fun auditNaturalRouterPhrases() = runTest {
        val h = harness()
        val cases = listOf(
            "dime la hora" to "time",
            "hora actual" to "time",
            "qué día estamos" to "time",
            "repítelo" to "repeat_last",
            "no escuché" to "repeat_last",
            "vamos a contar billetes" to "count_start",
            "quiero contar plata" to "count_start",
            "abre la cámara para contar" to "count_start",
            "agrega este billete" to "count_add",
            "toma este billete" to "count_add",
            "termina de contar" to "count_stop",
            "ya no cuentes más" to "count_stop",
            "cierra el conteo" to "count_stop",
            "cuánta plata conté" to "count_total",
            "cuánta plata salió" to "count_total",
            "cuánto hay en el conteo" to "count_total",
            "cuánta plata me queda" to "wallet_summary",
            "cuánto hay en la billetera" to "wallet_summary",
            "borra los gastos de hoy" to "wallet_reset",
            "activa la escucha continua" to "hands_free_start",
            "deja de escuchar" to "hands_free_stop",
            "cómo está el sistema" to "system_status",
            "qué compré hoy" to "expense_list",
            "compré almuerzo por 12 mil" to "expense_add",
            "dame ejemplos" to "help",
            "qué temporizadores tengo" to "reminder_list",
            "despiértame a las 5 y media" to "reminder_set",
            "apaga la luz" to "torch_off",
        )
        for ((text, expected) in cases) {
            val result = h.engine.handle(text)
            assertEquals(text, expected, result.action)
        }

        val change = h.engine.handle("me devuelven de 50 mil si vale 32 mil")
        assertEquals("calc_change", change.action)
        assertTrue(change.spoken.contains("dieciocho mil"))

        val half = h.engine.handle("la mitad de 50 mil")
        assertEquals("calc_math", half.action)
        assertTrue(half.spoken.contains("veinticinco mil"))

        val sum = h.engine.handle("cuánto es 100 más 50")
        assertEquals("calc_sum", sum.action)
        assertTrue(sum.spoken.contains("ciento cincuenta"))
    }

    @Test
    fun remembersTheLastAssistantAnswer() = runTest {
        val h = harness()
        h.engine.handle("¿Qué hora es?")
        val result = h.engine.handle("¿Qué me dijiste?")
        assertEquals("memory", result.action)
        assertTrue(result.spoken.contains("diez"))
    }

    @Test
    fun remembersTheLastExpense() = runTest {
        val h = harness()
        h.engine.handle("Gasté veinte mil en taxi")
        val result = h.engine.handle("¿Cuál fue mi último gasto?")
        assertEquals("memory", result.action)
        assertTrue(result.spoken.contains("veinte mil"))
        assertTrue(result.spoken.contains("taxi"))
    }

    @Test
    fun executesConcatenatedOrdersInSequence() = runTest {
        val h = harness()
        val result = h.engine.handle("Dime la hora y anota cinco mil en taxi")
        assertEquals("multi", result.action)
        assertTrue(result.spoken.contains("diez"))
        assertTrue(result.spoken.contains("cinco mil"))
        assertTrue(h.expenses.today(h.now).any { it.amount == 5_000L })
    }

    @Test
    fun summaryMentionsPreviousTurns() = runTest {
        val h = harness()
        h.engine.handle("¿Qué hora es?")
        h.engine.handle("Gasté diez mil en pan")
        val result = h.engine.handle("Resumen de la conversación")
        assertEquals("memory", result.action)
        assertTrue(result.spoken.contains("hablamos"))
    }

    @Test
    fun walletOpeningCountsBillsConfirmsAndPersists() = runTest {
        val h = harness(vision = FakeVisionPort(visionOf(20_000)))
        val started = h.engine.handle("Abre la billetera")
        assertEquals("count_start", started.action)
        assertTrue(started.spoken.contains("contar"))
        assertTrue(h.ledger.snapshot().counting)

        h.engine.handle("Cuenta este billete")
        h.engine.handle("Cuenta este billete")
        val stopped = h.engine.handle("Termina de contar")
        assertEquals("wallet_confirm", stopped.action)
        assertTrue(stopped.spoken.contains("cuarenta mil"))
        assertFalse(h.ledger.snapshot().counting)

        val confirmed = h.engine.handle("Sí")
        assertEquals("wallet_open", confirmed.action)
        assertEquals(40_000L, h.expenses.cashSummary(h.now).openingCash)
        val movement = h.expenses.walletHistory().last()
        assertEquals("open", movement.kind)
        assertEquals(2, movement.bills[20_000])
    }

    @Test
    fun walletCountCanBeRetriedBeforeOpening() = runTest {
        val h = harness(vision = FakeVisionPort(visionOf(10_000)))
        h.engine.handle("Pon plata en la billetera")
        h.engine.handle("Cuenta este billete")
        h.engine.handle("Termina de contar")

        val retry = h.engine.handle("Reintenta el conteo")
        assertEquals("count_start", retry.action)
        assertEquals(0L, h.ledger.snapshot().total)
        assertTrue(h.ledger.snapshot().counting)

        h.engine.handle("Cuenta este billete")
        h.engine.handle("Termina de contar")
        h.engine.handle("Sí")
        assertEquals(10_000L, h.expenses.cashSummary(h.now).openingCash)
    }

    @Test
    fun addsCashToAnAlreadyOpenWallet() = runTest {
        val h = harness()
        h.engine.handle("Empecé el día con cien mil pesos")
        val added = h.engine.handle("Agrega cincuenta mil a la billetera")
        assertEquals("wallet_open", added.action)
        assertEquals(150_000L, h.expenses.cashSummary(h.now).openingCash)
        assertEquals("add", h.expenses.walletHistory().last().kind)
    }

    @Test
    fun answersTheLastWalletOpeningAndCount() = runTest {
        val h = harness(vision = FakeVisionPort(visionOf(20_000)))
        h.engine.handle("Abre la billetera")
        h.engine.handle("Cuenta este billete")
        h.engine.handle("Termina de contar")
        h.engine.handle("Sí")

        val opening = h.engine.handle("¿Cómo abrí la billetera?")
        assertEquals("wallet_history", opening.action)
        assertTrue(opening.spoken.contains("veinte mil"))

        val counted = h.engine.handle("¿Cuánto conté?")
        assertEquals("wallet_history", counted.action)
        assertTrue(counted.spoken.contains("1 de veinte mil"))
    }

    @Test
    fun expensesSubtractFromTheCountedWallet() = runTest {
        val h = harness(vision = FakeVisionPort(visionOf(20_000)))
        h.engine.handle("Abre la billetera")
        h.engine.handle("Cuenta este billete")
        h.engine.handle("Cuenta este billete")
        h.engine.handle("Termina de contar")
        h.engine.handle("Sí")

        val spend = h.engine.handle("Gasté quince mil en taxi")
        assertEquals("expense_add", spend.action)
        assertTrue(spend.spoken.contains("Te quedan veinticinco mil pesos"))

        val summary = h.engine.handle("¿Cuánto me queda?")
        assertEquals("wallet_summary", summary.action)
        assertTrue(summary.spoken.contains("veinticinco mil pesos"))
    }

    @Test
    fun controlsCameraByVoice() = runTest {
        val h = harness()
        assertEquals("camera_start", h.engine.handle("Activa la cámara").action)
        assertEquals("camera_stop", h.engine.handle("Apaga la cámara").action)
        assertEquals("camera_start", h.engine.handle("Prende la cámara").action)
    }
}
