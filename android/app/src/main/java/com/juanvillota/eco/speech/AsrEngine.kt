package com.juanvillota.eco.speech

import com.juanvillota.eco.contract.AsrState
import kotlinx.coroutines.flow.StateFlow

/** Common contract for the selectable offline speech engines. */
interface AsrEngine {
    val asrState: StateFlow<AsrState>
    val ready: Boolean

    suspend fun ensureModel(): Boolean

    fun startListening(
        onPartial: (String) -> Unit,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        holdToTalk: Boolean = false,
    ): Boolean

    fun finish()
    fun stop()
    fun shutdown()
}
