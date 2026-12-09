package com.juanvillota.eco.qa

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.juanvillota.eco.contract.VisionResult
import com.juanvillota.eco.vision.VisionEngine
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the real two-stage ONNX pipeline on the packaged samples. This is the
 * same path the camera and the self-test use; no mocks and no OCR.
 */
@RunWith(AndroidJUnit4::class)
class VisionEngineTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun recognizesPackagedBanknoteSamples(): Unit = runBlocking {
        val engine = VisionEngine(context)
        try {
            val initialized = withTimeout(180_000) { engine.initialize() }
            assertTrue("VisionEngine.initialize() devolvió false", initialized)
            assertTrue("VisionEngine.ready es false tras inicializar", engine.ready)

            val twenty = analyze(engine, "samples/20000.jpg")
            assertEquals("single", twenty.status)
            assertEquals(1, twenty.detections.size)
            assertEquals(20_000, twenty.detections.single().denomination)
            assertTrue(
                "Confianza 20000 insuficiente: ${twenty.detections.single().confidence}",
                twenty.detections.single().confidence >= 0.90f,
            )
            assertTrue("inferenceMs debe ser > 0", twenty.inferenceMs > 0f)

            val ten = analyze(engine, "samples/10000.jpg")
            assertEquals("single", ten.status)
            assertEquals(1, ten.detections.size)
            assertEquals(10_000, ten.detections.single().denomination)
            assertTrue(
                "Confianza 10000 insuficiente: ${ten.detections.single().confidence}",
                ten.detections.single().confidence >= 0.90f,
            )
            assertTrue("inferenceMs debe ser > 0", ten.inferenceMs > 0f)

            val two = analyze(engine, "samples/dos-billetes.jpg")
            assertEquals("multiple", two.status)
            assertEquals(setOf(5_000, 100_000), two.detections.map { it.denomination }.toSet())
            assertTrue("inferenceMs debe ser > 0", two.inferenceMs > 0f)

            Log.i(
                TAG,
                "Visión OK: 20000=${twenty.detections.single().confidence} " +
                    "(${twenty.inferenceMs}ms), 10000=${ten.detections.single().confidence} " +
                    "(${ten.inferenceMs}ms), dos=${two.detections.joinToString { "${it.denomination}@${it.confidence}" }} " +
                    "(${two.inferenceMs}ms)",
            )
        } finally {
            engine.close()
        }
    }

    private suspend fun analyze(engine: VisionEngine, asset: String): VisionResult {
        val result = withTimeout(120_000) { engine.analyzeAsset(asset) }
        assertNotNull("analyzeAsset($asset) devolvió null (asset ilegible)", result)
        val value = result!!
        Log.i(
            TAG,
            "$asset status=${value.status} ms=${value.inferenceMs} " +
                "detections=${value.detections.map { "${it.denomination}@${it.confidence}" }} " +
                "candidatos=${value.candidates.map { "${it.denomination}@${it.confidence}:${it.reason}" }} " +
                "message=${value.message}",
        )
        return value
    }

    private companion object {
        const val TAG = "EcoQaVision"
    }
}
