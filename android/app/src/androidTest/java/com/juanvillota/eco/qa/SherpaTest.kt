package com.juanvillota.eco.qa

import android.util.Log
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.juanvillota.eco.EcoApp
import com.juanvillota.eco.MainActivity
import com.k2fsa.sherpa.onnx.WaveReader
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Loads the packaged Moonshine model and transcribes its Spanish sample. */
@RunWith(AndroidJUnit4::class)
class SherpaTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val testContext get() = InstrumentationRegistry.getInstrumentation().context

    @Test
    fun packagedMoonshineModelLoadsAndTranscribes(): Unit = runBlocking {
        // Keep the app in the foreground: the Infinix "hiber" service freezes
        // background UIDs, which leaves instrumentation waiting forever.
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
        // Reuse the app container: creating a second SherpaAsr would load a
        // second 63 MB model and can push the process over the device limit.
        val app = context.applicationContext as EcoApp
        val asr = app.container.asr
        val started = System.currentTimeMillis()
        val loaded = withTimeout(180_000) { asr.ensureModel() }
        val elapsed = System.currentTimeMillis() - started
        assertTrue("SherpaAsr.ensureModel() devolvió false", loaded)
        assertTrue("SherpaAsr.ready es false", asr.ready)
        assertTrue("Estado ASR no disponible: ${asr.asrState.value}", asr.asrState.value.isAvailable)

        val directory = File(context.filesDir, "asr/moonshine-es")
        assertTrue("No existe ${directory.absolutePath}", directory.isDirectory)
        val bytes = directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val mb = bytes / (1024.0 * 1024.0)
        Log.i(TAG, "Moonshine listo en ${elapsed}ms, tamaño=${"%.1f".format(mb)}MB")
        assertTrue("Modelo Moonshine demasiado pequeño: ${"%.1f".format(mb)}MB", bytes > 50L * 1024L * 1024L)

        val wave = WaveReader.readWave(testContext.assets, "asr-sample.wav")
        val text = asr.transcribeSamples(wave.samples, wave.sampleRate)
        Log.i(TAG, "Transcripción Moonshine: $text")
        assertTrue("Transcripción inesperada: $text", text.contains("pregunt", ignoreCase = true))
        } finally {
            scenario.close()
        }
    }

    private companion object {
        const val TAG = "EcoQaSherpa"
    }
}
