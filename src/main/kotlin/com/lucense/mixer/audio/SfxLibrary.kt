package com.lucense.mixer.audio

import com.lucense.mixer.dsp.BiquadFilter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

enum class SfxCategory(val label: String) {
    TRANSITION("Transitions"),
    NOISE("Ambient & Noises"),
    VOICE_SFX("Voice & Utility")
}

data class SfxPreset(
    val id: String,
    val name: String,
    val category: SfxCategory,
    val defaultDurationSec: Double,
    val colorHex: Long,
    val description: String
)

val SFX_PRESETS: List<SfxPreset> = listOf(
    // Transitions (6)
    SfxPreset("whoosh", "Cinematic Whoosh", SfxCategory.TRANSITION, 1.4, 0xFF38BDF8, "Stereo-panned resonant bandpass sweep for crisp cuts"),
    SfxPreset("riser", "Reverse Riser", SfxCategory.TRANSITION, 2.2, 0xFF60A5FA, "Rising filtered noise & harmonic tension swell"),
    SfxPreset("tape_stop", "Tape Stop", SfxCategory.TRANSITION, 0.9, 0xFFF97316, "Pitch-dropping vinyl/tape deceleration effect"),
    SfxPreset("glitch_zap", "Glitch Zap", SfxCategory.TRANSITION, 0.45, 0xFFA855F7, "Bitcrushed FM digital transition burst"),
    SfxPreset("sub_boom", "Sub Impact Boom", SfxCategory.TRANSITION, 1.6, 0xFFE11D48, "110→32 Hz punchy drop with airy impact transient"),
    SfxPreset("chime", "Broadcast Chime", SfxCategory.TRANSITION, 1.2, 0xFF2DD4BF, "Warm FM bell triad for segments & intros"),

    // Ambient & Noises (6)
    SfxPreset("vinyl_crackle", "Warm Vinyl Crackle", SfxCategory.NOISE, 8.0, 0xFFD97706, "Cozy lo-fi pink floor with subtle dust pops"),
    SfxPreset("soft_rain", "Soft Rain", SfxCategory.NOISE, 8.0, 0xFF64748B, "Stereo sculpted rain bed with gentle droplets"),
    SfxPreset("room_tone", "Studio Room Tone", SfxCategory.NOISE, 6.0, 0xFF94A3B8, "Subtle -36 dBFS air to bridge voice cuts seamlessly"),
    SfxPreset("tape_hiss", "Lo-Fi Tape Hiss", SfxCategory.NOISE, 6.0, 0xFF78716C, "Gentle analog high-shelf cassette hiss"),
    SfxPreset("wind_ambience", "Wind Ambience", SfxCategory.NOISE, 8.0, 0xFF38BDF8, "Slow LFO-modulated stereo breeze"),
    SfxPreset("radio_static", "Radio Static Burst", SfxCategory.NOISE, 0.8, 0xFF9CA3AF, "Crisp walkie-talkie squelch & crackle"),

    // Voice & Utility (4)
    SfxPreset("censor_beep", "Censor Beep (1 kHz)", SfxCategory.VOICE_SFX, 0.55, 0xFFEF4444, "Clean broadcast 1 kHz tone with smooth ramps"),
    SfxPreset("camera_shutter", "Camera Shutter", SfxCategory.VOICE_SFX, 0.35, 0xFFF59E0B, "Dual mechanical click transient for freeze frames"),
    SfxPreset("pop_accent", "Pop Accent", SfxCategory.VOICE_SFX, 0.25, 0xFF10B981, "Snappy pitched pop for callouts and jump cuts"),
    SfxPreset("heartbeat", "Dramatic Heartbeat", SfxCategory.VOICE_SFX, 3.2, 0xFFF43F5E, "Low-passed lub-dub tension pulses")
)

/**
 * Deterministic procedural sound-effect and ambient-noise synthesizer.
 * Lets users preview and stitch studio-ready SFX directly onto timeline lanes offline.
 */
object SfxLibrary {
    fun findPreset(id: String): SfxPreset? = SFX_PRESETS.firstOrNull { it.id == id }

    fun synthesize(
        presetId: String,
        sampleRate: Int = 44_100,
        durationSec: Double? = null
    ): DecodedAudio {
        val preset = findPreset(presetId) ?: SFX_PRESETS.first()
        val dur = (durationSec ?: preset.defaultDurationSec).coerceIn(0.1, 60.0)
        val frames = (dur * sampleRate).toInt().coerceAtLeast(128)
        val left = FloatArray(frames)
        val right = FloatArray(frames)
        val rng = Random(preset.id.hashCode())
        val sr = sampleRate.toDouble()

        when (preset.id) {
            "whoosh" -> synthWhoosh(left, right, sr, rng)
            "riser" -> synthRiser(left, right, sr, rng)
            "tape_stop" -> synthTapeStop(left, right, sr, rng)
            "glitch_zap" -> synthGlitchZap(left, right, sr, rng)
            "sub_boom" -> synthSubBoom(left, right, sr, rng)
            "chime" -> synthChime(left, right, sr)
            "vinyl_crackle" -> synthVinylCrackle(left, right, sr, rng)
            "soft_rain" -> synthSoftRain(left, right, sr, rng)
            "room_tone" -> synthRoomTone(left, right, sr, rng)
            "tape_hiss" -> synthTapeHiss(left, right, sr, rng)
            "wind_ambience" -> synthWind(left, right, sr, rng)
            "radio_static" -> synthRadioStatic(left, right, sr, rng)
            "censor_beep" -> synthCensorBeep(left, right, sr)
            "camera_shutter" -> synthCameraShutter(left, right, sr, rng)
            "pop_accent" -> synthPopAccent(left, right, sr)
            "heartbeat" -> synthHeartbeat(left, right, sr)
        }

        // Guarantee finite samples and safe peak ceiling
        val targetPeak = if (preset.id == "room_tone") 0.03f else if (preset.id == "tape_hiss") 0.14f else 0.84f
        var maxPk = 1e-6f
        for (i in 0 until frames) {
            val l = if (left[i].isFinite()) left[i] else 0f
            val r = if (right[i].isFinite()) right[i] else 0f
            left[i] = l
            right[i] = r
            val pk = maxOf(abs(l), abs(r))
            if (pk > maxPk) maxPk = pk
        }
        val gain = (targetPeak / maxPk).coerceAtMost(if (preset.id == "room_tone") 1.5f else 6f)
        for (i in 0 until frames) {
            left[i] = (left[i] * gain).coerceIn(-0.95f, 0.95f)
            right[i] = (right[i] * gain).coerceIn(-0.95f, 0.95f)
        }

        // Gentle click-free edge ramps (6 ms)
        val ramp = minOf((0.006 * sr).toInt().coerceAtLeast(1), frames / 4)
        for (i in 0 until ramp) {
            val w = i.toFloat() / ramp
            left[i] *= w; right[i] *= w
            left[frames - 1 - i] *= w; right[frames - 1 - i] *= w
        }

        return DecodedAudio(
            sampleRate = sampleRate,
            left = left,
            right = right,
            waveformPeaks = AudioFileIo.buildWaveformPeaks(left, right),
            sourceLabel = "Built-in ${preset.category.label}"
        )
    }

    private fun synthWhoosh(l: FloatArray, r: FloatArray, sr: Double, rng: Random) {
        val bp = BiquadFilter()
        val n = l.size
        for (i in 0 until n) {
            val u = i.toDouble() / (n - 1).coerceAtLeast(1)
            val env = sin(u * PI).pow(1.6)
            if (i % 64 == 0) {
                val fc = 180.0 * (22.0).pow(sin(u * PI * 0.92).coerceIn(0.0, 1.0))
                bp.setBandPass(sr, fc.coerceIn(120.0, sr * 0.42), 1.6)
            }
            val nL = rng.nextDouble() * 2.0 - 1.0
            val nR = rng.nextDouble() * 2.0 - 1.0
            val pan = (u * 2.0 - 1.0) * 0.65
            val gL = cos((pan + 1.0) * 0.25 * PI)
            val gR = sin((pan + 1.0) * 0.25 * PI)
            l[i] = (bp.processLeft(nL.toFloat()) * env * gL * 1.6).toFloat()
            r[i] = (bp.processRight(nR.toFloat()) * env * gR * 1.6).toFloat()
        }
    }

    private fun synthRiser(l: FloatArray, r: FloatArray, sr: Double, rng: Random) {
        val bp = BiquadFilter()
        var phase = 0.0
        var phase2 = 0.0
        val n = l.size
        for (i in 0 until n) {
            val u = i.toDouble() / (n - 1).coerceAtLeast(1)
            val env = u.pow(2.1) * (1.0 - exp(-(1.0 - u) * 30.0))
            if (i % 64 == 0) {
                val fc = 220.0 * (28.0).pow(u)
                bp.setBandPass(sr, fc.coerceIn(160.0, sr * 0.44), 2.2)
            }
            val f = 110.0 * (6.0).pow(u)
            phase += f / sr
            phase2 += (f * 1.503) / sr
            val tone = (sin(2.0 * PI * phase) + 0.55 * sin(2.0 * PI * phase2)) * 0.28
            val noiseL = bp.processLeft((rng.nextDouble() * 2.0 - 1.0).toFloat())
            val noiseR = bp.processRight((rng.nextDouble() * 2.0 - 1.0).toFloat())
            l[i] = ((noiseL * 0.85 + tone) * env).toFloat()
            r[i] = ((noiseR * 0.85 + tone * 0.95) * env).toFloat()
        }
    }

    private fun synthTapeStop(l: FloatArray, r: FloatArray, sr: Double, rng: Random) {
        var phase = 0.0
        var lp = 0.0
        val n = l.size
        for (i in 0 until n) {
            val u = i.toDouble() / (n - 1).coerceAtLeast(1)
            val pitchMult = (1.0 - u).pow(1.9).coerceAtLeast(0.02)
            val freq = 310.0 * pitchMult
            phase += freq / sr
            val fFrac = phase - phase.toInt()
            val raw = 0.45 * sin(2.0 * PI * phase) +
                0.35 * sin(2.0 * PI * phase * 1.498) +
                0.25 * (fFrac * 2.0 - 1.0) +
                0.08 * (rng.nextDouble() * 2.0 - 1.0)
            val alpha = (0.04 + 0.35 * pitchMult)
            lp += alpha * (raw - lp)
            val env = (1.0 - u.pow(3.2)).coerceAtLeast(0.0)
            val s = (tanh(lp * 1.4) * env).toFloat()
            l[i] = s
            r[i] = s * (0.96f + 0.04f * sin(u * 12.0).toFloat())
        }
    }

    private fun synthGlitchZap(l: FloatArray, r: FloatArray, sr: Double, rng: Random) {
        var phase = 0.0
        var modPhase = 0.0
        var holdL = 0f
        var holdR = 0f
        val n = l.size
        for (i in 0 until n) {
            val u = i.toDouble() / (n - 1).coerceAtLeast(1)
            val env = exp(-u * 4.2) * (if (u > 0.32 && u < 0.42) 0.15 else 1.0)
            val modFreq = 180.0 + 1900.0 * (1.0 - u)
            modPhase += modFreq / sr
            val carrier = 85.0 + 2600.0 * exp(-u * 5.0) + sin(2.0 * PI * modPhase) * 650.0
            phase += carrier / sr
            if (i % (4 + (u * 14).toInt()) == 0) {
                val raw = tanh(sin(2.0 * PI * phase) * 2.1 + (rng.nextDouble() * 2.0 - 1.0) * 0.28)
                val q = 6.0
                holdL = (kotlin.math.round(raw * q) / q * env).toFloat()
                holdR = (kotlin.math.round(raw * 0.92 * q) / q * env).toFloat()
            }
            l[i] = holdL
            r[i] = holdR
        }
    }

    private fun synthSubBoom(l: FloatArray, r: FloatArray, sr: Double, rng: Random) {
        var phase = 0.0
        var lp = 0.0
        val n = l.size
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            val freq = 32.0 + 95.0 * exp(-t * 9.5)
            phase += 2.0 * PI * freq / sr
            val sub = sin(phase) * exp(-t * 2.2)
            val hit = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 24.0) * 0.55
            lp = lp * 0.85 + hit * 0.15
            val s = tanh((sub * 1.15 + lp) * 1.2).toFloat()
            l[i] = s
            r[i] = s
        }
    }

    private fun synthChime(l: FloatArray, r: FloatArray, sr: Double) {
        val freqs = doubleArrayOf(523.25, 659.25, 783.99, 1046.5)
        val delays = doubleArrayOf(0.0, 0.075, 0.15, 0.22)
        val n = l.size
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            var sL = 0.0
            var sR = 0.0
            for (k in freqs.indices) {
                val dt = t - delays[k]
                if (dt >= 0.0) {
                    val f = freqs[k]
                    val mod = sin(2.0 * PI * f * 2.0 * dt) * exp(-dt * 8.0) * 0.6
                    val tone = sin(2.0 * PI * f * dt + mod) * exp(-dt * 3.1) * (1.0 - exp(-dt * 260.0))
                    val pan = (k - 1.5) * 0.28
                    sL += tone * (1.0 - pan) * 0.35
                    sR += tone * (1.0 + pan) * 0.35
                }
            }
            l[i] = sL.toFloat()
            r[i] = sR.toFloat()
        }
    }

    private fun synthVinylCrackle(l: FloatArray, r: FloatArray, sr: Double, rng: Random) {
        val hp = BiquadFilter().apply { setHighPass(sr, 480.0, 0.707) }
        var b0 = 0.0; var b1 = 0.0; var b2 = 0.0
        var popL = 0.0; var popR = 0.0
        for (i in l.indices) {
            val w = rng.nextDouble() * 2.0 - 1.0
            b0 = 0.997 * b0 + w * 0.029
            b1 = 0.985 * b1 + w * 0.032
            b2 = 0.950 * b2 + w * 0.048
            val hiss = (b0 + b1 + b2 + w * 0.04) * 0.22
            if (rng.nextDouble() < 0.00075) {
                val amp = 0.25 + rng.nextDouble() * 0.75
                if (rng.nextBoolean()) popL += amp else popR += amp * 0.9
            }
            if (rng.nextDouble() < 0.00018) {
                val big = 0.6 + rng.nextDouble() * 0.6
                popL += big * 0.8; popR += big * 0.8
            }
            popL *= 0.62
            popR *= 0.62
            l[i] = hp.processLeft((hiss + popL).toFloat())
            r[i] = hp.processRight((hiss * 0.95 + popR).toFloat())
        }
    }

    private fun synthSoftRain(l: FloatArray, r: FloatArray, sr: Double, rng: Random) {
        val lp = BiquadFilter().apply { setLowPass(sr, 4200.0, 0.7) }
        val hp = BiquadFilter().apply { setHighPass(sr, 260.0, 0.65) }
        var brownL = 0.0; var brownR = 0.0
        var dropL = 0.0; var dropR = 0.0
        for (i in l.indices) {
            val wL = rng.nextDouble() * 2.0 - 1.0
            val wR = rng.nextDouble() * 2.0 - 1.0
            brownL = (brownL + 0.04 * wL) / 1.04
            brownR = (brownR + 0.04 * wR) / 1.04
            if (rng.nextDouble() < 0.0009) {
                val d = (0.15 + rng.nextDouble() * 0.5)
                if (rng.nextBoolean()) dropL += d else dropR += d
            }
            dropL *= 0.91
            dropR *= 0.91
            val sL = hp.processLeft(lp.processLeft((brownL * 2.4 + wL * 0.22 + dropL).toFloat()))
            val sR = hp.processRight(lp.processRight((brownR * 2.4 + wR * 0.22 + dropR).toFloat()))
            l[i] = sL
            r[i] = sR
        }
    }

    private fun synthRoomTone(l: FloatArray, r: FloatArray, sr: Double, rng: Random) {
        val lp = BiquadFilter().apply { setLowPass(sr, 950.0, 0.7) }
        var bL = 0.0; var bR = 0.0
        for (i in l.indices) {
            bL = (bL + 0.025 * (rng.nextDouble() * 2.0 - 1.0)) / 1.025
            bR = (bR + 0.025 * (rng.nextDouble() * 2.0 - 1.0)) / 1.025
            l[i] = lp.processLeft((bL * 0.35).toFloat())
            r[i] = lp.processRight((bR * 0.35).toFloat())
        }
    }

    private fun synthTapeHiss(l: FloatArray, r: FloatArray, sr: Double, rng: Random) {
        val bp = BiquadFilter().apply { setHighPass(sr, 2200.0, 0.65) }
        val lp = BiquadFilter().apply { setLowPass(sr, 11500.0, 0.707) }
        for (i in l.indices) {
            val wL = (rng.nextDouble() * 2.0 - 1.0).toFloat() * 0.14f
            val wR = (rng.nextDouble() * 2.0 - 1.0).toFloat() * 0.14f
            l[i] = lp.processLeft(bp.processLeft(wL))
            r[i] = lp.processRight(bp.processRight(wR))
        }
    }

    private fun synthWind(l: FloatArray, r: FloatArray, sr: Double, rng: Random) {
        val bpL = BiquadFilter()
        val bpR = BiquadFilter()
        for (i in l.indices) {
            val t = i.toDouble() / sr
            val lfoL = 0.5 + 0.5 * sin(2.0 * PI * 0.19 * t)
            val lfoR = 0.5 + 0.5 * sin(2.0 * PI * 0.23 * t + 1.4)
            if (i % 128 == 0) {
                bpL.setBandPass(sr, 240.0 + lfoL * 780.0, 2.4)
                bpR.setBandPass(sr, 220.0 + lfoR * 740.0, 2.4)
            }
            val wL = (rng.nextDouble() * 2.0 - 1.0).toFloat()
            val wR = (rng.nextDouble() * 2.0 - 1.0).toFloat()
            l[i] = bpL.processLeft(wL) * (0.45f + 0.55f * lfoL.toFloat())
            r[i] = bpR.processRight(wR) * (0.45f + 0.55f * lfoR.toFloat())
        }
    }

    private fun synthRadioStatic(l: FloatArray, r: FloatArray, sr: Double, rng: Random) {
        val bp = BiquadFilter().apply { setBandPass(sr, 1750.0, 1.3) }
        val n = l.size
        for (i in 0 until n) {
            val u = i.toDouble() / (n - 1).coerceAtLeast(1)
            val gate = if (u < 0.08 || u > 0.88) 0.55 else 1.0
            val crackle = if (rng.nextDouble() < 0.015) (rng.nextDouble() * 2.0 - 1.0) * 1.6 else 0.0
            val w = rng.nextDouble() * 2.0 - 1.0
            val sig = bp.processLeft(((w * 0.65 + crackle) * gate).toFloat())
            val out = tanh(sig * 1.4).toFloat()
            l[i] = out
            r[i] = out * 0.94f
        }
    }

    private fun synthCensorBeep(l: FloatArray, r: FloatArray, sr: Double) {
        val n = l.size
        val ramp = minOf((0.008 * sr).toInt(), n / 6)
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            val env = when {
                i < ramp -> i.toDouble() / ramp
                i >= n - ramp -> (n - 1 - i).toDouble() / ramp
                else -> 1.0
            }
            val s = (sin(2.0 * PI * 1000.0 * t) * 0.72 * env).toFloat()
            l[i] = s
            r[i] = s
        }
    }

    private fun synthCameraShutter(l: FloatArray, r: FloatArray, sr: Double, rng: Random) {
        val bp = BiquadFilter().apply { setBandPass(sr, 2800.0, 1.4) }
        val n = l.size
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            val click1 = exp(-t * 140.0)
            val click2 = if (t >= 0.055) exp(-(t - 0.055) * 110.0) * 0.85 else 0.0
            val body = sin(2.0 * PI * 210.0 * t) * (click1 + click2) * 0.35
            val mech = bp.processLeft((rng.nextDouble() * 2.0 - 1.0).toFloat()) * (click1 + click2)
            val s = (body + mech).toFloat()
            l[i] = s
            r[i] = s
        }
    }

    private fun synthPopAccent(l: FloatArray, r: FloatArray, sr: Double) {
        var phase = 0.0
        for (i in l.indices) {
            val t = i.toDouble() / sr
            val freq = 180.0 + 760.0 * exp(-t * 36.0)
            phase += 2.0 * PI * freq / sr
            val env = (1.0 - exp(-t * 480.0)) * exp(-t * 28.0)
            val s = (sin(phase) * env).toFloat()
            l[i] = s
            r[i] = s
        }
    }

    private fun synthHeartbeat(l: FloatArray, r: FloatArray, sr: Double) {
        val lp = BiquadFilter().apply { setLowPass(sr, 120.0, 0.9) }
        for (i in l.indices) {
            val t = i.toDouble() / sr
            val cycle = t % 1.05
            var sig = 0.0
            if (cycle < 0.25) {
                val f = 54.0 + 36.0 * exp(-cycle * 24.0)
                sig += sin(2.0 * PI * f * cycle) * exp(-cycle * 14.0)
            }
            if (cycle in 0.24..0.52) {
                val d = cycle - 0.24
                val f = 46.0 + 30.0 * exp(-d * 26.0)
                sig += sin(2.0 * PI * f * d) * exp(-d * 17.0) * 0.72
            }
            val s = lp.processLeft(sig.toFloat())
            l[i] = s
            r[i] = s
        }
    }
}
