package com.juanvillota.eco.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One executed tool call, shown by the Advanced screen inspector. */
data class ToolTrace(
    val tool: String,
    val input: String,
    val output: String,
    val confidence: Float?,
    val route: String,
    val arguments: Map<String, String> = emptyMap(),
    val at: Long = System.currentTimeMillis(),
)

/** In-memory ring of the latest tool calls. Never persisted. */
object ToolTraceStore {
    private const val LIMIT = 60
    private val _traces = MutableStateFlow<List<ToolTrace>>(emptyList())
    val traces: StateFlow<List<ToolTrace>> = _traces.asStateFlow()

    fun record(trace: ToolTrace) {
        _traces.value = (listOf(trace) + _traces.value).take(LIMIT)
    }

    fun clear() {
        _traces.value = emptyList()
    }
}
