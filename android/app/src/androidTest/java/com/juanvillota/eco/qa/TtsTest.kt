package com.juanvillota.eco.qa

import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.juanvillota.eco.contract.TtsStatus
import com.juanvillota.eco.speech.AndroidTts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifies that the platform TTS engine configured on the device (eSpeak NG on
 * the AOSP emulator) reaches READY with a Spanish-ish voice. Skips when the
 * emulator has no default synthesizer, which would be an environment issue.
 */
@RunWith(AndroidJUnit4::class)
class TtsTest {

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    @Test
    fun platformTtsReachesReady() {
        val synth = Settings.Secure.getString(context.contentResolver, "tts_default_synth")
        Assume.assumeTrue(
            "No hay motor TTS por defecto (tts_default_synth=null); entorno sin voz",
            !synth.isNullOrBlank(),
        )

        val tts = AndroidTts(context)
        instrumentation.runOnMainSync { tts.initialize() }
        try {
            val deadline = SystemClock.elapsedRealtime() + 15_000
            var state = tts.ttsState.value
            while (state.status == TtsStatus.INITIALIZING && SystemClock.elapsedRealtime() < deadline) {
                Thread.sleep(100)
                state = tts.ttsState.value
            }
            Log.i(
                TAG,
                "TTS synth=$synth status=${state.status} language=${state.language} " +
                    "message=${state.message}",
            )
            assertNotEquals("TTS quedó UNAVAILABLE", TtsStatus.UNAVAILABLE, state.status)
            assertNotEquals("TTS quedó en ERROR", TtsStatus.ERROR, state.status)
            assertEquals("TTS no llegó a READY en 15s: ${state.status} ${state.message}", TtsStatus.READY, state.status)
            assertTrueVoiceLanguage(state.language)
        } finally {
            instrumentation.runOnMainSync { tts.shutdown() }
        }
    }

    private fun assertTrueVoiceLanguage(language: String) {
        org.junit.Assert.assertTrue(
            "El motor no reportó idioma (esperaba es-*): '$language'",
            language.startsWith("es"),
        )
    }

    private companion object {
        const val TAG = "EcoQaTts"
    }
}
