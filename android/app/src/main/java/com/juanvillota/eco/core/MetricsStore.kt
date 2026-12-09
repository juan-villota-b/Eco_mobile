package com.juanvillota.eco.core

import android.content.Context
import kotlinx.serialization.json.JsonObject
import java.io.File

/** Compact aggregate used by the advanced screen. */
data class MetricsSnapshot(
    val counts: Map<String, Int> = emptyMap(),
    val recent: List<String> = emptyList(),
    val visionMs: Float = 0f,
    val eventCount: Int = 0,
)

/**
 * Append-only JSONL event log plus rolling aggregates.
 *
 * The store is deliberately dependency-free: one JSON object per line keeps the
 * raw data easy to export and inspect. IO failures never propagate to the
 * assistant; metrics are diagnostic, not critical.
 */
class MetricsStore(path: File?) {
    constructor(context: Context) : this(File(context.filesDir, "eco/metrics.jsonl"))

    private data class RecentEvent(val event: String, val text: String)

    private val lock = Any()
    private val counts = LinkedHashMap<String, Int>()
    private val samples = LinkedHashMap<String, ArrayList<Double>>()
    private val fieldCounters = LinkedHashMap<String, LinkedHashMap<String, Int>>()
    private val recent = ArrayDeque<RecentEvent>()
    private val memoryEvents = ArrayList<JsonObject>()
    private val path: File? = path

    init {
        load()
    }

    fun record(event: String, data: Map<String, Any?> = emptyMap()) {
        val name = event.take(40)
        val clean = LinkedHashMap<String, Any?>()
        for ((key, value) in data) {
            if (key.isBlank()) continue
            clean[key.take(40)] = sanitizeValue(value)
            if (clean.size >= 30) break
        }
        synchronized(lock) {
            val now = System.currentTimeMillis() / 1_000.0
            val pairs = ArrayList<Pair<String, Any?>>(clean.size + 2)
            pairs += "ts" to now
            pairs += "event" to name
            clean.forEach { (key, value) -> pairs += key to value }
            val payload = JsonSupport.objOf(*pairs.toTypedArray())
            apply(name, clean, payload)
            appendLine(payload)
        }
    }

    fun section(name: String): MetricsSnapshot = synchronized(lock) {
        val fieldCounts = LinkedHashMap<String, Int>()
        for (field in FIELD_KEYS) {
            val bucket = fieldCounters["$name.$field"] ?: continue
            for ((value, count) in bucket) {
                fieldCounts[value] = (fieldCounts[value] ?: 0) + count
            }
        }
        val ms = samples[name]?.let { median(it) } ?: 0.0
        MetricsSnapshot(
            counts = fieldCounts,
            recent = recent
                .filter { it.event == name }
                .map { it.text }
                .takeLast(40)
                .reversed(),
            visionMs = ms.toFloat(),
            eventCount = counts[name] ?: 0,
        )
    }

    fun totals(): Map<String, Int> = synchronized(lock) { LinkedHashMap(counts) }

    fun snapshot(limit: Int = 20): Map<String, Any?> = synchronized(lock) {
        mapOf(
            "totals" to LinkedHashMap(counts),
            "events" to counts.values.sum(),
            "recent" to recentStrings(limit),
        )
    }

    fun exportJson(): String {
        val events = readEvents()
        val summary = snapshot(limit = 120)
        val payload = JsonSupport.objOf(
            "generated_at" to System.currentTimeMillis() / 1_000.0,
            "summary" to summary,
            "events" to events,
        )
        return JsonSupport.encode(payload, prettyPrint = true) + "\n"
    }

    fun exportCsv(): String {
        val events = readEvents()
        val keys = ArrayList<String>()
        for (event in events) {
            for (key in event.keys) {
                if (key !in keys) keys += key
            }
        }
        val builder = StringBuilder()
        builder.append(keys.joinToString(",") { csvField(it) })
        builder.append('\n')
        for (event in events) {
            builder.append(
                keys.joinToString(",") { key ->
                    val value = event[key]
                    val text = if (value == null) "" else JsonSupport.toAny(value)?.toString().orEmpty()
                    csvField(text)
                },
            )
            builder.append('\n')
        }
        return builder.toString()
    }

    fun reset() {
        synchronized(lock) {
            counts.clear()
            samples.clear()
            fieldCounters.clear()
            recent.clear()
            memoryEvents.clear()
            JsonSupport.writeText(path, "")
        }
    }

    private fun apply(name: String, data: Map<String, Any?>, payload: JsonObject) {
        counts[name] = (counts[name] ?: 0) + 1
        val ms = (data["ms"] as? Number)?.toDouble()
            ?: (data["ms"] as? String)?.toDoubleOrNull()
        if (ms != null && ms.isFinite()) {
            samples.getOrPut(name) { ArrayList() }.add(ms)
        }
        for (field in FIELD_KEYS) {
            val value = data[field] ?: continue
            val bucket = fieldCounters.getOrPut("$name.$field") { LinkedHashMap() }
            val key = value.toString().take(80)
            bucket[key] = (bucket[key] ?: 0) + 1
        }
        if (name == "vision") {
            val status = data["status"]?.toString()
            if (status == "single") bump("vision.announced")
        }
        recent.addLast(RecentEvent(name, describe(name, data)))
        while (recent.size > MAX_RECENT) recent.removeFirst()
        memoryEvents += payload
        while (memoryEvents.size > MAX_MEMORY_EVENTS) memoryEvents.removeAt(0)
    }

    private fun bump(key: String) {
        val bucket = fieldCounters.getOrPut(key) { LinkedHashMap() }
        bucket["total"] = (bucket["total"] ?: 0) + 1
    }

    private fun describe(name: String, data: Map<String, Any?>): String {
        val parts = ArrayList<String>(4)
        parts += name
        for (field in listOf("action", "source", "status", "denomination", "ms")) {
            val value = data[field] ?: continue
            parts += "$field=$value"
        }
        return parts.joinToString(" ").take(180)
    }

    private fun recentStrings(limit: Int): List<String> = synchronized(lock) {
        recent.takeLast(limit.coerceIn(1, MAX_RECENT)).map { it.text }.reversed()
    }

    private fun appendLine(payload: JsonObject) {
        val file = path ?: return
        try {
            val parent = file.absoluteFile.parentFile ?: return
            if (!parent.exists()) parent.mkdirs()
            file.appendText(JsonSupport.encode(payload) + "\n", Charsets.UTF_8)
        } catch (_: Exception) {
            // Metrics must never break a user turn.
        }
    }

    private fun readEvents(): List<JsonObject> {
        val file = path
        val fromDisk = ArrayList<JsonObject>()
        if (file != null && file.isFile) {
            try {
                file.forEachLine(Charsets.UTF_8) { line ->
                    val trimmed = line.trim()
                    if (trimmed.isEmpty()) return@forEachLine
                    val item = JsonSupport.parseObject(trimmed) ?: return@forEachLine
                    fromDisk += item
                    if (fromDisk.size > MAX_EVENTS) fromDisk.removeAt(0)
                }
            } catch (_: Exception) {
                // Ignore a partially written line and keep reading.
            }
        }
        return if (fromDisk.isNotEmpty()) fromDisk else synchronized(lock) { memoryEvents.toList() }
    }

    private fun load() {
        val file = path ?: return
        if (!file.isFile) return
        try {
            file.forEachLine(Charsets.UTF_8) { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty()) return@forEachLine
                val item = JsonSupport.parseObject(trimmed) ?: return@forEachLine
                val name = item.string("event")?.take(40) ?: return@forEachLine
                val data = LinkedHashMap<String, Any?>()
                for ((key, value) in item) {
                    if (key == "event" || key == "ts") continue
                    data[key] = JsonSupport.toAny(value)
                }
                apply(name, data, item)
            }
        } catch (_: Exception) {
            // A corrupt metrics file is ignored.
        }
    }

    private fun sanitizeValue(value: Any?): Any? = when (value) {
        null -> null
        is String -> value.take(500)
        is Boolean -> value
        is Int -> value
        is Long -> value
        is Float -> if (value.isFinite()) value else null
        is Double -> if (value.isFinite()) value else null
        else -> value.toString().take(500)
    }

    private fun csvField(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }

    private fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val ordered = values.sorted()
        val middle = ordered.size / 2
        return if (ordered.size % 2 == 0) {
            (ordered[middle - 1] + ordered[middle]) / 2.0
        } else {
            ordered[middle]
        }
    }

    companion object {
        const val MAX_RECENT: Int = 120
        const val MAX_MEMORY_EVENTS: Int = 5_000
        const val MAX_EVENTS: Int = 50_000
        private val FIELD_KEYS = listOf(
            "action", "source", "status", "name", "denomination", "view", "ok",
        )
    }
}
