package com.juanvillota.eco.contract

/** Normalized (0..1) bounding box, origin at top-left. */
data class NormBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val area: Float get() = width * height
}

/** One classified banknote candidate. */
data class MoneyDetection(
    val denomination: Int,
    val confidence: Float,
    val detectorConfidence: Float = 0f,
    val classifierConfidence: Float = 0f,
    val margin: Float = 0f,
    val box: NormBox = NormBox(0f, 0f, 1f, 1f),
    val boxPx: Float = 0f,
    /** "small", "ambiguous" or "low" when the item did not reach the threshold. */
    val reason: String? = null,
) {
    val spoken: String get() = denominationToWords(denomination)
}

data class VisionResult(
    val status: String,
    val detections: List<MoneyDetection> = emptyList(),
    val candidates: List<MoneyDetection> = emptyList(),
    val inferenceMs: Float = 0f,
    val medianInferenceMs: Float = 0f,
    val width: Int = 0,
    val height: Int = 0,
    val threshold: Float = 0.90f,
    val message: String = "",
) {
    val isEmpty: Boolean get() = detections.isEmpty()
    val isSingle: Boolean get() = detections.size == 1

    companion object {
        val NOT_READY = VisionResult(
            status = "not_ready",
            message = "Los modelos de visión no están disponibles.",
        )

        val EMPTY = VisionResult(status = "empty", message = "")
    }
}

/** The seven Colombian banknote denominations supported by the classifier. */
val SUPPORTED_DENOMINATIONS: List<Int> = listOf(1_000, 2_000, 5_000, 10_000, 20_000, 50_000, 100_000)

/** Spoken label for a denomination, e.g. 20000 -> "veinte mil pesos". */
fun denominationToWords(value: Int): String = when (value) {
    1_000 -> "mil pesos"
    2_000 -> "dos mil pesos"
    5_000 -> "cinco mil pesos"
    10_000 -> "diez mil pesos"
    20_000 -> "veinte mil pesos"
    50_000 -> "cincuenta mil pesos"
    100_000 -> "cien mil pesos"
    else -> "$value pesos"
}
