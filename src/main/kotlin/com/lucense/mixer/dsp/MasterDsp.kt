package com.lucense.mixer.dsp

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.tanh

data class MasterPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val targetLufs: Float,
    val settings: MasterSettings
)

data class MasterSettings(
    val enabled: Boolean = true,
    val presetId: String = "streaming",
    val targetLufs: Float = -14.0f,
    // 4-Band Master Tone EQ + Tilt
    val eqEnabled: Boolean = true,
    val eqLowDb: Float = 0.5f,        // 80 Hz
    val eqLowMidDb: Float = -0.3f,    // 350 Hz
    val eqPresenceDb: Float = 0.5f,   // 3 kHz
    val eqAirDb: Float = 0.8f,        // 12 kHz
    val tiltDb: Float = 0f,           // -6..+6 dB warm <-> bright
    // Glue Bus Compressor
    val glueEnabled: Boolean = true,
    val glueAmount: Float = 0.28f,    // 0..1
    // Analog Warmth / Tape Saturation
    val warmthEnabled: Boolean = true,
    val warmthAmount: Float = 0.18f,  // 0..1
    // Stereo Imager & Mono Bass
    val imagerEnabled: Boolean = true,
    val stereoWidth: Float = 1.06f,   // 0..1.5
    val monoBass: Boolean = true,     // sums <120 Hz to mono
    // Brickwall True-Peak Limiter
    val limiterEnabled: Boolean = true,
    val limiterDriveDb: Float = 2.5f, // 0..18 dB
    val limiterCeilingDb: Float = -1.0f, // -3.0..-0.1 dBTP
    // Shared Reverb Bus Character
    val reverbRoomSize: Float = 0.72f,
    val reverbDamping: Float = 0.45f
)

val MASTER_PRESETS = listOf(
    MasterPreset(
        id = "streaming",
        name = "Streaming",
        subtitle = "Spotify / YouTube · -14 LUFS",
        targetLufs = -14.0f,
        settings = MasterSettings(
            presetId = "streaming",
            targetLufs = -14.0f,
            eqLowDb = 0.5f, eqLowMidDb = -0.3f, eqPresenceDb = 0.6f, eqAirDb = 0.9f, tiltDb = 0f,
            glueAmount = 0.28f, warmthAmount = 0.16f, stereoWidth = 1.06f, monoBass = true,
            limiterDriveDb = 2.5f, limiterCeilingDb = -1.0f
        )
    ),
    MasterPreset(
        id = "club",
        name = "Club / Loud",
        subtitle = "EDM / Phonk / Hip-Hop · -9 LUFS",
        targetLufs = -9.0f,
        settings = MasterSettings(
            presetId = "club",
            targetLufs = -9.0f,
            eqLowDb = 1.8f, eqLowMidDb = -0.8f, eqPresenceDb = 1.0f, eqAirDb = 1.4f, tiltDb = 0.4f,
            glueAmount = 0.48f, warmthAmount = 0.30f, stereoWidth = 1.12f, monoBass = true,
            limiterDriveDb = 6.5f, limiterCeilingDb = -0.5f
        )
    ),
    MasterPreset(
        id = "warm",
        name = "Warm Analog",
        subtitle = "Indie / Rock / Acoustic · -12 LUFS",
        targetLufs = -12.0f,
        settings = MasterSettings(
            presetId = "warm",
            targetLufs = -12.0f,
            eqLowDb = 1.0f, eqLowMidDb = 0.3f, eqPresenceDb = 0.2f, eqAirDb = 0.4f, tiltDb = -0.7f,
            glueAmount = 0.36f, warmthAmount = 0.42f, stereoWidth = 1.04f, monoBass = true,
            limiterDriveDb = 3.8f, limiterCeilingDb = -1.0f
        )
    ),
    MasterPreset(
        id = "podcast",
        name = "Podcast / Voice",
        subtitle = "Speech Clarity · -16 LUFS",
        targetLufs = -16.0f,
        settings = MasterSettings(
            presetId = "podcast",
            targetLufs = -16.0f,
            eqLowDb = -1.5f, eqLowMidDb = -1.0f, eqPresenceDb = 2.4f, eqAirDb = 1.0f, tiltDb = 0.3f,
            glueAmount = 0.55f, warmthAmount = 0.10f, stereoWidth = 0.85f, monoBass = true,
            limiterDriveDb = 3.0f, limiterCeilingDb = -1.0f
        )
    ),
    MasterPreset(
        id = "transparent",
        name = "Transparent",
        subtitle = "Clean Safety Only · -14 LUFS",
        targetLufs = -14.0f,
        settings = MasterSettings(
            presetId = "transparent",
            targetLufs = -14.0f,
            eqLowDb = 0f, eqLowMidDb = 0f, eqPresenceDb = 0f, eqAirDb = 0f, tiltDb = 0f,
            glueAmount = 0f, warmthAmount = 0f, stereoWidth = 1.0f, monoBass = false,
            limiterDriveDb = 0f, limiterCeilingDb = -1.0f
        )
    )
)

/**
 * Studio Mastering Chain:
 * 4-Band EQ + Tilt -> Glue Bus Compressor -> Analog Warmth -> Stereo Imager & Mono Bass (<120 Hz)
 * -> 4 ms Lookahead Brickwall True-Peak Limiter.
 */
class MasterDsp(private val sampleRate: Int = 44_100) {
    private val eqLow = BiquadFilter()
    private val eqLowMid = BiquadFilter()
    private val eqPresence = BiquadFilter()
    private val eqAir = BiquadFilter()
    private val tiltLow = BiquadFilter()
    private val tiltHigh = BiquadFilter()

    // 2nd-order Linkwitz-Riley (cascaded Butterworth) 120 Hz bass-mono crossover
    private val bassLp1 = BiquadFilter()
    private val bassLp2 = BiquadFilter()
    private val bassHp1 = BiquadFilter()
    private val bassHp2 = BiquadFilter()

    private var lastEqKey = ""

    // Glue compressor state
    private var glueEnvSq = 0.0
    private var glueGr = 0.0
    private val glueAtk = exp(-1.0 / (0.025 * sampleRate))
    private val glueRel = exp(-1.0 / (0.200 * sampleRate))

    // Lookahead brickwall limiter (4 ms)
    private val lookaheadFrames = (sampleRate * 0.004).toInt().coerceAtLeast(32)
    private val delayL = FloatArray(lookaheadFrames)
    private val delayR = FloatArray(lookaheadFrames)
    private var delayIdx = 0
    private var limGain = 1.0
    private val limRel = exp(-1.0 / (0.085 * sampleRate))
    private val limAtk = exp(-1.0 / (0.0012 * sampleRate))

    @Volatile
    var lastGlueGrDb: Float = 0f
        private set

    @Volatile
    var lastLimiterGrDb: Float = 0f
        private set

    init {
        val sr = sampleRate.toDouble()
        bassLp1.setLowPass(sr, 120.0, 0.70710678)
        bassLp2.setLowPass(sr, 120.0, 0.70710678)
        bassHp1.setHighPass(sr, 120.0, 0.70710678)
        bassHp2.setHighPass(sr, 120.0, 0.70710678)
    }

    fun reset() {
        eqLow.reset(); eqLowMid.reset(); eqPresence.reset(); eqAir.reset()
        tiltLow.reset(); tiltHigh.reset()
        bassLp1.reset(); bassLp2.reset(); bassHp1.reset(); bassHp2.reset()
        glueEnvSq = 0.0; glueGr = 0.0
        delayL.fill(0f); delayR.fill(0f); delayIdx = 0; limGain = 1.0
        lastGlueGrDb = 0f; lastLimiterGrDb = 0f
    }

    private fun syncEq(s: MasterSettings) {
        val key = "${s.eqLowDb}|${s.eqLowMidDb}|${s.eqPresenceDb}|${s.eqAirDb}|${s.tiltDb}"
        if (key == lastEqKey) return
        lastEqKey = key
        val sr = sampleRate.toDouble()
        eqLow.setLowShelf(sr, 80.0, s.eqLowDb.toDouble())
        eqLowMid.setPeaking(sr, 350.0, s.eqLowMidDb.toDouble(), 0.9)
        eqPresence.setPeaking(sr, 3000.0, s.eqPresenceDb.toDouble(), 0.85)
        eqAir.setHighShelf(sr, 12000.0, s.eqAirDb.toDouble())
        val tilt = s.tiltDb.toDouble().coerceIn(-6.0, 6.0)
        tiltLow.setLowShelf(sr, 650.0, -tilt * 0.5, 0.55)
        tiltHigh.setHighShelf(sr, 650.0, tilt * 0.5, 0.55)
    }

    fun processBlock(left: FloatArray, right: FloatArray, frames: Int, settings: MasterSettings, bypassed: Boolean) {
        if (bypassed || !settings.enabled) {
            lastGlueGrDb = 0f
            lastLimiterGrDb = 0f
            return
        }
        syncEq(settings)

        val eqOn = settings.eqEnabled && (
            abs(settings.eqLowDb) >= 0.01f || abs(settings.eqLowMidDb) >= 0.01f ||
                abs(settings.eqPresenceDb) >= 0.01f || abs(settings.eqAirDb) >= 0.01f ||
                abs(settings.tiltDb) >= 0.01f
            )
        val glueOn = settings.glueEnabled && settings.glueAmount > 0.005f
        val glueThresh = -8.0 - settings.glueAmount * 14.0
        val glueRatio = 1.5 + settings.glueAmount * 2.5
        val glueMakeup = dbToLinear(settings.glueAmount * 2.4f)

        val warmthOn = settings.warmthEnabled && settings.warmthAmount > 0.005f
        val warmDrive = 1.0 + settings.warmthAmount * 2.2
        val warmNorm = 1.0 / tanh(warmDrive)

        val imagerOn = settings.imagerEnabled && (abs(settings.stereoWidth - 1f) > 0.005f || settings.monoBass)
        val width = settings.stereoWidth.coerceIn(0f, 1.5f)

        val limOn = settings.limiterEnabled
        val driveGain = dbToLinear(settings.limiterDriveDb.coerceIn(-12f, 18f))
        val ceilingLin = dbToLinear(settings.limiterCeilingDb.coerceIn(-3.0f, -0.1f)).toDouble()

        var maxGlue = 0.0
        var maxLim = 0.0

        for (i in 0 until frames) {
            var l = left[i]
            var r = right[i]

            if (eqOn) {
                l = eqLow.processLeft(l); r = eqLow.processRight(r)
                l = eqLowMid.processLeft(l); r = eqLowMid.processRight(r)
                l = eqPresence.processLeft(l); r = eqPresence.processRight(r)
                l = eqAir.processLeft(l); r = eqAir.processRight(r)
                if (abs(settings.tiltDb) >= 0.01f) {
                    l = tiltLow.processLeft(l); r = tiltLow.processRight(r)
                    l = tiltHigh.processLeft(l); r = tiltHigh.processRight(r)
                }
            }

            if (glueOn) {
                val pwr = 0.5 * (l.toDouble() * l + r.toDouble() * r)
                val c = if (pwr > glueEnvSq) glueAtk else glueRel
                glueEnvSq = c * glueEnvSq + (1.0 - c) * pwr
                val lvlDb = if (glueEnvSq > 1e-12) 10.0 * log10(glueEnvSq) else -120.0
                val over = lvlDb - glueThresh
                val knee = 6.0
                val gr = when {
                    over <= -knee * 0.5 -> 0.0
                    over >= knee * 0.5 -> over * (1.0 - 1.0 / glueRatio)
                    else -> {
                        val x = over + knee * 0.5
                        (1.0 - 1.0 / glueRatio) * (x * x) / (2.0 * knee)
                    }
                }
                glueGr = 0.994 * glueGr + 0.006 * gr
                if (glueGr > maxGlue) maxGlue = glueGr
                val g = 10.0.pow(-glueGr / 20.0).toFloat() * glueMakeup
                l *= g
                r *= g
            } else {
                glueGr = 0.0
            }

            if (warmthOn) {
                val satL = (tanh(l * warmDrive) * warmNorm).toFloat()
                val satR = (tanh(r * warmDrive) * warmNorm).toFloat()
                val mix = settings.warmthAmount * 0.65f
                l = l * (1f - mix) + satL * mix
                r = r * (1f - mix) + satR * mix
            }

            if (imagerOn) {
                if (settings.monoBass) {
                    val lowL = bassLp2.processLeft(bassLp1.processLeft(l))
                    val lowR = bassLp2.processRight(bassLp1.processRight(r))
                    val highL = bassHp2.processLeft(bassHp1.processLeft(l))
                    val highR = bassHp2.processRight(bassHp1.processRight(r))
                    val monoLow = 0.5f * (lowL + lowR)
                    val midH = 0.5f * (highL + highR)
                    val sideH = 0.5f * (highL - highR) * width
                    l = monoLow + midH + sideH
                    r = monoLow + midH - sideH
                } else {
                    val mid = 0.5f * (l + r)
                    val side = 0.5f * (l - r) * width
                    l = mid + side
                    r = mid - side
                }
            }

            if (limOn) {
                val drivenL = l * driveGain
                val drivenR = r * driveGain

                val outL = delayL[delayIdx]
                val outR = delayR[delayIdx]
                delayL[delayIdx] = drivenL
                delayR[delayIdx] = drivenR
                if (++delayIdx >= lookaheadFrames) delayIdx = 0

                val peak = max(
                    max(abs(drivenL.toDouble()), abs(drivenR.toDouble())),
                    max(abs(outL.toDouble()), abs(outR.toDouble()))
                )
                val targetGain = if (peak > ceilingLin) ceilingLin / peak else 1.0
                limGain = if (targetGain < limGain) {
                    limAtk * limGain + (1.0 - limAtk) * targetGain
                } else {
                    limRel * limGain + (1.0 - limRel) * targetGain
                }
                if (limGain < 1.0) {
                    val grDb = -20.0 * log10(limGain.coerceAtLeast(1e-6))
                    if (grDb > maxLim) maxLim = grDb
                }
                val cF = ceilingLin.toFloat()
                l = (outL * limGain.toFloat()).coerceIn(-cF, cF)
                r = (outR * limGain.toFloat()).coerceIn(-cF, cF)
            }

            left[i] = l
            right[i] = r
        }

        lastGlueGrDb = maxGlue.toFloat()
        lastLimiterGrDb = maxLim.toFloat()
    }
}
