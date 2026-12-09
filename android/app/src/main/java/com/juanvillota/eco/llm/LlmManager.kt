package com.juanvillota.eco.llm

import android.content.Context
import com.juanvillota.eco.contract.DownloadState
import com.juanvillota.eco.contract.LlmPort
import com.juanvillota.eco.contract.LlmState
import com.juanvillota.eco.contract.LlmStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** Baseline stub replaced by the android-ml lane. */
class LlmManager(private val context: Context) : LlmPort {
    private val state = MutableStateFlow(LlmState(status = LlmStatus.NOT_INSTALLED))
    private val downloadState = MutableStateFlow(DownloadState())
    val llmState: StateFlow<LlmState> = state
    val download: StateFlow<DownloadState> = downloadState

    override val ready: Boolean get() = false

    fun refreshState() = Unit

    suspend fun loadModel(path: String = modelPath()): Boolean = false

    fun unload() = Unit

    fun deleteModel(): Boolean = false

    fun modelFile(): File = File(context.filesDir, "models/$DEFAULT_MODEL_NAME")

    fun modelPath(): String = modelFile().absolutePath

    fun findInstalledModel(): File? = null

    suspend fun downloadModel(url: String = DEFAULT_URL): Boolean = false

    fun cancelDownload() = Unit

    override suspend fun chat(userText: String, maxTokens: Int): String? = null

    fun shutdown() = Unit

    companion object {
        const val DEFAULT_MODEL_NAME = "LFM2.5-350M-Q4_0.gguf"
        const val DEFAULT_URL =
            "https://huggingface.co/LiquidAI/LFM2.5-350M-GGUF/resolve/main/LFM2.5-350M-Q4_0.gguf"
    }
}
