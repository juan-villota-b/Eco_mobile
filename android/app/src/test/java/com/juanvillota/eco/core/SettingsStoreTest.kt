package com.juanvillota.eco.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsStoreTest {
    private val dirs = mutableListOf<File>()

    private fun dir(): File = newTempDir().also { dirs += it }

    @After
    fun tearDown() {
        dirs.forEach { cleanup(it) }
    }

    @Test
    fun defaultsAreValid() {
        val store = SettingsStore(File(dir(), "settings.json"))
        val values = store.snapshot()
        assertEquals(0.90f, values.confidenceThreshold, 0.0001f)
        assertEquals(0.55f, values.candidateThreshold, 0.0001f)
        assertEquals(4, values.cameraFps)
        assertEquals("dark", values.theme)
        assertEquals(1.0f, values.textScale, 0.0001f)
        assertEquals(4, store.effectiveFps())
        assertEquals("moonshine", values.asrModel)
    }

    @Test
    fun acceptsValidUpdates() {
        val store = SettingsStore(File(dir(), "settings.json"))
        val updated = store.update { it.copy(confidenceThreshold = 0.93f, cameraFps = 6) }
        assertEquals(0.93f, updated.confidenceThreshold, 0.0001f)
        assertEquals(6, updated.cameraFps)
        assertEquals(0.93f, store.settings.value.confidenceThreshold, 0.0001f)
    }

    @Test
    fun rejectsOutOfRangeThresholdAndInvalidFps() {
        val store = SettingsStore(File(dir(), "settings.json"))
        assertThrows(IllegalArgumentException::class.java) {
            store.update { it.copy(confidenceThreshold = 1.5f) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.update { it.copy(confidenceThreshold = 0.40f) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.update { it.copy(cameraFps = 7) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.update { it.copy(theme = "sepia") }
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.update { it.copy(textScale = 1.2f) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.update { it.copy(asrModel = "whisper") }
        }
    }

    @Test
    fun loweringThresholdPullsCandidateDown() {
        val store = SettingsStore(File(dir(), "settings.json"))
        val updated = store.update { it.copy(confidenceThreshold = 0.50f) }
        assertEquals(0.50f, updated.confidenceThreshold, 0.0001f)
        assertTrue(updated.candidateThreshold < updated.confidenceThreshold)
        assertTrue(updated.candidateThreshold >= 0.30f)
    }

    @Test
    fun candidateMustStayBelowThreshold() {
        val store = SettingsStore(File(dir(), "settings.json"))
        assertThrows(IllegalArgumentException::class.java) {
            store.update { it.copy(candidateThreshold = 0.95f) }
        }
    }

    @Test
    fun lowPowerForcesTwoFps() {
        val store = SettingsStore(File(dir(), "settings.json"))
        store.update { it.copy(lowPower = true, cameraFps = 8) }
        assertEquals(2, store.effectiveFps())
        assertEquals(2, store.snapshot().effectiveFps)
    }

    @Test
    fun persistsAcrossInstances() {
        val path = File(dir(), "settings.json")
        val store = SettingsStore(path)
        store.update { it.copy(lowPower = true, theme = "light", textScale = 1.3f, cameraFps = 8, asrModel = "vosk") }
        val reloaded = SettingsStore(path)
        assertTrue(reloaded.snapshot().lowPower)
        assertEquals("light", reloaded.snapshot().theme)
        assertEquals(1.3f, reloaded.snapshot().textScale, 0.0001f)
        assertEquals(8, reloaded.snapshot().cameraFps)
        assertEquals("vosk", reloaded.snapshot().asrModel)
    }

    @Test
    fun resetRestoresDefaults() {
        val store = SettingsStore(File(dir(), "settings.json"))
        store.update { it.copy(theme = "light") }
        val defaults = store.reset()
        assertEquals("dark", defaults.theme)
        assertEquals(0.90f, store.snapshot().confidenceThreshold, 0.0001f)
    }

    @Test
    fun corruptFileFallsBackToDefaults() {
        val path = File(dir(), "settings.json")
        path.writeText("{no es json", Charsets.UTF_8)
        val store = SettingsStore(path)
        assertEquals(0.90f, store.snapshot().confidenceThreshold, 0.0001f)
    }
}
