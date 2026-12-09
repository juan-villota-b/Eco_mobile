package com.juanvillota.eco.speech

import android.content.Context
import com.juanvillota.eco.contract.TtsState
import com.juanvillota.eco.contract.TtsStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Baseline stub replaced by the android-ml lane. */
class AndroidTts(private val context: Context) {
    private val state = MutableStateFlow(TtsState(status = TtsStatus.UNAVAILABLE))
    val ttsState: StateFlow<TtsState> = state
    val ready: Boolean get() = false

    fun initialize() = Unit
    fun speak(text: String) = Unit
    fun stop() = Unit
    fun shutdown() = Unit
}
