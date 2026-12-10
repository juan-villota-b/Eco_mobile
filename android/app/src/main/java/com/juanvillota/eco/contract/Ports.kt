package com.juanvillota.eco.contract

/**
 * Bridge between the deterministic core and the vision lane. Implemented by
 * `com.juanvillota.eco.vision.VisionEngine`; core only consumes the contract.
 */
interface VisionPort {
    val ready: Boolean

    /** Loads ONNX sessions if needed; returns true when both models are ready. */
    suspend fun ensureReady(): Boolean

    /** Latest result from the continuous camera loop, if any. */
    fun lastResult(): VisionResult

    /** Current result, analyzing a fresh supplied frame when available. */
    suspend fun inspect(): VisionResult
}

/**
 * Bridge between the deterministic agent and llama.cpp. Implemented by
 * `com.juanvillota.eco.llm.LlmManager`.
 */
interface LlmPort {
    val ready: Boolean

    /** True when the loaded model is large enough to select tools reliably. */
    val supportsTools: Boolean get() = false

    /** Generates a short Spanish answer, or null when the model is unavailable. */
    suspend fun chat(userText: String, maxTokens: Int = 160): String?

    /**
     * Generates a reply constrained to [grammar] (GBNF). Ports that cannot
     * constrain decoding fall back to a plain chat.
     */
    suspend fun chatWithGrammar(
        userText: String,
        grammar: String?,
        maxTokens: Int = 160,
    ): String? = chat(userText, maxTokens)
}
