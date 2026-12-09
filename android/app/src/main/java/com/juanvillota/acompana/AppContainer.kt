package com.juanvillota.acompana

import android.content.Context
import com.juanvillota.acompana.core.AgentEngine
import com.juanvillota.acompana.core.ChatStore
import com.juanvillota.acompana.core.ExpenseStore
import com.juanvillota.acompana.core.Ledger
import com.juanvillota.acompana.core.MetricsStore
import com.juanvillota.acompana.core.ReminderStore
import com.juanvillota.acompana.core.SettingsStore
import com.juanvillota.acompana.llm.LlmManager
import com.juanvillota.acompana.speech.AndroidTts
import com.juanvillota.acompana.speech.VoskAsr
import com.juanvillota.acompana.vision.VisionEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settings = SettingsStore(appContext)
    val metrics = MetricsStore(appContext)
    val chats = ChatStore(appContext)
    val ledger = Ledger(appContext)
    val reminders = ReminderStore(appContext)
    val expenses = ExpenseStore(appContext)
    val vision = VisionEngine(appContext)
    val tts = AndroidTts(appContext)
    val asr = VoskAsr(appContext)
    val llm = LlmManager(appContext)

    val agent = AgentEngine(
        context = appContext,
        settings = settings,
        metrics = metrics,
        chats = chats,
        ledger = ledger,
        reminders = reminders,
        expenses = expenses,
        vision = vision,
        tts = tts,
        llm = llm,
    )

    init {
        scope.launch { vision.initialize() }
        scope.launch { asr.ensureModel() }
        scope.launch { llm.refreshState() }
    }
}
