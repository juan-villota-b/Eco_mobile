package com.juanvillota.eco.speech

import com.juanvillota.eco.contract.TtsState
import kotlinx.coroutines.flow.StateFlow

/**
 * Text-to-speech seam. [AndroidTts] is the platform implementation; a future
 * Piper/sherpa-onnx engine only has to implement this interface and can be
 * swapped in the container without touching the UI or the agent.
 */
interface TtsEngine {
    /** True while the engine can accept [speak] calls. */
    val ready: Boolean

    val ttsState: StateFlow<TtsState>

    fun speak(text: String)

    fun stop()

    fun shutdown()
}
