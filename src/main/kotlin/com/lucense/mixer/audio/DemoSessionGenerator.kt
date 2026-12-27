package com.lucense.mixer.audio

import com.lucense.mixer.dsp.ChannelSettings
import com.lucense.mixer.dsp.TrackRole
import java.util.UUID
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Generates an instant, musical 4-stem synthwave groove (112 BPM, 16 s loopable)
 * directly in memory so users can test mixing, EQ, compression, Auto-Balance, and
 * Auto-Master on first launch without hunting for stem files.
 */
object DemoSessionGenerator {

    fun generate(sampleRate: Int = 44_100): List<MixerTrack> {
        val bpm = 112.0
        val beatSec = 60.0 / bpm
        val beats = 16 // 4 bars (~8.57 s) — repeated twice = ~17.1 s
        val totalBeats = beats * 2
        val totalFrames = (totalBeats * beatSec * sampleRate).toInt()

        val drumsL = FloatArray(totalFrames); val drumsR = FloatArray(totalFrames)
        val bassL = FloatArray(totalFrames); val bassR = FloatArray(totalFrames)
        val padL = FloatArray(totalFrames); val padR = FloatArray(totalFrames)
        val leadL = FloatArray(totalFrames); val leadR = FloatArray(totalFrames)

        val rng = Random(42)
        // Chord progression: Am - F - C - G (4 beats each)
        val roots = doubleArrayOf(55.0, 43.65, 65.41, 49.00)
        val chords = arrayOf(
            doubleArrayOf(220.0, 261.63, 329.63), // Am
            doubleArrayOf(174.61, 220.0, 261.63), // F
            doubleArrayOf(261.63, 329.63, 392.0), // C
            doubleArrayOf(196.0, 246.94, 293.66)  // G
        )
        val melodyFreqs = doubleArrayOf(
            440.0, 523.25, 659.25, 587.33, 523.25, 440.0, 392.0, 440.0,
            349.23, 440.0, 523.25, 659.25, 587.33, 523.25, 440.0, 392.0,
            523.25, 659.25, 783.99, 659.25, 587.33, 523.25, 440.0, 523.25,
            392.0, 493.88, 587.33, 659.25, 587.33, 493.88, 440.0, 392.0
        )

        var kickPhase = 0.0
        var bassPhase = 0.0
        var leadPhase = 0.0
        var padLpL = 0.0
        var padLpR = 0.0
        var bassLp = 0.0

        for (i in 0 until totalFrames) {
            val t = i.toDouble() / sampleRate
            val beatPos = t / beatSec
            val barIdx = (beatPos / 4.0).toInt() % 4
            val inBeat = beatPos - beatPos.toInt()
            val tInBeat = inBeat * beatSec

            // --- DRUMS: punchy kick on 1-2-3-4, crisp snare on 2 & 4, off-beat hats ---
            val beatInt = beatPos.toInt()
            val kickFreq = 52.0 + 130.0 * exp(-tInBeat * 34.0)
            kickPhase += 2.0 * PI * kickFreq / sampleRate
            val kickEnv = exp(-tInBeat * 8.5)
            val kick = (sin(kickPhase) * kickEnv * 0.72).toFloat()

            var snare = 0f
            if (beatInt % 2 == 1) {
                val nEnv = exp(-tInBeat * 18.0)
                val body = sin(2.0 * PI * 185.0 * tInBeat) * exp(-tInBeat * 22.0) * 0.35
                snare = (((rng.nextDouble() * 2.0 - 1.0) * 0.55 + body) * nEnv).toFloat()
            }
            val subBeat = (beatPos * 2.0) - (beatPos * 2.0).toInt()
            val tSub = subBeat * beatSec * 0.5
            val hat = ((rng.nextDouble() * 2.0 - 1.0) * exp(-tSub * 55.0) * 0.14).toFloat()
            val hatPan = if ((beatPos * 2.0).toInt() % 2 == 0) 0.15f else -0.15f
            drumsL[i] = kick + snare * 0.85f + hat * (1f - hatPan)
            drumsR[i] = kick + snare * 0.85f + hat * (1f + hatPan)

            // --- BASS: warm pulsing eighth-note synth bass ---
            val bassFreq = roots[barIdx]
            bassPhase += bassFreq / sampleRate
            val bassFrac = bassPhase - bassPhase.toInt()
            val saw = (bassFrac * 2.0 - 1.0)
            val sub = sin(2.0 * PI * bassPhase)
            val bRaw = 0.55 * saw + 0.55 * sub
            bassLp = bassLp * 0.88 + bRaw * 0.12
            val sidechain = (1.0 - exp(-tInBeat * 10.0)).coerceIn(0.25, 1.0)
            val bEnv = exp(-tSub * 4.2) * sidechain
            val bSample = (tanh(bassLp * 1.4) * bEnv * 0.52).toFloat()
            bassL[i] = bSample
            bassR[i] = bSample

            // --- WARM PAD: lush detuned triad chords ---
            val chord = chords[barIdx]
            var pL = 0.0
            var pR = 0.0
            for (c in chord.indices) {
                val f = chord[c]
                val v1 = sin(2.0 * PI * (f * 0.997) * t + c)
                val v2 = sin(2.0 * PI * (f * 1.003) * t + c * 1.7)
                val v3 = sin(2.0 * PI * (f * 2.0) * t) * 0.25
                pL += v1 + v3
                pR += v2 + v3
            }
            val barT = (beatPos % 4.0) * beatSec
            val pEnv = (1.0 - exp(-barT * 3.0)) * (0.68 + 0.32 * sidechain)
            padLpL = padLpL * 0.94 + (pL * 0.14 * pEnv) * 0.06
            padLpR = padLpR * 0.94 + (pR * 0.14 * pEnv) * 0.06
            padL[i] = (padLpL * 1.3).toFloat()
            padR[i] = (padLpR * 1.3).toFloat()

            // --- LEAD SYNTH: bright melodic pluck (acts as focal topline) ---
            val stepIdx = (beatPos * 2.0).toInt() % melodyFreqs.size
            val lFreq = melodyFreqs[stepIdx]
            leadPhase += lFreq / sampleRate
            val lFrac = leadPhase - leadPhase.toInt()
            val tri = (if (lFrac < 0.5) lFrac * 4.0 - 1.0 else 3.0 - lFrac * 4.0)
            val lSine = sin(2.0 * PI * leadPhase)
            val lEnv = exp(-tSub * 6.5) * (1.0 - exp(-tSub * 220.0))
            val lPan = sin(beatPos * 0.7) * 0.28
            val lSig = (0.55 * tri + 0.45 * lSine) * lEnv * 0.36
            leadL[i] = (lSig * (1.0 - lPan)).toFloat()
            leadR[i] = (lSig * (1.0 + lPan)).toFloat()
        }

        fun makeTrack(name: String, role: TrackRole, l: FloatArray, r: FloatArray, gainDb: Float, pan: Float, rev: Float): MixerTrack =
            MixerTrack(
                id = UUID.randomUUID().toString(),
                name = name,
                role = role,
                filePath = null,
                sampleRate = sampleRate,
                left = l,
                right = r,
                waveformPeaks = AudioFileIo.buildWaveformPeaks(l, r),
                sourceLabel = "Demo Synth",
                settings = ChannelSettings(gainDb = gainDb, pan = pan, reverbSend = rev)
            )

        return listOf(
            makeTrack("Lead Synth (Vocal Slot)", TrackRole.VOCALS, leadL, leadR, gainDb = -1.5f, pan = 0f, rev = 0.28f),
            makeTrack("Drums (112 BPM)", TrackRole.DRUMS, drumsL, drumsR, gainDb = -0.5f, pan = 0f, rev = 0.08f),
            makeTrack("Sub & Saw Bass", TrackRole.BASS, bassL, bassR, gainDb = -2.0f, pan = 0f, rev = 0f),
            makeTrack("Warm Pad Chords", TrackRole.KEYS, padL, padR, gainDb = -4.0f, pan = 0f, rev = 0.30f)
        )
    }
}
