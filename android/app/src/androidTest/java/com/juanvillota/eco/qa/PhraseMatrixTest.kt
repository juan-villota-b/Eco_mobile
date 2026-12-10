package com.juanvillota.eco.qa

import android.content.Context
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.juanvillota.eco.MainActivity
import com.juanvillota.eco.contract.AgentResult
import com.juanvillota.eco.core.AgentEngine
import com.juanvillota.eco.core.ChatStore
import com.juanvillota.eco.core.ExpenseStore
import com.juanvillota.eco.core.Ledger
import com.juanvillota.eco.core.MetricsStore
import com.juanvillota.eco.core.ReminderStore
import com.juanvillota.eco.core.SettingsStore
import com.juanvillota.eco.nlu.IntentRouter
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device matrix for the phrases a user actually says. It uses the real
 * IntentRouter model and the deterministic AgentRouter, without the UI and
 * without network tools.
 */
@RunWith(AndroidJUnit4::class)
class PhraseMatrixTest {

    @get:Rule
    val activity = ActivityScenarioRule(MainActivity::class.java)

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val roots = mutableListOf<File>()

    @After
    fun tearDown() {
        roots.forEach { runCatching { it.deleteRecursively() } }
    }

    private class Harness(
        val engine: AgentEngine,
        val ledger: Ledger,
        val expenses: ExpenseStore,
        val reminders: ReminderStore,
    )

    private fun harness(): Harness {
        val root = File(context.cacheDir, "phrase-matrix-${System.nanoTime()}")
        root.mkdirs()
        roots += root
        val now = LocalDateTime.of(2026, 12, 10, 10, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val settings = SettingsStore(File(root, "settings.json"))
        val metrics = MetricsStore(File(root, "metrics.jsonl"))
        val chats = ChatStore(File(root, "chats.json"))
        val ledger = Ledger(File(root, "ledger.json"))
        val reminders = ReminderStore(File(root, "reminders.json"))
        val expenses = ExpenseStore(File(root, "expenses.json"))
        val router = IntentRouter(context).also { it.load() }
        val engine = AgentEngine(
            appContext = context,
            settings = settings,
            metrics = metrics,
            chats = chats,
            ledger = ledger,
            reminders = reminders,
            expenses = expenses,
            vision = null,
            intentRouter = router,
            tts = null,
            clock = { now },
        )
        return Harness(engine, ledger, expenses, reminders)
    }

    private fun Harness.say(text: String): AgentResult = runBlocking {
        engine.handle(text)
    }

    private fun assertAction(expected: String, result: AgentResult) {
        assertEquals("frase inesperada: ${result.spoken}", expected, result.action)
    }

    @Test
    fun deterministicCriticalPhrases() {
        val h = harness()
        assertAction("time", h.say("¿Qué hora es?"))
        assertAction("time", h.say("¿Qué día es hoy?"))
        assertAction("calc_sum", h.say("cuánto es 50 mil más 20 mil"))
        assertAction("calc_percent", h.say("el 20 por ciento de 50 mil"))
        assertAction("calc_change", h.say("pagué con 50 y vale 32"))
        assertAction("torch_on", h.say("prende la linterna"))
        assertAction("torch_off", h.say("apaga la linterna"))
        assertAction("volume_control", h.say("sube el volumen"))
        assertAction("volume_control", h.say("baja el volumen"))
        assertAction("battery_status", h.say("¿cómo está la batería?"))
        assertAction("system_status", h.say("estado del sistema"))
        assertAction("view_settings", h.say("abre los ajustes"))
        assertAction("view_advanced", h.say("abre la pantalla avanzada"))
        assertAction("camera_start", h.say("Activa la cámara"))
        assertAction("camera_stop", h.say("Apaga la cámara"))
        assertAction("help", h.say("ayuda"))
    }

    @Test
    fun walletAndExpensePhrases() {
        val h = harness()
        assertAction("wallet_reset", h.say("reinicia la billetera"))
        assertAction("wallet_open", h.say("empecé el día con cien mil pesos"))
        assertEquals(100_000L, h.expenses.cashSummary().openingCash)
        assertAction("wallet_open", h.say("agrega cincuenta mil a la billetera"))
        assertEquals(150_000L, h.expenses.cashSummary().openingCash)
        assertAction("expense_add", h.say("gasté quince mil en taxi"))
        assertTrue(h.say("¿cuánto me queda?").spoken.contains("ciento treinta y cinco mil"))
        assertTrue(h.say("¿qué compré hoy?").spoken.contains("taxi"))
        assertAction("wallet_history", h.say("historial de la billetera"))
        assertAction("expense_total", h.say("¿cuánto he gastado?"))
    }

    @Test
    fun countingPhrases() {
        val h = harness()
        assertAction("count_start", h.say("empieza a contar"))
        assertAction("count_total", h.say("¿cuánto llevo?"))
        assertAction("count_stop", h.say("termina de contar"))
    }

    @Test
    fun memoryAndMultiOrderPhrases() {
        val h = harness()
        val time = h.say("¿Qué hora es?")
        assertAction("time", time)
        val memory = h.say("¿Qué me dijiste?")
        assertAction("memory", memory)
        assertTrue(memory.spoken.contains("Son las", ignoreCase = true))

        val multi = h.say("dime la hora y anota cinco mil en pan")
        assertAction("multi", multi)
        assertTrue(multi.spoken.contains("cinco mil"))
        assertTrue(h.expenses.today().any { it.amount == 5_000L && it.concept.contains("pan") })

        assertAction("memory", h.say("resumen de la conversación"))
    }

    @Test
    fun reminderPhrases() {
        val h = harness()
        val created = h.say("recuérdame a las seis y media de la mañana tomar agua")
        assertAction("reminder_set", created)
        assertTrue(h.reminders.pending().any { "tomar agua" in it.text })
        val cancelled = h.say("cancela el recordatorio de tomar agua")
        assertAction("reminder_cancel", cancelled)
        assertTrue(h.reminders.pending().none { "tomar agua" in it.text })
    }
}
