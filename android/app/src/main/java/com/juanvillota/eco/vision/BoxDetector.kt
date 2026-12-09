package com.juanvillota.eco.vision

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.graphics.Bitmap
import android.graphics.Paint
import android.os.SystemClock
import android.util.Log
import com.juanvillota.eco.contract.NormBox
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min

private const val TAG = "EcoVision"
private const val INPUT_SIZE = 640
private const val ROWS = 300
private const val VALUES_PER_ROW = 6
private const val MIN_BOX_CONFIDENCE = 0.25f
private const val MIN_BOX_SIDE = 0.005f
private const val HISTORY = 30
private const val MAX_BOXES = 5

/** A detected banknote box in normalized frame coordinates. */
internal data class DetectedBox(
    val box: NormBox,
    val confidence: Float,
)

/** Detector output, including the frame size used to map boxes back. */
internal data class BoxPassResult(
    val width: Int,
    val height: Int,
    val boxes: List<DetectedBox>,
    val inferenceMs: Float,
)

/**
 * One-class banknote detector. Port of `OneClassBoxDetector` from
 * `app/box_detector.py`: 3% gray border, letterbox to 640x640 with gray 114,
 * RGB /255, single CPU inference and box decoding back to normalized
 * coordinates.
 *
 * [detect] is not thread-safe; [VisionEngine] serializes all calls.
 */
internal class BoxDetector(
    private val environment: OrtEnvironment,
    private val session: OrtSession,
) : AutoCloseable {

    private val inputName = session.inputTensorName()
    private val canvas = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        isDither = false
        isAntiAlias = false
    }
    private val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
    private val tensorData = FloatArray(3 * INPUT_SIZE * INPUT_SIZE)
    private val timings = ArrayDeque<Float>(HISTORY + 1)

    val medianInferenceMs: Float
        get() = if (timings.isEmpty()) 0f else timings.sorted()[timings.size / 2]

    /** Runs a full-size gray frame through the session so the first real frame is not penalized. */
    fun warmUp() {
        java.util.Arrays.fill(tensorData, ImageOps.PAD_GRAY / 255f)
        val started = SystemClock.elapsedRealtimeNanos()
        runInference()
        Log.i(TAG, "Warmup detector: ${elapsedMs(started)} ms")
    }

    fun detect(source: Bitmap): BoxPassResult {
        val frame = ImageOps.software(source)
        try {
            val width = frame.width
            val height = frame.height
            if (width <= 0 || height <= 0) throw IllegalArgumentException("Frame vacío")

            val border = ImageOps.borderFor(width, height)
            val geometry = ImageOps.letterbox(frame, canvas, paint, border)
            ImageOps.toChw(canvas, pixels, tensorData)

            val started = SystemClock.elapsedRealtimeNanos()
            val output = runInference()
            val inferenceMs = elapsedMs(started)
            timings.addLast(inferenceMs)
            while (timings.size > HISTORY) timings.removeFirst()

            val boxes = ArrayList<DetectedBox>(ROWS)
            for (row in 0 until ROWS) {
                val base = row * VALUES_PER_ROW
                val confidence = output[base + 4]
                if (!confidence.isFinite() || confidence < MIN_BOX_CONFIDENCE) continue
                val rawX1 = output[base]
                val rawY1 = output[base + 1]
                val rawX2 = output[base + 2]
                val rawY2 = output[base + 3]
                if (!rawX1.isFinite() || !rawY1.isFinite() || !rawX2.isFinite() || !rawY2.isFinite()) continue

                var x1 = (((rawX1 - geometry.padX) / geometry.scale) - border) / width
                var y1 = (((rawY1 - geometry.padY) / geometry.scale) - border) / height
                var x2 = (((rawX2 - geometry.padX) / geometry.scale) - border) / width
                var y2 = (((rawY2 - geometry.padY) / geometry.scale) - border) / height
                x1 = max(0f, x1)
                y1 = max(0f, y1)
                x2 = min(1f, x2)
                y2 = min(1f, y2)
                if (x2 - x1 < MIN_BOX_SIDE || y2 - y1 < MIN_BOX_SIDE) continue
                boxes += DetectedBox(
                    box = NormBox(left = x1, top = y1, right = x2, bottom = y2),
                    confidence = confidence,
                )
            }
            boxes.sortByDescending { it.confidence }
            val limited = if (boxes.size > MAX_BOXES) boxes.subList(0, MAX_BOXES).toList() else boxes
            return BoxPassResult(width, height, limited, inferenceMs)
        } finally {
            if (frame !== source && !frame.isRecycled) frame.recycle()
        }
    }

    private fun runInference(): FloatArray {
        val shape = longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
        val tensor = OnnxTensor.createTensor(environment, FloatBuffer.wrap(tensorData), shape)
        try {
            val result = session.run(mapOf(inputName to tensor))
            try {
                val value = result.get(0) as OnnxTensor
                val buffer = value.floatBuffer
                val out = FloatArray(ROWS * VALUES_PER_ROW)
                buffer.get(out)
                return out
            } finally {
                result.close()
            }
        } finally {
            tensor.close()
        }
    }

    override fun close() {
        session.close()
    }
}

private fun elapsedMs(startedNanos: Long): Float =
    (SystemClock.elapsedRealtimeNanos() - startedNanos) / 1_000_000f
