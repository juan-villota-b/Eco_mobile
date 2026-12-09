package com.juanvillota.eco.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MetricsStoreTest {
    private val dirs = mutableListOf<File>()

    private fun dir(): File = newTempDir().also { dirs += it }

    @After
    fun tearDown() {
        dirs.forEach { cleanup(it) }
    }

    @Test
    fun recordsAndAggregatesEvents() {
        val store = MetricsStore(File(dir(), "metrics.jsonl"))
        store.record("agent", mapOf("ms" to 120.0, "action" to "time", "source" to "voice", "ok" to true))
        store.record("agent", mapOf("ms" to 80.0, "action" to "inspect_money", "source" to "text", "ok" to true))
        store.record("vision", mapOf("ms" to 40.0, "status" to "single", "denomination" to 20_000))
        store.record("tts", mapOf("ms" to 60.0, "chars" to 30))

        val agent = store.section("agent")
        assertEquals(2, agent.eventCount)
        assertEquals(1, agent.counts["time"])
        assertEquals(1, agent.counts["inspect_money"])
        assertEquals(2, agent.recent.size)

        val vision = store.section("vision")
        assertEquals(1, vision.eventCount)
        assertEquals(40f, vision.visionMs, 0.01f)
        assertEquals(1, vision.counts["20000"])
        assertEquals(1, vision.counts["single"])
    }

    @Test
    fun exportsJsonAndCsv() {
        val store = MetricsStore(File(dir(), "metrics.jsonl"))
        store.record("agent", mapOf("ms" to 10.0, "action" to "help", "source" to "text", "ok" to true))
        val json = store.exportJson()
        assertTrue(json.contains("\"agent\""))
        assertTrue(json.contains("\"events\""))
        val csv = store.exportCsv()
        assertTrue(csv.lines().first().contains("event"))
        assertTrue(csv.contains("agent"))
        assertEquals(1, store.snapshot()["events"])
    }

    @Test
    fun msSurvivesReloadAndAggregates() {
        val path = File(dir(), "metrics.jsonl")
        val store = MetricsStore(path)
        store.record("vision", mapOf("ms" to 33.0, "status" to "single", "denomination" to 10_000))
        store.record("agent", mapOf("ms" to 15.0, "action" to "time", "ok" to true))

        val reloaded = MetricsStore(path)
        assertEquals(1, reloaded.section("agent").eventCount)
        assertEquals(1, reloaded.section("vision").eventCount)
        assertEquals(33f, reloaded.section("vision").visionMs, 0.01f)
        assertEquals(1, reloaded.section("vision").counts["10000"])
    }

    @Test
    fun resetClearsMemoryAndFile() {
        val path = File(dir(), "metrics.jsonl")
        val store = MetricsStore(path)
        store.record("agent", mapOf("ms" to 10.0, "action" to "help", "ok" to true))
        store.reset()
        assertEquals(0, store.section("agent").eventCount)
        assertEquals("", path.readText(Charsets.UTF_8))
        assertEquals(0, store.exportCsv().trim().lines().filter { it.isNotBlank() }.size)
    }

    @Test
    fun corruptLinesAreIgnored() {
        val path = File(dir(), "metrics.jsonl")
        path.writeText("no-json\n{\"event\":\"agent\",\"ts\":1.0,\"ms\":5,\"action\":\"time\"}\n{otra\n", Charsets.UTF_8)
        val store = MetricsStore(path)
        assertEquals(1, store.section("agent").eventCount)
        assertEquals("time", store.section("agent").counts.keys.first())
    }

    @Test
    fun metricsNeverThrowOnUnwritablePath() {
        val store = MetricsStore(File("/proc/no-escribible/metrics.jsonl"))
        store.record("agent", mapOf("ms" to 1.0, "action" to "help"))
        assertEquals(1, store.section("agent").eventCount)
    }
}
