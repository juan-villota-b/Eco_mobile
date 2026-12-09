package com.juanvillota.eco.qa

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.juanvillota.eco.speech.VoskAsr
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Loads the packaged Vosk Spanish model and confirms it is fully extracted. */
@RunWith(AndroidJUnit4::class)
class VoskTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun packagedSpanishModelLoads(): Unit = runBlocking {
        val asr = VoskAsr(context)
        try {
            val started = System.currentTimeMillis()
            val loaded = withTimeout(180_000) { asr.ensureModel() }
            val elapsed = System.currentTimeMillis() - started
            assertTrue("VoskAsr.ensureModel() devolvió false", loaded)
            assertTrue("VoskAsr.ready es false", asr.ready)
            assertTrue("Estado ASR no disponible: ${asr.asrState.value}", asr.asrState.value.isAvailable)

            val directory = File(context.filesDir, "vosk/vosk-model-small-es-0.42")
            assertTrue("No existe ${directory.absolutePath}", directory.isDirectory)
            val bytes = directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            val mb = bytes / (1024.0 * 1024.0)
            Log.i(TAG, "Vosk listo en ${elapsed}ms, modelo=$directory, tamaño=${"%.1f".format(mb)}MB")
            assertTrue("Modelo Vosk demasiado pequeño: ${"%.1f".format(mb)}MB", bytes > 30L * 1024L * 1024L)
            assertTrue("Falta conf/model.conf", File(directory, "conf/model.conf").isFile)
        } finally {
            asr.shutdown()
        }
    }

    private companion object {
        const val TAG = "EcoQaVosk"
    }
}
