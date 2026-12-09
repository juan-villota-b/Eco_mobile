package com.juanvillota.eco.core

import android.content.Context

data class MetricsSnapshot(
    val counts: Map<String, Int> = emptyMap(),
    val recent: List<String> = emptyList(),
    val visionMs: Float = 0f,
    val eventCount: Int = 0,
)

class MetricsStore(context: Context) {
    private val events = mutableListOf<String>()

    fun record(event: String, data: Map<String, Any?> = emptyMap()) {
        events += event
    }

    fun section(name: String): MetricsSnapshot = MetricsSnapshot()

    fun exportJson(): String = "{}"
    fun exportCsv(): String = ""
}
