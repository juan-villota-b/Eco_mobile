package com.juanvillota.eco.qa

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.juanvillota.eco.platform.OllamaChat
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/** Optional end-to-end check of the local Ollama client. */
@RunWith(AndroidJUnit4::class)
class OllamaChatTest {

    @Test
    fun localOllamaAnswersWhenReachable() = runBlocking {
        val base = "http://127.0.0.1:11434"
        val reachable = runCatching {
            val connection = URL("$base/api/tags").openConnection() as HttpURLConnection
            connection.connectTimeout = 1000
            connection.readTimeout = 1500
            connection.responseCode == 200
        }.getOrDefault(false)
        assumeTrue("Ollama no alcanzable; usa adb reverse tcp:11434 tcp:11434", reachable)

        val text = OllamaChat().chat(
            base,
            "eco-lfm2.5:latest",
            listOf("user" to "Responde solo: hola"),
        )
        assertFalse("Ollama devolvió una respuesta vacía", text.isNullOrBlank())
    }
}
