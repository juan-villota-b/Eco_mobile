package com.juanvillota.eco.speech

import android.content.Context
import com.juanvillota.eco.contract.AsrState
import com.juanvillota.eco.contract.AsrStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Baseline stub replaced by the android-ml lane. */
class VoskAsr(private val context: Context) {
    private val state = MutableStateFlow(AsrState(status = AsrStatus.UNAVAILABLE))
    val asrState: StateFlow<AsrState> = state
    val ready: Boolean get() = false

    suspend fun ensureModel(): Boolean = false

    fun startListening(
        onPartial: (String) -> Unit,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
    ): Boolean = false

    fun stop() = Unit
    fun shutdown() = Unit
}
