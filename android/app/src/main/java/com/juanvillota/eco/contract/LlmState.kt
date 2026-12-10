package com.juanvillota.eco.contract

enum class LlmStatus { NOT_INSTALLED, LOADING, READY, GENERATING, UNAVAILABLE, ERROR }

data class LlmState(
    val status: LlmStatus = LlmStatus.NOT_INSTALLED,
    val modelName: String = "LFM2.5-1.2B-Instruct-Q4_0.gguf",
    val modelPath: String = "",
    val sizeBytes: Long = 0L,
    val message: String = "",
    val tokensPerSecond: Float = 0f,
) {
    val isReady: Boolean get() = status == LlmStatus.READY || status == LlmStatus.GENERATING
    val isGenerating: Boolean get() = status == LlmStatus.GENERATING
    val isDownloaded: Boolean get() = sizeBytes > 0L
}

/** Progress of an in-app model download. */
data class DownloadState(
    val active: Boolean = false,
    val bytes: Long = 0L,
    val total: Long = 0L,
    val message: String = "",
    val error: Boolean = false,
) {
    val progress: Float
        get() = if (total > 0L) (bytes.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
}
