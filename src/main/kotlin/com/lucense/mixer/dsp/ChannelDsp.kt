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
import kotlin.math.tanh

enum class TrackRole(val label: String, val colorHex: Long) {
    VOCALS("Vocals", 0xFFFF742E),
    DRUMS("Drums", 0xFFE55365),
    BASS("Bass", 0xFF7B68EE),
    GUITAR("Guitar", 0xFFF5A623),
    KEYS("Keys", 0xFF2AA198),
    BEAT("Beat", 0xFF4CCCE6),
    SFX("SFX", 0xFF38BDF8),
    NOISE("Noise", 0xFF94A3B8),
    OTHER("Other", 0xFFB8A398);

    companion object {
        fun guessFromName(name: String): TrackRole {
            val n = name.lowercase()
            return when {
                "vocal" in n || "vox" in n || "voice" in n || "lead" in n || "sing" in n || "narra" in n || "podcast" in n -> VOCALS
                "sfx" in n || "whoosh" in n || "riser" in n || "beep" in n || "shutter" in n || "boom" in n || "zap" in n || "fx" in n -> SFX
                "noise" in n || "rain" in n || "vinyl" in n || "ambien" in n || "room" in n || "wind" in n || "hiss" in n || "static" in n -> NOISE
                "drum" in n || "kick" in n || "snare" in n || "hat" in n || "perc" in n -> DRUMS
                "bass" in n || "sub" in n || "808" in n -> BASS
                "guitar" in n || "gtr" in n -> GUITAR
                "key" in n || "piano" in n || "synth" in n || "pad" in n || "chord" in n -> KEYS
                "beat" in n || "inst" in n || "backing" in n || "music" in n || "bed" in n -> BEAT
                else -> OTHER
            }
        }
    }
}

enum class VoiceFxMode(val label: String) {
    NONE("Clean"),
    BROADCAST("Broadcast"),
    RADIO("Radio / Walkie"),
    TELEPHONE("Telephone"),
    MEGAPHONE("Megaphone"),
    LOFI("Lo-Fi Tape"),
    ECHO("Voice Echo")
}

data class ChannelPreset(
    val name: String,
    val hpfHz: Float,
    val lowDb: Float,
    val midDb: Float,
    val highDb: Float,
    val compAmount: Float,
    val width: Float,
    val reverbSend: Float,
    val gateThresholdDb: Float = -60f,
    val deEsserAmount: Float = 0f,
    val voiceFx: VoiceFxMode = VoiceFxMode.NONE
)

val CHANNEL_PRESETS = listOf(
    ChannelPreset("Flat", 0f, 0f, 0f, 0f, 0f, 1.0f, 0f),
    ChannelPreset("Podcast Voice", 85f, 1.0f, 1.5f, 2.5f, 0.55f, 1.0f, 0.08f, gateThresholdDb = -44f, deEsserAmount = 0.45f, voiceFx = VoiceFxMode.BROADCAST),
    ChannelPreset("Vocal Presence", 100f, -1.5f, 2.5f, 3.0f, 0.45f, 1.0f, 0.22f, gateThresholdDb = -48f, deEsserAmount = 0.25f),
    ChannelPreset("Radio Voice", 240f, -3.0f, 3.5f, -2.0f, 0.65f, 0.5f, 0.05f, gateThresholdDb = -42f, voiceFx = VoiceFxMode.RADIO),
    ChannelPreset("Ambient Bed", 120f, -1.0f, -0.5f, -2.0f, 0.15f, 1.25f, 0.20f),
    ChannelPreset("Punchy Drums", 35f, 2.5f, -1.5f, 2.0f, 0.50f, 1.05f, 0.08f),
    ChannelPreset("Tight Bass", 30f, 3.0f, -1.0f, -2.0f, 0.55f, 0.45f, 0f),
    ChannelPreset("Warm Keys", 80f, 1.0f, 0.5f, -1.0f, 0.25f, 1.25f, 0.25f),
    ChannelPreset("Air & Sparkle", 120f, -2.0f, 1.0f, 4.5f, 0.30f, 1.30f, 0.20f),
    ChannelPreset("Acoustic Clean", 90f, 0.5f, -0.5f, 2.0f, 0.30f, 1.10f, 0.18f)
)

data class ChannelSettings(
    val gainDb: Float = 0f,             // -60..+6 dB
    val pan: Float = 0f,                // -1 (L) .. +1 (R)
    val muted: Boolean = false,
    val solo: Boolean = false,
    val hpfHz: Float = 0f,              // 0 = Off, else 20..300 Hz
    val eqLowDb: Float = 0f,            // 100 Hz Low Shelf (-12..+12)
    val eqMidDb: Float = 0f,            // 1.2 kHz Peaking (-12..+12)
    val eqHighDb: Float = 0f,           // 8 kHz High Shelf (-12..+12)
    val compAmount: Float = 0f,         // 0..1 one-knob musical compressor
    val stereoWidth: Float = 1f,        // 0..1.6
    val reverbSend: Float = 0f,         // 0..1
    val offsetMs: Long = 0L,            // legacy timeline alignment offset in ms
    val presetName: String = "Flat",
    val gateThresholdDb: Float = -60f,  // -60 = Off, else -55..-15 dB
    val deEsserAmount: Float = 0f,      // 0..1 dynamic sibilance tamer
    val voiceFx: VoiceFxMode = VoiceFxMode.NONE,
    val duckingEnabled: Boolean = false
) {
    fun withPreset(p: ChannelPreset): ChannelSettings = copy(
        hpfHz = p.hpfHz,
        eqLowDb = p.lowDb,
        eqMidDb = p.midDb,
        eqHighDb = p.highDb,
        compAmount = p.compAmount,
        stereoWidth = p.width,
        reverbSend = p.reverbSend,
        gateThresholdDb = p.gateThresholdDb,
        deEsserAmount = p.deEsserAmount,
        voiceFx = p.voiceFx,
        presetName = p.name
    )
}

/**
 * Real-time per-channel audio processor:
 * HPF -> Noise Gate -> De-Esser -> Voice Character FX -> 3-Band EQ -> Soft-Knee Compressor
 * -> Mid/Side Width -> Equal-Power Pan -> Fader.
 */
class ChannelDsp(private val sampleRate: Int = 44_100) {
    private val hpf = BiquadFilter()
    private val lowShelf = BiquadFilter()
    private val midPeak = BiquadFilter()
    private val highShelf = BiquadFilter()

    // De-esser detector & dynamic shelf
    private val deEssDetect = BiquadFilter().apply { setBandPass(sampleRate.toDouble(), 6_800.0, 2.2) }
    private val deEssCut = BiquadFilter()
    private var deEssEnvSq = 0.0
    private var deEssGainDb = 0.0
    private var lastDeEssGainApplied = 0.0

    // Noise gate envelope
    private var gateEnvSq = 0.0
    private var gateGain = 1.0
    private val gateAttack = exp(-1.0 / (0.005 * sampleRate))
    private val gateRelease = exp(-1.0 / (0.080 * sampleRate))

    // Voice character FX filters & echo buffer
    private val fxHp = BiquadFilter()
    private val fxLp = BiquadFilter()
    private val fxPeak = BiquadFilter()
    private var lastVoiceFx: VoiceFxMode = VoiceFxMode.NONE
    private val echoLen = (0.24 * sampleRate).toInt().coerceAtLeast(16)
    private val echoBufL = FloatArray(echoLen)
    private val echoBufR = FloatArray(echoLen)
    private var echoIdx = 0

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
        deEssDetect.reset()
        deEssCut.reset()
        fxHp.reset()
        fxLp.reset()
        fxPeak.reset()
        echoBufL.fill(0f)
        echoBufR.fill(0f)
        echoIdx = 0
        deEssEnvSq = 0.0
        deEssGainDb = 0.0
        lastDeEssGainApplied = 0.0
        gateEnvSq = 0.0
        gateGain = 1.0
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
        if (s.voiceFx != lastVoiceFx) {
            fxHp.reset(); fxLp.reset(); fxPeak.reset()
            when (s.voiceFx) {
                VoiceFxMode.NONE, VoiceFxMode.ECHO -> {
                    fxHp.setBypass(); fxLp.setBypass(); fxPeak.setBypass()
                }
                VoiceFxMode.BROADCAST -> {
                    fxHp.setLowShelf(sr, 120.0, 2.5)
                    fxPeak.setPeaking(sr, 3500.0, 2.2, 1.1)
                    fxLp.setLowPass(sr, 14500.0, 0.707)
                }
                VoiceFxMode.RADIO -> {
                    fxHp.setHighPass(sr, 400.0, 0.85)
                    fxLp.setLowPass(sr, 3200.0, 0.9)
                    fxPeak.setPeaking(sr, 1650.0, 4.0, 1.5)
                }
                VoiceFxMode.TELEPHONE -> {
                    fxHp.setHighPass(sr, 350.0, 1.1)
                    fxLp.setLowPass(sr, 2800.0, 1.1)
                    fxPeak.setPeaking(sr, 1400.0, 3.0, 1.3)
                }
                VoiceFxMode.MEGAPHONE -> {
                    fxHp.setHighPass(sr, 600.0, 1.1)
                    fxLp.setLowPass(sr, 3500.0, 1.2)
                    fxPeak.setPeaking(sr, 1950.0, 6.5, 1.9)
                }
                VoiceFxMode.LOFI -> {
                    fxHp.setHighPass(sr, 150.0, 0.75)
                    fxLp.setLowPass(sr, 4500.0, 0.8)
                    fxPeak.setPeaking(sr, 850.0, 1.8, 0.9)
                }
            }
            lastVoiceFx = s.voiceFx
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

        val sr = sampleRate.toDouble()
        val linearGain = dbToLinear(settings.gainDb)
        val panAngle = ((settings.pan.coerceIn(-1f, 1f) + 1f) * 0.25 * PI)
        val panL = (cos(panAngle) * sqrt(2.0)).toFloat().coerceAtMost(1.4142f)
        val panR = (sin(panAngle) * sqrt(2.0)).toFloat().coerceAtMost(1.4142f)
        val width = settings.stereoWidth.coerceIn(0f, 1.6f)
        val comp = settings.compAmount.coerceIn(0f, 1f)
        val revSend = settings.reverbSend.coerceIn(0f, 1f)
        val gateOn = settings.gateThresholdDb > -59.0f
        val gateThreshDb = settings.gateThresholdDb.toDouble()
        val deEss = settings.deEsserAmount.coerceIn(0f, 1f)
        val fxMode = settings.voiceFx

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

            // Downward noise gate (cleans hum/breath between voice lines)
            if (gateOn) {
                val pwr = 0.5 * (l.toDouble() * l + r.toDouble() * r)
                val c = if (pwr > gateEnvSq) gateAttack else gateRelease
                gateEnvSq = c * gateEnvSq + (1.0 - c) * pwr
                val lvlDb = if (gateEnvSq > 1e-12) 10.0 * log10(gateEnvSq) else -120.0
                val target = when {
                    lvlDb >= gateThreshDb -> 1.0
                    lvlDb <= gateThreshDb - 10.0 -> 0.0
                    else -> {
                        val u = (lvlDb - (gateThreshDb - 10.0)) / 10.0
                        u * u
                    }
                }
                gateGain = gateGain * 0.99 + target * 0.01
                l *= gateGain.toFloat()
                r *= gateGain.toFloat()
            } else {
                gateGain = 1.0
            }

            // Dynamic split-band De-Esser (targets 6.8 kHz sibilance)
            if (deEss > 0.01f) {
                val sL = deEssDetect.processLeft(l)
                val sR = deEssDetect.processRight(r)
                val sPwr = 0.5 * (sL.toDouble() * sL + sR.toDouble() * sR)
                val c = if (sPwr > deEssEnvSq) gateAttack else releaseCoeff
                deEssEnvSq = c * deEssEnvSq + (1.0 - c) * sPwr
                val sibDb = if (deEssEnvSq > 1e-12) 10.0 * log10(deEssEnvSq) else -120.0
                val detThresh = -14.0 - deEss * 18.0
                val over = (sibDb - detThresh).coerceAtLeast(0.0)
                val targetCut = (-over * (0.45 + deEss * 0.55)).coerceIn(-12.0 * deEss, 0.0)
                deEssGainDb = deEssGainDb * 0.96 + targetCut * 0.04
                if (i % 16 == 0 || abs(deEssGainDb - lastDeEssGainApplied) > 0.15) {
                    deEssCut.setPeaking(sr, 6_800.0, deEssGainDb, 1.8)
                    lastDeEssGainApplied = deEssGainDb
                }
                if (abs(deEssGainDb) > 0.05) {
                    l = deEssCut.processLeft(l)
                    r = deEssCut.processRight(r)
                }
            }

            // Voice Character FX
            if (fxMode != VoiceFxMode.NONE) {
                if (fxMode == VoiceFxMode.ECHO) {
                    val dL = echoBufL[echoIdx]
                    val dR = echoBufR[echoIdx]
                    echoBufL[echoIdx] = l + dR * 0.36f
                    echoBufR[echoIdx] = r + dL * 0.36f
                    echoIdx = (echoIdx + 1) % echoLen
                    l = l * 0.85f + dL * 0.42f
                    r = r * 0.85f + dR * 0.42f
                } else {
                    l = fxPeak.processLeft(fxLp.processLeft(fxHp.processLeft(l)))
                    r = fxPeak.processRight(fxLp.processRight(fxHp.processRight(r)))
                    when (fxMode) {
                        VoiceFxMode.RADIO -> {
                            l = tanh(l * 2.2).toFloat() * 0.72f
                            r = tanh(r * 2.2).toFloat() * 0.72f
                        }
                        VoiceFxMode.MEGAPHONE -> {
                            l = tanh(l * 3.1).toFloat() * 0.65f
                            r = tanh(r * 3.1).toFloat() * 0.65f
                        }
                        VoiceFxMode.TELEPHONE -> {
                            l = tanh(l * 1.4).toFloat() * 0.82f
                            r = tanh(r * 1.4).toFloat() * 0.82f
                        }
                        VoiceFxMode.LOFI -> {
                            l = tanh(l * 1.65).toFloat() * 0.86f
                            r = tanh(r * 1.65).toFloat() * 0.86f
                        }
                        else -> Unit
                    }
                }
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

            left[i] = if (l.isFinite()) l else 0f
            right[i] = if (r.isFinite()) r else 0f

            if (revSend > 0.001f && reverbBusL != null && reverbBusR != null) {
                reverbBusL[i] += left[i] * revSend
                reverbBusR[i] += right[i] * revSend
            }

            val aL = abs(left[i])
            val aR = abs(right[i])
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
