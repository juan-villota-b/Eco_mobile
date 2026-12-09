package com.juanvillota.eco.speech

import java.util.Random
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests for the capture filters. No microphone, emulator or Android
 * runtime is involved: every class under test is pure Kotlin.
 */
class AudioFiltersTest {

    private val sampleRate = AUDIO_SAMPLE_RATE
    private val frameSize = 320 // 20 ms at 16 kHz

    @Test
    fun highPass_removesDcOffset() {
        val input = ShortArray(sampleRate) { 8_000.toShort() }
        val output = filterSignal(input, BiquadHighPass(sampleRate))
        val tailRms = rms(output, sampleRate / 2, sampleRate)

        assertTrue("DC should decay to near zero, RMS=$tailRms", tailRms < 10.0)
    }

    @Test
    fun highPass_attenuatesMainsHum() {
        for (frequency in listOf(50.0, 60.0)) {
            val input = sineWave(sampleRate, amplitude = 8_000, frequency = frequency)
            val output = filterSignal(input, BiquadHighPass(sampleRate))
            val inputRms = rms(input, sampleRate / 2, sampleRate)
            val outputRms = rms(output, sampleRate / 2, sampleRate)
            val ratio = outputRms / inputRms

            assertTrue(
                "$frequency Hz should be attenuated strongly, ratio=$ratio",
                ratio < 0.4,
            )
        }
    }

    @Test
    fun highPass_preservesSpeechBand() {
        val input = sineWave(sampleRate, amplitude = 8_000, frequency = 1_000.0)
        val output = filterSignal(input, BiquadHighPass(sampleRate))
        val inputRms = rms(input, sampleRate / 2, sampleRate)
        val outputRms = rms(output, sampleRate / 2, sampleRate)
        val ratio = outputRms / inputRms

        assertTrue("1 kHz should pass, ratio=$ratio", ratio > 0.9)
    }

    @Test
    fun gate_mutesBackgroundNoiseAfterCalibration() {
        val filters = AudioFilters(sampleRate)

        // Calibrate and let the gate settle on the background noise.
        feed(filters, noiseFrames(count = 32, amplitude = 300))

        var inputEnergy = 0.0
        var outputEnergy = 0.0
        val random = Random(11L)
        repeat(50) {
            val frame = noiseFrame(random, amplitude = 300)
            inputEnergy += energy(frame, frame.size)
            filters.process(frame, frame.size)
            outputEnergy += energy(frame, frame.size)
        }

        assertFalse("Gate should close on background noise", filters.gateOpen)
        assertTrue(
            "Background should be muted, in=$inputEnergy out=$outputEnergy",
            outputEnergy < inputEnergy * 0.05,
        )
    }

    @Test
    fun gate_opensForSpeechLevelToneAndPreservesIt() {
        val filters = AudioFilters(sampleRate)
        feed(filters, noiseFrames(count = 14, amplitude = 300))

        var inputEnergy = 0.0
        var outputEnergy = 0.0
        repeat(50) {
            val frame = sineWave(frameSize, amplitude = 6_000, frequency = 300.0)
            inputEnergy += energy(frame, frame.size)
            filters.process(frame, frame.size)
            outputEnergy += energy(frame, frame.size)
        }

        assertTrue("Speech-level tone should open the gate", filters.gateOpen)
        assertTrue(
            "Open gate should preserve the tone, in=$inputEnergy out=$outputEnergy",
            outputEnergy > inputEnergy * 0.8,
        )
    }

    @Test
    fun gate_recoversWhenCalibrationCaughtSpeech() {
        val filters = AudioFilters(sampleRate)
        // Push-to-talk: the user pressed the button and started talking
        // immediately, so the whole calibration window is speech-level.
        feed(filters, List(14) { sineWave(frameSize, amplitude = 6_000, frequency = 300.0) })

        var inputEnergy = 0.0
        var outputEnergy = 0.0
        repeat(50) {
            val frame = sineWave(frameSize, amplitude = 6_000, frequency = 300.0)
            inputEnergy += energy(frame, frame.size)
            filters.process(frame, frame.size)
            outputEnergy += energy(frame, frame.size)
        }

        assertTrue("Speech caught during calibration must still open the gate", filters.gateOpen)
        assertTrue(
            "Speech must not be muted, in=$inputEnergy out=$outputEnergy",
            outputEnergy > inputEnergy * 0.8,
        )
    }

    @Test
    fun gate_closesAfterHoldWhenSpeechStops() {
        val filters = AudioFilters(sampleRate)
        feed(filters, noiseFrames(count = 14, amplitude = 300))
        feed(filters, listOf(sineWave(frameSize, amplitude = 9_000, frequency = 300.0)))
        assertTrue("Tone must open the gate", filters.gateOpen)

        // 300 ms of quiet: longer than the 200 ms hold.
        feed(filters, List(15) { ShortArray(frameSize) })

        assertFalse("Gate should close after the hold time", filters.gateOpen)
    }

    @Test
    fun level_isZeroForSilence() {
        val filters = AudioFilters(sampleRate)
        val silence = ShortArray(frameSize)
        var level = 1f
        repeat(25) { level = filters.process(silence, silence.size) }

        assertEquals(0f, level, 1e-4f)
    }

    @Test
    fun level_isHighForLoudTone() {
        val filters = AudioFilters(sampleRate)
        var level = 0f
        repeat(50) {
            val frame = sineWave(frameSize, amplitude = 12_000, frequency = 300.0)
            level = filters.process(frame, frame.size)
        }

        assertTrue("Loud tone should exceed 0.5, level=$level", level > 0.5f)
        assertTrue("Level must stay in 0..1, level=$level", level <= 1f)
    }

    @Test
    fun level_isMonotonicWithAmplitude() {
        val amplitudes = listOf(500, 2_000, 8_000, 20_000)
        val levels = amplitudes.map { amplitude ->
            val filters = AudioFilters(sampleRate)
            var level = 0f
            repeat(60) {
                val frame = sineWave(frameSize, amplitude, frequency = 300.0)
                level = filters.process(frame, frame.size)
            }
            level
        }

        for (index in 1 until levels.size) {
            assertTrue(
                "Level must grow with amplitude: ${levels[index - 1]} -> ${levels[index]}",
                levels[index] > levels[index - 1],
            )
        }
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private fun feed(filters: AudioFilters, frames: List<ShortArray>) {
        frames.forEach { frame ->
            filters.process(frame, frame.size)
        }
    }

    /** Filters a whole signal in 20 ms chunks while keeping the filter state. */
    private fun filterSignal(input: ShortArray, filter: BiquadHighPass): ShortArray {
        val output = input.copyOf()
        val scratch = ShortArray(frameSize)
        var offset = 0
        while (offset < output.size) {
            val count = min(frameSize, output.size - offset)
            output.copyInto(scratch, destinationOffset = 0, startIndex = offset, endIndex = offset + count)
            filter.process(scratch, count)
            scratch.copyInto(output, destinationOffset = offset, startIndex = 0, endIndex = count)
            offset += count
        }
        return output
    }

    private fun sineWave(
        samples: Int,
        amplitude: Int,
        frequency: Double,
    ): ShortArray = ShortArray(samples) { index ->
        (amplitude * sin(2.0 * PI * frequency * index / sampleRate))
            .roundToInt()
            .coerceIn(-32_768, 32_767)
            .toShort()
    }

    private fun noiseFrames(count: Int, amplitude: Int): List<ShortArray> {
        val random = Random(7L)
        return List(count) { noiseFrame(random, amplitude, frameSize) }
    }

    private fun noiseFrame(
        random: Random,
        amplitude: Int,
        samples: Int = frameSize,
    ): ShortArray = ShortArray(samples) {
        (random.nextInt(2 * amplitude + 1) - amplitude).toShort()
    }

    private fun energy(frame: ShortArray, length: Int): Double {
        var sum = 0.0
        for (index in 0 until length) {
            val value = frame[index].toDouble()
            sum += value * value
        }
        return sum
    }

    private fun rms(signal: ShortArray, from: Int, to: Int): Double {
        var sum = 0.0
        for (index in from until to) {
            val value = signal[index].toDouble()
            sum += value * value
        }
        return sqrt(sum / (to - from).coerceAtLeast(1))
    }
}
