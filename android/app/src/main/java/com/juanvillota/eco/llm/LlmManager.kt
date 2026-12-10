package com.juanvillota.eco.llm

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.arm.aichat.AiChat
import com.arm.aichat.InferenceEngine
import com.juanvillota.eco.contract.DownloadState
import com.juanvillota.eco.contract.LlmPort
import com.juanvillota.eco.contract.LlmState
import com.juanvillota.eco.contract.LlmStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

private const val TAG = "EcoLlm"

/**
 * System prompt for the local LFM2.5 model. The model is the agent: it chooses
 * a skill/tool and the tool executes the exact deterministic code.
 */
internal const val PROMPT_ECO = """
Eres Eco, un asistente de voz para una persona con baja visión en Colombia.
Responde siempre en español colombiano, en máximo dos frases cortas y claras.
Eres un agente con skills y tools. Si el mensaje incluye una lista de skills o
tools, responde SIEMPRE con el objeto JSON exacto que se te pide y nada más:
no saludes, no expliques y no contestes en texto libre.
Sé directo: no empieces con "¿Puedo ayudarte?" ni "¿En qué puedo ayudarte?".
Si no sabes algo, dilo en una frase y ofrece una alternativa concreta.
No inventes cantidades de billetes, horas, conteos, vueltas ni recordatorios: esos datos los calcula la aplicación y llegan en el contexto.
Si falta un dato exacto, dilo en una frase y sugiere repetir la acción.
No leas texto de imágenes ni describas la cámara; no hay OCR.
"""

/**
 * Local llama.cpp manager around [AiChat.getInferenceEngine] with model
 * discovery in `filesDir/models`, a resumable SHA-256 verified download of the
 * LFM2.5 1.2B Instruct Q4_0 model and a mutex-protected chat entry point.
 */
class LlmManager(private val context: Context) : LlmPort {

    override val supportsTools: Boolean
        get() = state.value.modelName.contains("1.2B", ignoreCase = true)

    private val state = MutableStateFlow(LlmState(status = LlmStatus.NOT_INSTALLED))
    private val downloadState = MutableStateFlow(DownloadState())
    val llmState: StateFlow<LlmState> = state.asStateFlow()
    val download: StateFlow<DownloadState> = downloadState.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val loadMutex = Mutex()
    private val chatMutex = Mutex()
    private val downloadMutex = Mutex()

    private val engineRef = AtomicReference<InferenceEngine?>(null)
    private val downloadCall = AtomicReference<Call?>(null)
    private val cancelRequested = AtomicBoolean(false)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    override val ready: Boolean
        get() = state.value.isReady && engineRef.get()?.state?.value is InferenceEngine.State.ModelReady

    init {
        refreshState()
        scope.launch {
            val engine = inferenceEngine()
            if (engine == null) {
                state.value = state.value.copy(
                    status = LlmStatus.UNAVAILABLE,
                    message = "El motor de lenguaje no está disponible en este dispositivo.",
                )
                return@launch
            }
            engine.state.collect { engineState -> mapEngineState(engineState) }
        }
    }

    /** Reads `filesDir/models` and updates [llmState] without loading anything. */
    fun refreshState() {
        val installed = findInstalledModel()
        val current = state.value
        if (installed == null) {
            state.value = current.copy(
                status = LlmStatus.NOT_INSTALLED,
                modelPath = "",
                sizeBytes = 0L,
                message = "No hay modelo descargado.",
            )
            return
        }
        val engineState = engineRef.get()?.state?.value
        val status = when (engineState) {
            is InferenceEngine.State.ModelReady,
            is InferenceEngine.State.Generating,
            is InferenceEngine.State.ProcessingUserPrompt,
            is InferenceEngine.State.ProcessingSystemPrompt,
            is InferenceEngine.State.Benchmarking,
            -> LlmStatus.READY
            is InferenceEngine.State.Error -> LlmStatus.ERROR
            else -> LlmStatus.UNAVAILABLE
        }
        state.value = current.copy(
            status = status,
            modelName = installed.name,
            modelPath = installed.absolutePath,
            sizeBytes = installed.length(),
            message = if (status == LlmStatus.READY) current.message else "Modelo disponible sin cargar.",
        )
    }

    /**
     * Loads [path] into llama.cpp, installs [PROMPT_ECO] and leaves the engine
     * READY. Retries while the native engine is still initializing.
     */
    suspend fun loadModel(path: String = modelPath()): Boolean = loadMutex.withLock {
        val file = File(path)
        if (!file.isFile || !file.canRead()) {
            state.value = state.value.copy(
                status = LlmStatus.NOT_INSTALLED,
                message = "No se encontró el modelo en ${file.absolutePath}",
            )
            return@withLock false
        }
        val engine = inferenceEngine()
        if (engine == null) {
            state.value = state.value.copy(
                status = LlmStatus.UNAVAILABLE,
                message = "El motor de lenguaje no está disponible en este dispositivo.",
            )
            return@withLock false
        }
        state.value = state.value.copy(
            status = LlmStatus.LOADING,
            modelName = file.name,
            modelPath = file.absolutePath,
            sizeBytes = file.length(),
            message = "Cargando modelo…",
            tokensPerSecond = 0f,
        )
        try {
            val readyState = waitForEngineInitialized(engine)
            when (readyState) {
                is InferenceEngine.State.Error -> {
                    state.value = state.value.copy(
                        status = LlmStatus.ERROR,
                        message = readyState.exception.message ?: "El motor de lenguaje falló al iniciar.",
                    )
                    return@withLock false
                }
                null -> {
                    state.value = state.value.copy(
                        status = LlmStatus.ERROR,
                        message = "El motor de lenguaje tardó demasiado en iniciar.",
                    )
                    return@withLock false
                }
                else -> Unit
            }
            if (engine.state.value is InferenceEngine.State.ModelReady) {
                runCatching { engine.cleanUp() }
            }
            engine.loadModel(file.absolutePath)
            engine.setSystemPrompt(PROMPT_ECO.trimIndent())
            state.value = state.value.copy(
                status = LlmStatus.READY,
                message = "",
            )
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.e(TAG, "No se pudo cargar el modelo", error)
            runCatching { engine.cleanUp() }
            state.value = state.value.copy(
                status = LlmStatus.ERROR,
                message = "No se pudo cargar el modelo: ${error.message ?: "error desconocido"}",
            )
            false
        }
    }

    /**
     * Releases the model without deleting the file. Runs off the main thread;
     * the state becomes UNAVAILABLE when the engine finishes.
     */
    fun unload() {
        val engine = engineRef.get() ?: return
        state.value = state.value.copy(status = LlmStatus.LOADING, message = "Liberando modelo…")
        scope.launch {
            runCatching { engine.cleanUp() }
                .onFailure { Log.w(TAG, "cleanUp falló al liberar el modelo", it) }
            val installed = findInstalledModel()
            state.value = state.value.copy(
                status = if (installed == null) LlmStatus.NOT_INSTALLED else LlmStatus.UNAVAILABLE,
                modelName = installed?.name ?: DEFAULT_MODEL_NAME,
                modelPath = installed?.absolutePath ?: "",
                sizeBytes = installed?.length() ?: 0L,
                message = if (installed == null) "No hay modelo descargado." else "Modelo disponible sin cargar.",
                tokensPerSecond = 0f,
            )
        }
    }

    /** Deletes every downloaded GGUF (and partial download). Returns true when something was removed. */
    fun deleteModel(): Boolean {
        unload()
        val directory = modelsDirectory()
        val files = directory.listFiles { file -> file.isFile && (file.extension == "gguf" || file.name.endsWith(".gguf.part")) }
            ?: emptyArray()
        var removed = false
        for (file in files) {
            if (file.delete()) removed = true
        }
        state.value = LlmState(
            status = LlmStatus.NOT_INSTALLED,
            modelName = DEFAULT_MODEL_NAME,
            message = if (removed) "Modelo borrado." else "No había modelo que borrar.",
        )
        return removed
    }

    fun modelFile(): File = File(modelsDirectory(), DEFAULT_MODEL_NAME)

    fun modelPath(): String = (findInstalledModel() ?: modelFile()).absolutePath

    /** Installed 1.2B model, exact first and then any LFM2.5 1.2B GGUF. */
    fun findInstalledModel(): File? {
        val directory = modelsDirectory()
        val files = directory.listFiles { file -> file.isFile && file.extension == "gguf" } ?: return null
        files.firstOrNull { it.name == DEFAULT_MODEL_NAME }?.let { return it }
        return files.firstOrNull {
            it.name.contains("1.2B", ignoreCase = true) &&
                it.name.contains("LFM2.5", ignoreCase = true)
        }
    }

    /**
     * Downloads the 1.2B model with HTTP range resume into a `.part` file,
     * reports progress through [download] and only publishes the file after a
     * SHA-256 match. Never runs automatically.
     */
    suspend fun downloadModel(url: String = DEFAULT_URL): Boolean {
        if (!downloadMutex.tryLock()) return false
        try {
            val target = modelFile()
            if (target.isFile && target.length() == MODEL_BYTES) {
                downloadState.value = DownloadState(
                    active = false,
                    bytes = MODEL_BYTES,
                    total = MODEL_BYTES,
                    message = "El modelo ya está descargado.",
                )
                refreshState()
                return true
            }
            val part = File(target.parentFile, "${target.name}.part")
            target.parentFile?.mkdirs()
            if (cancelRequested.get()) return false
            cancelRequested.set(false)
            downloadState.value = DownloadState(
                active = true,
                bytes = if (part.isFile) part.length() else 0L,
                total = MODEL_BYTES,
                message = "Descargando modelo…",
            )
            val result = withContext(Dispatchers.IO) { runDownload(url, target, part) }
            if (result) {
                state.value = state.value.copy(
                    status = if (state.value.isReady) state.value.status else LlmStatus.UNAVAILABLE,
                    modelName = target.name,
                    modelPath = target.absolutePath,
                    sizeBytes = target.length(),
                    message = "Modelo descargado. Cárgalo para conversar.",
                    tokensPerSecond = 0f,
                )
            }
            return result
        } finally {
            downloadCall.set(null)
            downloadMutex.unlock()
        }
    }

    /** Cancels an in-flight download; the partial file is kept for resume. */
    fun cancelDownload() {
        cancelRequested.set(true)
        downloadCall.get()?.cancel()
    }

    /**
     * Sends one user prompt and returns the cleaned answer, or null when the
     * model is unavailable, the answer is empty, or generation fails.
     */
    override suspend fun chat(userText: String, maxTokens: Int): String? = chatMutex.withLock {
        generateLocked(userText, maxTokens)
    }

    override suspend fun chatWithGrammar(
        userText: String,
        grammar: String?,
        maxTokens: Int,
    ): String? = chatMutex.withLock {
        val engine = engineRef.get()
        if (engine == null || !ready) return@withLock null
        engine.setGrammar(grammar)
        try {
            generateLocked(userText, maxTokens)
        } finally {
            runCatching { engine.setGrammar(null) }
        }
    }

    private suspend fun generateLocked(userText: String, maxTokens: Int): String? {
        val engine = engineRef.get()
        if (engine == null || !ready) return null
        if (engine.state.value !is InferenceEngine.State.ModelReady) return null
        val prompt = userText.trim()
        if (prompt.isEmpty()) return null

        val answer = StringBuilder()
        var tokens = 0
        val started = SystemClock.elapsedRealtime()
        state.value = state.value.copy(status = LlmStatus.GENERATING, tokensPerSecond = 0f)
        try {
            engine.sendUserPrompt(prompt, maxTokens).collect { piece ->
                answer.append(piece)
                tokens += 1
                if (tokens % 8 == 0) {
                    state.value = state.value.copy(
                        status = LlmStatus.GENERATING,
                        tokensPerSecond = tokensPerSecond(tokens, started),
                    )
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.e(TAG, "Fallo al generar la respuesta", error)
            state.value = state.value.copy(
                status = LlmStatus.ERROR,
                message = "No se pudo generar la respuesta: ${error.message ?: "error desconocido"}",
            )
            return null
        }
        val elapsedMs = (SystemClock.elapsedRealtime() - started).coerceAtLeast(1L)
        val rate = tokens * 1000f / elapsedMs
        val text = cleanReply(answer.toString())
        state.value = state.value.copy(
            status = LlmStatus.READY,
            tokensPerSecond = rate,
            message = if (text.isNullOrEmpty()) "El modelo no devolvió texto." else "",
        )
        return text
    }

    /** Destroys the native engine and stops observing it. */
    fun shutdown() {
        cancelDownload()
        val engine = engineRef.getAndSet(null)
        if (engine != null) {
            runCatching { engine.cleanUp() }
            runCatching { engine.destroy() }
        }
        scope.cancel()
    }

    private fun inferenceEngine(): InferenceEngine? {
        engineRef.get()?.let { return it }
        return try {
            val created = AiChat.getInferenceEngine(context.applicationContext)
            engineRef.compareAndSet(null, created)
            engineRef.get()
        } catch (error: Throwable) {
            Log.e(TAG, "No se pudo crear el motor de inferencia", error)
            state.value = state.value.copy(
                status = LlmStatus.UNAVAILABLE,
                message = "El motor de lenguaje no está disponible: ${error.message ?: "error desconocido"}",
            )
            null
        }
    }

    private suspend fun waitForEngineInitialized(engine: InferenceEngine): InferenceEngine.State? =
        withTimeoutOrNull(ENGINE_INIT_TIMEOUT_MS) {
            var observed: InferenceEngine.State? = engine.state.value
            var attempts = 0
            while (attempts < ENGINE_INIT_RETRIES) {
                val current = engine.state.value
                observed = current
                when (current) {
                    is InferenceEngine.State.Initialized,
                    is InferenceEngine.State.ModelReady,
                    is InferenceEngine.State.Error,
                    -> return@withTimeoutOrNull current
                    else -> {
                        attempts += 1
                        kotlinx.coroutines.delay(ENGINE_INIT_RETRY_MS)
                    }
                }
            }
            observed
        }

    private fun mapEngineState(engineState: InferenceEngine.State) {
        val current = state.value
        val installed = findInstalledModel()
        val mapped = when (engineState) {
            is InferenceEngine.State.Uninitialized -> current.copy(
                status = if (installed == null) LlmStatus.NOT_INSTALLED else LlmStatus.UNAVAILABLE,
                message = "Motor de lenguaje sin iniciar.",
            )
            is InferenceEngine.State.Initializing -> current.copy(
                status = LlmStatus.LOADING,
                message = "Iniciando el motor de lenguaje…",
            )
            is InferenceEngine.State.Initialized -> current.copy(
                status = if (installed == null) LlmStatus.NOT_INSTALLED else LlmStatus.UNAVAILABLE,
                modelName = installed?.name ?: DEFAULT_MODEL_NAME,
                modelPath = installed?.absolutePath ?: "",
                sizeBytes = installed?.length() ?: 0L,
                message = if (installed == null) "No hay modelo descargado." else "Modelo disponible sin cargar.",
            )
            is InferenceEngine.State.LoadingModel -> current.copy(
                status = LlmStatus.LOADING,
                message = "Cargando modelo…",
            )
            is InferenceEngine.State.UnloadingModel -> current.copy(
                status = LlmStatus.LOADING,
                message = "Liberando modelo…",
            )
            is InferenceEngine.State.ModelReady -> current.copy(
                status = LlmStatus.READY,
                message = "",
            )
            is InferenceEngine.State.Benchmarking -> current.copy(
                status = LlmStatus.READY,
                message = "Midiendo rendimiento…",
            )
            is InferenceEngine.State.ProcessingSystemPrompt -> current.copy(
                status = LlmStatus.LOADING,
                message = "Preparando instrucciones…",
            )
            is InferenceEngine.State.ProcessingUserPrompt -> current.copy(
                status = LlmStatus.GENERATING,
                message = "",
            )
            is InferenceEngine.State.Generating -> current.copy(
                status = LlmStatus.GENERATING,
            )
            is InferenceEngine.State.Error -> current.copy(
                status = LlmStatus.ERROR,
                message = engineState.exception.message ?: "Error del motor de lenguaje.",
            )
        }
        state.value = mapped
    }

    private fun runDownload(url: String, target: File, part: File): Boolean {
        val existing = if (part.isFile) part.length() else 0L
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/octet-stream")
        if (existing > 0L) builder.header("Range", "bytes=$existing-")
        val call = httpClient.newCall(builder.build())
        downloadCall.set(call)
        return try {
            call.execute().use { response ->
                if (response.code == 416 && existing >= MODEL_BYTES) {
                    return validateAndPublish(part, target)
                }
                if (!response.isSuccessful) {
                    downloadState.value = DownloadState(
                        active = false,
                        bytes = existing,
                        total = MODEL_BYTES,
                        message = "El servidor respondió ${response.code}.",
                        error = true,
                    )
                    return false
                }
                val append = existing > 0L && response.code == 206
                if (!append && part.exists()) part.delete()
                var written = if (append) part.length() else 0L
                val body = response.body ?: throw IOException("Respuesta vacía del servidor")
                var lastReported = written
                var lastReportAt = SystemClock.elapsedRealtime()
                body.byteStream().use { input ->
                    FileOutputStream(part, append).use { output ->
                        val buffer = ByteArray(256 * 1024)
                        while (true) {
                            if (cancelRequested.get()) throw DownloadCancelled()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            written += read
                            val now = SystemClock.elapsedRealtime()
                            if (written - lastReported >= PROGRESS_STEP_BYTES || now - lastReportAt >= PROGRESS_STEP_MS) {
                                lastReported = written
                                lastReportAt = now
                                downloadState.value = DownloadState(
                                    active = true,
                                    bytes = written.coerceAtMost(MODEL_BYTES),
                                    total = MODEL_BYTES,
                                    message = "Descargando modelo…",
                                )
                            }
                        }
                        output.flush()
                        output.fd.sync()
                    }
                }
                validateAndPublish(part, target)
            }
        } catch (cancelled: DownloadCancelled) {
            downloadState.value = DownloadState(
                active = false,
                bytes = if (part.isFile) part.length() else 0L,
                total = MODEL_BYTES,
                message = "Descarga cancelada.",
            )
            false
        } catch (cancelled: IOException) {
            if (cancelRequested.get()) {
                downloadState.value = DownloadState(
                    active = false,
                    bytes = if (part.isFile) part.length() else 0L,
                    total = MODEL_BYTES,
                    message = "Descarga cancelada.",
                )
            } else {
                Log.w(TAG, "Descarga interrumpida", cancelled)
                downloadState.value = DownloadState(
                    active = false,
                    bytes = if (part.isFile) part.length() else 0L,
                    total = MODEL_BYTES,
                    message = "Error de descarga: ${cancelled.message ?: "sin conexión"}",
                    error = true,
                )
            }
            false
        } catch (error: Throwable) {
            Log.e(TAG, "Descarga fallida", error)
            downloadState.value = DownloadState(
                active = false,
                bytes = if (part.isFile) part.length() else 0L,
                total = MODEL_BYTES,
                message = "Error de descarga: ${error.message ?: "error desconocido"}",
                error = true,
            )
            false
        } finally {
            downloadCall.compareAndSet(call, null)
        }
    }

    private fun validateAndPublish(part: File, target: File): Boolean {
        if (!part.isFile || part.length() != MODEL_BYTES) {
            downloadState.value = DownloadState(
                active = false,
                bytes = if (part.isFile) part.length() else 0L,
                total = MODEL_BYTES,
                message = "Descarga incompleta: ${part.length()} de $MODEL_BYTES bytes.",
                error = true,
            )
            return false
        }
        val digest = try {
            sha256(part)
        } catch (error: Exception) {
            Log.e(TAG, "No se pudo calcular el SHA-256", error)
            downloadState.value = DownloadState(
                active = false,
                bytes = part.length(),
                total = MODEL_BYTES,
                message = "No se pudo verificar el archivo descargado.",
                error = true,
            )
            return false
        }
        if (!digest.equals(EXPECTED_SHA256, ignoreCase = true)) {
            part.delete()
            downloadState.value = DownloadState(
                active = false,
                bytes = 0L,
                total = MODEL_BYTES,
                message = "El SHA-256 no coincide; el archivo se borró. Reintenta la descarga.",
                error = true,
            )
            return false
        }
        if (target.exists() && !target.delete()) {
            downloadState.value = DownloadState(
                active = false,
                bytes = part.length(),
                total = MODEL_BYTES,
                message = "No se pudo reemplazar el modelo anterior.",
                error = true,
            )
            return false
        }
        if (!part.renameTo(target)) {
            downloadState.value = DownloadState(
                active = false,
                bytes = part.length(),
                total = MODEL_BYTES,
                message = "No se pudo mover el modelo descargado.",
                error = true,
            )
            return false
        }
        downloadState.value = DownloadState(
            active = false,
            bytes = target.length(),
            total = MODEL_BYTES,
            message = "Modelo descargado y verificado.",
        )
        return true
    }

    private fun modelsDirectory(): File = File(context.filesDir, "models")

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun cleanReply(raw: String): String? {
        if (raw.isBlank()) return null
        var text = raw.replace('\u0000', ' ')
        for (token in listOf("<|im_end|>", "<|im_start|>", "<|endoftext|>", "<|startoftext|>", "<|pad|>")) {
            text = text.replace(token, " ")
        }
        // The local model occasionally emits Markdown despite the prompt; the
        // product speaks plain Spanish, so strip the common markers.
        text = text.replace(Regex("\\*\\*|__|`"), "")
        text = text.replace(Regex("(?m)^\\s*[-*•]\\s+"), "")
        text = text.replace(Regex("(?m)^\\s*#+\\s*"), "")
        text = text.replace(Regex("\\s+"), " ").trim()
        for (prefix in listOf("assistant:", "Assistant:", "Eco:", "eco:")) {
            if (text.startsWith(prefix)) {
                text = text.removePrefix(prefix).trim()
                break
            }
        }
        return text.ifEmpty { null }
    }

    private fun tokensPerSecond(tokens: Int, startedAtMs: Long): Float {
        val elapsed = (SystemClock.elapsedRealtime() - startedAtMs).coerceAtLeast(1L)
        return tokens * 1000f / elapsed
    }

    private class DownloadCancelled : Exception()

    companion object {
        const val DEFAULT_MODEL_NAME = "LFM2.5-1.2B-Instruct-Q4_0.gguf"
        const val DEFAULT_URL =
            "https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/resolve/main/LFM2.5-1.2B-Instruct-Q4_0.gguf"

        /** Exact size of `LFM2.5-1.2B-Instruct-Q4_0.gguf` in bytes. */
        const val MODEL_BYTES = 695_751_488L

        /** SHA-256 of the verified `LFM2.5-1.2B-Instruct-Q4_0.gguf`. */
        const val EXPECTED_SHA256 = "2ea801949d760cdf1a2cc04a54262c22c3c0c54f0769d57760c9adeb0e59233f"

        private const val USER_AGENT = "EcoAndroid/0.1"
        private const val ENGINE_INIT_TIMEOUT_MS = 20_000L
        private const val ENGINE_INIT_RETRY_MS = 150L
        private const val ENGINE_INIT_RETRIES = 120
        private const val PROGRESS_STEP_BYTES = 512 * 1024L
        private const val PROGRESS_STEP_MS = 300L
    }
}
