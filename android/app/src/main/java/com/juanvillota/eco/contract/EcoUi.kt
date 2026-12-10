package com.juanvillota.eco.contract

import android.graphics.Bitmap

/** High-level state shown by the "Ahora" screen. */
enum class EcoStatus {
    READY,
    LISTENING,
    THINKING,
    SPEAKING,
    COUNTING,
    ERROR,
}

data class VisionUi(
    val status: String = "idle",
    val message: String = "",
    val detections: List<MoneyDetection> = emptyList(),
    val candidates: List<MoneyDetection> = emptyList(),
    val inferenceMs: Float = 0f,
    val medianInferenceMs: Float = 0f,
    val modelReady: Boolean = false,
    val lastSample: String = "",
    /** Size of the analyzed frame, for mapping normalized boxes over the preview. */
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
)

data class LlmUi(
    val state: LlmState = LlmState(),
    val download: DownloadState = DownloadState(),
    val selectedId: String = "350m",
)

data class CountUi(
    val counting: Boolean = false,
    val count: Int = 0,
    val total: Long = 0L,
    val byDenomination: Map<Int, Int> = emptyMap(),
    val lastAdded: Int? = null,
)

data class PermissionsUi(
    val microphone: Boolean = false,
    val camera: Boolean = false,
    val notifications: Boolean = false,
    val exactAlarms: Boolean = false,
) {
    val canListen: Boolean get() = microphone
    val canSee: Boolean get() = camera
}

data class SettingsUi(
    val confidenceThreshold: Float = 0.90f,
    val candidateThreshold: Float = 0.55f,
    val cameraFps: Int = 4,
    val announceDetections: Boolean = true,
    val interfaceVoice: Boolean = true,
    val lowPower: Boolean = false,
    val theme: String = "dark",
    val textScale: Float = 1.0f,
)

data class MetricsUi(
    val visionMs: Float = 0f,
    val visionMedianMs: Float = 0f,
    val asrReady: Boolean = false,
    val ttsReady: Boolean = false,
    val llmStatus: String = "no",
    val ramUsedMb: Long = 0L,
    val ramTotalMb: Long = 0L,
    val batteryPercent: Int = -1,
    val batteryTempC: Float = 0f,
    val eventCount: Int = 0,
    val recentEvents: List<String> = emptyList(),
)

data class ModelFileUi(
    val name: String,
    val sizeBytes: Long,
    val ready: Boolean,
    val path: String = "",
)

data class ModelsUi(
    val detector: ModelFileUi = ModelFileUi("billetes_detector.onnx", 0L, false),
    val classifier: ModelFileUi = ModelFileUi("billetes_classifier.onnx", 0L, false),
    val vosk: ModelFileUi = ModelFileUi("vosk-model-small-es-0.42", 0L, false),
    val llm: LlmUi = LlmUi(),
)

data class ReminderUi(
    val id: Int,
    val text: String,
    val dueAt: Long,
    val kind: String,
)

data class ChatUi(
    val id: String,
    val title: String,
    val preview: String,
    val updatedAt: Long,
)

/** Who authored one line of the live conversation on the "Ahora" screen. */
enum class MessageRole { PERSON, ECO, VISION, SYSTEM }

/**
 * One entry of the live conversation. [denomination] and [confidence] are only
 * set for [MessageRole.VISION] entries so the UI can render a banknote chip.
 */
data class MessageUi(
    val id: Long,
    val role: MessageRole,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val denomination: Int? = null,
    val confidence: Float? = null,
    val counting: Boolean = false,
    /** Name of the tool the agent called for this turn, if any. */
    val tool: String? = null,
)

/** Everything the Compose layer renders. Immutable and safe to diff. */
data class UiState(
    val status: EcoStatus = EcoStatus.READY,
    val statusDetail: String = "",
    val answer: String = "",
    val transcript: String = "",
    /** Microphone level 0..1 while listening, 0 otherwise. */
    val asrLevel: Float = 0f,
    val lastAction: String = "",
    val handsFree: Boolean = false,
    val cameraActive: Boolean = false,
    val torchOn: Boolean = false,
    val advanced: Boolean = false,
    val busy: Boolean = false,
    val initialized: Boolean = false,
    val vision: VisionUi = VisionUi(),
    val llm: LlmUi = LlmUi(),
    val count: CountUi = CountUi(),
    val permissions: PermissionsUi = PermissionsUi(),
    val settings: SettingsUi = SettingsUi(),
    val metrics: MetricsUi = MetricsUi(),
    val models: ModelsUi = ModelsUi(),
    val reminders: List<ReminderUi> = emptyList(),
    val chats: List<ChatUi> = emptyList(),
    val messages: List<MessageUi> = emptyList(),
    val selfTest: String = "",
    val snackbar: String? = null,
    val appVersion: String = "",
)

/**
 * Callbacks invoked by the UI. The ViewModel owns all state transitions; the
 * Compose layer never touches stores, ONNX, Vosk or llama.cpp directly.
 */
interface EcoActions {
    /** Toggles listening; kept for accessibility actions and compatibility. */
    fun onTalk()

    /** Push-to-talk: the finger went down on the talk control. */
    fun onTalkStart()

    /** Push-to-talk: the finger came up; capture must finalize the utterance. */
    fun onTalkStop()

    /** Push-to-talk: the gesture was cancelled; discard the utterance. */
    fun onTalkCancel()

    fun onHandsFreeToggle()
    fun onStop()
    fun onRepeat()
    fun onTextCommand(text: String)
    fun onCameraToggle()
    fun onToggleTorch()
    fun onCameraFrame(bitmap: Bitmap)
    fun onCameraError(message: String)
    fun onSample(sample: String)
    fun onCountStart()
    fun onCountStop()
    fun onCountAdd()
    fun onCountUndo()
    fun onCountReset()
    fun onCountTotal()
    fun onOpenAdvanced()
    fun onCloseAdvanced()
    fun onSetThreshold(value: Float)
    fun onSetCameraFps(value: Int)
    fun onAnnounceToggle(enabled: Boolean)
    fun onInterfaceVoiceToggle(enabled: Boolean)
    fun onLowPowerToggle(enabled: Boolean)
    fun onThemeChange(theme: String)
    fun onTextScale(value: Float)
    fun onDownloadLlm()
    fun onCancelDownload()
    fun onLoadLlm()
    fun onUnloadLlm()
    fun onDeleteLlm()
    fun onSelectLlmModel(id: String)
    fun onSelfTest()
    fun onExportDiagnostics()
    fun onClearReminders()
    fun onCancelReminder(id: Int)
    fun onRequestMicrophone()
    fun onRequestCamera()
    fun onRequestNotifications()
    fun onDismissSnackbar()
}
