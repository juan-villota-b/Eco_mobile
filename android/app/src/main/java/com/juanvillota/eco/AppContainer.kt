package com.juanvillota.eco

import android.content.Context
import com.juanvillota.eco.core.AgentEngine
import com.juanvillota.eco.core.ChatStore
import com.juanvillota.eco.core.ExpenseStore
import com.juanvillota.eco.core.Ledger
import com.juanvillota.eco.core.MetricsStore
import com.juanvillota.eco.core.ReminderStore
import com.juanvillota.eco.core.SettingsStore
import com.juanvillota.eco.llm.LlmManager
import com.juanvillota.eco.nlu.IntentRouter
import com.juanvillota.eco.platform.DiagnosticsExporter
import com.juanvillota.eco.platform.NotificationHelper
import com.juanvillota.eco.platform.ReminderScheduler
import com.juanvillota.eco.speech.AndroidTts
import com.juanvillota.eco.speech.VoskAsr
import com.juanvillota.eco.vision.VisionEngine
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
    val intentRouter = IntentRouter(appContext)
    val scheduler = ReminderScheduler(appContext, reminders)
    val diagnostics = DiagnosticsExporter(appContext)

    val agent = AgentEngine(
        appContext = appContext,
        settings = settings,
        metrics = metrics,
        chats = chats,
        ledger = ledger,
        reminders = reminders,
        expenses = expenses,
        vision = vision,
        intentRouter = intentRouter,
    )

    init {
        NotificationHelper.createChannels(appContext)
        // TextToSpeech must be created on the main thread; AppContainer is
        // built from Application.onCreate, which is the main thread.
        tts.initialize()
        scope.launch {
            settings.settings.collect { values ->
                vision.setThreshold(values.confidenceThreshold)
                vision.setCandidateThreshold(values.candidateThreshold)
            }
        }
        scope.launch { vision.initialize() }
        scope.launch { asr.ensureModel() }
        scope.launch { llm.refreshState() }
        scope.launch { intentRouter.load() }
        scope.launch { scheduler.rescheduleAll() }
    }
}
