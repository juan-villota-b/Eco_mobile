package com.juanvillota.eco.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.juanvillota.eco.contract.TtsState
import com.juanvillota.eco.contract.TtsStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "EcoTts"

/**
 * Android platform TTS with a Spanish locale preference chain
 * (`es-CO`, `es-MX`, `es-ES`, system default). A missing Spanish voice never
 * crashes or disables speech: the engine falls back to the system voice and
 * reports the chosen language in [ttsState].
 */
class AndroidTts(private val context: Context) : TtsEngine {

    private val state = MutableStateFlow(TtsState(status = TtsStatus.INITIALIZING, message = "Iniciando voz…"))
    override val ttsState: StateFlow<TtsState> = state.asStateFlow()

    private var tts: TextToSpeech? = null
    private val utteranceCounter = AtomicInteger(0)
    private var pendingText: String? = null

    /** Status delivered by a synchronous constructor callback, applied after assignment. */
    @Volatile
    private var pendingInitStatus: Int? = null

    @Volatile
    private var initialized = false

    @Volatile
    private var shuttingDown = false

    override val ready: Boolean get() = state.value.isReady

    /** Creates the platform engine once; repeated calls are ignored. */
    fun initialize() {
        if (tts != null || shuttingDown) return
        state.value = TtsState(status = TtsStatus.INITIALIZING, message = "Iniciando voz…")
        try {
            val created = TextToSpeech(context.applicationContext) { status ->
                onInitialized(status)
            }
            tts = created
            // Some engines invoke the listener synchronously, before the
            // constructor returns and `tts` can be assigned. Replay that status
            // now that the instance exists.
            pendingInitStatus?.let { status ->
                pendingInitStatus = null
                onInitialized(status)
            }
        } catch (error: Throwable) {
            Log.e(TAG, "No se pudo crear TextToSpeech", error)
            state.value = TtsState(
                status = TtsStatus.UNAVAILABLE,
                message = "No se pudo iniciar el motor de voz.",
            )
        }
    }

    private fun onInitialized(status: Int) {
        if (initialized || shuttingDown) return
        val engine = tts
        if (engine == null) {
            pendingInitStatus = status
            return
        }
        initialized = true
        if (status != TextToSpeech.SUCCESS) {
            Log.w(TAG, "TextToSpeech init failed: $status")
            state.value = TtsState(
                status = TtsStatus.UNAVAILABLE,
                message = "El sistema no tiene un motor de voz instalado.",
            )
            return
        }

        engine.setOnUtteranceProgressListener(progressListener)
        engine.setSpeechRate(0.95f)
        engine.setPitch(1.0f)

        val candidates = listOf(
            Locale("es", "CO"),
            Locale("es", "MX"),
            Locale("es", "ES"),
            Locale("es"),
            Locale.getDefault(),
        )
        var chosen: Locale? = null
        for (candidate in candidates) {
            val result = engine.setLanguage(candidate)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                continue
            }
            chosen = candidate
            break
        }

        if (chosen == null) {
            state.value = TtsState(
                status = TtsStatus.UNAVAILABLE,
                message = "No hay voces instaladas en el dispositivo.",
            )
            return
        }

        val spanish = chosen.language == "es"
        val message = if (spanish) {
            ""
        } else {
            "No hay voz en español instalada; se usa la voz del sistema (${chosen.toLanguageTag()})."
        }
        state.value = TtsState(
            status = TtsStatus.READY,
            language = chosen.toLanguageTag(),
            message = message,
        )
        pendingText?.let { text ->
            pendingText = null
            speak(text)
        }
    }

    override fun speak(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (shuttingDown) return
        val engine = tts
        if (engine == null) {
            pendingText = clean
            initialize()
            return
        }
        val status = state.value.status
        if (status == TtsStatus.UNAVAILABLE || status == TtsStatus.ERROR) return
        if (status == TtsStatus.INITIALIZING) {
            pendingText = clean
            return
        }
        val utteranceId = "eco-tts-${utteranceCounter.incrementAndGet()}"
        val result = engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.ERROR) {
            Log.w(TAG, "No se pudo iniciar la locución")
            state.value = state.value.copy(
                status = TtsStatus.ERROR,
                message = "No se pudo reproducir la voz.",
            )
        } else {
            state.value = state.value.copy(status = TtsStatus.SPEAKING, message = "")
        }
    }

    override fun stop() {
        tts?.stop()
        if (state.value.status == TtsStatus.SPEAKING) {
            state.value = state.value.copy(status = TtsStatus.READY)
        }
    }

    override fun shutdown() {
        shuttingDown = true
        pendingText = null
        val engine = tts
        tts = null
        if (engine != null) {
            runCatching { engine.stop() }
            runCatching { engine.shutdown() }
        }
        state.value = TtsState(status = TtsStatus.UNAVAILABLE, message = "Voz detenida.")
    }

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            if (shuttingDown) return
            state.value = state.value.copy(status = TtsStatus.SPEAKING)
        }

        override fun onDone(utteranceId: String?) {
            if (shuttingDown) return
            state.value = state.value.copy(status = TtsStatus.READY)
        }

        @Deprecated("Deprecated in the platform API")
        override fun onError(utteranceId: String?) {
            if (shuttingDown) return
            state.value = state.value.copy(
                status = TtsStatus.READY,
                message = "Error al reproducir la voz.",
            )
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            if (shuttingDown) return
            Log.w(TAG, "Utterance error $errorCode")
            state.value = state.value.copy(
                status = TtsStatus.READY,
                message = "Error al reproducir la voz.",
            )
        }

        override fun onStop(utteranceId: String?, interrupted: Boolean) {
            if (shuttingDown) return
            state.value = state.value.copy(status = TtsStatus.READY)
        }
    }
}
