package com.juanvillota.eco.vision

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtLoggingLevel
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Log
import com.juanvillota.eco.contract.MoneyDetection
import com.juanvillota.eco.contract.VisionPort
import com.juanvillota.eco.contract.VisionResult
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
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

private const val TAG = "EcoVision"

private const val MAX_FRAME_BYTES = 3 * 1024 * 1024
private const val MAX_FRAME_PIXELS = 4_000_000L

/** Combined (detector x classifier) acceptance threshold, same as the Python MVP. */
private const val DEFAULT_THRESHOLD = 0.90f

/** Combined threshold that still reports a weak detection as a candidate. */
private const val DEFAULT_CANDIDATE_THRESHOLD = 0.55f

/** Boxes under this long side are "small" and never accepted as detections. */
private const val SMALL_BOX_PX = 120f

/** Boxes at least this large are cropped without extra padding. */
private const val LARGE_BOX_PX = 160f

/** Crop padding applied to small boxes. */
private const val SMALL_BOX_PAD = 0.05f

/** Margin below which a 5.000 note next to 10.000/20.000 is ambiguous. */
private const val AMBIGUOUS_5000_MARGIN = 0.60f

private const val HISTORY = 30

/**
 * Two-stage banknote pipeline: one-class ONNX boxes plus a 7-class crop
 * classifier, ported from `app/two_stage.py`, `app/box_detector.py` and
 * `app/classifier.py`.
 *
 * Inference and Bitmap preprocessing are serialized with a [Mutex] and run on
 * [Dispatchers.Default]; callers never block the main thread. There is no OCR
 * anywhere in this pipeline and denominations only come from the classifier
 * class order.
 */
class VisionEngine(private val context: Context) : VisionPort {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val state = MutableStateFlow(VisionResult.NOT_READY)
    val results: StateFlow<VisionResult> = state.asStateFlow()

    private val loadMutex = Mutex()
    private val inferenceMutex = Mutex()
    private val frameLock = Any()

    private var detector: BoxDetector? = null
    private var classifier: NoteClassifier? = null

    @Volatile
    private var readyFlag = false

    @Volatile
    private var closed = false

    @Volatile
    private var combinedThreshold = DEFAULT_THRESHOLD

    @Volatile
    private var candidateCombinedThreshold = DEFAULT_CANDIDATE_THRESHOLD

    @Volatile
    private var pendingFrame: Bitmap? = null

    private val analyzing = AtomicBoolean(false)
    private val timings = ArrayDeque<Float>(HISTORY + 1)
    private val frameTimes = ArrayDeque<Long>(16)

    /** Frames per second measured over the camera loop that feeds [submitFrame]. */
    @Volatile
    var fps: Float = 0f
        private set

    /** Last asset analyzed through [analyzeAsset], for the advanced screen. */
    @Volatile
    var lastSample: String = ""
        private set

    override val ready: Boolean get() = readyFlag && !closed

    /**
     * Copies the ONNX assets into `filesDir/vision` when needed and opens both
     * CPU sessions. Safe to call repeatedly; only one load runs at a time.
     */
    suspend fun initialize(): Boolean {
        if (closed) return false
        if (readyFlag) return true
        return loadMutex.withLock {
            if (closed) return@withLock false
            if (readyFlag) return@withLock true
            withContext(Dispatchers.IO) {
                try {
                    val environment = OrtEnvironment.getEnvironment(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR)
                    val detectorFile = ensureVisionAsset(context, DETECTOR_ASSET)
                    val classifierFile = ensureVisionAsset(context, CLASSIFIER_ASSET)
                    val detectorSession = openDetectorSession(environment, detectorFile)
                    val (classifierSession, inputSize) = try {
                        openClassifierSession(environment, classifierFile)
                    } catch (error: Exception) {
                        detectorSession.close()
                        throw error
                    }
                    val boxDetector = BoxDetector(environment, detectorSession)
                    val noteClassifier = NoteClassifier(environment, classifierSession, inputSize)
                    // Publish before warming up so a warmup failure still frees both sessions.
                    detector = boxDetector
                    classifier = noteClassifier
                    boxDetector.warmUp()
                    noteClassifier.warmUp()
                    readyFlag = true
                    state.value = VisionResult(
                        status = "empty",
                        threshold = combinedThreshold,
                        message = "",
                    )
                    Log.i(TAG, "Modelos de visión listos (clasificador ${inputSize}px)")
                    true
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
                    Log.e(TAG, "No se pudieron cargar los modelos de visión", error)
                    closeSessions()
                    readyFlag = false
                    state.value = VisionResult(
                        status = "not_ready",
                        threshold = combinedThreshold,
                        message = "Los modelos de visión no están disponibles: ${error.message ?: "error desconocido"}",
                    )
                    false
                }
            }
        }
    }

    override suspend fun ensureReady(): Boolean = if (ready) true else initialize()

    override fun lastResult(): VisionResult = state.value

    /**
     * Returns the latest result, or analyzes the frame submitted by the camera
     * loop when one is still pending.
     */
    override suspend fun inspect(): VisionResult {
        val frame = synchronized(frameLock) { pendingFrame.also { pendingFrame = null } }
        return if (frame != null) detect(frame) else state.value
    }

    /**
     * Hands one camera frame to the continuous pipeline. Frames newer than the
     * running inference replace the pending one, so the loop never queues.
     * The caller keeps ownership of [bitmap]; this class never recycles it.
     */
    fun submitFrame(bitmap: Bitmap) {
        if (closed) return
        synchronized(frameLock) { pendingFrame = bitmap }
        if (!analyzing.compareAndSet(false, true)) return
        scope.launch {
            try {
                while (true) {
                    val frame = synchronized(frameLock) { pendingFrame.also { pendingFrame = null } } ?: break
                    analyzeFrame(frame)
                }
            } finally {
                analyzing.set(false)
            }
            val leftovers = synchronized(frameLock) { pendingFrame }
            if (leftovers != null) submitFrame(leftovers)
        }
    }

    /** Decodes a JPEG frame and runs the two-stage pipeline. Never throws. */
    suspend fun detectJpeg(bytes: ByteArray): VisionResult {
        if (!ready && !ensureReady()) return notReadyResult()
        if (bytes.isEmpty() || bytes.size > MAX_FRAME_BYTES) return errorResult("Frame vacío o demasiado grande")
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bitmap = try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } catch (error: Throwable) {
            Log.w(TAG, "JPEG ilegible", error)
            null
        } ?: return errorResult("El frame no es una imagen JPEG válida")
        return try {
            if (bitmap.width.toLong() * bitmap.height > MAX_FRAME_PIXELS) {
                errorResult("El frame excede el límite de píxeles")
            } else {
                runPipeline(bitmap)
            }
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    /** Runs the two-stage pipeline on an already decoded frame. Never throws. */
    suspend fun detect(bitmap: Bitmap): VisionResult {
        if (!ready && !ensureReady()) return notReadyResult()
        if (bitmap.isRecycled) return errorResult("El frame ya fue liberado")
        if (bitmap.width <= 0 || bitmap.height <= 0) return errorResult("Frame vacío o demasiado grande")
        if (bitmap.width.toLong() * bitmap.height > MAX_FRAME_PIXELS) {
            return errorResult("El frame excede el límite de píxeles")
        }
        return runPipeline(bitmap)
    }

    /**
     * Detects the banknotes of a packaged sample (for example
     * `samples/20000.jpg`). Returns null when the asset cannot be decoded.
     */
    suspend fun analyzeAsset(assetName: String): VisionResult? {
        if (!ready && !ensureReady()) return notReadyResult()
        val bitmap = try {
            context.assets.open(assetName).use { stream -> BitmapFactory.decodeStream(stream) }
        } catch (error: Exception) {
            Log.w(TAG, "No se pudo abrir el asset $assetName", error)
            null
        } ?: return null
        return try {
            if (bitmap.width.toLong() * bitmap.height > MAX_FRAME_PIXELS) {
                errorResult("El frame excede el límite de píxeles")
            } else {
                lastSample = assetName
                runPipeline(bitmap)
            }
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    fun setThreshold(value: Float) {
        combinedThreshold = value.coerceIn(0.05f, 1f)
        val current = state.value
        if (current.status != "not_ready") {
            state.value = current.copy(threshold = combinedThreshold)
        }
    }

    fun setCandidateThreshold(value: Float) {
        candidateCombinedThreshold = value.coerceIn(0.05f, 1f)
    }

    fun close() {
        closed = true
        readyFlag = false
        synchronized(frameLock) { pendingFrame = null }
        val currentDetector = detector
        val currentClassifier = classifier
        detector = null
        classifier = null
        scope.launch {
            inferenceMutex.withLock {
                runCatching { currentDetector?.close() }
                runCatching { currentClassifier?.close() }
            }
            state.value = VisionResult.NOT_READY
            scope.cancel()
        }
    }

    private suspend fun runPipeline(bitmap: Bitmap): VisionResult = inferenceMutex.withLock {
        val boxDetector = detector
        val noteClassifier = classifier
        if (boxDetector == null || noteClassifier == null) return notReadyResult()
        val frame = ImageOps.software(bitmap)
        try {
            val started = SystemClock.elapsedRealtimeNanos()
            val boxPass = boxDetector.detect(frame)
            val detections = ArrayList<MoneyDetection>(boxPass.boxes.size)
            val candidates = ArrayList<MoneyDetection>(boxPass.boxes.size)

            for (item in boxPass.boxes) {
                val boxPx = boxPixels(item.box, boxPass.width, boxPass.height)
                val pad = if (boxPx >= LARGE_BOX_PX) 0f else SMALL_BOX_PAD
                val crop = ImageOps.cropNormalized(frame, item.box, pad) ?: continue
                val prediction = try {
                    noteClassifier.classifyRotations(crop)
                } finally {
                    if (!crop.isRecycled) crop.recycle()
                }
                val denomination = CLASS_ORDER[prediction.classIndex]
                val combined = (item.confidence * prediction.confidence).coerceIn(0f, 1f)
                val small = boxPx < SMALL_BOX_PX
                val ambiguous5000 = prediction.classIndex == CLASS_5000_INDEX &&
                    prediction.secondIndex in AMBIGUOUS_5K_NEIGHBOURS &&
                    prediction.margin < AMBIGUOUS_5000_MARGIN
                val detection = MoneyDetection(
                    denomination = denomination,
                    confidence = round5(combined),
                    detectorConfidence = round5(item.confidence),
                    classifierConfidence = round5(prediction.confidence),
                    margin = round5(prediction.margin),
                    box = item.box,
                    boxPx = (boxPx * 10f).roundToInt() / 10f,
                    reason = null,
                )
                if (combined >= combinedThreshold && !small && !ambiguous5000) {
                    detections += detection
                } else if (combined >= candidateCombinedThreshold) {
                    val reason = when {
                        small -> "small"
                        ambiguous5000 -> "ambiguous"
                        else -> "low"
                    }
                    candidates += detection.copy(reason = reason)
                }
            }

            val elapsedMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000f
            timings.addLast(elapsedMs)
            while (timings.size > HISTORY) timings.removeFirst()
            val median = medianOf(timings)
            detections.sortByDescending { it.confidence }
            candidates.sortByDescending { it.confidence }
            val status = when {
                detections.isEmpty() -> "empty"
                detections.size == 1 -> "single"
                else -> "multiple"
            }
            val result = VisionResult(
                status = status,
                detections = detections,
                candidates = candidates,
                inferenceMs = round2(elapsedMs),
                medianInferenceMs = round2(median),
                width = boxPass.width,
                height = boxPass.height,
                threshold = combinedThreshold,
                message = "",
            )
            state.value = result
            result
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Log.e(TAG, "Fallo en la inferencia de visión", error)
            errorResult("No se pudo analizar el frame: ${error.message ?: "error desconocido"}")
        } finally {
            if (frame !== bitmap && !frame.isRecycled) frame.recycle()
        }
    }

    private suspend fun analyzeFrame(bitmap: Bitmap) {
        try {
            detect(bitmap)
        } finally {
            val now = SystemClock.elapsedRealtime()
            synchronized(frameTimes) {
                frameTimes.addLast(now)
                while (frameTimes.size > 2 && now - frameTimes.first() > 2000L) frameTimes.removeFirst()
                val span = now - frameTimes.first()
                fps = if (span > 0L && frameTimes.size > 1) {
                    (frameTimes.size - 1) * 1000f / span
                } else {
                    0f
                }
            }
        }
    }

    private fun medianOf(values: ArrayDeque<Float>): Float {
        if (values.isEmpty()) return 0f
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[middle]
        } else {
            (sorted[middle - 1] + sorted[middle]) / 2f
        }
    }

    private fun closeSessions() {
        runCatching { detector?.close() }
        runCatching { classifier?.close() }
        detector = null
        classifier = null
    }

    private fun notReadyResult(): VisionResult = VisionResult(
        status = "not_ready",
        threshold = combinedThreshold,
        message = "Los modelos de visión no están disponibles.",
    )

    private fun errorResult(message: String): VisionResult = VisionResult(
        status = "error",
        threshold = combinedThreshold,
        message = message,
    )

    private fun round2(value: Float): Float = (value * 100f).roundToInt() / 100f

    private fun round5(value: Float): Float = (value * 100_000f).roundToInt() / 100_000f
}
