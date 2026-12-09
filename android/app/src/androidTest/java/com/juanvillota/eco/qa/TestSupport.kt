package com.juanvillota.eco.qa

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag

/**
 * Shared helpers for the Eco instrumentation suite. They only observe the
 * Compose tree and never touch app internals.
 */

/** All text values currently attached to nodes with [tag], merged or not. */
fun ComposeTestRule.tagTexts(tag: String): List<String> = runCatching {
    onAllNodesWithTag(tag).fetchSemanticsNodes().mapNotNull { node ->
        node.config.getOrNull(SemanticsProperties.Text)
            ?.joinToString("\n") { it.text }
    }
}.getOrDefault(emptyList())

/** Waits until a node with [tag] exists, failing with a readable message. */
fun ComposeTestRule.waitForTag(tag: String, timeoutMs: Long = 30_000) {
    try {
        waitUntil(timeoutMs) {
            runCatching {
                onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        }
    } catch (error: ComposeTimeoutException) {
        throw AssertionError("No apareció el nodo '$tag' en ${timeoutMs}ms", error)
    }
}

/**
 * Waits until the node tagged [tag] contains every one of [parts]
 * (case-insensitive substring match) and returns the matching text.
 */
fun ComposeTestRule.waitForTaggedText(
    tag: String,
    vararg parts: String,
    timeoutMs: Long = 30_000,
): String {
    var last: List<String> = emptyList()
    try {
        waitUntil(timeoutMs) {
            last = tagTexts(tag)
            last.any { text -> parts.all { text.contains(it, ignoreCase = true) } }
        }
    } catch (error: ComposeTimeoutException) {
        throw AssertionError(
            "El nodo '$tag' no contenía ${parts.toList()} en ${timeoutMs}ms. " +
                "Último texto observado: $last",
            error,
        )
    }
    return last.first { text -> parts.all { text.contains(it, ignoreCase = true) } }
}
