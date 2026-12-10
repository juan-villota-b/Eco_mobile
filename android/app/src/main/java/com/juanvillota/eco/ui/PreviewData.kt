package com.juanvillota.eco.ui

import android.graphics.Bitmap
import com.juanvillota.eco.contract.ChatUi
import com.juanvillota.eco.contract.CountUi
import com.juanvillota.eco.contract.DownloadState
import com.juanvillota.eco.contract.EcoActions
import com.juanvillota.eco.contract.EcoStatus
import com.juanvillota.eco.contract.LlmState
import com.juanvillota.eco.contract.LlmStatus
import com.juanvillota.eco.contract.LlmUi
import com.juanvillota.eco.contract.MetricsUi
import com.juanvillota.eco.contract.MessageRole
import com.juanvillota.eco.contract.MessageUi
import com.juanvillota.eco.contract.ModelFileUi
import com.juanvillota.eco.contract.ModelsUi
import com.juanvillota.eco.contract.MoneyDetection
import com.juanvillota.eco.contract.PermissionsUi
import com.juanvillota.eco.contract.ReminderUi
import com.juanvillota.eco.contract.SettingsUi
import com.juanvillota.eco.contract.UiState
import com.juanvillota.eco.contract.VisionUi

/** No-op actions so every screen can be rendered in @Preview without a ViewModel. */
internal object PreviewEcoActions : EcoActions {
    override fun onTalk() = Unit
    override fun onTalkStart() = Unit
    override fun onTalkStop() = Unit
    override fun onTalkCancel() = Unit
    override fun onHandsFreeToggle() = Unit
    override fun onStop() = Unit
    override fun onRepeat() = Unit
    override fun onTextCommand(text: String) = Unit
    override fun onCameraToggle() = Unit
    override fun onToggleTorch() = Unit
    override fun onCameraFrame(bitmap: Bitmap) = Unit
    override fun onCameraError(message: String) = Unit
    override fun onSample(sample: String) = Unit
    override fun onCountStart() = Unit
    override fun onCountStop() = Unit
    override fun onCountAdd() = Unit
    override fun onCountUndo() = Unit
    override fun onCountReset() = Unit
    override fun onCountTotal() = Unit
    override fun onOpenAdvanced() = Unit
    override fun onCloseAdvanced() = Unit
    override fun onSetThreshold(value: Float) = Unit
    override fun onSetCameraFps(value: Int) = Unit
    override fun onAnnounceToggle(enabled: Boolean) = Unit
    override fun onInterfaceVoiceToggle(enabled: Boolean) = Unit
    override fun onLowPowerToggle(enabled: Boolean) = Unit
    override fun onThemeChange(theme: String) = Unit
    override fun onTextScale(value: Float) = Unit
    override fun onDownloadLlm() = Unit
    override fun onCancelDownload() = Unit
    override fun onLoadLlm() = Unit
    override fun onUnloadLlm() = Unit
    override fun onDeleteLlm() = Unit
    override fun onSelectLlmModel(id: String) = Unit
    override fun onSelfTest() = Unit
    override fun onExportDiagnostics() = Unit
    override fun onClearReminders() = Unit
    override fun onCancelReminder(id: Int) = Unit
    override fun onRequestMicrophone() = Unit
    override fun onRequestCamera() = Unit
    override fun onRequestNotifications() = Unit
    override fun onDismissSnackbar() = Unit
}

private val previewDetection = MoneyDetection(
    denomination = 20_000,
    confidence = 0.96f,
    detectorConfidence = 0.98f,
    classifierConfidence = 0.96f,
    margin = 0.42f,
)

private val previewCandidate = MoneyDetection(
    denomination = 10_000,
    confidence = 0.61f,
    detectorConfidence = 0.83f,
    classifierConfidence = 0.61f,
    margin = 0.08f,
    reason = "ambiguous",
)

/** "Ahora" with a confirmed 20.000 detection and the camera off. */
internal val PreviewNowState = UiState(
    status = EcoStatus.READY,
    statusDetail = "",
    answer = "Es un billete de veinte mil pesos.",
    transcript = "¿Qué billete es este?",
    lastAction = "vision",
    initialized = true,
    messages = listOf(
        MessageUi(1, MessageRole.PERSON, "¿Cuánto es 20.000 por 3?"),
        MessageUi(2, MessageRole.ECO, "Son $ 60.000 pesos."),
        MessageUi(3, MessageRole.PERSON, "¿Qué billete es este?"),
        MessageUi(4, MessageRole.ECO, "Es un billete de veinte mil pesos."),
        MessageUi(
            5,
            MessageRole.VISION,
            "Billete de veinte mil pesos",
            denomination = 20_000,
            confidence = 0.96f,
        ),
    ),
    vision = VisionUi(
        status = "ok",
        message = "",
        detections = listOf(previewDetection),
        candidates = listOf(previewCandidate),
        inferenceMs = 118f,
        medianInferenceMs = 124f,
        modelReady = true,
        frameWidth = 480,
        frameHeight = 640,
    ),
    permissions = PermissionsUi(
        microphone = true,
        camera = false,
        notifications = false,
        exactAlarms = false,
    ),
    settings = SettingsUi(),
    metrics = MetricsUi(
        visionMs = 118f,
        visionMedianMs = 124f,
        asrReady = true,
        ttsReady = true,
        llmStatus = "ready",
        ramUsedMb = 1_850L,
        ramTotalMb = 8_000L,
        batteryPercent = 74,
        batteryTempC = 31.5f,
        eventCount = 12,
        recentEvents = listOf("vision:ok 118ms", "asr:result", "tts:speak"),
    ),
    models = ModelsUi(
        detector = ModelFileUi("billetes_detector.onnx", 9_863_571L, true, "/data/models/billetes_detector.onnx"),
        classifier = ModelFileUi("billetes_classifier.onnx", 6_186_716L, true, "/data/models/billetes_classifier.onnx"),
        vosk = ModelFileUi("vosk-model-small-es-0.42", 57_000_000L, true, "/data/vosk"),
        llm = LlmUi(
            state = LlmState(
                status = LlmStatus.READY,
                modelName = "LFM2.5-1.2B-Instruct-Q4_0.gguf",
                modelPath = "/data/models/LFM2.5-1.2B-Instruct-Q4_0.gguf",
                sizeBytes = 229_000_000L,
                tokensPerSecond = 18.4f,
            ),
        ),
    ),
    appVersion = "0.1.0-debug",
    snackbar = null,
)

/** "Ahora" at launch: no messages, microphone ready, camera off. */
internal val PreviewEmptyState = PreviewNowState.copy(
    answer = "",
    transcript = "",
    messages = emptyList(),
    asrLevel = 0f,
    vision = VisionUi(),
    permissions = PermissionsUi(
        microphone = true,
        camera = false,
        notifications = false,
        exactAlarms = false,
    ),
)

/** "Ahora" while listening, with a live partial transcript. */
internal val PreviewConversationState = PreviewNowState.copy(
    status = EcoStatus.READY,
    transcript = "",
    asrLevel = 0f,
)

/** "Ahora" with an active count and a pending permission. */
internal val PreviewCountState = PreviewNowState.copy(
    status = EcoStatus.COUNTING,
    statusDetail = "Cuenta en curso.",
    answer = "Llevas tres billetes: cincuenta mil pesos.",
    transcript = "",
    messages = PreviewNowState.messages + listOf(
        MessageUi(6, MessageRole.SYSTEM, "Conteo iniciado."),
        MessageUi(7, MessageRole.ECO, "Llevas tres billetes: $ 50.000 pesos."),
    ),
    vision = PreviewNowState.vision.copy(
        detections = listOf(
            previewDetection,
            previewDetection.copy(denomination = 20_000, confidence = 0.93f),
            previewDetection.copy(denomination = 10_000, confidence = 0.95f),
        ),
    ),
    count = CountUi(
        counting = true,
        count = 3,
        total = 50_000L,
        byDenomination = mapOf(20_000 to 2, 10_000 to 1),
        lastAdded = 10_000,
    ),
    snackbar = "No se pudo activar la cámara.",
)

/** "Avanzado" with models, a running download, reminders and history. */
internal val PreviewAdvancedState = PreviewNowState.copy(
    advanced = true,
    settings = SettingsUi(
        confidenceThreshold = 0.92f,
        candidateThreshold = 0.55f,
        cameraFps = 4,
        announceDetections = true,
        interfaceVoice = true,
        lowPower = false,
        theme = "dark",
        textScale = 1.15f,
    ),
    models = PreviewNowState.models.copy(
        llm = LlmUi(
            state = LlmState(
                status = LlmStatus.NOT_INSTALLED,
                modelName = "LFM2.5-1.2B-Instruct-Q4_0.gguf",
                sizeBytes = 0L,
            ),
            download = DownloadState(
                active = true,
                bytes = 96_000_000L,
                total = 229_000_000L,
                message = "",
            ),
        ),
    ),
    reminders = listOf(
        ReminderUi(1, "Llamar al banco", 1_766_000_000_000L, "alarm"),
        ReminderUi(2, "Tomar el bus", 1_766_003_600_000L, "alarm"),
    ),
    chats = listOf(
        ChatUi("1", "¿Cuánto es 20.000 por 3?", "Son sesenta mil pesos.", 1_765_999_000_000L),
        ChatUi("2", "¿Qué billete es este?", "Son veinte mil pesos.", 1_765_998_000_000L),
        ChatUi("3", "Recuérdame llamar al banco", "Listo, te aviso a las 4.", 1_765_997_000_000L),
    ),
    selfTest = """
        vision: OK (118 ms, mediana 124 ms)
        asr: OK (Vosk small es)
        tts: OK (es-CO)
        llm: no instalado
        ram: 1850/8000 MB
        batería: 74 % · 31,5 °C
    """.trimIndent(),
)
