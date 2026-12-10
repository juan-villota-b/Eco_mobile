package com.juanvillota.eco.speech

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/** Default capture rate shared with the ASR engine. */
const val AUDIO_SAMPLE_RATE = 16_000

/**
 * Second-order Butterworth high-pass biquad (RBJ cookbook).
 *
 * Removes DC offset, handling rumble and low-frequency room noise before the
 * audio reaches the ASR engine. The filter keeps its state across frames, so callers must
 * feed contiguous 16-bit PCM frames and call [reset] at the start of every
 * capture session.
 *
 * This class is pure Kotlin on purpose: it is unit-tested on the JVM without
 * an Android runtime.
 */
class BiquadHighPass(
    sampleRate: Int = AUDIO_SAMPLE_RATE,
    cutoffHz: Double = 100.0,
    q: Double = 0.707,
) {
    private val b0: Float
    private val b1: Float
    private val b2: Float
    private val a1: Float
    private val a2: Float

    private var z1 = 0f
    private var z2 = 0f

    init {
        require(sampleRate > 0) { "sampleRate must be positive" }
        require(cutoffHz > 0.0 && cutoffHz < sampleRate / 2.0) { "cutoff out of range" }
        require(q > 0.0) { "q must be positive" }

        val w0 = 2.0 * PI * cutoffHz / sampleRate
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2.0 * q)
        val a0 = 1.0 + alpha
        val gain = (1.0 + cosW0) / 2.0

        b0 = (gain / a0).toFloat()
        b1 = (-(1.0 + cosW0) / a0).toFloat()
        b2 = b0
        a1 = (-2.0 * cosW0 / a0).toFloat()
        a2 = ((1.0 - alpha) / a0).toFloat()
    }

    /** Clears the delay line so a new session starts from silence. */
    fun reset() {
        z1 = 0f
        z2 = 0f
    }

    /**
     * Filters [length] samples of [frame] in place. No allocation happens inside
     * the loop.
     */
    fun process(frame: ShortArray, length: Int = frame.size) {
        val count = length.coerceAtMost(frame.size)
        if (count <= 0) return
        var state1 = z1
        var state2 = z2
        for (index in 0 until count) {
            val input = frame[index].toFloat()
            val output = b0 * input + state1
            state1 = b1 * input - a1 * output + state2
            state2 = b2 * input - a2 * output
            frame[index] = output.toInt().coerceIn(MIN_PCM, MAX_PCM).toShort()
        }
        z1 = state1
        z2 = state2
    }

    private companion object {
        const val MIN_PCM = -32_768
        const val MAX_PCM = 32_767
    }
}

/**
 * Adaptive noise gate with hysteresis.
 *
 * The first [calibrationMillis] of audio are never gated: their frame energies
 * become the initial noise floor (25th percentile, capped), so the first words
 * of a session are not swallowed and speech captured during calibration cannot
 * become an immovable threshold.
 * Afterwards the gate opens as soon as a frame is [openRatio] times louder than
 * the floor or above [loudOverrideRms], and stays open until the input has been
 * below [closeRatio] times the floor for [holdMillis]. While closed the frame is
 * filled with zeros, which keeps the ASR engine from decoding background chatter.
 *
 * The floor only adapts while the gate is closed, so speech cannot drag the
 * threshold up. This class is pure Kotlin and JVM-testable.
 */
class AdaptiveNoiseGate(
    private val sampleRate: Int = AUDIO_SAMPLE_RATE,
    calibrationMillis: Int = 250,
    holdMillis: Int = 200,
    private val openRatio: Double = 3.0,
    private val closeRatio: Double = 1.7,
    private val minFloorRms: Double = 8.0,
    private val maxFloorRms: Double = 600.0,
    private val loudOverrideRms: Double = 1_600.0,
) {
    private val calibrationSamples = sampleRate * calibrationMillis / 1000
    private val holdSamples = sampleRate * holdMillis / 1000
    private val calibrationFrames = FloatArray(MAX_CALIBRATION_FRAMES)

    init {
        require(maxFloorRms >= minFloorRms) { "maxFloorRms must be >= minFloorRms" }
        require(loudOverrideRms > 0.0) { "loudOverrideRms must be positive" }
    }

    private var calibrationRemaining = calibrationSamples
    private var calibrationFrameCount = 0
    private var floorRms = minFloorRms
    private var holdRemaining = holdSamples

    /** True while audio is passed through; false while frames are zeroed. */
    var isOpen: Boolean = true
        private set

    /** Clears calibration and gate state for a new capture session. */
    fun reset() {
        calibrationRemaining = calibrationSamples
        calibrationFrameCount = 0
        floorRms = minFloorRms
        holdRemaining = holdSamples
        isOpen = true
    }

    /**
     * Gates [length] samples of [frame] in place and reports whether the frame
     * was passed through.
     */
    fun process(frame: ShortArray, length: Int = frame.size): Boolean {
        val count = length.coerceAtMost(frame.size)
        if (count <= 0) return isOpen

        val rms = rmsOf(frame, count)

        if (calibrationRemaining > 0) {
            if (calibrationFrameCount < calibrationFrames.size) {
                calibrationFrames[calibrationFrameCount++] = rms.toFloat()
            }
            calibrationRemaining -= count
            if (calibrationRemaining <= 0) {
                // A push-to-talk session can start while the user is already
                // talking. The 25th percentile ignores the loudest part of the
                // window, and the cap keeps a contaminated window from
                // becoming an immovable threshold.
                floorRms = calibrationFloor()
                isOpen = true
                holdRemaining = holdSamples
            }
            return true
        }

        val openThreshold = floorRms * openRatio
        val closeThreshold = floorRms * closeRatio

        if (rms >= openThreshold || rms >= loudOverrideRms) {
            isOpen = true
            holdRemaining = holdSamples
        } else if (isOpen && rms <= closeThreshold) {
            holdRemaining -= count
            if (holdRemaining <= 0) {
                isOpen = false
                holdRemaining = 0
            }
        }

        if (!isOpen) {
            // Track slow changes in the background level while muted. The time
            // constant is ~2 s, long enough not to chase short blips.
            val alpha = (count.toDouble() / (sampleRate * 2.0)).coerceIn(0.0, 0.5)
            floorRms += (rms - floorRms) * alpha
            frame.fill(0, 0, count)
            return false
        }
        return true
    }

    private fun calibrationFloor(): Double {
        if (calibrationFrameCount <= 0) return minFloorRms
        val values = calibrationFrames.copyOf(calibrationFrameCount)
        values.sort()
        val index = ((values.size - 1) * 0.25).toInt().coerceIn(0, values.lastIndex)
        return values[index].toDouble().coerceIn(minFloorRms, maxFloorRms)
    }

    private fun rmsOf(frame: ShortArray, count: Int): Double {
        var sum = 0.0
        for (index in 0 until count) {
            val value = frame[index].toDouble()
            sum += value * value
        }
        return sqrt(sum / count)
    }

    private companion object {
        const val MAX_CALIBRATION_FRAMES = 32
    }
}

/**
 * Maps short-term RMS to a smoothed 0..1 level for the talk-button waveform.
 *
 * The mapping is logarithmic over [floorDb]..0 dBFS, so quiet speech still
 * moves the indicator. Values are computed from the high-passed frame before
 * the gate, because the UI should show that the microphone hears something even
 * when background noise is muted for the recognizer.
 */
class LevelMeter(
    private val floorDb: Float = -60f,
    private val smoothing: Float = 0.35f,
) {
    private var smoothed = 0f

    fun reset() {
        smoothed = 0f
    }

    fun update(frame: ShortArray, length: Int = frame.size): Float {
        val count = length.coerceAtMost(frame.size)
        if (count <= 0) return smoothed

        var sum = 0.0
        for (index in 0 until count) {
            val value = frame[index].toDouble()
            sum += value * value
        }
        val rms = sqrt(sum / count)
        val target = if (rms <= 0.0) {
            0f
        } else {
            val db = (20.0 * log10(rms / PCM_FULL_SCALE)).toFloat()
            ((db - floorDb) / -floorDb).coerceIn(0f, 1f)
        }
        smoothed += (target - smoothed) * smoothing
        return smoothed
    }

    private companion object {
        const val PCM_FULL_SCALE = 32_768.0
    }
}

/**
 * Capture pipeline applied before ASR: high-pass, level metering and an
 * adaptive noise gate. One instance belongs to one capture session; [reset] is
 * available for reuse.
 */
class AudioFilters(sampleRate: Int = AUDIO_SAMPLE_RATE) {
    private val highPass = BiquadHighPass(sampleRate)
    private val gate = AdaptiveNoiseGate(sampleRate)
    private val meter = LevelMeter()

    /** True while the gate passes audio through. */
    val gateOpen: Boolean get() = gate.isOpen

    fun reset() {
        highPass.reset()
        gate.reset()
        meter.reset()
    }

    /**
     * Filters [frame] in place and returns the smoothed input level (0..1).
     * The level is measured after the high-pass and before the gate.
     */
    fun process(frame: ShortArray, length: Int = frame.size): Float {
        highPass.process(frame, length)
        val level = meter.update(frame, length)
        gate.process(frame, length)
        return level
    }
}
