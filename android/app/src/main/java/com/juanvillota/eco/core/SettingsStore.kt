package com.juanvillota.eco.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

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
) {
    val effectiveFps: Int get() = if (lowPower) 2 else cameraFps
}

class SettingsStore(context: Context) {
    private val state = MutableStateFlow(EcoSettings())
    val settings: StateFlow<EcoSettings> = state

    fun snapshot(): EcoSettings = state.value

    fun update(transform: (EcoSettings) -> EcoSettings): EcoSettings {
        val next = transform(state.value)
        state.value = next
        return next
    }

    fun reset(): EcoSettings = EcoSettings().also { state.value = it }
}
