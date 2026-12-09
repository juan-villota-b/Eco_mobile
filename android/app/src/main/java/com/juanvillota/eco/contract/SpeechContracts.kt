package com.juanvillota.eco.contract

enum class TtsStatus { INITIALIZING, READY, SPEAKING, UNAVAILABLE, ERROR }

data class TtsState(
    val status: TtsStatus = TtsStatus.INITIALIZING,
    val language: String = "",
    val message: String = "",
) {
    val isReady: Boolean get() = status == TtsStatus.READY || status == TtsStatus.SPEAKING
    val isSpeaking: Boolean get() = status == TtsStatus.SPEAKING
}

enum class AsrStatus { IDLE, PREPARING, LISTENING, PROCESSING, UNAVAILABLE, ERROR }

data class AsrState(
    val status: AsrStatus = AsrStatus.IDLE,
    /** True while the Vosk model is being extracted from the APK asset. */
    val preparing: Boolean = false,
    val message: String = "",
    val lastPartial: String = "",
    val lastResult: String = "",
    /** Input level 0..1 while capturing; drives the talk-button waveform. */
    val level: Float = 0f,
) {
    val isListening: Boolean get() = status == AsrStatus.LISTENING
    val isAvailable: Boolean get() = status != AsrStatus.UNAVAILABLE && status != AsrStatus.ERROR
}
