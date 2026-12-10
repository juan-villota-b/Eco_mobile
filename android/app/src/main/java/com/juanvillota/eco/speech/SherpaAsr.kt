package com.juanvillota.eco.speech

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.NoiseSuppressor
import android.os.SystemClock
import android.util.Log
import com.juanvillota.eco.contract.AsrState
import com.juanvillota.eco.contract.AsrStatus
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineMoonshineModelConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min

private const val TAG = "EcoAsr"

private const val MODEL_ASSET_DIR = "asr/moonshine-es"
private const val MODEL_DIRECTORY = "moonshine-es"
private const val MODEL_MARKER = "moonshine-es:1"
private const val VAD_ASSET = "asr/silero_vad.onnx"

/** TTS and ASR share this rate; keep capture and recognizer in sync. */
private const val SAMPLE_RATE = AUDIO_SAMPLE_RATE

/** 20 ms of 16-bit mono audio: small enough for fast level decisions. */
private const val FRAME_SAMPLES = 320

/** Silero VAD expects 512-sample windows at 16 kHz. */
private const val VAD_WINDOW = 512

/** 0.2 s of 16-bit mono doubled, bounded below by two minimum buffers. */
private const val RECORD_BUFFER_BYTES = 12_800

/** Emit UI level at most 20 times per second. */
private const val LEVEL_INTERVAL_NANOS = 50_000_000L

/** Do not emit a new state for imperceptible level changes. */
private const val LEVEL_EPSILON = 0.01f

private const val MIN_UTTERANCE_SAMPLES = SAMPLE_RATE / 5
private const val MAX_UTTERANCE_SAMPLES = SAMPLE_RATE * 30

private const val STOP_JOIN_TIMEOUT_MS = 700L
private const val CLOSE_JOIN_TIMEOUT_MS = 1_000L

/**
 * Offline Spanish ASR with sherpa-onnx and Moonshine Base ES v2.
 *
 * The model is a 2026 language-specific Moonshine encoder/decoder pair. It is
 * copied from `assets/asr/moonshine-es` to internal storage once, then decoded
 * on CPU. Silero VAD segments hands-free audio into utterances; push-to-talk
 * buffers the whole utterance and decodes it when the user releases the button.
 *
 * Capture reuses Eco's [AudioRecord] pipeline: 16 kHz mono PCM, a high-pass
 * filter and an adaptive noise gate. No audio leaves the phone.
 */
class SherpaAsr(private val context: Context) : AsrEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val state = MutableStateFlow(AsrState(status = AsrStatus.IDLE))
    override val asrState: StateFlow<AsrState> = state.asStateFlow()

    private val modelMutex = Mutex()

    /** Guards native recognizer/VAD calls and their release. */
    private val nativeLock = Any()
    private val sessionLock = Any()

    private var recognizer: OfflineRecognizer? = null
    private var vad: Vad? = null

    @Volatile
    private var capture: CaptureSession? = null

    @Volatile
    private var closed = false

    /** Incremented for every capture; guards late results from old sessions. */
    private var generation = 0L

    @Volatile
    private var suppressCallbacks = false

    @Volatile
    private var lastDelivered = ""

    /** True once the recognizer and VAD are loaded. */
    override val ready: Boolean get() = recognizer != null && vad != null && !closed

    private class CaptureSession(
        val generation: Long,
        val record: AudioRecord,
        val noiseSuppressor: NoiseSuppressor?,
        val echoCanceler: AcousticEchoCanceler?,
        val onPartial: (String) -> Unit,
        val onResult: (String) -> Unit,
        val onError: (String) -> Unit,
        val holdToTalk: Boolean,
    ) {
        @Volatile
        var cancelled = false

        @Volatile
        var finishRequested = false

        @Volatile
        var thread: Thread? = null
    }

    /** Growable float buffer for one utterance. */
    private class SampleBuffer(initialCapacity: Int = SAMPLE_RATE * 8) {
        private var data = FloatArray(initialCapacity)
        var size: Int = 0
            private set

        fun append(source: FloatArray) {
            ensure(source.size)
            source.copyInto(data, size)
            size += source.size
        }

        fun append(source: ShortArray, length: Int) {
            ensure(length)
            for (index in 0 until length) {
                data[size + index] = source[index] / 32768f
            }
            size += length
        }

        fun toArray(): FloatArray = data.copyOf(size)

        private fun ensure(extra: Int) {
            if (size + extra <= data.size) return
            var capacity = data.size
            while (capacity < size + extra) capacity *= 2
            data = data.copyOf(capacity)
        }
    }

    /**
     * Copies the packaged Moonshine model when needed and opens the recognizer
     * and Silero VAD. Safe to call repeatedly and from several coroutines.
     */
    override suspend fun ensureModel(): Boolean {
        if (closed) return false
        if (ready) return true
        return modelMutex.withLock {
            if (closed) return@withLock false
            if (ready) return@withLock true
            withContext(Dispatchers.IO) {
                try {
                    state.value = AsrState(
                        status = AsrStatus.PREPARING,
                        preparing = true,
                        message = "Preparando Moonshine…",
                    )
                    val directory = ensureModelDirectory()
                    val config = OfflineRecognizerConfig(
                        featConfig = FeatureConfig(
                            sampleRate = SAMPLE_RATE,
                            featureDim = 80,
                        ),
                        modelConfig = OfflineModelConfig(
                            moonshine = OfflineMoonshineModelConfig(
                                encoder = File(directory, "encoder_model.ort").absolutePath,
                                mergedDecoder = File(
                                    directory,
                                    "decoder_model_merged.ort",
                                ).absolutePath,
                            ),
                            tokens = File(directory, "tokens.txt").absolutePath,
                            numThreads = 2,
                            debug = false,
                            provider = "cpu",
                        ),
                    )
                    var loadedRecognizer: OfflineRecognizer? = null
                    var loadedVad: Vad? = null
                    try {
                        loadedRecognizer = OfflineRecognizer(config = config)
                        loadedVad = Vad(
                            assetManager = context.assets,
                            config = VadModelConfig(
                                sileroVadModelConfig = SileroVadModelConfig(
                                    model = VAD_ASSET,
                                    threshold = 0.5f,
                                    minSilenceDuration = 0.35f,
                                    minSpeechDuration = 0.20f,
                                    windowSize = VAD_WINDOW,
                                    maxSpeechDuration = 15f,
                                ),
                                sampleRate = SAMPLE_RATE,
                                numThreads = 1,
                                provider = "cpu",
                            ),
                        )
                    } catch (error: Throwable) {
                        runCatching { loadedVad?.release() }
                        runCatching { loadedRecognizer?.release() }
                        throw error
                    }
                    synchronized(nativeLock) {
                        recognizer = loadedRecognizer
                        vad = loadedVad
                    }
                    state.value = AsrState(status = AsrStatus.IDLE, message = "")
                    Log.i(TAG, "Modelo Moonshine listo en ${directory.absolutePath}")
                    true
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
                    Log.e(TAG, "No se pudo cargar Moonshine", error)
                    closeModel()
                    state.value = AsrState(
                        status = AsrStatus.ERROR,
                        message = "No se pudo cargar la voz: ${error.message ?: "error desconocido"}",
                    )
                    false
                }
            }
        }
    }

    /**
     * Starts one listening session. Returns false when the microphone
     * permission is missing, the model is still preparing, or another session
     * is already running; the state explains why.
     */
    override fun startListening(
        onPartial: (String) -> Unit,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        holdToTalk: Boolean,
    ): Boolean {
        if (closed) return false

        if (!hasMicrophonePermission()) {
            state.value = AsrState(
                status = AsrStatus.UNAVAILABLE,
                message = "Permiso de micrófono no concedido.",
            )
            return false
        }

        if (!ready) {
            state.value = AsrState(
                status = AsrStatus.PREPARING,
                preparing = true,
                message = "El modelo de voz todavía se está preparando.",
            )
            scope.launch { ensureModel() }
            return false
        }

        synchronized(sessionLock) {
            if (closed) return false
            if (capture != null) return false

            suppressCallbacks = false
            lastDelivered = ""
            runCatching { synchronized(nativeLock) { vad?.reset() } }

            val record = try {
                openAudioRecord()
            } catch (error: Throwable) {
                Log.e(TAG, "No se pudo abrir el micrófono", error)
                state.value = AsrState(
                    status = AsrStatus.UNAVAILABLE,
                    message = "No se pudo abrir el micrófono: ${error.message ?: "ocupado"}",
                )
                return false
            }

            val noiseSuppressor = createNoiseSuppressor(record.audioSessionId)
            val echoCanceler = createEchoCanceler(record.audioSessionId)

            generation += 1
            val session = CaptureSession(
                generation = this@SherpaAsr.generation,
                record = record,
                noiseSuppressor = noiseSuppressor,
                echoCanceler = echoCanceler,
                onPartial = onPartial,
                onResult = onResult,
                onError = onError,
                holdToTalk = holdToTalk,
            )
            val thread = Thread({ runCapture(session) }, "eco-asr-capture")
            session.thread = thread
            capture = session
            state.value = AsrState(
                status = AsrStatus.LISTENING,
                lastPartial = "",
                lastResult = "",
                message = "",
            )
            try {
                thread.start()
            } catch (error: Throwable) {
                Log.e(TAG, "No se pudo iniciar el hilo de captura", error)
                capture = null
                releaseAudio(session)
                state.value = AsrState(
                    status = AsrStatus.ERROR,
                    message = "No se pudo iniciar la captura de audio: ${error.message ?: "error desconocido"}",
                )
                return false
            }
        }
        return true
    }

    /**
     * Ends a push-to-talk capture and delivers the final utterance. Unlike
     * [stop] this must not discard the audio already captured.
     */
    override fun finish() {
        if (closed) return
        val session = synchronized(sessionLock) { capture } ?: return
        if (session.finishRequested) return
        session.finishRequested = true
        Log.d(TAG, "Push-to-talk finalization requested")
        state.update { current ->
            if (current.status == AsrStatus.LISTENING) {
                current.copy(status = AsrStatus.PROCESSING)
            } else {
                current
            }
        }
    }

    /** Stops the current session, if any, and releases the microphone. */
    override fun stop() {
        suppressCallbacks = true
        lastDelivered = ""
        val session = synchronized(sessionLock) { capture }
        if (session != null) {
            session.cancelled = true
            // Unblocks a pending AudioRecord.read so the capture thread exits
            // promptly instead of waiting for the next frame.
            runCatching { session.record.stop() }
            val thread = session.thread
            if (thread != null && thread !== Thread.currentThread()) {
                runCatching { thread.join(STOP_JOIN_TIMEOUT_MS) }
            }
            if (thread == null || !thread.isAlive) {
                synchronized(sessionLock) {
                    if (capture === session) capture = null
                }
                runCatching { synchronized(nativeLock) { vad?.reset() } }
            } else {
                Log.w(TAG, "El hilo de captura no terminó en $STOP_JOIN_TIMEOUT_MS ms")
            }
        }
        resetToIdle()
    }

    /** Stops recognition and frees the native model. */
    override fun shutdown() {
        closed = true
        stop()
        closeModel()
        state.value = AsrState(status = AsrStatus.IDLE, message = "Voz a texto detenida.")
        scope.cancel()
    }

    // ---------------------------------------------------------------------
    // Capture thread
    // ---------------------------------------------------------------------

    private fun runCapture(session: CaptureSession) {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO)
        val filters = AudioFilters(SAMPLE_RATE)
        val frame = ShortArray(FRAME_SAMPLES)
        val utterance = SampleBuffer()
        val vadWindow = FloatArray(VAD_WINDOW)
        var vadCount = 0
        var failure: String? = null
        var decoded: String? = null
        var lastLevelAt = 0L

        try {
            while (!session.cancelled) {
                val read = session.record.read(frame, 0, frame.size)
                if (session.cancelled) break
                if (read < 0) {
                    failure = "código $read"
                    Log.e(TAG, "AudioRecord.read devolvió $read")
                    break
                }
                if (read == 0) continue

                val level = filters.process(frame, read)
                val now = SystemClock.elapsedRealtimeNanos()
                if (now - lastLevelAt >= LEVEL_INTERVAL_NANOS) {
                    lastLevelAt = now
                    publishLevel(level)
                }

                if (session.holdToTalk) {
                    utterance.append(frame, read)
                    if (session.finishRequested) break
                    if (utterance.size >= MAX_UTTERANCE_SAMPLES) {
                        Log.w(TAG, "Utterance push-to-talk truncada a 30 s")
                        break
                    }
                    continue
                }

                var offset = 0
                var endpoint = false
                while (offset < read && !session.cancelled) {
                    val take = min(VAD_WINDOW - vadCount, read - offset)
                    for (index in 0 until take) {
                        vadWindow[vadCount + index] = frame[offset + index] / 32768f
                    }
                    vadCount += take
                    offset += take
                    if (vadCount < VAD_WINDOW) continue

                    val activeVad = synchronized(nativeLock) { vad }
                    if (activeVad == null) {
                        failure = "el detector de voz se cerró"
                        break
                    }
                    activeVad.acceptWaveform(vadWindow)
                    if (!activeVad.empty()) {
                        val segment = activeVad.front()
                        activeVad.pop()
                        if (segment.samples.size >= MIN_UTTERANCE_SAMPLES) {
                            utterance.append(segment.samples)
                            endpoint = true
                        }
                    }
                    vadCount = 0
                    if (endpoint) break
                }
                if (failure != null || endpoint) break
                if (session.finishRequested) break
            }

            if (!session.cancelled && failure == null) {
                if (session.holdToTalk && session.finishRequested) {
                    drainPending(session, filters, utterance)
                }
                if (utterance.size >= MIN_UTTERANCE_SAMPLES) {
                    decoded = transcribe(utterance.toArray())
                } else if (!session.holdToTalk && !session.cancelled) {
                    flushVad(utterance)
                    if (utterance.size >= MIN_UTTERANCE_SAMPLES) {
                        decoded = transcribe(utterance.toArray())
                    }
                }
            }
        } catch (error: Throwable) {
            if (!session.cancelled) {
                Log.e(TAG, "Fallo en la captura de audio", error)
                failure = error.message ?: "error desconocido"
            }
        } finally {
            releaseAudio(session)
            synchronized(sessionLock) {
                if (capture === session) capture = null
            }
        }

        deliverSessionResult(session, decoded, failure)
    }

    /** Feeds audio still sitting in the recorder buffer before decoding. */
    private fun drainPending(
        session: CaptureSession,
        filters: AudioFilters,
        utterance: SampleBuffer,
    ) {
        val frame = ShortArray(FRAME_SAMPLES)
        while (!session.cancelled && utterance.size < MAX_UTTERANCE_SAMPLES) {
            val read = session.record.read(
                frame,
                0,
                frame.size,
                AudioRecord.READ_NON_BLOCKING,
            )
            if (read <= 0) break
            filters.process(frame, read)
            utterance.append(frame, read)
        }
    }

    /** Drains a final VAD segment when the capture stops exactly at silence. */
    private fun flushVad(utterance: SampleBuffer) {
        val activeVad = synchronized(nativeLock) { vad } ?: return
        activeVad.flush()
        while (!activeVad.empty()) {
            val segment = activeVad.front()
            activeVad.pop()
            if (segment.samples.size >= MIN_UTTERANCE_SAMPLES) {
                utterance.append(segment.samples)
            }
        }
    }

    private fun transcribe(samples: FloatArray): String {
        if (samples.isEmpty()) return ""
        val activeRecognizer = synchronized(nativeLock) { recognizer } ?: return ""
        val stream = activeRecognizer.createStream()
        return try {
            stream.acceptWaveform(samples, SAMPLE_RATE)
            activeRecognizer.decode(stream)
            activeRecognizer.getResult(stream).text.trim()
        } finally {
            runCatching { stream.release() }
        }
    }

    /** Test hook: transcribes 16 kHz mono float samples without the microphone. */
    internal fun transcribeSamples(samples: FloatArray, sampleRate: Int = SAMPLE_RATE): String {
        if (!ready || samples.isEmpty()) return ""
        val activeRecognizer = synchronized(nativeLock) { recognizer } ?: return ""
        val stream = activeRecognizer.createStream()
        return try {
            stream.acceptWaveform(samples, sampleRate)
            activeRecognizer.decode(stream)
            activeRecognizer.getResult(stream).text.trim()
        } finally {
            runCatching { stream.release() }
        }
    }

    /**
     * Runs after the microphone is released. State changes are coalesced so a
     * late level update cannot overwrite PROCESSING.
     */
    private fun deliverSessionResult(
        session: CaptureSession,
        text: String?,
        failure: String?,
    ) {
        val superseded = synchronized(sessionLock) {
            capture != null || session.generation != generation
        }
        if (superseded) {
            Log.d(TAG, "Resultado de una sesión anterior descartado")
            return
        }

        val cancelled = session.cancelled || suppressCallbacks
        if (cancelled) {
            Log.d(TAG, "Sesión cancelada; texto pendiente descartado")
            resetToIdle()
            return
        }

        if (failure != null) {
            suppressCallbacks = true
            val message = "No se pudo capturar audio: $failure"
            state.value = AsrState(status = AsrStatus.ERROR, message = message)
            runCatching { session.onError(message) }
                .onFailure { Log.w(TAG, "onError lanzó una excepción", it) }
            return
        }

        val clean = text?.trim().orEmpty()
        if (clean.isEmpty()) {
            Log.d(TAG, "Sesión terminada sin voz reconocida")
            state.update { current ->
                current.copy(
                    status = AsrStatus.IDLE,
                    level = 0f,
                    lastPartial = "",
                    preparing = false,
                )
            }
            runCatching { session.onResult("") }
                .onFailure { Log.w(TAG, "onResult vacío lanzó una excepción", it) }
            return
        }
        if (clean == lastDelivered) {
            resetToIdle()
            return
        }

        lastDelivered = clean
        state.update { current ->
            current.copy(
                status = AsrStatus.IDLE,
                level = 0f,
                lastPartial = "",
                lastResult = clean,
                preparing = false,
            )
        }
        if (suppressCallbacks || session.cancelled) return
        Log.d(TAG, "Utterance: $clean")
        runCatching { session.onResult(clean) }
            .onFailure { Log.w(TAG, "onResult lanzó una excepción", it) }
    }

    private fun publishLevel(level: Float) {
        state.update { current ->
            if (current.status == AsrStatus.LISTENING && abs(current.level - level) >= LEVEL_EPSILON) {
                current.copy(level = level)
            } else {
                current
            }
        }
    }

    private fun resetToIdle() {
        state.update { current ->
            when (current.status) {
                AsrStatus.LISTENING, AsrStatus.PROCESSING -> current.copy(
                    status = AsrStatus.IDLE,
                    preparing = false,
                    lastPartial = "",
                    level = 0f,
                )
                else -> current.copy(level = 0f)
            }
        }
    }

    // ---------------------------------------------------------------------
    // Model extraction
    // ---------------------------------------------------------------------

    private fun ensureModelDirectory(): File {
        val directory = File(context.filesDir, "asr/$MODEL_DIRECTORY")
        val marker = File(directory, ".ready")
        val required = listOf(
            "encoder_model.ort" to 15_000_000L,
            "decoder_model_merged.ort" to 30_000_000L,
            "tokens.txt" to 100_000L,
        )
        if (marker.isFile && required.all { (name, minimum) ->
                File(directory, name).length() >= minimum
            }
        ) {
            return directory
        }
        directory.deleteRecursively()
        if (!directory.mkdirs() && !directory.isDirectory) {
            throw IOException("No se pudo crear ${directory.absolutePath}")
        }
        copyAssetDirectory(MODEL_ASSET_DIR, directory)
        marker.writeText(MODEL_MARKER, Charsets.UTF_8)
        Log.i(TAG, "Modelo extraído en ${directory.absolutePath}")
        return directory
    }

    private fun copyAssetDirectory(assetPath: String, target: File) {
        val children = context.assets.list(assetPath)
        if (children != null && children.isNotEmpty()) {
            if (!target.mkdirs() && !target.isDirectory) {
                throw IOException("No se pudo crear ${target.absolutePath}")
            }
            for (child in children) {
                copyAssetDirectory("$assetPath/$child", File(target, child))
            }
            return
        }
        context.assets.open(assetPath).use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
    }

    // ---------------------------------------------------------------------
    // Microphone and audio effects
    // ---------------------------------------------------------------------

    @SuppressLint("MissingPermission")
    private fun openAudioRecord(): AudioRecord {
        val minimum = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            android.media.AudioFormat.CHANNEL_IN_MONO,
            android.media.AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minimum <= 0) {
            throw IOException("El dispositivo no admite 16 kHz mono PCM (código $minimum)")
        }
        val bufferBytes = maxOf(minimum * 2, RECORD_BUFFER_BYTES)
        val sources = intArrayOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC,
        )
        var lastFailure: String? = null
        for (source in sources) {
            val record = try {
                AudioRecord(
                    source,
                    SAMPLE_RATE,
                    android.media.AudioFormat.CHANNEL_IN_MONO,
                    android.media.AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes,
                )
            } catch (error: Exception) {
                lastFailure = error.message
                null
            }
            if (record == null) continue
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                lastFailure = "AudioRecord no inicializado"
                runCatching { record.release() }
                continue
            }
            try {
                record.startRecording()
            } catch (error: Exception) {
                lastFailure = error.message
                runCatching { record.release() }
                continue
            }
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                lastFailure = "startRecording falló"
                runCatching { record.release() }
                continue
            }
            if (source == MediaRecorder.AudioSource.MIC) {
                Log.i(TAG, "VOICE_RECOGNITION no disponible; se usa MIC")
            }
            return record
        }
        throw IOException(lastFailure ?: "sin fuente de audio disponible")
    }

    private fun createNoiseSuppressor(sessionId: Int): NoiseSuppressor? {
        if (!NoiseSuppressor.isAvailable()) {
            Log.i(TAG, "NoiseSuppressor no disponible en este dispositivo")
            return null
        }
        val effect = runCatching { NoiseSuppressor.create(sessionId) }.getOrNull()
        if (effect == null) {
            Log.i(TAG, "No se pudo crear NoiseSuppressor")
            return null
        }
        val status = runCatching { effect.setEnabled(true) }.getOrDefault(AudioEffect.ERROR)
        if (status != AudioEffect.SUCCESS) {
            Log.w(TAG, "NoiseSuppressor no se pudo activar (estado $status)")
            runCatching { effect.release() }
            return null
        }
        return effect
    }

    private fun createEchoCanceler(sessionId: Int): AcousticEchoCanceler? {
        if (!AcousticEchoCanceler.isAvailable()) {
            Log.i(TAG, "AcousticEchoCanceler no disponible en este dispositivo")
            return null
        }
        val effect = runCatching { AcousticEchoCanceler.create(sessionId) }.getOrNull()
        if (effect == null) {
            Log.i(TAG, "No se pudo crear AcousticEchoCanceler")
            return null
        }
        val status = runCatching { effect.setEnabled(true) }.getOrDefault(AudioEffect.ERROR)
        if (status != AudioEffect.SUCCESS) {
            Log.w(TAG, "AcousticEchoCanceler no se pudo activar (estado $status)")
            runCatching { effect.release() }
            return null
        }
        return effect
    }

    /** Releases effects and recorder; safe to call more than once. */
    private fun releaseAudio(session: CaptureSession) {
        runCatching { session.echoCanceler?.release() }
        runCatching { session.noiseSuppressor?.release() }
        runCatching {
            if (session.record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                session.record.stop()
            }
        }
        runCatching { session.record.release() }
    }

    private fun hasMicrophonePermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun closeModel() {
        val session = synchronized(sessionLock) { capture }
        val thread = session?.thread
        if (thread != null && thread !== Thread.currentThread()) {
            runCatching { thread.join(CLOSE_JOIN_TIMEOUT_MS) }
        }
        if (thread?.isAlive == true) {
            Log.w(TAG, "Hilo de captura vivo; se omite cerrar el modelo para evitar un crash nativo")
            return
        }
        synchronized(nativeLock) {
            runCatching { recognizer?.release() }
            runCatching { vad?.release() }
            recognizer = null
            vad = null
        }
    }
}
