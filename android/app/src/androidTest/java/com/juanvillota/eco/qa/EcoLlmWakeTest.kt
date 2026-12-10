package com.juanvillota.eco.qa

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.juanvillota.eco.EcoApp
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The optional "Eco ..." wake word must use Ollama without touching critical tools. */
@RunWith(AndroidJUnit4::class)
class EcoLlmWakeTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun ecoWakeWordUsesLocalOllama() = runBlocking {
        val base = "http://127.0.0.1:11434"
        val reachable = runCatching {
            val connection = URL("$base/api/tags").openConnection() as HttpURLConnection
            connection.connectTimeout = 1000
            connection.readTimeout = 1500
            connection.responseCode == 200
        }.getOrDefault(false)
        assumeTrue("Ollama no alcanzable; usa adb reverse tcp:11434 tcp:11434", reachable)

        val app = context.applicationContext as EcoApp
        val original = app.container.settings.snapshot()
        app.container.settings.update {
            it.copy(
                llmEnabled = true,
                llmBaseUrl = base,
                llmModel = "eco-lfm2.5:latest",
            )
        }
        try {
            val result = app.container.agent.handle("Eco, cuéntame algo")
            assertEquals("chat", result.action)
            assertEquals("ollama", result.meta["tool"])
        } finally {
            app.container.settings.update { original }
        }
    }
}
