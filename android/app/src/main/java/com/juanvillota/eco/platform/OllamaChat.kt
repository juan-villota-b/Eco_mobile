package com.juanvillota.eco.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Minimal Ollama client used only for the optional "Eco" chat mode.
 *
 * Critical actions never call this class. The server is expected to be on the
 * local network; if it is missing or slow, the caller falls back to the local
 * conversation response.
 */
class OllamaChat {

    suspend fun chat(
        baseUrl: String,
        model: String,
        messages: List<Pair<String, String>>,
    ): String? = withContext(Dispatchers.IO) {
        val endpoint = baseUrl.trim().trimEnd('/') + "/api/chat"
        val payload = JSONObject().apply {
            put("model", model)
            put("stream", false)
            put(
                "messages",
                org.json.JSONArray().apply {
                    messages.forEach { (role, content) ->
                        put(
                            JSONObject().apply {
                                put("role", role)
                                put("content", content)
                            },
                        )
                    }
                },
            )
            put(
                "options",
                JSONObject().apply {
                    put("temperature", 0.2)
                    put("num_predict", 120)
                },
            )
        }.toString()
        val connection = try {
            (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 4_000
                readTimeout = 12_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        } catch (_: Exception) {
            return@withContext null
        }
        try {
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            if (connection.responseCode !in 200..299) return@withContext null
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            JSONObject(body).optJSONObject("message")?.optString("content")?.trim()
                ?.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }
}
