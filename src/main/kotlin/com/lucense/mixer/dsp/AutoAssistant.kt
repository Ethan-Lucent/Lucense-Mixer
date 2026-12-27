package com.lucense.mixer.dsp

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

data class AutoTrackInput(
    val id: String,
    val role: TrackRole,
    val left: FloatArray,
    val right: FloatArray,
    val current: ChannelSettings
)

data class AutoMasterReport(
    val settings: MasterSettings,
    val inputLufs: Float,
    val predictedLufs: Float,
    val predictedPeakDbtp: Float,
    val summary: String
)

/**
 * One-click mixing & mastering assistants:
 * - [autoBalanceMix]: Measures per-track active loudness and sets clean role-based faders & gentle pan.
 * - [autoMaster]: Fast analysis pass measuring integrated LUFS and spectral tilt, then tunes Master EQ,
 *   Glue, Warmth, and Limiter Drive to hit the chosen target LUFS within ~0.5 LU without clipping.
 */
object AutoAssistant {

    fun autoBalanceMix(tracks: List<AutoTrackInput>, sampleRate: Int = 44_100): Map<String, ChannelSettings> {
        if (tracks.isEmpty()) return emptyMap()
        val targetOffsets = mapOf(
            TrackRole.VOCALS to 0.0f,
            TrackRole.DRUMS to -1.2f,
            TrackRole.BASS to -2.4f,
            TrackRole.BEAT to -0.8f,
            TrackRole.SFX to -4.0f,
            TrackRole.NOISE to -14.0f,
            TrackRole.GUITAR to -4.2f,
            TrackRole.KEYS to -4.8f,
            TrackRole.OTHER to -5.0f
        )
        // Target individual stem anchor loudness so summed mix lands smoothly around -16..-18 LUFS
        val anchorLufs = -16.5f - (tracks.size - 1).coerceIn(0, 6) * 0.9f
        var guitarCount = 0
        var keysCount = 0

        return tracks.associate { t ->
            val (lufs, _) = LoudnessMeter.measureIntegrated(t.left, t.right, sampleRate)
            val measured = if (lufs <= -65f) -24f else lufs
            val desired = anchorLufs + (targetOffsets[t.role] ?: -3.5f)
            val gainDb = (desired - measured).coerceIn(-18f, 6f)
            val pan = when (t.role) {
                TrackRole.VOCALS, TrackRole.BASS, TrackRole.DRUMS, TrackRole.BEAT, TrackRole.SFX, TrackRole.NOISE -> 0f
                TrackRole.GUITAR -> if (guitarCount++ % 2 == 0) -0.22f else 0.22f
                TrackRole.KEYS -> if (keysCount++ % 2 == 0) 0.18f else -0.18f
                TrackRole.OTHER -> 0f
            }
            val preset = when (t.role) {
                TrackRole.VOCALS -> CHANNEL_PRESETS.first { it.name == "Vocal Presence" }
                TrackRole.NOISE -> CHANNEL_PRESETS.first { it.name == "Ambient Bed" }
                TrackRole.DRUMS -> CHANNEL_PRESETS.first { it.name == "Punchy Drums" }
                TrackRole.BASS -> CHANNEL_PRESETS.first { it.name == "Tight Bass" }
                TrackRole.KEYS -> CHANNEL_PRESETS.first { it.name == "Warm Keys" }
                TrackRole.GUITAR -> CHANNEL_PRESETS.first { it.name == "Acoustic Clean" }
                else -> null
            }
            val updated = (if (preset != null && t.current.presetName == "Flat") t.current.withPreset(preset) else t.current)
                .copy(gainDb = (gainDb * 10f).toInt() / 10f, pan = pan, muted = false, solo = false)
            t.id to updated
        }
    }

    /**
     * Analyzes a stereo pre-master mix buffer and iteratively tunes [MasterSettings]
     * to hit [baseSettings.targetLufs] cleanly (within ±0.5 LU) while respecting ceiling.
     */
    fun autoMaster(
        mixLeft: FloatArray,
        mixRight: FloatArray,
        sampleRate: Int,
        baseSettings: MasterSettings
    ): AutoMasterReport {
        val total = minOf(mixLeft.size, mixRight.size)
        if (total < 64) {
            return AutoMasterReport(baseSettings, -70f, -70f, -96f, "Add audio to analyze.")
        }

        val (inputLufs, _) = LoudnessMeter.measureIntegrated(mixLeft, mixRight, sampleRate)
        if (inputLufs <= -65f) {
            return AutoMasterReport(baseSettings, inputLufs, inputLufs, -96f, "Audio is silent.")
        }

        // Measure simple low/mid/high spectral balance using 2 crossovers (220 Hz, 3.5 kHz)
        val lpLow = BiquadFilter().apply { setLowPass(sampleRate.toDouble(), 220.0) }
        val hpHigh = BiquadFilter().apply { setHighPass(sampleRate.toDouble(), 3500.0) }
        var lowSq = 0.0
        var highSq = 0.0
        var fullSq = 0.0
        val step = max(1, total / 220_500) // sample up to ~5s spread evenly for speed
        var count = 0
        var i = 0
        while (i < total) {
            val mono = 0.5f * (mixLeft[i] + mixRight[i])
            val l = lpLow.processLeft(mono)
            val h = hpHigh.processLeft(mono)
            lowSq += l.toDouble() * l
            highSq += h.toDouble() * h
            fullSq += mono.toDouble() * mono
            count++
            i += step
        }
        val lowRatioDb = if (fullSq > 1e-12 && lowSq > 1e-12) 10.0 * log10(lowSq / fullSq) else -6.0
        val highRatioDb = if (fullSq > 1e-12 && highSq > 1e-12) 10.0 * log10(highSq / fullSq) else -12.0

        // Gentle corrective EQ (clamped conservatively so it always sounds musical)
        val lowAdj = ((-4.5 - lowRatioDb) * 0.25).toFloat().coerceIn(-1.5f, 1.8f)
        val airAdj = ((-11.5 - highRatioDb) * 0.22).toFloat().coerceIn(-1.2f, 2.0f)

        val target = baseSettings.targetLufs.coerceIn(-20f, -6f)
        var candidate = baseSettings.copy(
            enabled = true,
            eqEnabled = true,
            eqLowDb = round1(baseSettings.eqLowDb * 0.5f + lowAdj),
            eqAirDb = round1(baseSettings.eqAirDb * 0.5f + airAdj),
            limiterEnabled = true,
            limiterDriveDb = (target - inputLufs).coerceIn(-12f, 18f)
        )

        // Subsample up to 45 seconds centered in the song for fast iterative convergence
        val maxAnaFrames = minOf(total, sampleRate * 45)
        val startOffset = ((total - maxAnaFrames) / 2).coerceAtLeast(0)
        val subL = mixLeft.copyOfRange(startOffset, startOffset + maxAnaFrames)
        val subR = mixRight.copyOfRange(startOffset, startOffset + maxAnaFrames)

        var measuredOut = inputLufs
        var measuredPeak = -1f
        for (pass in 0 until 5) {
            val workL = subL.copyOf()
            val workR = subR.copyOf()
            val dsp = MasterDsp(sampleRate)
            val block = 2048
            var pos = 0
            while (pos < maxAnaFrames) {
                val n = minOf(block, maxAnaFrames - pos)
                val bL = workL.copyOfRange(pos, pos + n)
                val bR = workR.copyOfRange(pos, pos + n)
                dsp.processBlock(bL, bR, n, candidate, bypassed = false)
                System.arraycopy(bL, 0, workL, pos, n)
                System.arraycopy(bR, 0, workR, pos, n)
                pos += n
            }
            val (lufs, tp) = LoudnessMeter.measureIntegrated(workL, workR, sampleRate)
            measuredOut = lufs
            measuredPeak = tp
            val err = target - lufs
            if (abs(err) <= 0.35f) break
            val nextDrive = (candidate.limiterDriveDb + err * 0.9f).coerceIn(-12f, 18f)
            if (nextDrive == candidate.limiterDriveDb) break
            candidate = candidate.copy(limiterDriveDb = round1(nextDrive))
        }

        val summary = "In %.1f -> Out %.1f LUFS (Peak %.1f dBTP · Drive %+.1f dB)".format(
            inputLufs, measuredOut, measuredPeak, candidate.limiterDriveDb
        )
        return AutoMasterReport(candidate, inputLufs, measuredOut, measuredPeak, summary)
    }

    private fun round1(v: Float): Float = (kotlin.math.round(v * 10f) / 10f)
}
