package com.juanvillota.eco.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * The only online tools in Eco: weather and news. They check connectivity
 * first and never touch money, time, reminders or banknotes.
 */
object OnlineTools {

    private const val TIMEOUT_MS = 5_000

    private val CITIES = mapOf(
        "bogota" to (4.7110 to -74.0721),
        "medellin" to (6.2442 to -75.5812),
        "cali" to (3.4516 to -76.5320),
        "barranquilla" to (10.9685 to -74.7813),
        "cartagena" to (10.3910 to -75.4794),
        "bucaramanga" to (7.1193 to -73.1227),
        "pereira" to (4.8133 to -75.6961),
        "manizales" to (5.0703 to -75.5138),
        "santa marta" to (11.2408 to -74.1990),
        "cucuta" to (7.8891 to -72.4967),
    )

    fun hasConnection(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun weather(context: Context, city: String?): String {
        if (!hasConnection(context)) return NO_CONNECTION
        val key = city?.lowercase()?.trim()?.takeIf { it.isNotBlank() } ?: "bogota"
        val coords = CITIES[key]
        if (coords == null) {
            return "No tengo esa ciudad. Prueba Bogotá, Medellín o Cali."
        }
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=${coords.first}&longitude=${coords.second}" +
            "&current=temperature_2m,weather_code" +
            "&daily=temperature_2m_max,temperature_2m_min" +
            "&timezone=America%2FBogota&forecast_days=1"
        val body = get(url) ?: return "No pude consultar el clima. Intenta de nuevo."
        return runCatching { parseWeather(body) }
            .getOrElse { "No pude consultar el clima. Intenta de nuevo." }
    }

    fun news(context: Context, topic: String?): String {
        if (!hasConnection(context)) return NO_CONNECTION
        val query = topic?.trim()?.takeIf { it.isNotBlank() && it != "general" }
        val url = if (query == null) {
            "https://news.google.com/rss?hl=es-419&gl=CO&ceid=CO:es-419"
        } else {
            "https://news.google.com/rss/search?q=${URLEncoder.encode(query, "UTF-8")}" +
                "&hl=es-419&gl=CO&ceid=CO:es-419"
        }
        val body = get(url) ?: return "No pude consultar las noticias. Intenta de nuevo."
        val titles = runCatching { parseNews(body) }
            .getOrElse { emptyList() }
        if (titles.isEmpty()) return "No pude consultar las noticias. Intenta de nuevo."
        return "Titulares: " + titles.joinToString(". ") { it }
    }

    internal fun parseWeather(json: String): String {
        val root = JSONObject(json)
        val current = root.getJSONObject("current")
        val temp = current.getDouble("temperature_2m").toInt()
        val code = current.getInt("weather_code")
        val daily = root.getJSONObject("daily")
        val max = daily.getJSONArray("temperature_2m_max").getDouble(0).toInt()
        val min = daily.getJSONArray("temperature_2m_min").getDouble(0).toInt()
        return "Hay $temp grados, ${weatherCode(code)}. Máxima $max, mínima $min."
    }

    internal fun parseNews(xml: String): List<String> {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))
        val titles = ArrayList<String>(3)
        var inItem = false
        var inTitle = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && titles.size < 3) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name.equals("item", ignoreCase = true)) inItem = true
                    if (inItem && parser.name.equals("title", ignoreCase = true)) inTitle = true
                }
                XmlPullParser.TEXT -> {
                    if (inItem && inTitle) {
                        val clean = cleanTitle(parser.text)
                        if (clean.isNotBlank()) titles.add(clean)
                        inTitle = false
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.equals("item", ignoreCase = true)) inItem = false
                }
            }
            event = parser.next()
        }
        return titles
    }

    private fun cleanTitle(raw: String): String {
        var text = raw.replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("\\s+"), " ")
            .trim()
        val dash = text.lastIndexOf(" - ")
        if (dash > 20) text = text.substring(0, dash)
        return text.take(140)
    }

    private fun weatherCode(code: Int): String = when (code) {
        0 -> "despejado"
        1, 2 -> "mayormente despejado"
        3 -> "nublado"
        45, 48 -> "con niebla"
        51, 53, 55, 56, 57 -> "con llovizna"
        61, 63, 65, 66, 67 -> "con lluvia"
        71, 73, 75, 77 -> "con nieve"
        80, 81, 82 -> "con chubascos"
        95, 96, 99 -> "con tormenta"
        else -> "con cielo variable"
    }

    private fun get(url: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("User-Agent", "Eco/0.0.1 (Android; offline-first)")
            }
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private const val NO_CONNECTION = "No hay conexión a internet. Revisa el Wi-Fi o los datos móviles."
}
