package com.juanvillota.eco.core

import com.juanvillota.eco.contract.LlmPort
import com.juanvillota.eco.contract.MoneyDetection
import com.juanvillota.eco.contract.VisionPort
import com.juanvillota.eco.contract.VisionResult

internal class FakeVisionPort(
    private val result: VisionResult = VisionResult.EMPTY,
    override val ready: Boolean = true,
) : VisionPort {
    var ensureCalls: Int = 0
        private set

    override suspend fun ensureReady(): Boolean {
        ensureCalls += 1
        return ready
    }

    override fun lastResult(): VisionResult = result

    override suspend fun inspect(): VisionResult = result
}

internal class FakeLlmPort(
    private val answer: String?,
    override val ready: Boolean = true,
    override val supportsTools: Boolean = false,
) : LlmPort {
    var calls: Int = 0
        private set

    override suspend fun chat(userText: String, maxTokens: Int): String? {
        calls += 1
        return answer
    }
}

internal fun detection(value: Int, confidence: Float = 0.97f): MoneyDetection =
    MoneyDetection(denomination = value, confidence = confidence)

internal fun visionOf(vararg values: Int, status: String = "single"): VisionResult =
    VisionResult(
        status = status,
        detections = values.map { detection(it) },
        candidates = emptyList(),
        inferenceMs = 12f,
    )
