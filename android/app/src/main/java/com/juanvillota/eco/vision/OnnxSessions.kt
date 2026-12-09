package com.juanvillota.eco.vision

import ai.onnxruntime.NodeInfo
import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtException
import ai.onnxruntime.OrtLoggingLevel
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Name of the one-class banknote detector packaged in `assets/vision`. */
internal const val DETECTOR_ASSET = "billetes_detector.onnx"

/** Name of the 7-class banknote classifier packaged in `assets/vision`. */
internal const val CLASSIFIER_ASSET = "billetes_classifier.onnx"

private const val TAG = "EcoVision"

/** Contract of the exported detector: fixed batch, 3 RGB channels, 640x640, 300 rows of 6 values. */
internal val DETECTOR_INPUT_SHAPE = longArrayOf(1, 3, 640, 640)
internal val DETECTOR_OUTPUT_SHAPE = longArrayOf(1, 300, 6)

/** Number of banknote classes the crop classifier returns. */
internal const val CLASSIFIER_CLASSES = 7

/**
 * Copies an ONNX asset into `filesDir/vision` when it is missing or its size
 * differs from the packaged asset. ONNX Runtime needs a real file path.
 */
internal fun ensureVisionAsset(context: Context, assetName: String): File {
    val directory = File(context.filesDir, "vision")
    if (!directory.exists() && !directory.mkdirs()) {
        throw IOException("No se pudo crear ${directory.absolutePath}")
    }
    val target = File(directory, assetName)
    val assetPath = "vision/$assetName"
    val expectedSize = runCatching {
        context.assets.openFd(assetPath).use { it.length }
    }.getOrNull()
    val needsCopy = !target.isFile || target.length() == 0L ||
        (expectedSize != null && expectedSize > 0L && target.length() != expectedSize)
    if (!needsCopy) return target

    Log.i(TAG, "Copiando asset $assetPath (${expectedSize ?: -1} B) a ${target.absolutePath}")
    val temporary = File(directory, "$assetName.tmp")
    context.assets.open(assetPath).use { input ->
        FileOutputStream(temporary).use { output ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
            }
            output.flush()
            output.fd.sync()
        }
    }
    if (expectedSize != null && expectedSize > 0L && temporary.length() != expectedSize) {
        temporary.delete()
        throw IOException("Copia incompleta de $assetName")
    }
    if (!temporary.renameTo(target)) {
        temporary.copyTo(target, overwrite = true)
        temporary.delete()
    }
    return target
}

/** Builds the shared CPU session options used by both banknote models. */
internal fun visionSessionOptions(): OrtSession.SessionOptions =
    OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
        setInterOpNumThreads(1)
        setExecutionMode(OrtSession.SessionOptions.ExecutionMode.SEQUENTIAL)
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        setSessionLogLevel(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR)
    }

/** Loads the one-class detector and validates its fixed tensor contract. */
internal fun openDetectorSession(environment: OrtEnvironment, file: File): OrtSession {
    val session = createSession(environment, file)
    try {
        val input = session.firstInputTensor()
        if (!input.shape.contentEquals(DETECTOR_INPUT_SHAPE)) {
            throw IOException("Contrato de entrada inesperado: ${input.shape.contentToString()}")
        }
        val output = session.firstOutputTensor()
        if (!output.shape.contentEquals(DETECTOR_OUTPUT_SHAPE)) {
            throw IOException("Contrato de salida inesperado: ${output.shape.contentToString()}")
        }
    } catch (error: Exception) {
        session.close()
        throw error
    }
    return session
}

/**
 * Loads the crop classifier, validates a square RGB input and the seven-class
 * output, and returns the session together with its input side in pixels.
 */
internal fun openClassifierSession(environment: OrtEnvironment, file: File): Pair<OrtSession, Int> {
    val session = createSession(environment, file)
    try {
        val input = session.firstInputTensor()
        val shape = input.shape
        if (shape.size != 4 || shape[0] != 1L || shape[1] != 3L || shape[2] != shape[3] || shape[2] < 1L) {
            throw IOException("Entrada del clasificador no es NCHW cuadrada: ${shape.contentToString()}")
        }
        val output = session.firstOutputTensor()
        if (!output.shape.contentEquals(longArrayOf(1, CLASSIFIER_CLASSES.toLong()))) {
            throw IOException("Salida del clasificador inesperada: ${output.shape.contentToString()}")
        }
        return session to shape[2].toInt()
    } catch (error: Exception) {
        session.close()
        throw error
    }
}

private fun createSession(environment: OrtEnvironment, file: File): OrtSession {
    val options = visionSessionOptions()
    return try {
        environment.createSession(file.absolutePath, options)
    } catch (error: OrtException) {
        throw IOException("No se pudo cargar ${file.name}: ${error.message}", error)
    } finally {
        options.close()
    }
}

internal fun OrtSession.firstInputTensor(): TensorInfo =
    inputInfo.values.firstOrNull()?.floatTensorInfo()
        ?: throw IOException("El modelo no declara una entrada float")

internal fun OrtSession.firstOutputTensor(): TensorInfo =
    outputInfo.values.firstOrNull()?.floatTensorInfo()
        ?: throw IOException("El modelo no declara una salida float")

internal fun OrtSession.inputTensorName(): String =
    inputInfo.keys.firstOrNull() ?: throw IOException("El modelo no declara entradas")

private fun NodeInfo.floatTensorInfo(): TensorInfo? {
    val value = info as? TensorInfo ?: return null
    return if (value.type == OnnxJavaType.FLOAT) value else null
}
