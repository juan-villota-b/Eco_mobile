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
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.math.abs

private const val TAG = "EcoAsr"

private const val MODEL_ASSET = "vosk/vosk-model-small-es-0.42.zip"
private const val MODEL_URL =
    "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip"
private const val MODEL_DIRECTORY = "vosk-model-small-es-0.42"
private const val READY_MARKER = "vosk-model-small-es-0.42:1"

/** TTS and Vosk share this rate; keep capture and recognizer in sync. */
private const val SAMPLE_RATE = AUDIO_SAMPLE_RATE

/** 20 ms of 16-bit mono audio: small enough for fast level/gate decisions. */
private const val FRAME_SAMPLES = 320

/** 0.2 s of 16-bit mono doubled, bounded below by two minimum buffers. */
private const val RECORD_BUFFER_BYTES = 12_800

/** Emit UI level at most 20 times per second. */
private const val LEVEL_INTERVAL_NANOS = 50_000_000L

/** Do not emit a new state for imperceptible level changes. */
private const val LEVEL_EPSILON = 0.01f

private const val STOP_JOIN_TIMEOUT_MS = 700L
private const val CLOSE_JOIN_TIMEOUT_MS = 1_000L

/**
 * Offline Spanish ASR with Vosk. The small model ships inside the APK and is
 * extracted once to `filesDir/vosk/vosk-model-small-es-0.42`, guarded against
 * zip-slip and marked with a `.ready` file so a second launch only loads it.
 *
 * Capture is our own [AudioRecord] pipeline instead of Vosk's SpeechService:
 * 16 kHz mono PCM, a high-pass filter and an adaptive noise gate before the
 * [Recognizer]. One dedicated thread owns the recognizer while capturing, so
 * no native call is made concurrently. The microphone and audio effects are
 * released on every terminal path.
 */
class VoskAsr(private val context: Context) : AsrEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val state = MutableStateFlow(AsrState(status = AsrStatus.IDLE))
    override val asrState: StateFlow<AsrState> = state.asStateFlow()

    private val modelMutex = Mutex()

    /** Guards native recognizer calls: only one thread may touch it at once. */
    private val recognizerLock = Any()

    private val sessionLock = Any()

    private var model: Model? = null
    private var recognizer: Recognizer? = null

    @Volatile
    private var capture: CaptureSession? = null

    @Volatile
    private var closed = false

    /** Incremented for every capture; guards late results from old sessions. */
    private var generation = 0L

    /**
     * True while callbacks from a cancelled session must be ignored. Set by
     * [stop], cleared by [startListening]; [finish] deliberately keeps
     * delivering because the captured utterance belongs to the user.
     */
    @Volatile
    private var suppressCallbacks = false

    @Volatile
    private var lastDelivered = ""

    /** True once the recognizer is loaded and the engine can listen. */
    override val ready: Boolean get() = recognizer != null && !closed

    /** One capture run: owns the recorder, its effects and the callback set. */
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

    /**
     * Extracts the packaged Vosk model when needed and loads it. Safe to call
     * repeatedly and from several coroutines.
     */
    override suspend fun ensureModel(): Boolean {
        if (closed) return false
        if (recognizer != null) return true
        return modelMutex.withLock {
            if (closed) return@withLock false
            if (recognizer != null) return@withLock true
            withContext(Dispatchers.IO) {
                try {
                    state.value = AsrState(
                        status = AsrStatus.PREPARING,
                        preparing = true,
                        message = "Preparando el modelo de voz…",
                    )
                    val directory = extractModel()
                    val loadedModel = Model(directory.absolutePath)
                    val loadedRecognizer = try {
                        Recognizer(loadedModel, SAMPLE_RATE.toFloat())
                    } catch (error: Exception) {
                        loadedModel.close()
                        throw error
                    }
                    model = loadedModel
                    recognizer = loadedRecognizer
                    state.value = AsrState(status = AsrStatus.IDLE, message = "")
                    Log.i(TAG, "Modelo Vosk listo en ${directory.absolutePath}")
                    true
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
                    Log.e(TAG, "No se pudo cargar el modelo Vosk", error)
                    closeModel()
                    state.value = AsrState(
                        status = AsrStatus.ERROR,
                        message = "No se pudo cargar el modelo de voz: ${error.message ?: "error desconocido"}",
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

        val currentRecognizer = recognizer
        if (currentRecognizer == null) {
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
            runCatching {
                synchronized(recognizerLock) { currentRecognizer.reset() }
            }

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
                generation = this@VoskAsr.generation,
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
     * [stop] this must not discard the audio already captured: the capture
     * thread drains the recorder buffer and calls `Recognizer.finalResult`.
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
                runCatching {
                    synchronized(recognizerLock) { recognizer?.reset() }
                }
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
        val transcript = TranscriptAccumulator()
        var endpoint = false
        var finalText: String? = null
        var failure: String? = null
        var lastPartialText = ""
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

                var detected = false
                var detectedText: String? = null
                var partial: String? = null
                synchronized(recognizerLock) {
                    val active = recognizer
                    if (active == null) {
                        failure = "el modelo de voz se cerró"
                    } else {
                        detected = active.acceptWaveForm(frame, read)
                        if (detected) {
                            detectedText = parseText(active.result, "text")
                        } else {
                            partial = parseText(active.partialResult, "partial")
                        }
                    }
                }
                if (failure != null) break

                if (!detected && partial != null && partial != lastPartialText) {
                    lastPartialText = partial
                    publishPartial(session, partial)
                }

                if (detected) {
                    if (session.holdToTalk) {
                        // A pause during a held push-to-talk must not become its
                        // own turn: keep the segment and wait for the release.
                        transcript.add(detectedText)
                        lastPartialText = ""
                        if (session.finishRequested) break
                        continue
                    }
                    endpoint = true
                    break
                }
                if (session.finishRequested) break
            }

            if (!session.cancelled && failure == null && session.finishRequested && !endpoint) {
                // Push-to-talk release: consume whatever the recorder already
                // buffered before asking for the final hypothesis.
                endpoint = drainPending(session, filters, frame, transcript)
            }

            if (!session.cancelled && failure == null) {
                finalText = synchronized(recognizerLock) {
                    val active = recognizer
                    if (active == null) {
                        null
                    } else {
                        parseText(if (endpoint) active.result else active.finalResult, "text")
                    }
                }
                if (session.holdToTalk) {
                    finalText = transcript.combine(finalText)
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

        deliverSessionResult(session, endpoint, finalText, failure)
    }

    /**
     * Feeds audio still sitting in the recorder buffer to the recognizer.
     * Returns true when Vosk detected an endpoint while draining.
     */
    private fun drainPending(
        session: CaptureSession,
        filters: AudioFilters,
        frame: ShortArray,
        transcript: TranscriptAccumulator,
    ): Boolean {
        while (!session.cancelled) {
            val read = session.record.read(frame, 0, frame.size, AudioRecord.READ_NON_BLOCKING)
            if (read <= 0) return false
            filters.process(frame, read)
            var detected = false
            var detectedText: String? = null
            synchronized(recognizerLock) {
                val active = recognizer
                if (active != null) {
                    detected = active.acceptWaveForm(frame, read)
                    if (detected) detectedText = parseText(active.result, "text")
                }
            }
            if (detected) {
                if (session.holdToTalk) {
                    transcript.add(detectedText)
                    continue
                }
                return true
            }
        }
        return false
    }

    /**
     * Runs after the microphone is released. State changes are coalesced so a
     * late level/partial update cannot overwrite PROCESSING.
     */
    private fun deliverSessionResult(
        session: CaptureSession,
        endpoint: Boolean,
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
            Log.d(TAG, "Sesión terminada sin voz reconocida (endpoint=$endpoint)")
            state.update { current ->
                current.copy(status = AsrStatus.IDLE, level = 0f, lastPartial = "", preparing = false)
            }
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
        Log.d(TAG, "Utterance (endpoint=$endpoint): $clean")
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

    private fun publishPartial(session: CaptureSession, text: String) {
        if (session.cancelled || suppressCallbacks) return
        state.update { current ->
            if (current.status == AsrStatus.LISTENING) current.copy(lastPartial = text) else current
        }
        if (!session.cancelled && !suppressCallbacks) {
            runCatching { session.onPartial(text) }
                .onFailure { Log.w(TAG, "onPartial lanzó una excepción", it) }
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

    // ---------------------------------------------------------------------
    // Model
    // ---------------------------------------------------------------------

    private fun hasMicrophonePermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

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
        synchronized(recognizerLock) {
            runCatching { recognizer?.close() }
            runCatching { model?.close() }
            recognizer = null
            model = null
        }
    }

    private fun parseText(hypothesis: String?, field: String): String? {
        if (hypothesis.isNullOrBlank()) return null
        return try {
            val json = JSONObject(hypothesis)
            val value = json.optString(field, "").ifBlank { json.optString("text", "") }
            value.trim().ifEmpty { null }
        } catch (error: Exception) {
            Log.w(TAG, "JSON de Vosk inválido", error)
            null
        }
    }

    /**
     * Extracts the packaged zip once into `filesDir/vosk`, rejecting any entry
     * that escapes the destination directory.
     */
    private fun openModelZip(): java.io.InputStream {
        val packaged = runCatching { context.assets.open(MODEL_ASSET) }.getOrNull()
        if (packaged != null) return packaged
        Log.i(TAG, "Modelo Vosk no empaquetado; descargando desde $MODEL_URL")
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .build()
        val request = Request.Builder()
            .url(MODEL_URL)
            .header("User-Agent", "Eco-Android")
            .build()
        val response = client.newCall(request).execute()
        if (!response.isSuccessful) {
            response.close()
            throw IOException("La descarga de Vosk devolvió HTTP ${response.code}")
        }
        return response.body?.byteStream()
            ?: throw IOException("La descarga de Vosk llegó vacía")
    }

    private fun extractModel(): File {
        val root = File(context.filesDir, "vosk")
        if (!root.exists() && !root.mkdirs()) {
            throw IOException("No se pudo crear ${root.absolutePath}")
        }
        val finalDirectory = File(root, MODEL_DIRECTORY)
        val marker = File(root, ".ready")
        val ready = finalDirectory.isDirectory &&
            File(finalDirectory, "conf/model.conf").isFile &&
            marker.isFile &&
            marker.readText().trim() == READY_MARKER
        if (ready) return finalDirectory

        Log.i(TAG, "Extrayendo $MODEL_ASSET por primera vez")
        val temporaryRoot = File(root, ".tmp-${System.currentTimeMillis()}")
        if (!temporaryRoot.mkdirs()) {
            throw IOException("No se pudo crear el directorio temporal de Vosk")
        }
        val canonicalRoot = temporaryRoot.canonicalFile
        val canonicalPrefix = canonicalRoot.path + File.separator
        try {
            openModelZip().use { raw ->
                ZipInputStream(BufferedInputStream(raw)).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        val destination = File(canonicalRoot, entry.name).canonicalFile
                        if (destination != canonicalRoot && !destination.path.startsWith(canonicalPrefix)) {
                            throw IOException("Entrada de zip fuera del destino: ${entry.name}")
                        }
                        if (entry.isDirectory) {
                            destination.mkdirs()
                        } else {
                            destination.parentFile?.mkdirs()
                            FileOutputStream(destination).use { output ->
                                zip.copyTo(output, bufferSize = 128 * 1024)
                            }
                        }
                        zip.closeEntry()
                    }
                }
            }
            val extracted = File(temporaryRoot, MODEL_DIRECTORY)
            if (!File(extracted, "conf/model.conf").isFile) {
                throw IOException("El zip de Vosk no contiene $MODEL_DIRECTORY")
            }
            if (finalDirectory.exists() && !finalDirectory.deleteRecursively()) {
                throw IOException("No se pudo reemplazar el modelo de voz anterior")
            }
            if (!extracted.renameTo(finalDirectory)) {
                extracted.copyRecursively(finalDirectory, overwrite = true)
            }
            marker.writeText(READY_MARKER)
            return finalDirectory
        } finally {
            temporaryRoot.deleteRecursively()
        }
    }
}
