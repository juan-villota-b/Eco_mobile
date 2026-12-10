package com.juanvillota.eco.qa

import android.os.Debug
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.juanvillota.eco.llm.LlmManager
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Loads the real LFM2.5-1.2B-Instruct-Q4_0 GGUF with llama.cpp on the emulator
 * and generates one short answer. The emulator numbers (x86_64, no NPU) are not
 * representative of the Infinix target device and are logged as such.
 */
@RunWith(AndroidJUnit4::class)
class LlmTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun loads1_2bModelAndGeneratesTokens(): Unit = runBlocking {
        val model = File(context.filesDir, "models/LFM2.5-1.2B-Instruct-Q4_0.gguf")
        Assume.assumeTrue(
            "Modelo 1.2B no instalado en ${model.absolutePath} (${model.length()} bytes)",
            model.isFile && model.length() > 0L,
        )

        val manager = LlmManager(context)
        try {
            val loadStart = SystemClock.elapsedRealtime()
            val loaded = withTimeoutOrNull(120_000) { manager.loadModel(model.absolutePath) }
            val loadMs = SystemClock.elapsedRealtime() - loadStart
            Log.i(TAG, "LLM loadModel=$loaded loadMs=$loadMs state=${manager.llmState.value}")
            assertTrue("loadModel no terminó en 120s (resultado=$loaded)", loaded == true)
            assertTrue("LlmManager.ready es false tras cargar", manager.ready)
            logMemory("modelo cargado")

            val chatStart = SystemClock.elapsedRealtime()
            val answer = withTimeoutOrNull(180_000) { manager.chat("Di en una frase qué eres.", 64) }
            val chatMs = SystemClock.elapsedRealtime() - chatStart
            val rate = manager.llmState.value.tokensPerSecond
            Log.i(
                TAG,
                "LLM answer='${answer.orEmpty()}' chatMs=$chatMs tokensPerSecond=$rate " +
                    "estado=${manager.llmState.value.status}",
            )
            assertFalse("El modelo devolvió una respuesta vacía", answer.isNullOrBlank())
            assertTrue("tokensPerSecond debe ser > 0: $rate", rate > 0f)
            logMemory("tras generar")
        } finally {
            manager.unload()
            val deadline = SystemClock.elapsedRealtime() + 30_000
            while (manager.ready && SystemClock.elapsedRealtime() < deadline) {
                Thread.sleep(200)
            }
        }
    }

    /**
     * PSS/native footprint of the whole test process while the GGUF is loaded.
     * The 696 MB mmap is partly shared, so PSS is the meaningful number. This
     * is an emulator measurement, not the Infinix target.
     */
    private fun logMemory(stage: String) {
        val info = Debug.MemoryInfo()
        Debug.getMemoryInfo(info)
        val runtime = Runtime.getRuntime()
        Log.i(
            TAG,
            "Memoria ($stage): totalPss=${info.totalPss}kB nativePss=${info.nativePss}kB " +
                "dalvikPss=${info.dalvikPss}kB privateDirty=${info.totalPrivateDirty}kB " +
                "javaHeap=${(runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)}MB " +
                "javaMax=${runtime.maxMemory() / (1024 * 1024)}MB",
        )
    }

    private companion object {
        const val TAG = "EcoQaLlm"
    }
}
