package com.juanvillota.eco.speech

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream

private const val TAG = "EcoAsr"

private const val MODEL_ASSET = "vosk/vosk-model-small-es-0.42.zip"
private const val MODEL_DIRECTORY = "vosk-model-small-es-0.42"
private const val READY_MARKER = "vosk-model-small-es-0.42:1"
private const val SAMPLE_RATE = 16_000f

/**
 * Offline Spanish ASR with Vosk. The small model ships inside the APK and is
 * extracted once to `filesDir/vosk/vosk-model-small-es-0.42`, guarded against
 * zip-slip and marked with a `.ready` file so a second launch only loads it.
 *
 * Recognition runs through [SpeechService] at 16 kHz. Missing RECORD_AUDIO
 * permission produces a clear [AsrStatus.UNAVAILABLE] state instead of a
 * crash.
 */
class VoskAsr(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val state = MutableStateFlow(AsrState(status = AsrStatus.IDLE))
    val asrState: StateFlow<AsrState> = state.asStateFlow()

    private val modelMutex = Mutex()

    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var service: SpeechService? = null

    @Volatile
    private var closed = false

    @Volatile
    private var onPartial: ((String) -> Unit)? = null

    @Volatile
    private var onResult: ((String) -> Unit)? = null

    @Volatile
    private var onError: ((String) -> Unit)? = null

    /**
     * True while callbacks from a stopped or finished session must be ignored.
     * Vosk posts a final result when the recognition thread is interrupted, and
     * that text usually repeats the last delivered result.
     */
    @Volatile
    private var suppressCallbacks = false

    @Volatile
    private var lastDelivered = ""

    /** True once the recognizer is loaded and the engine can listen. */
    val ready: Boolean get() = recognizer != null && !closed

    /**
     * Extracts the packaged Vosk model when needed and loads it. Safe to call
     * repeatedly and from several coroutines.
     */
    suspend fun ensureModel(): Boolean {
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
                        Recognizer(loadedModel, SAMPLE_RATE)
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
    fun startListening(
        onPartial: (String) -> Unit,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
    ): Boolean {
        if (closed) return false
        this.onPartial = onPartial
        this.onResult = onResult
        this.onError = onError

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

        if (service != null) return false

        suppressCallbacks = false
        lastDelivered = ""
        runCatching { currentRecognizer.reset() }
        val newService = try {
            SpeechService(currentRecognizer, SAMPLE_RATE)
        } catch (error: Exception) {
            Log.e(TAG, "No se pudo abrir el micrófono", error)
            state.value = AsrState(
                status = AsrStatus.UNAVAILABLE,
                message = "No se pudo abrir el micrófono: ${error.message ?: "ocupado"}",
            )
            return false
        }
        if (!newService.startListening(listener)) {
            runCatching { newService.shutdown() }
            state.value = AsrState(
                status = AsrStatus.ERROR,
                message = "No se pudo iniciar la escucha.",
            )
            return false
        }
        service = newService
        state.value = AsrState(
            status = AsrStatus.LISTENING,
            lastPartial = "",
            lastResult = "",
            message = "",
        )
        return true
    }

    /**
     * Ends a push-to-talk capture and delivers the final utterance. Unlike
     * [stop] this must not discard the audio already captured.
     */
    fun finish() {
        stop()
    }

    /** Stops the current session, if any, and releases the microphone. */
    fun stop() {
        suppressCallbacks = true
        lastDelivered = ""
        val current = service
        service = null
        if (current != null) {
            runCatching { current.stop() }
            runCatching { current.shutdown() }
        }
        runCatching { recognizer?.reset() }
        if (!closed) {
            state.value = state.value.copy(
                status = AsrStatus.IDLE,
                preparing = false,
                lastPartial = "",
            )
        }
    }

    /** Stops recognition and frees the native model. */
    fun shutdown() {
        closed = true
        stop()
        closeModel()
        onPartial = null
        onResult = null
        onError = null
        state.value = AsrState(status = AsrStatus.IDLE, message = "Voz a texto detenida.")
        scope.cancel()
    }

    private fun hasMicrophonePermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun closeModel() {
        runCatching { recognizer?.close() }
        runCatching { model?.close() }
        recognizer = null
        model = null
    }

    private val listener = object : RecognitionListener {
        override fun onPartialResult(hypothesis: String?) {
            if (suppressCallbacks) return
            val text = extractText(hypothesis, "partial")
            if (text.isNullOrEmpty()) return
            state.value = state.value.copy(status = AsrStatus.LISTENING, lastPartial = text)
            onPartial?.invoke(text)
        }

        override fun onResult(hypothesis: String?) {
            if (suppressCallbacks) return
            val text = extractText(hypothesis, "text")
            if (text.isNullOrEmpty()) return
            lastDelivered = text
            state.value = state.value.copy(
                status = AsrStatus.LISTENING,
                lastPartial = "",
                lastResult = text,
            )
            onResult?.invoke(text)
        }

        override fun onFinalResult(hypothesis: String?) {
            val text = extractText(hypothesis, "text")
            val alreadyDelivered = suppressCallbacks || text.isNullOrEmpty() || text == lastDelivered
            if (!text.isNullOrEmpty()) {
                state.value = state.value.copy(status = AsrStatus.IDLE, lastResult = text, lastPartial = "")
            } else {
                state.value = state.value.copy(status = AsrStatus.IDLE, lastPartial = "")
            }
            suppressCallbacks = true
            if (!alreadyDelivered) onResult?.invoke(text)
            releaseService()
        }

        override fun onError(exception: Exception?) {
            if (suppressCallbacks) return
            Log.e(TAG, "Error de reconocimiento", exception)
            suppressCallbacks = true
            releaseService()
            val message = exception?.message ?: "Error de reconocimiento de voz."
            state.value = AsrState(status = AsrStatus.ERROR, message = message)
            onError?.invoke(message)
        }

        override fun onTimeout() {
            if (suppressCallbacks) return
            suppressCallbacks = true
            releaseService()
            state.value = state.value.copy(status = AsrStatus.IDLE, lastPartial = "")
        }
    }

    /**
     * The Vosk recognition thread ends after a final result or timeout but the
     * service keeps the recorder open, so it is released here before the next
     * session creates a fresh one.
     */
    private fun releaseService() {
        val current = service
        service = null
        if (current != null) {
            runCatching { current.shutdown() }
        }
    }

    private fun extractText(hypothesis: String?, field: String): String? {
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
            context.assets.open(MODEL_ASSET).use { raw ->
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
