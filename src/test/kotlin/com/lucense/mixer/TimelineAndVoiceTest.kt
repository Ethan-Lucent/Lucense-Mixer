package com.lucense.mixer

import com.lucense.mixer.audio.ClipSource
import com.lucense.mixer.audio.DemoSessionGenerator
import com.lucense.mixer.audio.ExportFormat
import com.lucense.mixer.audio.FadeCurve
import com.lucense.mixer.audio.MixerTrack
import com.lucense.mixer.audio.OfflineRenderer
import com.lucense.mixer.audio.ProjectIo
import com.lucense.mixer.audio.SFX_PRESETS
import com.lucense.mixer.audio.SavedClipSource
import com.lucense.mixer.audio.SavedProject
import com.lucense.mixer.audio.SavedTrack
import com.lucense.mixer.audio.SfxLibrary
import com.lucense.mixer.audio.TimelineClip
import com.lucense.mixer.audio.TimelineEditor
import com.lucense.mixer.audio.TimelineMarker
import com.lucense.mixer.dsp.AutoDucking
import com.lucense.mixer.dsp.AutomationPoint
import com.lucense.mixer.dsp.ChannelDsp
import com.lucense.mixer.dsp.ChannelSettings
import com.lucense.mixer.dsp.DuckingConfig
import com.lucense.mixer.dsp.MASTER_PRESETS
import com.lucense.mixer.dsp.TrackRole
import com.lucense.mixer.dsp.VoiceFxMode
import com.lucense.mixer.dsp.dbToLinear
import java.io.File
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TimelineAndVoiceTest {

    private fun sine(freqHz: Double, amp: Float, seconds: Double, sr: Int = 44_100): FloatArray {
        val n = (seconds * sr).toInt()
        return FloatArray(n) { i -> (sin(2.0 * PI * freqHz * i / sr) * amp).toFloat() }
    }

    private fun rms(buf: FloatArray, start: Int = 0, end: Int = buf.size): Double {
        var sum = 0.0
        val count = (end - start).coerceAtLeast(1)
        for (i in start until end) sum += buf[i].toDouble() * buf[i]
        return sqrt(sum / count)
    }

    private fun simpleTrack(id: String = "t1", frames: Int = 44_100 * 4): Pair<MixerTrack, ClipSource> {
        val data = FloatArray(frames) { i -> (i % 1000) / 1000f - 0.5f }
        val src = ClipSource("s1", "Take", null, null, 44_100, data, data.copyOf(), FloatArray(64), "Test")
        val clip = TimelineClip("c1", src.id, "Take", startFrame = 0, sourceInFrame = 0, durationFrames = frames)
        val track = MixerTrack(id, "Voice", TrackRole.VOCALS, null, 44_100, data, data.copyOf(), FloatArray(64), "Test", clips = listOf(clip))
        return track to src
    }

    @Test
    fun `razor split preserves exact continuous sample frames`() {
        val (track, src) = simpleTrack()
        val splitPoint = 44_100 * 2
        val result = TimelineEditor.splitClipAt(listOf(track), track.id, "c1", splitPoint)
        val clips = result.first().clips
        assertEquals(2, clips.size)
        assertEquals(0, clips[0].startFrame)
        assertEquals(splitPoint, clips[0].durationFrames)
        assertEquals(splitPoint, clips[1].startFrame)
        assertEquals(splitPoint, clips[1].sourceInFrame)
        assertEquals(44_100 * 4 - splitPoint, clips[1].durationFrames)

        // Verify exact rendered audio matches unsplit clip sample-for-sample
        val sources = mapOf(src.id to src)
        val outUnsplitL = FloatArray(1024); val outUnsplitR = FloatArray(1024)
        val outSplitL = FloatArray(1024); val outSplitR = FloatArray(1024)
        val start = splitPoint - 512
        TimelineEditor.renderTrackBlock(track, sources, start, 1024, 44_100, outUnsplitL, outUnsplitR)
        TimelineEditor.renderTrackBlock(result.first(), sources, start, 1024, 44_100, outSplitL, outSplitR)
        for (i in 0 until 1024) {
            assertEquals(outUnsplitL[i], outSplitL[i], 1e-6f, "Sample mismatch across razor cut at index $i")
        }
    }

    @Test
    fun `trim left and right clamp cleanly within source bounds`() {
        val (track, src) = simpleTrack(frames = 44_100 * 4)
        val movedRight = TimelineEditor.trimClipLeft(listOf(track), "c1", 22_050, src.frames)
        val c1 = movedRight.first().clips.first()
        assertEquals(22_050, c1.startFrame)
        assertEquals(22_050, c1.sourceInFrame)
        assertEquals(44_100 * 4 - 22_050, c1.durationFrames)

        // Attempting to trim left past sourceInFrame=0 clamps cleanly
        val clampedLeft = TimelineEditor.trimClipLeft(movedRight, "c1", -5000, src.frames)
        assertEquals(0, clampedLeft.first().clips.first().sourceInFrame)

        // Attempting to trim right past source length clamps to sourceFrames
        val clampedRight = TimelineEditor.trimClipRight(listOf(track), "c1", 44_100 * 10, src.frames)
        assertEquals(src.frames, clampedRight.first().clips.first().endFrame)
    }

    @Test
    fun `delete and ripple delete behave accurately`() {
        val data = FloatArray(44_100 * 2) { 0.1f }
        val t = MixerTrack(
            "t1", "Voice", TrackRole.VOCALS, null, 44_100, data, data, FloatArray(16), "Test",
            clips = listOf(
                TimelineClip("a", "s1", "A", startFrame = 0, durationFrames = 10_000),
                TimelineClip("b", "s1", "B", startFrame = 15_000, durationFrames = 10_000),
                TimelineClip("c", "s1", "C", startFrame = 30_000, durationFrames = 10_000)
            )
        )
        val normalDel = TimelineEditor.deleteClip(listOf(t), "b", ripple = false).first().clips
        assertEquals(2, normalDel.size)
        assertEquals(30_000, normalDel[1].startFrame)

        val rippleDel = TimelineEditor.deleteClip(listOf(t), "b", ripple = true).first().clips
        assertEquals(2, rippleDel.size)
        assertEquals(20_000, rippleDel[1].startFrame)
    }

    @Test
    fun `all 16 procedural SFX and noise presets synthesize cleanly`() {
        assertEquals(16, SFX_PRESETS.size)
        for (preset in SFX_PRESETS) {
            val audio = SfxLibrary.synthesize(preset.id, 44_100, durationSec = minOf(preset.defaultDurationSec, 1.0))
            assertTrue(audio.frames >= 4410, "Preset ${preset.id} too short")
            var peak = 0f
            for (i in 0 until audio.frames) {
                assertTrue(audio.left[i].isFinite() && audio.right[i].isFinite(), "Non-finite sample in ${preset.id}")
                val p = maxOf(abs(audio.left[i]), abs(audio.right[i]))
                if (p > peak) peak = p
            }
            assertTrue(peak > 0.005f, "Preset ${preset.id} is silent (peak=$peak)")
            assertTrue(peak <= 0.96f, "Preset ${preset.id} clips (peak=$peak)")
        }
    }

    @Test
    fun `auto ducking detects speech and lowers music bed during voice regions`() {
        val sr = 44_100
        val total = sr * 4
        val voiceL = FloatArray(total)
        val voiceR = FloatArray(total)
        // Speech burst strictly from 1.0s to 2.5s
        val speechStart = sr
        val speechEnd = (2.5 * sr).toInt()
        for (i in speechStart until speechEnd) {
            val s = (sin(2.0 * PI * 220.0 * i / sr) * 0.45).toFloat()
            voiceL[i] = s; voiceR[i] = s
        }

        val env = AutoDucking.envelopeDb(voiceL, voiceR, sr, hopSec = 0.01f, windowSec = 0.05f)
        val regions = AutoDucking.activity(env, 0.01f, AutoDucking.sensitivityThresholdDb(5f), 0.12f, 0.35f)
        assertEquals(1, regions.size, "Expected 1 detected speech region, got $regions")
        assertTrue(regions[0].first in 0.92..1.08 && regions[0].second in 2.42..2.58)

        val kfs = AutoDucking.duckKeyframes(regions, 0.0, 4.0, baseDb = 0.0, reduceDb = 12.0, fadeSec = 0.25)
        assertTrue(kfs.size >= 4)
        val points = kfs.map { (sec, db) -> AutomationPoint((sec * sr).toInt(), db.toFloat()) }
        val music = sine(330.0, 0.4f, 4.0, sr)
        val mSrc = ClipSource("m1", "Music", null, null, sr, music, music, FloatArray(32), "Test")
        val mTrack = MixerTrack(
            "tm", "Music", TrackRole.BEAT, null, sr, music, music, FloatArray(32), "Test",
            clips = listOf(TimelineClip("cm", mSrc.id, "Music", 0, durationFrames = total, automation = points))
        )
        val (outL, _) = OfflineRenderer.renderPreMaster(listOf(mTrack), sr, clipSources = mapOf(mSrc.id to mSrc))
        val preRms = rms(outL, 0, (0.5 * sr).toInt())
        val duckedRms = rms(outL, (1.4 * sr).toInt(), (2.1 * sr).toInt())
        assertTrue(duckedRms < preRms * 0.32, "Expected ~-12dB ducking, pre=$preRms ducked=$duckedRms")
    }

    @Test
    fun `noise gate, de-esser, and voice character FX process audio cleanly`() {
        val sr = 44_100
        // Noise gate silences -55 dBFS floor when threshold is -35 dB
        val quietAmp = dbToLinear(-55f)
        val qL = sine(200.0, quietAmp, 0.4, sr)
        val qR = qL.copyOf()
        val dsp = ChannelDsp(sr)
        dsp.processBlock(qL, qR, qL.size, ChannelSettings(gateThresholdDb = -35f), true, null, null)
        assertTrue(rms(qL, qL.size / 2, qL.size) < quietAmp * 0.15, "Gate should suppress -55 dBFS floor")

        // De-esser reduces 6.8 kHz sibilance much more than 400 Hz tone
        dsp.reset()
        val sibL = sine(6800.0, 0.55f, 0.5, sr); val sibR = sibL.copyOf()
        dsp.processBlock(sibL, sibR, sibL.size, ChannelSettings(deEsserAmount = 0.9f), true, null, null)
        dsp.reset()
        val midL = sine(400.0, 0.55f, 0.5, sr); val midR = midL.copyOf()
        dsp.processBlock(midL, midR, midL.size, ChannelSettings(deEsserAmount = 0.9f), true, null, null)
        val sibRatio = rms(sibL, sr / 5, sibL.size) / rms(sine(6800.0, 0.55f, 0.5, sr))
        val midRatio = rms(midL, sr / 5, midL.size) / rms(sine(400.0, 0.55f, 0.5, sr))
        assertTrue(sibRatio < midRatio * 0.72, "De-esser should tame 6.8kHz ($sibRatio) more than 400Hz ($midRatio)")

        // Every VoiceFxMode produces finite non-silent output
        for (mode in VoiceFxMode.entries) {
            dsp.reset()
            val vL = sine(900.0, 0.35f, 0.3, sr); val vR = vL.copyOf()
            dsp.processBlock(vL, vR, vL.size, ChannelSettings(voiceFx = mode), true, null, null)
            assertTrue(vL.all { it.isFinite() } && rms(vL) > 0.02, "VoiceFX $mode failed")
        }
    }

    @Test
    fun `project io v2 round trips clips, markers, sfx, automation and loads v1 files`() {
        val tmp = Files.createTempFile("lucense-mixer-v2-", ".lmix").toFile()
        try {
            val saved = SavedProject(
                name = "Podcast Ep 1",
                sampleRate = 44_100,
                master = MASTER_PRESETS.first { it.id == "podcast" }.settings,
                clipSources = listOf(
                    SavedClipSource("src-fx", "Cinematic Whoosh", null, "whoosh", 1.4)
                ),
                markers = listOf(
                    TimelineMarker("mk1", 44_100, "Intro", 0xFF38BDF8)
                ),
                duckingConfig = DuckingConfig(sensitivity = 6.5f, reduceDb = 14f, fadeMs = 400f),
                tracks = listOf(
                    SavedTrack(
                        name = "SFX",
                        role = TrackRole.SFX,
                        filePath = null,
                        settings = ChannelSettings(
                            gateThresholdDb = -44f,
                            deEsserAmount = 0.5f,
                            voiceFx = VoiceFxMode.BROADCAST,
                            duckingEnabled = true
                        ),
                        locked = true,
                        clips = listOf(
                            TimelineClip(
                                id = "clip-1",
                                sourceId = "src-fx",
                                name = "Whoosh Hit",
                                startFrame = 12_000,
                                durationFrames = 44_100,
                                gainDb = -2.5f,
                                fadeInFrames = 2_200,
                                fadeOutFrames = 4_400,
                                fadeCurve = FadeCurve.LINEAR,
                                automation = listOf(AutomationPoint(12_000, 0f), AutomationPoint(22_000, -12f))
                            )
                        )
                    )
                )
            )
            ProjectIo.save(tmp, saved)
            val loaded = ProjectIo.load(tmp)
            assertEquals("Podcast Ep 1", loaded.name)
            assertEquals(1, loaded.clipSources.size)
            assertEquals("whoosh", loaded.clipSources[0].sfxPresetId)
            assertEquals(1, loaded.markers.size)
            assertEquals("Intro", loaded.markers[0].label)
            assertEquals(14f, loaded.duckingConfig.reduceDb)
            val t = loaded.tracks[0]
            assertEquals(true, t.locked)
            assertEquals(-44f, t.settings.gateThresholdDb)
            assertEquals(0.5f, t.settings.deEsserAmount)
            assertEquals(VoiceFxMode.BROADCAST, t.settings.voiceFx)
            assertEquals(FadeCurve.LINEAR, t.clips[0].fadeCurve)
            assertEquals(2, t.clips[0].automation.size)

            // Backwards compatibility with v1 JSON
            tmp.writeText(
                """{"format":"lucense-mixer-project","version":1,"name":"Old Session","sampleRate":48000,"tracks":[{"name":"Vocals","role":"VOCALS","filePath":"/tmp/v.wav","settings":{"gainDb":-2.0}}]}""",
                Charsets.UTF_8
            )
            val v1 = ProjectIo.load(tmp)
            assertEquals("Old Session", v1.name)
            assertEquals(48_000, v1.sampleRate)
            assertEquals(1, v1.tracks.size)
            assertEquals(VoiceFxMode.NONE, v1.tracks[0].settings.voiceFx)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun `voice and fx demo exports end to end to valid WAV`() {
        val bundle = DemoSessionGenerator.generateVoiceFxDemo(44_100)
        assertEquals(4, bundle.tracks.size)
        assertEquals(3, bundle.markers.size)
        assertNotNull(bundle.sources.values.firstOrNull { it.sfxPresetId == "whoosh" })

        val tmpDir = Files.createTempDirectory("lucense-voice-demo-").toFile()
        try {
            val outFile = File(tmpDir, "voice-demo.wav")
            val res = OfflineRenderer.renderAndExport(
                tracks = bundle.tracks,
                masterSettings = MASTER_PRESETS.first { it.id == "podcast" }.settings,
                outputFile = outFile,
                format = ExportFormat.WAV_24,
                exportSampleRate = 44_100,
                normalizeToTarget = true,
                clipSources = bundle.sources
            )
            assertTrue(outFile.isFile && outFile.length() > 100_000L)
            assertTrue(res.durationSec > 10.0)
            assertTrue(res.truePeakDbtp <= -0.5f)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun `engine defaults to easy mode on home page and toggles pro mode cleanly`() {
        com.lucense.mixer.audio.MixerEngine().use { engine ->
            assertEquals(com.lucense.mixer.audio.AppPage.HOME, engine.state.value.activePage)
            assertEquals(false, engine.state.value.proMode)

            engine.setProMode(true)
            assertEquals(true, engine.state.value.proMode)

            engine.setPage(com.lucense.mixer.audio.AppPage.SFX)
            assertEquals(com.lucense.mixer.audio.AppPage.SFX, engine.state.value.activePage)

            engine.loadVoiceDemoSession()
            assertEquals(com.lucense.mixer.audio.AppPage.VOICE, engine.state.value.activePage)
            assertEquals(4, engine.state.value.tracks.size)
        }
    }
}
