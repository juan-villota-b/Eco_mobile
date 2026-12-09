package com.juanvillota.eco.vision

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.util.Log
import com.juanvillota.eco.contract.NormBox
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.exp

private const val TAG = "EcoVision"
private const val SQUARE_PAD_SIZE = 256

/**
 * Banknote denominations in the exact order the 7-class classifier was
 * trained with. `app/classifier.py` defines the same tuple.
 */
internal val CLASS_ORDER = intArrayOf(100_000, 5_000, 50_000, 10_000, 2_000, 20_000, 1_000)

/** Rank of the `5_000` class inside [CLASS_ORDER], used by the ambiguity guard. */
internal const val CLASS_5000_INDEX = 1

/** Ranks of `10_000` and `20_000`, the neighbours that make a 5k ambiguous. */
internal val AMBIGUOUS_5K_NEIGHBOURS = intArrayOf(3, 5)

/** Best softmax result of a crop, with all seven probabilities. */
internal data class ClassPrediction(
    val classIndex: Int,
    val secondIndex: Int,
    val confidence: Float,
    val probabilities: FloatArray,
    val margin: Float,
)

/**
 * Crop classifier. Port of `CropClassifier` from `app/classifier.py`: gray
 * 114 square pad, /255 RGB CHW tensor, softmax probabilities and the best of
 * four right-angle rotations.
 *
 * [classifyRotations] is not thread-safe; [VisionEngine] serializes calls.
 */
internal class NoteClassifier(
    private val environment: OrtEnvironment,
    private val session: OrtSession,
    private val inputSize: Int,
) : AutoCloseable {

    private val inputName = session.inputTensorName()
    private val square = Bitmap.createBitmap(SQUARE_PAD_SIZE, SQUARE_PAD_SIZE, Bitmap.Config.ARGB_8888)
    private val resized = Bitmap.createBitmap(inputSize, inputSize, Bitmap.Config.ARGB_8888)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        isDither = false
        isAntiAlias = false
    }
    private val pixels = IntArray(inputSize * inputSize)
    private val tensorData = FloatArray(3 * inputSize * inputSize)

    /** Full-size gray crop through the session, so the first real crop pays no setup cost. */
    fun warmUp() {
        java.util.Arrays.fill(tensorData, ImageOps.PAD_GRAY / 255f)
        runInference()
        Log.i(TAG, "Warmup classifier: listo (${inputSize}px)")
    }

    /** Classifies the crop in all four right-angle orientations and keeps the best. */
    fun classifyRotations(cropBmp: Bitmap): ClassPrediction {
        val crop = ImageOps.software(cropBmp)
        try {
            var best: ClassPrediction? = null
            for (index in 0 until 4) {
                val rotated = rotate(crop, index)
                try {
                    val prediction = classify(rotated)
                    if (best == null || prediction.confidence > best.confidence) best = prediction
                } finally {
                    if (rotated !== crop && !rotated.isRecycled) rotated.recycle()
                }
            }
            return best ?: ClassPrediction(0, 0, 0f, FloatArray(CLASS_ORDER.size), 0f)
        } finally {
            if (crop !== cropBmp && !crop.isRecycled) crop.recycle()
        }
    }

    private fun classify(crop: Bitmap): ClassPrediction {
        ImageOps.squareInto(crop, square, paint)
        ImageOps.resizeInto(square, resized, paint)
        ImageOps.toChw(resized, pixels, tensorData)
        val output = runInference()
        val probabilities = softmax(output)
        var bestIndex = 0
        for (i in 1 until probabilities.size) {
            if (probabilities[i] > probabilities[bestIndex]) bestIndex = i
        }
        val secondIndex = probabilities.indices.filter { it != bestIndex }.maxByOrNull { probabilities[it] } ?: bestIndex
        val margin = if (secondIndex != bestIndex) probabilities[bestIndex] - probabilities[secondIndex] else probabilities[bestIndex]
        return ClassPrediction(bestIndex, secondIndex, probabilities[bestIndex], probabilities, margin)
    }

    private fun rotate(source: Bitmap, rotation: Int): Bitmap {
        if (rotation == 0) return source
        val matrix = Matrix()
        matrix.postRotate(rotation * 90f)
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun runInference(): FloatArray {
        val shape = longArrayOf(1, 3, inputSize.toLong(), inputSize.toLong())
        val tensor = OnnxTensor.createTensor(environment, FloatBuffer.wrap(tensorData), shape)
        try {
            val result = session.run(mapOf(inputName to tensor))
            try {
                val value = result.get(0) as OnnxTensor
                val out = FloatArray(CLASS_ORDER.size)
                value.floatBuffer.get(out)
                return out
            } finally {
                result.close()
            }
        } finally {
            tensor.close()
        }
    }

    /**
     * `classifier._softmax`: keep the output untouched when it already sums to
     * one, otherwise apply a numerically stable softmax.
     */
    private fun softmax(output: FloatArray): FloatArray {
        var sum = 0f
        for (value in output) sum += value
        if (abs(sum - 1f) <= 1e-3f) return output
        var maxValue = Float.NEGATIVE_INFINITY
        for (value in output) if (value > maxValue) maxValue = value
        val values = FloatArray(output.size)
        var total = 0f
        for (i in output.indices) {
            val scaled = exp((output[i] - maxValue).toDouble()).toFloat()
            values[i] = scaled
            total += scaled
        }
        val divisor = if (total > 0f) total else 1f
        for (i in values.indices) values[i] /= divisor
        return values
    }

    override fun close() {
        session.close()
    }
}

/**
 * Composes the crop window in pixels for a detected box. Mirrors the
 * `box_px` guard used by `two_stage.py`.
 */
internal fun boxPixels(box: NormBox, width: Int, height: Int): Float =
    maxOf((box.right - box.left) * width, (box.bottom - box.top) * height).coerceAtLeast(0f)
