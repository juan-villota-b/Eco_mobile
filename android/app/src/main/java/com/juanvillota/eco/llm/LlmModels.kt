package com.juanvillota.eco.llm

/** One selectable local model. */
data class LlmModelOption(
    val id: String,
    val label: String,
    val fileName: String,
    val url: String,
    val bytes: Long,
    val sha256: String,
    val supportsTools: Boolean,
)

/**
 * The two local checkpoints. The 350M is the fast option; the 1.2B is the
 * capable option that can select skills/tools. Both are downloaded separately
 * and verified with size + SHA-256.
 */
object LlmModels {
    val small350 = LlmModelOption(
        id = "350m",
        label = "350M · rápido",
        fileName = "LFM2.5-350M-Q4_0.gguf",
        url = "https://huggingface.co/LiquidAI/LFM2.5-350M-GGUF/resolve/main/LFM2.5-350M-Q4_0.gguf",
        bytes = 219_309_792L,
        sha256 = "85e32858daafad55b7bcd6b97a1343ee0661188e8036f9862d14d6b563142f50",
        supportsTools = false,
    )

    val instruct12b = LlmModelOption(
        id = "1.2b",
        label = "1.2B · más capaz",
        fileName = "LFM2.5-1.2B-Instruct-Q4_0.gguf",
        url = "https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/resolve/main/LFM2.5-1.2B-Instruct-Q4_0.gguf",
        bytes = 695_751_488L,
        sha256 = "2ea801949d760cdf1a2cc04a54262c22c3c0c54f0769d57760c9adeb0e59233f",
        supportsTools = true,
    )

    val all = listOf(small350, instruct12b)

    fun byId(id: String?): LlmModelOption? =
        all.firstOrNull { it.id.equals(id, ignoreCase = true) }
}
