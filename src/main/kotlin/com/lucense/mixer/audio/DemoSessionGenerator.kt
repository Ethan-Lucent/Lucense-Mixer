package com.lucense.mixer.audio

import com.lucense.mixer.dsp.ChannelSettings
import com.lucense.mixer.dsp.TrackRole
import com.lucense.mixer.dsp.VoiceFxMode
import java.util.UUID
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

data class VoiceDemoBundle(
    val tracks: List<MixerTrack>,
    val sources: Map<String, ClipSource>,
    val markers: List<TimelineMarker>
)

/**
 * Generates instant loopable demo sessions directly in memory:
 *  - 4-stem synthwave music session (`generate`)
 *  - Voice & FX Studio showcase with narrated formant phrases, music bed, stitched SFX,
 *    vinyl crackle ambience, and named markers (`generateVoiceFxDemo`)
 */
object DemoSessionGenerator {

    fun generate(sampleRate: Int = 44_100): List<MixerTrack> {
        val bpm = 112.0
        val beatSec = 60.0 / bpm
        val beats = 16
        val totalBeats = beats * 2
        val totalFrames = (totalBeats * beatSec * sampleRate).toInt()

        val drumsL = FloatArray(totalFrames); val drumsR = FloatArray(totalFrames)
        val bassL = FloatArray(totalFrames); val bassR = FloatArray(totalFrames)
        val padL = FloatArray(totalFrames); val padR = FloatArray(totalFrames)
        val leadL = FloatArray(totalFrames); val leadR = FloatArray(totalFrames)

        val rng = Random(42)
        val roots = doubleArrayOf(55.0, 43.65, 65.41, 49.00)
        val chords = arrayOf(
            doubleArrayOf(220.0, 261.63, 329.63),
            doubleArrayOf(174.61, 220.0, 261.63),
            doubleArrayOf(261.63, 329.63, 392.0),
            doubleArrayOf(196.0, 246.94, 293.66)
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

        fun makeTrack(name: String, role: TrackRole, l: FloatArray, r: FloatArray, gainDb: Float, pan: Float, rev: Float): MixerTrack {
            val id = UUID.randomUUID().toString()
            return MixerTrack(
                id = id,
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
        }

        return listOf(
            makeTrack("Lead Synth (Vocal Slot)", TrackRole.VOCALS, leadL, leadR, gainDb = -1.5f, pan = 0f, rev = 0.28f),
            makeTrack("Drums (112 BPM)", TrackRole.DRUMS, drumsL, drumsR, gainDb = -0.5f, pan = 0f, rev = 0.08f),
            makeTrack("Sub & Saw Bass", TrackRole.BASS, bassL, bassR, gainDb = -2.0f, pan = 0f, rev = 0f),
            makeTrack("Warm Pad Chords", TrackRole.KEYS, padL, padR, gainDb = -4.0f, pan = 0f, rev = 0.30f)
        )
    }

    /**
     * Generates a 14-second Voice & FX Studio demo showcasing multi-clip dialogue lanes,
     * stitched procedural SFX/ambience, named timeline markers, and ducking-ready music bed.
     */
    fun generateVoiceFxDemo(sampleRate: Int = 44_100): VoiceDemoBundle {
        val totalFrames = (14.0 * sampleRate).toInt()
        val rng = Random(2026)

        // Synthesize natural-cadence formant voice phrases (2 takes so users see multi-clip cuts)
        fun synthPhrase(durSec: Double, baseHz: Double, seed: Int): Pair<FloatArray, FloatArray> {
            val n = (durSec * sampleRate).toInt()
            val l = FloatArray(n)
            val r = FloatArray(n)
            val rLocal = Random(seed)
            var phase = 0.0
            var lp = 0.0
            for (i in 0 until n) {
                val t = i.toDouble() / sampleRate
                // Syllabic cadence envelope with crisp micro-pauses
                val syl = (0.5 + 0.5 * sin(2.0 * PI * 3.4 * t + seed * 0.4)).coerceIn(0.0, 1.0)
                val edge = minOf(t / 0.04, (durSec - t) / 0.06, 1.0).coerceIn(0.0, 1.0)
                val pitch = baseHz * (1.0 + 0.14 * sin(2.0 * PI * 1.15 * t) - 0.05 * (t / durSec))
                phase += pitch / sampleRate
                val glottal = sin(2.0 * PI * phase) * 0.55 +
                    sin(4.0 * PI * phase) * 0.32 +
                    sin(6.0 * PI * phase) * 0.18 +
                    sin(10.0 * PI * phase) * 0.09
                val breath = (rLocal.nextDouble() * 2.0 - 1.0) * 0.04
                val raw = (glottal + breath) * (0.28 + 0.72 * syl * syl) * edge
                lp = lp * 0.72 + raw * 0.28
                val s = (tanh(lp * 1.35) * 0.72).toFloat()
                l[i] = s
                r[i] = s
            }
            return l to r
        }

        val (v1L, v1R) = synthPhrase(3.1, 148.0, 11)
        val (v2L, v2R) = synthPhrase(3.6, 156.0, 29)
        val (v3L, v3R) = synthPhrase(2.5, 142.0, 53)

        val v1Src = ClipSource(UUID.randomUUID().toString(), "Voice Take 1 — Intro", null, null, sampleRate, v1L, v1R, AudioFileIo.buildWaveformPeaks(v1L, v1R), "Demo Voice")
        val v2Src = ClipSource(UUID.randomUUID().toString(), "Voice Take 2 — Story", null, null, sampleRate, v2L, v2R, AudioFileIo.buildWaveformPeaks(v2L, v2R), "Demo Voice")
        val v3Src = ClipSource(UUID.randomUUID().toString(), "Voice Take 3 — Outro", null, null, sampleRate, v3L, v3R, AudioFileIo.buildWaveformPeaks(v3L, v3R), "Demo Voice")

        // Warm ambient chord bed (full 14s)
        val bedL = FloatArray(totalFrames)
        val bedR = FloatArray(totalFrames)
        val chords = arrayOf(
            doubleArrayOf(196.0, 246.94, 293.66),
            doubleArrayOf(164.81, 207.65, 246.94),
            doubleArrayOf(220.0, 261.63, 329.63),
            doubleArrayOf(174.61, 220.0, 261.63)
        )
        var bLpL = 0.0; var bLpR = 0.0
        for (i in 0 until totalFrames) {
            val t = i.toDouble() / sampleRate
            val ch = chords[(t / 3.5).toInt() % chords.size]
            var sL = 0.0; var sR = 0.0
            for (k in ch.indices) {
                val f = ch[k]
                sL += sin(2.0 * PI * (f * 0.998) * t + k) * 0.22
                sR += sin(2.0 * PI * (f * 1.002) * t + k * 1.2) * 0.22
            }
            val pulse = 0.72 + 0.28 * sin(2.0 * PI * 0.5 * t)
            bLpL = bLpL * 0.94 + sL * pulse * 0.06
            bLpR = bLpR * 0.94 + sR * pulse * 0.06
            val subtle = (rng.nextDouble() * 2.0 - 1.0) * 0.004
            bedL[i] = (bLpL + subtle).toFloat()
            bedR[i] = (bLpR + subtle).toFloat()
        }
        val bedSrc = ClipSource(UUID.randomUUID().toString(), "Warm Podcast Bed", null, null, sampleRate, bedL, bedR, AudioFileIo.buildWaveformPeaks(bedL, bedR), "Demo Music")

        // Stitched procedural SFX & Noise
        val whooshAudio = SfxLibrary.synthesize("whoosh", sampleRate, 1.3)
        val whooshSrc = ClipSource(UUID.randomUUID().toString(), "Cinematic Whoosh", null, "whoosh", sampleRate, whooshAudio.left, whooshAudio.right, whooshAudio.waveformPeaks, whooshAudio.sourceLabel)
        val chimeAudio = SfxLibrary.synthesize("chime", sampleRate, 1.2)
        val chimeSrc = ClipSource(UUID.randomUUID().toString(), "Broadcast Chime", null, "chime", sampleRate, chimeAudio.left, chimeAudio.right, chimeAudio.waveformPeaks, chimeAudio.sourceLabel)
        val vinylAudio = SfxLibrary.synthesize("vinyl_crackle", sampleRate, 12.0)
        val vinylSrc = ClipSource(UUID.randomUUID().toString(), "Warm Vinyl Crackle", null, "vinyl_crackle", sampleRate, vinylAudio.left, vinylAudio.right, vinylAudio.waveformPeaks, vinylAudio.sourceLabel)

        val voiceTrack = MixerTrack(
            id = UUID.randomUUID().toString(),
            name = "Voice Over",
            role = TrackRole.VOCALS,
            filePath = null,
            sampleRate = sampleRate,
            left = v1L,
            right = v1R,
            waveformPeaks = v1Src.waveformPeaks,
            sourceLabel = "Demo Voice",
            settings = ChannelSettings(
                gainDb = 0f,
                hpfHz = 85f,
                eqLowDb = 1.0f,
                eqMidDb = 1.5f,
                eqHighDb = 2.5f,
                compAmount = 0.55f,
                reverbSend = 0.08f,
                gateThresholdDb = -44f,
                deEsserAmount = 0.45f,
                voiceFx = VoiceFxMode.BROADCAST,
                presetName = "Podcast Voice"
            ),
            clips = listOf(
                TimelineClip(UUID.randomUUID().toString(), v1Src.id, "Intro Take", startFrame = (0.7 * sampleRate).toInt(), durationFrames = v1Src.frames, fadeInFrames = (0.04 * sampleRate).toInt(), fadeOutFrames = (0.08 * sampleRate).toInt(), colorHex = TrackRole.VOCALS.colorHex),
                TimelineClip(UUID.randomUUID().toString(), v2Src.id, "Story Cut", startFrame = (5.0 * sampleRate).toInt(), durationFrames = v2Src.frames, fadeInFrames = (0.04 * sampleRate).toInt(), fadeOutFrames = (0.08 * sampleRate).toInt(), colorHex = TrackRole.VOCALS.colorHex),
                TimelineClip(UUID.randomUUID().toString(), v3Src.id, "Outro Callout", startFrame = (10.1 * sampleRate).toInt(), durationFrames = v3Src.frames, fadeInFrames = (0.04 * sampleRate).toInt(), fadeOutFrames = (0.14 * sampleRate).toInt(), colorHex = TrackRole.VOCALS.colorHex)
            )
        )

        val sfxTrack = MixerTrack(
            id = UUID.randomUUID().toString(),
            name = "SFX Transitions",
            role = TrackRole.SFX,
            filePath = null,
            sampleRate = sampleRate,
            left = whooshAudio.left,
            right = whooshAudio.right,
            waveformPeaks = whooshAudio.waveformPeaks,
            sourceLabel = "Built-in SFX",
            settings = ChannelSettings(gainDb = -5.5f, stereoWidth = 1.2f, reverbSend = 0.22f),
            clips = listOf(
                TimelineClip(UUID.randomUUID().toString(), chimeSrc.id, "Broadcast Chime", startFrame = (0.15 * sampleRate).toInt(), durationFrames = chimeSrc.frames, fadeOutFrames = (0.25 * sampleRate).toInt(), colorHex = 0xFF2DD4BF),
                TimelineClip(UUID.randomUUID().toString(), whooshSrc.id, "Cinematic Whoosh", startFrame = (3.8 * sampleRate).toInt(), durationFrames = whooshSrc.frames, fadeInFrames = (0.08 * sampleRate).toInt(), fadeOutFrames = (0.18 * sampleRate).toInt(), colorHex = 0xFF38BDF8),
                TimelineClip(UUID.randomUUID().toString(), whooshSrc.id, "Cinematic Whoosh", startFrame = (8.7 * sampleRate).toInt(), durationFrames = whooshSrc.frames, gainDb = -1.5f, fadeInFrames = (0.08 * sampleRate).toInt(), fadeOutFrames = (0.18 * sampleRate).toInt(), colorHex = 0xFF38BDF8)
            )
        )

        val noiseTrack = MixerTrack(
            id = UUID.randomUUID().toString(),
            name = "Ambience & Noise",
            role = TrackRole.NOISE,
            filePath = null,
            sampleRate = sampleRate,
            left = vinylAudio.left,
            right = vinylAudio.right,
            waveformPeaks = vinylAudio.waveformPeaks,
            sourceLabel = "Built-in Noise",
            settings = ChannelSettings(gainDb = -18.0f, hpfHz = 120f, stereoWidth = 1.25f, presetName = "Ambient Bed", duckingEnabled = false),
            clips = listOf(
                TimelineClip(UUID.randomUUID().toString(), vinylSrc.id, "Warm Vinyl Crackle", startFrame = 0, durationFrames = vinylSrc.frames, fadeInFrames = (0.8 * sampleRate).toInt(), fadeOutFrames = (1.2 * sampleRate).toInt(), colorHex = 0xFFD97706)
            )
        )

        val musicTrack = MixerTrack(
            id = UUID.randomUUID().toString(),
            name = "Music Bed",
            role = TrackRole.BEAT,
            filePath = null,
            sampleRate = sampleRate,
            left = bedL,
            right = bedR,
            waveformPeaks = bedSrc.waveformPeaks,
            sourceLabel = "Demo Music",
            settings = ChannelSettings(gainDb = -4.0f, eqHighDb = -1.5f, reverbSend = 0.2f, duckingEnabled = true),
            clips = listOf(
                TimelineClip(UUID.randomUUID().toString(), bedSrc.id, "Warm Podcast Bed", startFrame = 0, durationFrames = bedSrc.frames, fadeInFrames = (0.6 * sampleRate).toInt(), fadeOutFrames = (1.4 * sampleRate).toInt(), colorHex = TrackRole.BEAT.colorHex)
            )
        )

        val markers = listOf(
            TimelineMarker(UUID.randomUUID().toString(), (0.7 * sampleRate).toInt(), "Intro", 0xFF2DD4BF),
            TimelineMarker(UUID.randomUUID().toString(), (4.6 * sampleRate).toInt(), "Whoosh Cut", 0xFF38BDF8),
            TimelineMarker(UUID.randomUUID().toString(), (10.1 * sampleRate).toInt(), "Outro", 0xFFFF742E)
        )

        val sources = listOf(v1Src, v2Src, v3Src, bedSrc, whooshSrc, chimeSrc, vinylSrc).associateBy { it.id }
        return VoiceDemoBundle(listOf(voiceTrack, sfxTrack, noiseTrack, musicTrack), sources, markers)
    }
}
