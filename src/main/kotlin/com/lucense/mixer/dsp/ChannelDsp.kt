package com.lucense.mixer.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class TrackRole(val label: String, val colorHex: Long) {
    VOCALS("Vocals", 0xFFFF742E),
    DRUMS("Drums", 0xFFE55365),
    BASS("Bass", 0xFF7B68EE),
    GUITAR("Guitar", 0xFFF5A623),
    KEYS("Keys", 0xFF2AA198),
    BEAT("Beat", 0xFF4CCCE6),
    OTHER("Other", 0xFFB8A398);

    companion object {
        fun guessFromName(name: String): TrackRole {
            val n = name.lowercase()
            return when {
                "vocal" in n || "vox" in n || "voice" in n || "lead" in n || "sing" in n -> VOCALS
                "drum" in n || "kick" in n || "snare" in n || "hat" in n || "perc" in n -> DRUMS
                "bass" in n || "sub" in n || "808" in n -> BASS
                "guitar" in n || "gtr" in n -> GUITAR
                "key" in n || "piano" in n || "synth" in n || "pad" in n || "chord" in n -> KEYS
                "beat" in n || "inst" in n || "backing" in n -> BEAT
                else -> OTHER
            }
        }
    }
}

data class ChannelPreset(
    val name: String,
    val hpfHz: Float,
    val lowDb: Float,
    val midDb: Float,
    val highDb: Float,
    val compAmount: Float,
    val width: Float,
    val reverbSend: Float
)

val CHANNEL_PRESETS = listOf(
    ChannelPreset("Flat", 0f, 0f, 0f, 0f, 0f, 1.0f, 0f),
    ChannelPreset("Vocal Presence", 100f, -1.5f, 2.5f, 3.0f, 0.45f, 1.0f, 0.22f),
    ChannelPreset("Punchy Drums", 35f, 2.5f, -1.5f, 2.0f, 0.50f, 1.05f, 0.08f),
    ChannelPreset("Tight Bass", 30f, 3.0f, -1.0f, -2.0f, 0.55f, 0.45f, 0f),
    ChannelPreset("Warm Keys", 80f, 1.0f, 0.5f, -1.0f, 0.25f, 1.25f, 0.25f),
    ChannelPreset("Air & Sparkle", 120f, -2.0f, 1.0f, 4.5f, 0.30f, 1.30f, 0.20f),
    ChannelPreset("Acoustic Clean", 90f, 0.5f, -0.5f, 2.0f, 0.30f, 1.10f, 0.18f)
)

data class ChannelSettings(
    val gainDb: Float = 0f,          // -60..+6 dB
    val pan: Float = 0f,             // -1 (L) .. +1 (R)
    val muted: Boolean = false,
    val solo: Boolean = false,
    val hpfHz: Float = 0f,           // 0 = Off, else 20..300 Hz
    val eqLowDb: Float = 0f,         // 100 Hz Low Shelf (-12..+12)
    val eqMidDb: Float = 0f,         // 1.2 kHz Peaking (-12..+12)
    val eqHighDb: Float = 0f,        // 8 kHz High Shelf (-12..+12)
    val compAmount: Float = 0f,      // 0..1 one-knob musical compressor
    val stereoWidth: Float = 1f,     // 0..1.6
    val reverbSend: Float = 0f,      // 0..1
    val offsetMs: Long = 0L,         // timeline alignment offset in ms
    val presetName: String = "Flat"
) {
    fun withPreset(p: ChannelPreset): ChannelSettings = copy(
        hpfHz = p.hpfHz,
        eqLowDb = p.lowDb,
        eqMidDb = p.midDb,
        eqHighDb = p.highDb,
        compAmount = p.compAmount,
        stereoWidth = p.width,
        reverbSend = p.reverbSend,
        presetName = p.name
    )
}

/**
 * Real-time per-channel audio processor:
 * HPF -> 3-Band Musical EQ -> One-Knob Soft-Knee Compressor -> Mid/Side Width -> Equal-Power Pan -> Fader.
 */
class ChannelDsp(private val sampleRate: Int = 44_100) {
    private val hpf = BiquadFilter()
    private val lowShelf = BiquadFilter()
    private val midPeak = BiquadFilter()
    private val highShelf = BiquadFilter()

    private var lastHpf = -1f
    private var lastLow = Float.NaN
    private var lastMid = Float.NaN
    private var lastHigh = Float.NaN

    // One-knob compressor state
    private var envSq = 0.0
    private var smoothedGrDb = 0.0
    private val attackCoeff = exp(-1.0 / (0.012 * sampleRate))
    private val releaseCoeff = exp(-1.0 / (0.120 * sampleRate))

    @Volatile
    var lastGainReductionDb: Float = 0f
        private set

    fun reset() {
        hpf.reset()
        lowShelf.reset()
        midPeak.reset()
        highShelf.reset()
        envSq = 0.0
        smoothedGrDb = 0.0
        lastGainReductionDb = 0f
    }

    private fun syncFilters(s: ChannelSettings) {
        val sr = sampleRate.toDouble()
        if (s.hpfHz != lastHpf) {
            if (s.hpfHz >= 18f) hpf.setHighPass(sr, s.hpfHz.toDouble(), 0.7071) else hpf.setBypass()
            lastHpf = s.hpfHz
        }
        if (s.eqLowDb != lastLow) {
            lowShelf.setLowShelf(sr, 100.0, s.eqLowDb.toDouble())
            lastLow = s.eqLowDb
        }
        if (s.eqMidDb != lastMid) {
            midPeak.setPeaking(sr, 1200.0, s.eqMidDb.toDouble(), 1.0)
            lastMid = s.eqMidDb
        }
        if (s.eqHighDb != lastHigh) {
            highShelf.setHighShelf(sr, 8000.0, s.eqHighDb.toDouble())
            lastHigh = s.eqHighDb
        }
    }

    /**
     * Processes [left]/[right] in place, returning peak (L, R) after fader and
     * accumulating post-fader wet reverb send into [reverbBusL]/[reverbBusR].
     */
    fun processBlock(
        left: FloatArray,
        right: FloatArray,
        frames: Int,
        settings: ChannelSettings,
        audible: Boolean,
        reverbBusL: FloatArray?,
        reverbBusR: FloatArray?
    ): Pair<Float, Float> {
        if (!audible || settings.muted || settings.gainDb <= -59.5f) {
            left.fill(0f, 0, frames)
            right.fill(0f, 0, frames)
            lastGainReductionDb = 0f
            return 0f to 0f
        }
        syncFilters(settings)

        val linearGain = dbToLinear(settings.gainDb)
        val panAngle = ((settings.pan.coerceIn(-1f, 1f) + 1f) * 0.25 * PI)
        val panL = (cos(panAngle) * sqrt(2.0)).toFloat().coerceAtMost(1.4142f)
        val panR = (sin(panAngle) * sqrt(2.0)).toFloat().coerceAtMost(1.4142f)
        val width = settings.stereoWidth.coerceIn(0f, 1.6f)
        val comp = settings.compAmount.coerceIn(0f, 1f)
        val revSend = settings.reverbSend.coerceIn(0f, 1f)

        // One-knob compressor curve: threshold -6..-28 dB, ratio 1.5..5.0, soft knee 6 dB
        val threshDb = -6.0 - comp * 22.0
        val ratio = 1.5 + comp * 3.5
        val kneeDb = 6.0
        val makeupGain = if (comp > 0.005f) dbToLinear((comp * 5.0).toFloat()) else 1f

        var peakL = 0f
        var peakR = 0f
        var maxGr = 0.0

        for (i in 0 until frames) {
            var l = left[i]
            var r = right[i]

            if (settings.hpfHz >= 18f) {
                l = hpf.processLeft(l)
                r = hpf.processRight(r)
            }
            if (abs(settings.eqLowDb) >= 0.01f) {
                l = lowShelf.processLeft(l)
                r = lowShelf.processRight(r)
            }
            if (abs(settings.eqMidDb) >= 0.01f) {
                l = midPeak.processLeft(l)
                r = midPeak.processRight(r)
            }
            if (abs(settings.eqHighDb) >= 0.01f) {
                l = highShelf.processLeft(l)
                r = highShelf.processRight(r)
            }

            if (comp > 0.005f) {
                val power = 0.5 * (l.toDouble() * l + r.toDouble() * r)
                val coeff = if (power > envSq) attackCoeff else releaseCoeff
                envSq = coeff * envSq + (1.0 - coeff) * power
                val levelDb = if (envSq > 1e-12) 10.0 * log10(envSq) else -120.0
                val over = levelDb - threshDb
                val grDb = when {
                    over <= -kneeDb * 0.5 -> 0.0
                    over >= kneeDb * 0.5 -> over * (1.0 - 1.0 / ratio)
                    else -> {
                        val x = over + kneeDb * 0.5
                        (1.0 - 1.0 / ratio) * (x * x) / (2.0 * kneeDb)
                    }
                }
                smoothedGrDb = 0.992 * smoothedGrDb + 0.008 * grDb
                if (smoothedGrDb > maxGr) maxGr = smoothedGrDb
                val compGain = (10.0.pow(-smoothedGrDb / 20.0)).toFloat() * makeupGain
                l *= compGain
                r *= compGain
            } else {
                smoothedGrDb = 0.0
            }

            if (abs(width - 1f) > 0.005f) {
                val mid = 0.5f * (l + r)
                val side = 0.5f * (l - r) * width
                l = mid + side
                r = mid - side
            }

            l *= panL * linearGain
            r *= panR * linearGain

            left[i] = l
            right[i] = r

            if (revSend > 0.001f && reverbBusL != null && reverbBusR != null) {
                reverbBusL[i] += l * revSend
                reverbBusR[i] += r * revSend
            }

            val aL = abs(l)
            val aR = abs(r)
            if (aL > peakL) peakL = aL
            if (aR > peakR) peakR = aR
        }

        lastGainReductionDb = maxGr.toFloat()
        return peakL to peakR
    }
}

fun dbToLinear(db: Float): Float = if (db <= -60f) 0f else 10.0.pow(db / 20.0).toFloat()

fun linearToDb(linear: Float): Float =
    if (linear <= 1e-6f) -120f else (20.0 * ln(linear.toDouble()) / ln(10.0)).toFloat()
