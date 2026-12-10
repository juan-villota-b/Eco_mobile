package com.juanvillota.eco.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

data class EcoSettings(
    val confidenceThreshold: Float = 0.90f,
    val candidateThreshold: Float = 0.55f,
    val cameraFps: Int = 4,
    val announceDetections: Boolean = true,
    val interfaceVoice: Boolean = true,
    val lowPower: Boolean = false,
    val theme: String = "dark",
    val textScale: Float = 1.0f,
    val wakeWord: String = "Eco",
    val asrModel: String = "moonshine",
    val llmEnabled: Boolean = false,
    val llmBaseUrl: String = "http://10.0.2.2:11434",
    val llmModel: String = "eco-lfm2.5:latest",
) {
    val effectiveFps: Int get() = if (lowPower) 2 else cameraFps
}

/**
 * Thread-safe, atomically persisted runtime settings.
 *
 * Every value is validated before it reaches the state flow. Invalid input
 * throws [IllegalArgumentException] so callers can show a clear message; a
 * corrupt file silently falls back to defaults.
 */
class SettingsStore(path: File?) {
    constructor(context: Context) : this(File(context.filesDir, "eco/settings.json"))

    private val path: File? = path
    private val state = MutableStateFlow(load(path))
    val settings: StateFlow<EcoSettings> = state

    fun snapshot(): EcoSettings = state.value

    @Throws(IllegalArgumentException::class)
    fun update(transform: (EcoSettings) -> EcoSettings): EcoSettings {
        val current = state.value
        val next = validate(transform(current), current)
        state.value = next
        save(next)
        return next
    }

    fun reset(): EcoSettings {
        val defaults = EcoSettings()
        state.value = defaults
        save(defaults)
        return defaults
    }

    fun effectiveFps(): Int = state.value.effectiveFps

    private fun validate(candidate: EcoSettings, current: EcoSettings): EcoSettings {
        val threshold = candidate.confidenceThreshold
        require(threshold.isFinite() && threshold in 0.50f..0.995f) {
            "El umbral debe estar entre 50 % y 99,5 %"
        }
        var candidateThreshold = candidate.candidateThreshold
        if (candidateThreshold.isFinite() && candidateThreshold >= threshold) {
            if (threshold < current.confidenceThreshold &&
                candidateThreshold == current.candidateThreshold
            ) {
                candidateThreshold = round3(maxOf(0.30f, threshold - 0.05f))
            } else {
                throw IllegalArgumentException("El umbral de candidatos debe ser menor que el umbral")
            }
        }
        require(candidateThreshold.isFinite() && candidateThreshold >= 0.30f) {
            "El umbral de candidatos debe ser al menos 30 %"
        }
        require(candidate.cameraFps in FPS_VALUES) {
            "Los fotogramas por segundo deben ser 2, 4, 6 u 8"
        }
        val theme = candidate.theme.trim().lowercase()
        require(theme in THEMES) { "Tema inválido" }
        require(candidate.asrModel in ASR_MODELS) { "Modelo de voz inválido" }
        require(candidate.textScale in TEXT_SCALES) { "Tamaño de texto inválido" }
        val asrModel = candidate.asrModel.trim().lowercase()
        val llmBaseUrl = candidate.llmBaseUrl.trim().trimEnd('/')
        val llmModel = candidate.llmModel.trim().take(80)
        val wakeWord = TextSupport.collapse(candidate.wakeWord).take(40)
        return candidate.copy(
            confidenceThreshold = round3(threshold),
            candidateThreshold = round3(candidateThreshold),
            theme = theme,
            wakeWord = wakeWord.ifEmpty { EcoSettings().wakeWord },
            asrModel = asrModel,
            llmBaseUrl = llmBaseUrl,
            llmModel = llmModel,
        )
    }

    private fun round3(value: Float): Float = Math.round(value * 1_000f) / 1_000f

    private fun load(file: File?): EcoSettings {
        val payload = JsonSupport.parseObject(JsonSupport.readText(file)) ?: return EcoSettings()
        val defaults = EcoSettings()
        var settings = defaults
        payload.string("theme")?.let {
            if (it in THEMES) settings = settings.copy(theme = it)
        }
        payload.boolean("announce_detections")?.let { settings = settings.copy(announceDetections = it) }
        payload.boolean("interface_voice")?.let { settings = settings.copy(interfaceVoice = it) }
        payload.boolean("low_power")?.let { settings = settings.copy(lowPower = it) }
        payload.int("camera_fps")?.let {
            if (it in FPS_VALUES) settings = settings.copy(cameraFps = it)
        }
        payload.double("text_scale")?.toFloat()?.let {
            if (it in TEXT_SCALES) settings = settings.copy(textScale = it)
        }
        payload.double("confidence_threshold")?.toFloat()?.let {
            if (it.isFinite() && it in 0.50f..0.995f) {
                settings = settings.copy(confidenceThreshold = round3(it))
            }
        }
        payload.double("candidate_threshold")?.toFloat()?.let {
            if (it.isFinite() && it >= 0.30f && it < settings.confidenceThreshold) {
                settings = settings.copy(candidateThreshold = round3(it))
            } else if (it.isFinite() && it >= settings.confidenceThreshold) {
                settings = settings.copy(
                    candidateThreshold = round3(maxOf(0.30f, settings.confidenceThreshold - 0.05f)),
                )
            }
        }
        payload.string("wake_word")?.let {
            val clean = TextSupport.collapse(it).take(40)
            if (clean.isNotEmpty()) settings = settings.copy(wakeWord = clean)
        }
        payload.string("asr_model")?.let {
            if (it in ASR_MODELS) settings = settings.copy(asrModel = it)
        }
        payload.boolean("llm_enabled")?.let { settings = settings.copy(llmEnabled = it) }
        payload.string("llm_base_url")?.let {
            settings = settings.copy(llmBaseUrl = it.trim().trimEnd('/'))
        }
        payload.string("llm_model")?.let {
            if (it.isNotBlank()) settings = settings.copy(llmModel = it.trim().take(80))
        }
        return try {
            validate(settings, defaults)
        } catch (_: IllegalArgumentException) {
            defaults
        }
    }

    private fun save(settings: EcoSettings) {
        val payload = JsonSupport.objOf(
            "confidence_threshold" to settings.confidenceThreshold,
            "candidate_threshold" to settings.candidateThreshold,
            "camera_fps" to settings.cameraFps,
            "announce_detections" to settings.announceDetections,
            "interface_voice" to settings.interfaceVoice,
            "low_power" to settings.lowPower,
            "theme" to settings.theme,
            "text_scale" to settings.textScale,
            "wake_word" to settings.wakeWord,
            "asr_model" to settings.asrModel,
            "llm_enabled" to settings.llmEnabled,
            "llm_base_url" to settings.llmBaseUrl,
            "llm_model" to settings.llmModel,
        )
        JsonSupport.writeText(path, JsonSupport.encode(payload, prettyPrint = true) + "\n")
    }

    companion object {
        val FPS_VALUES: Set<Int> = setOf(2, 4, 6, 8)
        val THEMES: Set<String> = setOf("dark", "light", "auto")
        val TEXT_SCALES: Set<Float> = setOf(1.0f, 1.15f, 1.3f)
        val ASR_MODELS: Set<String> = setOf("moonshine", "vosk")
    }
}
