package com.juanvillota.eco.ui

import android.Manifest
import android.app.ActivityManager
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.juanvillota.eco.AppContainer
import com.juanvillota.eco.BuildConfig
import com.juanvillota.eco.EcoApp
import com.juanvillota.eco.contract.AgentResult
import com.juanvillota.eco.contract.ChatUi
import com.juanvillota.eco.contract.CountUi
import com.juanvillota.eco.contract.Destination
import com.juanvillota.eco.contract.DownloadState
import com.juanvillota.eco.contract.EcoActions
import com.juanvillota.eco.contract.EcoStatus
import com.juanvillota.eco.contract.LlmUi
import com.juanvillota.eco.contract.MessageRole
import com.juanvillota.eco.contract.MessageUi
import com.juanvillota.eco.contract.MetricsUi
import com.juanvillota.eco.contract.ModelFileUi
import com.juanvillota.eco.contract.ModelsUi
import com.juanvillota.eco.contract.MoneyDetection
import com.juanvillota.eco.contract.PermissionsUi
import com.juanvillota.eco.contract.ReminderUi
import com.juanvillota.eco.contract.SettingsUi
import com.juanvillota.eco.contract.UiState
import com.juanvillota.eco.contract.VisionResult
import com.juanvillota.eco.contract.VisionUi
import com.juanvillota.eco.contract.denominationToWords
import com.juanvillota.eco.llm.LlmModels
import com.juanvillota.eco.platform.DiagnosticsExporter
import com.juanvillota.eco.platform.NotificationHelper
import com.juanvillota.eco.platform.ReminderReceiver
import com.juanvillota.eco.platform.ReminderScheduler
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Single state owner for Eco. Compose renders [state] and calls [EcoActions];
 * everything critical (time, money, counting, reminders, change) is delegated
 * to the deterministic core.
 */
class EcoViewModel(application: Application) : AndroidViewModel(application), EcoActions {
    private val container: AppContainer = (application as EcoApp).container
    private val appContext: Context = application.applicationContext

    private val _state = MutableStateFlow(
        UiState(
            appVersion = BuildConfig.VERSION_NAME,
            initialized = false,
            status = EcoStatus.READY,
            statusDetail = "Preparando…",
        )
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _permissionRequests = MutableSharedFlow<Array<String>>(extraBufferCapacity = 4)
    val permissionRequests: SharedFlow<Array<String>> = _permissionRequests.asSharedFlow()

    private val scheduler = ReminderScheduler(appContext, container.reminders)
    private val diagnostics = DiagnosticsExporter(appContext)

    private var foreground = false
    @Volatile
    private var lastFrameAt = 0L

    @Volatile
    private var frameBusy = false
    private var lastAnnouncedDenomination: Int? = null
    private var lastAnnounceAt = 0L
    private var announcementStreak = 0
    private var wasSpeaking = false
    private var listeningJob: Job? = null
    private var pendingTalk = false
    private var pendingCamera = false
    private var messageSeq = 0L

    private val reminderReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != ReminderReceiver.ACTION_DUE) return
            val id = intent.getIntExtra(ReminderReceiver.EXTRA_ID, -1)
            if (id >= 0) {
                scheduler.cancel(id)
                container.reminders.cancelId(id)
            }
            val text = intent.getStringExtra(ReminderReceiver.EXTRA_TEXT).orEmpty()
            if (text.isNotBlank()) {
                appendMessage(MessageRole.ECO, text, tool = "reminder")
                _state.update {
                    it.copy(
                        answer = text,
                        status = EcoStatus.READY,
                        statusDetail = "Recordatorio",
                        snackbar = text,
                    )
                }
                speak(text)
            }
            refreshReminders()
        }
    }

    init {
        NotificationHelper.createChannels(appContext)
        registerReminderReceiver()
        observeFlows()
        refreshPermissions()
        refreshReminders()
        refreshChats()
        refreshModels()
        startTicker()
    }

    private fun registerReminderReceiver() {
        val filter = IntentFilter(ReminderReceiver.ACTION_DUE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(reminderReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            appContext.registerReceiver(reminderReceiver, filter)
        }
    }

    private fun observeFlows() {
        viewModelScope.launch {
            container.settings.settings.collect { settings ->
                container.vision.setThreshold(settings.confidenceThreshold)
                container.vision.setCandidateThreshold(settings.candidateThreshold)
                _state.update {
                    it.copy(
                        settings = SettingsUi(
                            confidenceThreshold = settings.confidenceThreshold,
                            candidateThreshold = settings.candidateThreshold,
                            cameraFps = settings.cameraFps,
                            announceDetections = settings.announceDetections,
                            interfaceVoice = settings.interfaceVoice,
                            lowPower = settings.lowPower,
                            theme = settings.theme,
                            textScale = settings.textScale,
                        )
                    )
                }
            }
        }
        viewModelScope.launch {
            container.tts.ttsState.collect { tts ->
                val speaking = tts.isSpeaking
                _state.update {
                    it.copy(
                        status = when {
                            speaking -> EcoStatus.SPEAKING
                            it.status == EcoStatus.SPEAKING -> EcoStatus.READY
                            else -> it.status
                        },
                        statusDetail = when {
                            speaking -> "Hablando"
                            tts.message.isNotBlank() -> tts.message
                            else -> it.statusDetail
                        },
                        metrics = it.metrics.copy(ttsReady = tts.isReady),
                    )
                }
                if (wasSpeaking && !speaking) {
                    scheduleHandsFreeRestart()
                }
                wasSpeaking = speaking
            }
        }
        viewModelScope.launch {
            container.asr.asrState.collect { asr ->
                _state.update {
                    it.copy(
                        transcript = if (asr.lastPartial.isNotBlank()) asr.lastPartial else it.transcript,
                        asrLevel = if (asr.isListening) asr.level else 0f,
                        metrics = it.metrics.copy(asrReady = asr.isAvailable && !asr.preparing),
                        status = when {
                            asr.isListening -> EcoStatus.LISTENING
                            it.status == EcoStatus.LISTENING -> EcoStatus.READY
                            else -> it.status
                        },
                        statusDetail = when {
                            asr.isListening -> "Escuchando"
                            asr.preparing -> "Preparando voz"
                            asr.message.isNotBlank() -> asr.message
                            it.status == EcoStatus.LISTENING -> "Listo"
                            else -> it.statusDetail
                        },
                    )
                }
            }
        }
        viewModelScope.launch {
            container.vision.results.collect { result ->
                _state.update {
                    it.copy(
                        vision = it.vision.copy(
                            status = if (result.status.isBlank()) it.vision.status else result.status,
                            message = result.message,
                            modelReady = container.vision.ready,
                            frameWidth = if (result.width > 0) result.width else it.vision.frameWidth,
                            frameHeight = if (result.height > 0) result.height else it.vision.frameHeight,
                        ),
                        metrics = it.metrics.copy(
                            visionMs = if (result.inferenceMs > 0f) result.inferenceMs else it.metrics.visionMs,
                            visionMedianMs = if (result.medianInferenceMs > 0f) result.medianInferenceMs else it.metrics.visionMedianMs,
                        ),
                    )
                }
            }
        }
        viewModelScope.launch {
            container.llm.llmState.collect { llm ->
                _state.update {
                    it.copy(
                        llm = it.llm.copy(state = llm),
                        models = it.models.copy(llm = it.models.llm.copy(state = llm)),
                        metrics = it.metrics.copy(llmStatus = llm.status.name.lowercase()),
                    )
                }
            }
        }
        viewModelScope.launch {
            container.llm.download.collect { download ->
                _state.update { it.copy(llm = it.llm.copy(download = download)) }
            }
        }
    }

    private fun startTicker() {
        viewModelScope.launch {
            while (true) {
                delay(5_000)
                refreshPermissions()
                refreshReminders()
                refreshMetrics()
                if (!_state.value.initialized) {
                    _state.update {
                        it.copy(initialized = true, statusDetail = "Listo")
                    }
                }
            }
        }
    }

    fun onResume() {
        foreground = true
        refreshPermissions()
        refreshReminders()
        scheduler.rescheduleAll()
        if (pendingTalk && hasMicrophone()) {
            pendingTalk = false
            startListening(holdToTalk = true)
            return
        }
        if (pendingCamera && hasCamera()) {
            pendingCamera = false
            _state.update { it.copy(cameraActive = true) }
        }
        if (_state.value.handsFree && hasMicrophone() && !container.asr.asrState.value.isListening) {
            startListening()
        }
    }

    fun onPause() {
        foreground = false
        listeningJob?.cancel()
        container.asr.stop()
        _state.update {
            if (it.status == EcoStatus.LISTENING) it.copy(status = EcoStatus.READY, statusDetail = "Listo")
            else it
        }
    }

    fun onPermissionsChanged() {
        refreshPermissions()
        if (pendingTalk && hasMicrophone()) {
            pendingTalk = false
            startListening(holdToTalk = true)
            return
        }
        if (pendingCamera && hasCamera()) {
            pendingCamera = false
            _state.update { it.copy(cameraActive = true) }
        }
        if (_state.value.handsFree && hasMicrophone() && !container.asr.asrState.value.isListening) {
            startListening()
        }
    }

    fun consumeOpenReminder(id: Int) {
        val text = container.reminders.pending().firstOrNull { it.id == id }?.text ?: return
        appendMessage(MessageRole.ECO, text, tool = "reminder")
        _state.update { it.copy(answer = text, snackbar = text) }
        speak(text)
    }

    // ---------------------------------------------------------------------
    // EcoActions
    // ---------------------------------------------------------------------

    override fun onTalk() {
        if (!hasMicrophone()) {
            pendingTalk = true
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO))
            return
        }
        if (_state.value.status == EcoStatus.LISTENING) {
            container.asr.finish()
            return
        }
        startListening(holdToTalk = true)
    }

    override fun onTalkStart() {
        if (!hasMicrophone()) {
            pendingTalk = true
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO))
            return
        }
        if (_state.value.status == EcoStatus.LISTENING) return
        container.tts.stop()
        startListening(holdToTalk = true)
    }

    override fun onTalkStop() {
        if (!container.asr.asrState.value.isListening) return
        container.asr.finish()
    }

    override fun onTalkCancel() {
        listeningJob?.cancel()
        container.asr.stop()
        _state.update {
            it.copy(
                status = EcoStatus.READY,
                statusDetail = "Listo",
                transcript = "",
            )
        }
    }

    override fun onHandsFreeToggle() {
        val enabled = !_state.value.handsFree
        _state.update { it.copy(handsFree = enabled) }
        if (enabled) {
            if (!hasMicrophone()) {
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO))
            } else {
                startListening()
            }
        } else {
            listeningJob?.cancel()
            container.asr.stop()
            _state.update { it.copy(status = EcoStatus.READY, statusDetail = "Listo") }
        }
    }

    override fun onStop() {
        container.tts.stop()
        listeningJob?.cancel()
        container.asr.stop()
        _state.update {
            it.copy(
                status = EcoStatus.READY,
                statusDetail = "Listo",
                handsFree = false,
            )
        }
    }

    override fun onRepeat() {
        val answer = _state.value.answer.ifBlank { container.chats.lastAssistant() }
        if (answer.isNotBlank()) speak(answer)
    }

    override fun onTextCommand(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        listeningJob?.cancel()
        container.asr.stop()
        handleText(clean, source = "text")
    }

    override fun onCameraToggle() {
        if (_state.value.cameraActive) {
            _state.update { it.copy(cameraActive = false, torchOn = false) }
            return
        }
        if (!hasCamera()) {
            pendingCamera = true
            requestPermissions(arrayOf(Manifest.permission.CAMERA))
        } else {
            _state.update { it.copy(cameraActive = true) }
        }
    }

    override fun onToggleTorch() {
        if (!hasCamera()) {
            pendingCamera = true
            requestPermissions(arrayOf(Manifest.permission.CAMERA))
            return
        }
        _state.update {
            it.copy(
                cameraActive = true,
                torchOn = !it.torchOn,
            )
        }
    }

    override fun onCameraFrame(bitmap: Bitmap) {
        if (!_state.value.cameraActive) {
            bitmap.recycle()
            return
        }
        val now = SystemClock.elapsedRealtime()
        val settings = _state.value.settings
        val fps = (if (settings.lowPower) 2 else settings.cameraFps).coerceAtLeast(1)
        val interval = 1_000L / fps
        if (frameBusy || now - lastFrameAt < interval) {
            bitmap.recycle()
            return
        }
        lastFrameAt = now
        frameBusy = true
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.Default) { container.vision.detect(bitmap) }
                applyVisionResult(result, announce = true)
            } catch (error: Throwable) {
                _state.update {
                    it.copy(statusDetail = "Error de cámara: ${error.message ?: "desconocido"}")
                }
            } finally {
                frameBusy = false
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    override fun onCameraError(message: String) {
        _state.update {
            it.copy(
                cameraActive = false,
                torchOn = false,
                statusDetail = "Cámara: $message",
                snackbar = "No se pudo abrir la cámara: $message",
            )
        }
    }

    override fun onSample(sample: String) {
        viewModelScope.launch {
            _state.update { it.copy(status = EcoStatus.THINKING, statusDetail = "Analizando muestra") }
            val ready = runCatching { container.vision.ensureReady() }.getOrDefault(false)
            if (!ready) {
                _state.update {
                    it.copy(
                        status = EcoStatus.READY,
                        statusDetail = "Visión no disponible",
                        snackbar = "Los modelos de visión todavía no están listos.",
                    )
                }
                return@launch
            }
            val result = withContext(Dispatchers.Default) {
                runCatching { container.vision.analyzeAsset(sample) }.getOrNull()
            }
            if (result == null) {
                _state.update {
                    it.copy(
                        status = EcoStatus.READY,
                        statusDetail = "Visión no disponible",
                        snackbar = "No pude analizar la muestra.",
                    )
                }
                return@launch
            }
            applyVisionResult(result, announce = false)
            val answer = when {
                result.detections.isEmpty() -> "No reconocí un billete en la muestra."
                result.detections.size == 1 -> {
                    val item = result.detections.first()
                    "Es un billete de ${denominationToWords(item.denomination)}."
                }
                else -> {
                    val labels = result.detections.joinToString(", ") {
                        denominationToWords(it.denomination)
                    }
                    "Veo ${result.detections.size} billetes: $labels."
                }
            }
            _state.update {
                it.copy(
                    answer = answer,
                    status = EcoStatus.READY,
                    statusDetail = "Listo",
                    vision = it.vision.copy(lastSample = sample),
                )
            }
            appendMessage(MessageRole.ECO, answer, tool = "vision")
            speak(answer)
        }
    }

    override fun onCountStart() {
        val update = container.ledger.start()
        _state.update { it.copy(count = update.toUi(), cameraActive = hasCamera()) }
        if (!hasCamera()) {
            pendingCamera = true
            requestPermissions(arrayOf(Manifest.permission.CAMERA))
        }
        appendMessage(MessageRole.SYSTEM, "Conteo iniciado.", tool = "counter")
        speak("Conteo iniciado. Muéstrame un billete y lo cuento.")
    }

    override fun onCountStop() {
        val update = container.ledger.stop()
        _state.update { it.copy(count = update.toUi(), cameraActive = false) }
        val answer = "Conteo terminado: ${update.count} billetes, total ${update.total} pesos."
        _state.update { it.copy(answer = answer) }
        appendMessage(MessageRole.ECO, answer, tool = "counter")
        speak(answer)
    }

    override fun onCountAdd() {
        val denomination = container.vision.lastResult().detections.firstOrNull()?.denomination
        if (denomination == null) {
            _state.update { it.copy(snackbar = "No veo un billete para contar.") }
            return
        }
        val update = container.ledger.addManual(denomination)
        _state.update { it.copy(count = update.toUi()) }
        appendMessage(
            role = MessageRole.VISION,
            text = "Billete de ${denominationToWords(denomination)}",
            denomination = denomination,
            confidence = container.vision.lastResult().detections.firstOrNull()?.confidence,
            counting = true,
        )
        speak("Agregué ${denominationToWords(denomination)}. Total ${update.total} pesos.")
    }

    override fun onCountUndo() {
        val update = container.ledger.undo()
        _state.update { it.copy(count = update.toUi()) }
        appendMessage(MessageRole.SYSTEM, "Quité el último billete.", tool = "counter")
        speak("Quité el último billete. Total ${update.total} pesos.")
    }

    override fun onCountReset() {
        val update = container.ledger.reset()
        _state.update { it.copy(count = update.toUi()) }
        appendMessage(MessageRole.SYSTEM, "Conteo reiniciado.", tool = "counter")
        speak("Conteo reiniciado.")
    }

    override fun onCountTotal() {
        val update = container.ledger.snapshot()
        _state.update { it.copy(count = update.toUi(lastAdded = null)) }
        appendMessage(MessageRole.SYSTEM, "Llevas ${update.count} billetes, total ${update.total} pesos.", tool = "counter")
        speak("Llevas ${update.count} billetes, total ${update.total} pesos.")
    }

    override fun onOpenAdvanced() {
        refreshMetrics()
        refreshModels()
        refreshReminders()
        refreshChats()
        _state.update { it.copy(advanced = true) }
    }

    override fun onCloseAdvanced() {
        _state.update { it.copy(advanced = false) }
    }

    override fun onSetThreshold(value: Float) {
        val clamped = value.coerceIn(0.50f, 0.995f)
        container.settings.update { current ->
            val candidate = current.candidateThreshold.coerceAtMost(clamped - 0.01f)
            current.copy(confidenceThreshold = clamped, candidateThreshold = candidate)
        }
        container.vision.setThreshold(clamped)
    }

    override fun onSetCameraFps(value: Int) {
        if (value !in listOf(2, 4, 6, 8)) return
        container.settings.update { it.copy(cameraFps = value) }
    }

    override fun onAnnounceToggle(enabled: Boolean) {
        container.settings.update { it.copy(announceDetections = enabled) }
    }

    override fun onInterfaceVoiceToggle(enabled: Boolean) {
        container.settings.update { it.copy(interfaceVoice = enabled) }
        if (!enabled) container.tts.stop()
    }

    override fun onLowPowerToggle(enabled: Boolean) {
        container.settings.update { it.copy(lowPower = enabled) }
    }

    override fun onThemeChange(theme: String) {
        if (theme !in listOf("dark", "light", "auto")) return
        container.settings.update { it.copy(theme = theme) }
    }

    override fun onTextScale(value: Float) {
        if (value !in listOf(1.0f, 1.15f, 1.3f)) return
        container.settings.update { it.copy(textScale = value) }
    }

    override fun onDownloadLlm() {
        viewModelScope.launch {
            if (_state.value.llm.download.active) return@launch
            val option = container.llm.selectedModel()
            _state.update { it.copy(snackbar = "Descargando ${option.label}…") }
            val ok = withContext(Dispatchers.IO) { container.llm.downloadModel(option) }
            refreshModels()
            _state.update {
                it.copy(
                    snackbar = if (ok) "${option.label} descargado y verificado."
                    else "No se pudo descargar el modelo. Revisa la conexión.",
                )
            }
        }
    }

    override fun onSelectLlmModel(id: String) {
        val option = LlmModels.byId(id) ?: return
        container.llm.selectModel(option)
        _state.update { it.copy(llm = it.llm.copy(selectedId = option.id)) }
        refreshModels()
    }

    override fun onCancelDownload() {
        container.llm.cancelDownload()
        _state.update { it.copy(snackbar = "Descarga cancelada.") }
    }

    override fun onLoadLlm() {
        viewModelScope.launch {
            val option = container.llm.selectedModel()
            val file = container.llm.findInstalledModel(option)
            if (file == null) {
                _state.update { it.copy(snackbar = "Primero descarga ${option.label}.") }
                return@launch
            }
            _state.update { it.copy(status = EcoStatus.THINKING, statusDetail = "Cargando modelo") }
            val ok = withContext(Dispatchers.IO) {
                runCatching { container.llm.loadModel(file.absolutePath) }.getOrDefault(false)
            }
            refreshModels()
            _state.update {
                it.copy(
                    status = EcoStatus.READY,
                    statusDetail = if (ok) "Modelo cargado" else "No se pudo cargar el modelo",
                    snackbar = if (ok) "Modelo local listo." else "El modelo no se pudo cargar.",
                )
            }
        }
    }

    override fun onUnloadLlm() {
        viewModelScope.launch(Dispatchers.IO) {
            if (container.llm.ready) container.llm.unload()
            refreshModels()
        }
    }

    override fun onDeleteLlm() {
        viewModelScope.launch(Dispatchers.IO) {
            if (container.llm.ready) container.llm.unload()
            val deleted = container.llm.deleteModel(container.llm.selectedModel())
            refreshModels()
            _state.update {
                it.copy(snackbar = if (deleted) "Modelo eliminado." else "No había modelo instalado.")
            }
        }
    }

    override fun onSelfTest() {
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(selfTest = "Ejecutando autodiagnóstico…") }
            val report = buildString {
                appendLine("Eco ${BuildConfig.VERSION_NAME}")
                appendLine("Dispositivo: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                appendLine()
                appendLine("Permisos")
                appendLine("  Micrófono: ${if (hasMicrophone()) "OK" else "FALTA"}")
                appendLine("  Cámara: ${if (hasCamera()) "OK" else "FALTA"}")
                appendLine("  Notificaciones: ${if (hasNotifications()) "OK" else "FALTA"}")
                appendLine()
                appendLine("Modelos")
                val visionReady = runCatching { container.vision.ensureReady() }.getOrDefault(false)
                appendLine("  Visión ONNX: ${if (visionReady) "OK" else "NO DISPONIBLE"}")
                appendLine("  Vosk: ${if (container.asr.ready) "OK" else "NO DISPONIBLE"}")
                appendLine("  TTS: ${if (container.tts.ready) "OK" else "NO DISPONIBLE"}")
                val llmFile = container.llm.findInstalledModel()
                appendLine(
                    "  LLM 1.2B: " + when {
                        llmFile == null -> "NO INSTALADO"
                        container.llm.ready -> "CARGADO (${formatBytes(llmFile.length())})"
                        else -> "INSTALADO (${formatBytes(llmFile.length())})"
                    }
                )
                appendLine()
                appendLine("Visión sobre muestras")
                val samples = listOf(
                    "samples/20000.jpg" to setOf(20_000),
                    "samples/10000.jpg" to setOf(10_000),
                    "samples/dos-billetes.jpg" to setOf(5_000, 100_000),
                )
                var allSamplesOk = true
                for ((asset, expected) in samples) {
                    val result = runCatching { container.vision.analyzeAsset(asset) }.getOrNull()
                    if (result == null) {
                        allSamplesOk = false
                        appendLine("  $asset: SIN MODELO")
                        continue
                    }
                    val found = result.detections.map { it.denomination }.toSet()
                    val ok = found == expected
                    if (!ok) allSamplesOk = false
                    val detail = result.detections.joinToString(", ") {
                        "${it.denomination} (${"%.2f".format(Locale.US, it.confidence)})"
                    }.ifEmpty { "sin detecciones" }
                    appendLine("  $asset: ${if (ok) "OK" else "FALLO"} [$detail] ${result.inferenceMs.toInt()} ms")
                }
                appendLine()
                appendLine("Conteo: ${if (container.ledger.snapshot().counting) "activo" else "inactivo"}")
                appendLine("Recordatorios pendientes: ${container.reminders.pending().size}")
                appendLine("Gastos de hoy: ${container.expenses.totalToday()} pesos")
                appendLine("Resultado: ${if (allSamplesOk && visionReady) "APTO" else "REVISAR"}")
            }
            _state.update { it.copy(selfTest = report) }
        }
    }

    override fun onExportDiagnostics() {
        viewModelScope.launch(Dispatchers.IO) {
            val json = buildString {
                appendLine("{")
                appendLine("  \"app\": \"Eco\",")
                appendLine("  \"version\": \"${BuildConfig.VERSION_NAME}\",")
                appendLine("  \"device\": \"${Build.MANUFACTURER} ${Build.MODEL}\",")
                appendLine("  \"android\": \"${Build.VERSION.RELEASE}\",")
                appendLine("  \"sdk\": ${Build.VERSION.SDK_INT},")
                appendLine("  \"visionReady\": ${container.vision.ready},")
                appendLine("  \"asrReady\": ${container.asr.ready},")
                appendLine("  \"ttsReady\": ${container.tts.ready},")
                appendLine("  \"llmStatus\": \"${container.llm.llmState.value.status}\",")
                appendLine("  \"settings\": \"${container.settings.snapshot()}\",")
                appendLine("  \"selfTest\": ${jsonString(_state.value.selfTest)}")
                appendLine("}")
            }
            val file = runCatching {
                diagnostics.export(json, container.metrics.exportCsv())
            }.getOrNull()
            if (file == null) {
                _state.update { it.copy(snackbar = "No se pudo exportar el diagnóstico.") }
                return@launch
            }
            withContext(Dispatchers.Main) {
                runCatching {
                    appContext.startActivity(diagnostics.shareIntent(file))
                }.onFailure {
                    _state.update { it.copy(snackbar = "Diagnóstico guardado en ${file.absolutePath}") }
                }
            }
        }
    }

    override fun onClearReminders() {
        container.reminders.pending().forEach { scheduler.cancel(it.id) }
        val count = container.reminders.clear()
        refreshReminders()
        _state.update { it.copy(snackbar = "Recordatorios borrados: $count") }
    }

    override fun onCancelReminder(id: Int) {
        scheduler.cancel(id)
        container.reminders.cancelId(id)
        refreshReminders()
    }

    override fun onRequestMicrophone() {
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO))
    }

    override fun onRequestCamera() {
        requestPermissions(arrayOf(Manifest.permission.CAMERA))
    }

    override fun onRequestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
    }

    override fun onDismissSnackbar() {
        _state.update { it.copy(snackbar = null) }
    }

    /**
     * Appends one line to the live conversation. Consecutive identical lines
     * within a short window are ignored so a camera stream cannot spam the
     * timeline; the list is bounded to keep memory flat during long sessions.
     */
    private fun appendMessage(
        role: MessageRole,
        text: String,
        denomination: Int? = null,
        confidence: Float? = null,
        counting: Boolean = false,
        tool: String? = null,
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val now = System.currentTimeMillis()
        _state.update { current ->
            val last = current.messages.lastOrNull()
            if (last != null && last.role == role && last.text == clean && now - last.timestamp < 1_500L) {
                return@update current
            }
            val next = current.messages + MessageUi(
                id = ++messageSeq,
                role = role,
                text = clean,
                timestamp = now,
                denomination = denomination,
                confidence = confidence,
                counting = counting,
                tool = tool,
            )
            current.copy(messages = next.takeLast(80))
        }
    }

    // ---------------------------------------------------------------------
    // Internals
    // ---------------------------------------------------------------------

    private fun handleText(text: String, source: String) {
        viewModelScope.launch {
            appendMessage(MessageRole.PERSON, text)
            _state.update {
                it.copy(
                    status = EcoStatus.THINKING,
                    statusDetail = "Pensando",
                    transcript = text,
                    busy = true,
                )
            }
            val remindersBefore = container.reminders.pending().map { it.id }
            val result = runCatching { container.agent.handle(text, source) }
                .getOrElse { error ->
                    AgentResult.error(
                        "No pude procesar la orden: ${error.message ?: "error interno"}",
                    )
                }
            applyAgentResult(result, remindersBefore)
            appendMessage(
                MessageRole.ECO,
                result.display.ifBlank { result.spoken },
                tool = result.meta["tool"],
            )
            _state.update {
                it.copy(
                    status = when {
                        container.tts.ttsState.value.isSpeaking -> EcoStatus.SPEAKING
                        result.status == "error" -> EcoStatus.ERROR
                        else -> EcoStatus.READY
                    },
                    statusDetail = when {
                        result.status == "error" -> "Error"
                        container.tts.ttsState.value.isSpeaking -> "Hablando"
                        else -> "Listo"
                    },
                    busy = false,
                )
            }
            refreshCount()
            refreshReminders()
            refreshChats()
            speak(result.spoken)
        }
    }

    private fun applyAgentResult(result: AgentResult, remindersBefore: List<Int>) {
        _state.update {
            it.copy(
                answer = result.display.ifBlank { result.spoken },
                lastAction = result.action,
            )
        }
        when (result.navigate) {
            Destination.ADVANCED,
            Destination.CHATS,
            Destination.METRICS,
            Destination.SETTINGS,
            -> {
                refreshMetrics()
                refreshModels()
                refreshReminders()
                refreshChats()
                _state.update { it.copy(advanced = true) }
            }
            Destination.NOW -> _state.update { it.copy(advanced = false) }
            Destination.HELP, null -> Unit
        }
        if (result.action.startsWith("reminder_")) {
            // Cancel every alarm that existed before this turn, then re-arm the
            // reminders that survived. This also removes alarms for cancel/clear.
            remindersBefore.forEach { scheduler.cancel(it) }
            refreshReminders()
            scheduler.rescheduleAll()
            if (result.action == "reminder_set" && !hasNotifications()) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
        }
        when (result.action) {
            "count_start" -> {
                refreshCount()
                if (hasCamera()) {
                    _state.update { it.copy(cameraActive = true) }
                } else {
                    pendingCamera = true
                    requestPermissions(arrayOf(Manifest.permission.CAMERA))
                }
            }
            "count_stop" -> {
                refreshCount()
                _state.update { it.copy(cameraActive = false) }
            }
            "count_add", "count_total", "count_reset", "ledger_reset", "ledger_undo" -> refreshCount()
            "camera_start" -> {
                if (hasCamera()) {
                    _state.update { it.copy(cameraActive = true) }
                } else {
                    pendingCamera = true
                    requestPermissions(arrayOf(Manifest.permission.CAMERA))
                }
            }
            "camera_stop" -> _state.update { it.copy(cameraActive = false, torchOn = false) }
            "torch_on" -> {
                if (hasCamera()) {
                    _state.update { it.copy(cameraActive = true, torchOn = true) }
                } else {
                    pendingCamera = true
                    requestPermissions(arrayOf(Manifest.permission.CAMERA))
                }
            }
            "torch_off" -> _state.update { it.copy(torchOn = false) }
            "hands_free_start" -> {
                if (!_state.value.handsFree) onHandsFreeToggle()
            }
            "hands_free_stop" -> {
                if (_state.value.handsFree) onHandsFreeToggle()
            }
            "stop_audio" -> {
                container.tts.stop()
                container.asr.stop()
            }
            "self_test" -> onSelfTest()
            "expense_add", "expense_total", "expense_list" -> Unit
            "help" -> Unit
        }
    }

    private fun applyVisionResult(result: VisionResult, announce: Boolean) {
        _state.update {
            it.copy(
                vision = VisionUi(
                    status = result.status,
                    message = result.message,
                    detections = result.detections,
                    candidates = result.candidates,
                    inferenceMs = result.inferenceMs,
                    medianInferenceMs = result.medianInferenceMs,
                    modelReady = container.vision.ready,
                    lastSample = it.vision.lastSample,
                    frameWidth = result.width,
                    frameHeight = result.height,
                ),
                metrics = it.metrics.copy(
                    visionMs = result.inferenceMs,
                    visionMedianMs = result.medianInferenceMs,
                ),
            )
        }
        val count = _state.value.count
        if (count.counting) {
            val update = container.ledger.observe(result.detections.map { it.denomination })
            _state.update { it.copy(count = update.toUi()) }
            if (update.added != null) {
                appendMessage(
                    role = MessageRole.VISION,
                    text = "Billete de ${denominationToWords(update.added)}",
                    denomination = update.added,
                    confidence = result.detections.firstOrNull { it.denomination == update.added }?.confidence,
                    counting = true,
                    tool = "counter",
                )
                if (_state.value.settings.announceDetections) {
                    speak("Agregué ${denominationToWords(update.added)}. Total ${update.total} pesos.")
                }
            }
            return
        }
        if (!announce || !_state.value.settings.announceDetections) return
        val single = result.detections.singleOrNull() ?: run {
            announcementStreak = 0
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (single.denomination == lastAnnouncedDenomination) {
            announcementStreak = 0
            return
        }
        announcementStreak += 1
        if (announcementStreak < 3) return
        if (now - lastAnnounceAt < 2_500L) return
        lastAnnouncedDenomination = single.denomination
        lastAnnounceAt = now
        announcementStreak = 0
        appendMessage(
            role = MessageRole.VISION,
            text = "Detecté un billete de ${denominationToWords(single.denomination)}",
            denomination = single.denomination,
            confidence = single.confidence,
            tool = "vision",
        )
        speak("Veo un billete de ${denominationToWords(single.denomination)}.")
    }

    private fun startListening(holdToTalk: Boolean = false) {
        if (!hasMicrophone()) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO))
            return
        }
        listeningJob?.cancel()
        _state.update {
            it.copy(status = EcoStatus.LISTENING, statusDetail = "Escuchando", transcript = "")
        }
        val started = container.asr.startListening(
            onPartial = { partial ->
                _state.update { it.copy(transcript = partial, status = EcoStatus.LISTENING) }
            },
            onResult = { text ->
                viewModelScope.launch {
                    container.asr.stop()
                    if (text.isBlank()) {
                        _state.update {
                            it.copy(
                                transcript = "",
                                status = EcoStatus.READY,
                                statusDetail = "Listo",
                            )
                        }
                        scheduleHandsFreeRestart()
                    } else {
                        // Move out of LISTENING before appending the final
                        // person message so the draft cannot flash as a second
                        // bubble while the turn settles.
                        _state.update {
                            it.copy(
                                transcript = text,
                                status = EcoStatus.THINKING,
                                statusDetail = "Pensando",
                            )
                        }
                        handleText(text, source = "voice")
                    }
                }
            },
            onError = { message ->
                viewModelScope.launch {
                    _state.update {
                        it.copy(
                            status = EcoStatus.READY,
                            statusDetail = "Voz: $message",
                            snackbar = message,
                        )
                    }
                    scheduleHandsFreeRestart()
                }
            },
            holdToTalk = holdToTalk,
        )
        if (!started) {
            _state.update {
                it.copy(
                    status = EcoStatus.READY,
                    statusDetail = "Micrófono no disponible",
                    snackbar = "El reconocimiento de voz todavía no está listo.",
                )
            }
        }
    }

    private fun speak(text: String) {
        if (text.isBlank()) {
            scheduleHandsFreeRestart()
            return
        }
        if (!_state.value.settings.interfaceVoice) {
            scheduleHandsFreeRestart()
            return
        }
        container.tts.speak(text)
        if (!container.tts.ready) {
            scheduleHandsFreeRestart()
        } else {
            viewModelScope.launch {
                delay(20_000)
                if (_state.value.status == EcoStatus.SPEAKING && !container.tts.ttsState.value.isSpeaking) {
                    _state.update { it.copy(status = EcoStatus.READY, statusDetail = "Listo") }
                    scheduleHandsFreeRestart()
                }
            }
        }
    }

    private fun scheduleHandsFreeRestart() {
        if (!_state.value.handsFree || !foreground) return
        if (container.asr.asrState.value.isListening) return
        listeningJob?.cancel()
        listeningJob = viewModelScope.launch {
            delay(700)
            if (_state.value.handsFree && foreground && !container.asr.asrState.value.isListening) {
                startListening()
            }
        }
    }

    private fun refreshCount() {
        val update = container.ledger.snapshot()
        _state.update { it.copy(count = update.toUi(lastAdded = null)) }
    }

    private fun refreshReminders() {
        val items = container.reminders.pending().map {
            ReminderUi(id = it.id, text = it.text, dueAt = it.dueAt, kind = it.kind)
        }
        _state.update { it.copy(reminders = items) }
    }

    private fun refreshChats() {
        val items = container.chats.list(limit = 10).map {
            ChatUi(
                id = it.id,
                title = it.title,
                preview = it.messages.lastOrNull()?.content.orEmpty(),
                updatedAt = it.updatedAt,
            )
        }
        _state.update { it.copy(chats = items) }
    }

    private fun refreshModels() {
        val selected = container.llm.selectedModel()
        val llm = container.llm.llmState.value
        val file = container.llm.findInstalledModel(selected)
        _state.update {
            it.copy(
                llm = it.llm.copy(state = llm),
                models = ModelsUi(
                    detector = ModelFileUi(
                        name = "billetes_detector.onnx",
                        sizeBytes = assetSize("vision/billetes_detector.onnx"),
                        ready = container.vision.ready,
                        path = "assets/vision/billetes_detector.onnx",
                    ),
                    classifier = ModelFileUi(
                        name = "billetes_classifier.onnx",
                        sizeBytes = assetSize("vision/billetes_classifier.onnx"),
                        ready = container.vision.ready,
                        path = "assets/vision/billetes_classifier.onnx",
                    ),
                    vosk = ModelFileUi(
                        name = "vosk-model-small-es-0.42",
                        sizeBytes = dirSize(File(appContext.filesDir, "vosk")),
                        ready = container.asr.ready,
                        path = "files/vosk/vosk-model-small-es-0.42",
                    ),
                    llm = LlmUi(
                        state = llm.copy(
                            modelName = file?.name ?: selected.fileName,
                            modelPath = file?.absolutePath ?: "",
                            sizeBytes = file?.length() ?: 0L,
                        ),
                        download = container.llm.download.value,
                        selectedId = selected.id,
                    ),
                ),
            )
        }
    }

    private fun refreshMetrics() {
        val runtime = Runtime.getRuntime()
        val activityManager = appContext.getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memory)
        val totalMb = memory.totalMem / (1024 * 1024)
        val usedMb = (memory.totalMem - memory.availMem) / (1024 * 1024)
        val battery = batteryState()
        val totals = runCatching { container.metrics.totals() }.getOrDefault(emptyMap())
        val recent = runCatching {
            (container.metrics.snapshot(limit = 10)["recent"] as? List<*>)
                ?.mapNotNull { it?.toString() }
                .orEmpty()
        }.getOrDefault(emptyList())
        _state.update {
            it.copy(
                metrics = MetricsUi(
                    visionMs = it.vision.inferenceMs,
                    visionMedianMs = it.vision.medianInferenceMs,
                    asrReady = container.asr.ready,
                    ttsReady = container.tts.ready,
                    llmStatus = container.llm.llmState.value.status.name.lowercase(),
                    ramUsedMb = usedMb,
                    ramTotalMb = totalMb,
                    batteryPercent = battery.first,
                    batteryTempC = battery.second,
                    eventCount = totals.values.sum(),
                    recentEvents = recent,
                ),
                permissions = permissions(),
            )
        }
        if (runtime.maxMemory() > 0 && totalMb == 0L) {
            // Nothing to do; kept for parity with hosts that hide memory info.
        }
    }

    private fun batteryState(): Pair<Int, Float> {
        val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return -1 to 0f
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val temperature = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        val percent = if (level >= 0) level * 100 / scale else -1
        return percent to temperature
    }

    private fun refreshPermissions() {
        _state.update { it.copy(permissions = permissions()) }
    }

    private fun permissions(): PermissionsUi = PermissionsUi(
        microphone = hasMicrophone(),
        camera = hasCamera(),
        notifications = hasNotifications(),
        exactAlarms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(android.app.AlarmManager::class.java)
                ?.canScheduleExactAlarms() == true
        } else {
            true
        },
    )

    private fun hasMicrophone(): Boolean = ContextCompat.checkSelfPermission(
        appContext, Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED

    private fun hasCamera(): Boolean = ContextCompat.checkSelfPermission(
        appContext, Manifest.permission.CAMERA,
    ) == PackageManager.PERMISSION_GRANTED

    private fun hasNotifications(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                appContext, Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    private fun requestPermissions(permissions: Array<String>) {
        viewModelScope.launch { _permissionRequests.emit(permissions) }
    }

    private fun assetSize(path: String): Long = runCatching {
        appContext.assets.openFd(path).use { it.length }
    }.getOrElse {
        runCatching { appContext.assets.open(path).use { stream -> stream.available().toLong() } }
            .getOrDefault(0L)
    }

    private fun dirSize(dir: File): Long = runCatching {
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)

    private fun formatBytes(bytes: Long): String = when {
        bytes >= 1024L * 1024L * 1024L -> "%.2f GB".format(Locale.US, bytes / (1024.0 * 1024.0 * 1024.0))
        bytes >= 1024L * 1024L -> "%.1f MB".format(Locale.US, bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> "%.0f KB".format(Locale.US, bytes / 1024.0)
        else -> "$bytes B"
    }

    private fun jsonString(value: String): String = buildString {
        append('"')
        value.forEach { char ->
            when (char) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(char)
            }
        }
        append('"')
    }

    @Suppress("unused")
    private fun shortDate(epochMs: Long): String =
        SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(epochMs))

    override fun onCleared() {
        runCatching { appContext.unregisterReceiver(reminderReceiver) }
        container.asr.stop()
        container.tts.stop()
        super.onCleared()
    }
}
