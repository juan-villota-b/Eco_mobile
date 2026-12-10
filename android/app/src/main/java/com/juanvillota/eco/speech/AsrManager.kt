package com.juanvillota.eco.speech

import android.content.Context
import com.juanvillota.eco.contract.AsrState
import com.juanvillota.eco.contract.AsrStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Keeps one ASR engine active and switches between Moonshine and Vosk.
 *
 * Moonshine ships inside the APK. Vosk is optional: its model is downloaded on
 * first selection, so the base APK stays small for the common path.
 */
class AsrManager(private val context: Context) : AsrEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val state = MutableStateFlow(AsrState(status = AsrStatus.IDLE))
    override val asrState: StateFlow<AsrState> = state.asStateFlow()

    private var engine: AsrEngine? = null
    private var engineModel: String = ""
    private var collectJob: Job? = null
    private var closed = false

    override val ready: Boolean get() = engine?.ready == true

    val currentModel: String get() = engineModel.ifEmpty { MODEL_MOONSHINE }

    /** Selects `moonshine` or `vosk`; safe to call repeatedly. */
    fun select(model: String) {
        if (closed) return
        val clean = if (model == MODEL_VOSK) MODEL_VOSK else MODEL_MOONSHINE
        synchronized(this) {
            if (clean == engineModel && engine != null) return
            val previous = engine
            engine = null
            engineModel = clean
            collectJob?.cancel()
            previous?.shutdown()
            val next: AsrEngine = if (clean == MODEL_VOSK) {
                VoskAsr(context)
            } else {
                SherpaAsr(context)
            }
            engine = next
            state.value = next.asrState.value
            collectJob = scope.launch {
                next.asrState.collect { current -> state.value = current }
            }
            scope.launch { next.ensureModel() }
        }
    }

    override suspend fun ensureModel(): Boolean {
        val active = engine ?: run {
            select(MODEL_MOONSHINE)
            engine
        }
        return active?.ensureModel() == true
    }

    override fun startListening(
        onPartial: (String) -> Unit,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        holdToTalk: Boolean,
    ): Boolean = engine?.startListening(onPartial, onResult, onError, holdToTalk) == true

    override fun finish() {
        engine?.finish()
    }

    override fun stop() {
        engine?.stop()
    }

    /** Test hook: only available when Moonshine is selected. */
    internal fun transcribeSamples(samples: FloatArray, sampleRate: Int): String =
        (engine as? SherpaAsr)?.transcribeSamples(samples, sampleRate).orEmpty()

    override fun shutdown() {
        closed = true
        collectJob?.cancel()
        engine?.shutdown()
        engine = null
        scope.cancel()
    }

    companion object {
        const val MODEL_MOONSHINE = "moonshine"
        const val MODEL_VOSK = "vosk"
    }
}
