package com.lucense.mixer

import com.lucense.mixer.audio.AudioFileIo
import com.lucense.mixer.audio.DemoSessionGenerator
import com.lucense.mixer.audio.ExportFormat
import com.lucense.mixer.audio.OfflineRenderer
import com.lucense.mixer.dsp.AutoAssistant
import com.lucense.mixer.dsp.AutoTrackInput
import com.lucense.mixer.dsp.BiquadFilter
import com.lucense.mixer.dsp.ChannelDsp
import com.lucense.mixer.dsp.ChannelSettings
import com.lucense.mixer.dsp.LoudnessMeter
import com.lucense.mixer.dsp.MASTER_PRESETS
import com.lucense.mixer.dsp.MasterDsp
import com.lucense.mixer.dsp.TrackRole
import com.lucense.mixer.dsp.dbToLinear
import java.io.File
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DspEngineTest {

    private fun sine(freqHz: Double, amp: Float, seconds: Double, sr: Int = 44_100): FloatArray {
        val n = (seconds * sr).toInt()
        return FloatArray(n) { i -> (sin(2.0 * PI * freqHz * i / sr) * amp).toFloat() }
    }

    private fun rms(buf: FloatArray): Double {
        var sum = 0.0
        for (x in buf) sum += x.toDouble() * x
        return sqrt(sum / buf.size.coerceAtLeast(1))
    }

    @Test
    fun `high pass filter attenuates 40 Hz and passes 4 kHz`() {
        val sr = 44_100
        val low = sine(40.0, 0.5f, 0.5, sr)
        val high = sine(4_000.0, 0.5f, 0.5, sr)
        val fLow = BiquadFilter().apply { setHighPass(sr.toDouble(), 160.0) }
        val fHigh = BiquadFilter().apply { setHighPass(sr.toDouble(), 160.0) }
        val lowOut = FloatArray(low.size) { fLow.processLeft(low[it]) }
        val highOut = FloatArray(high.size) { fHigh.processLeft(high[it]) }
        val lowAtten = rms(lowOut) / rms(low)
        val highGain = rms(highOut) / rms(high)
        assertTrue(lowAtten < 0.15, "Expected heavy 40 Hz attenuation, got ratio $lowAtten")
        assertTrue(highGain > 0.95, "Expected 4 kHz pass-through, got ratio $highGain")
    }

    @Test
    fun `channel dsp handles mute, pan, width, and compression gain reduction`() {
        val sr = 44_100
        val l = sine(440.0, 0.8f, 0.4, sr)
        val r = l.copyOf()
        val dsp = ChannelDsp(sr)

        // Mute zeroes output
        val ml = l.copyOf(); val mr = r.copyOf()
        dsp.processBlock(ml, mr, ml.size, ChannelSettings(muted = true), audible = true, null, null)
        assertEquals(0f, ml.maxOf { abs(it) })

        // Hard left pan silences right channel
        dsp.reset()
        val pl = l.copyOf(); val pr = r.copyOf()
        dsp.processBlock(pl, pr, pl.size, ChannelSettings(pan = -1f), audible = true, null, null)
        assertTrue(rms(pl) > 0.5 && rms(pr) < 0.001, "Expected hard-left pan, L=${rms(pl)} R=${rms(pr)}")

        // One-knob compressor yields measurable GR on hot signal
        dsp.reset()
        val cl = l.copyOf(); val cr = r.copyOf()
        dsp.processBlock(cl, cr, cl.size, ChannelSettings(compAmount = 0.85f), audible = true, null, null)
        assertTrue(dsp.lastGainReductionDb > 2.0f, "Expected compressor GR > 2 dB, got ${dsp.lastGainReductionDb}")
    }

    @Test
    fun `master brickwall limiter strictly respects ceiling`() {
        val sr = 44_100
        val l = sine(1000.0, 1.5f, 0.5, sr)
        val r = sine(1000.0, 1.5f, 0.5, sr)
        val ceilingDb = -1.0f
        val ceilingLin = dbToLinear(ceilingDb)
        val master = MasterDsp(sr)
        val settings = MASTER_PRESETS.first().settings.copy(
            eqEnabled = false,
            glueEnabled = false,
            warmthEnabled = false,
            imagerEnabled = false,
            limiterEnabled = true,
            limiterDriveDb = 12f,
            limiterCeilingDb = ceilingDb
        )
        master.processBlock(l, r, l.size, settings, bypassed = false)
        val peak = max(l.maxOf { abs(it) }, r.maxOf { abs(it) })
        assertTrue(peak <= ceilingLin + 0.0005f, "Peak $peak exceeded ceiling $ceilingLin")
        assertTrue(master.lastLimiterGrDb > 6f, "Expected significant limiter GR, got ${master.lastLimiterGrDb}")
    }

    @Test
    fun `mono bass sums sub 120 Hz stereo side energy`() {
        val sr = 44_100
        val l = sine(60.0, 0.5f, 0.5, sr)
        val r = FloatArray(l.size) { -l[it] } // 100% out-of-phase sub bass
        val master = MasterDsp(sr)
        val settings = MASTER_PRESETS.first().settings.copy(
            eqEnabled = false,
            glueEnabled = false,
            warmthEnabled = false,
            imagerEnabled = true,
            stereoWidth = 1.0f,
            monoBass = true,
            limiterEnabled = false
        )
        master.processBlock(l, r, l.size, settings, bypassed = false)
        // After steady state (skip first 4000 samples transient), side signal should be heavily suppressed
        var sideSq = 0.0
        var n = 0
        for (i in 4000 until l.size) {
            val side = 0.5 * (l[i] - r[i])
            sideSq += side * side
            n++
        }
        val sideRms = sqrt(sideSq / n)
        assertTrue(sideRms < 0.08, "Expected sub-120Hz side energy near 0, got $sideRms")
    }

    @Test
    fun `loudness meter measures -14 dBFS stereo sine accurately`() {
        val sr = 44_100
        val amp = dbToLinear(-14.0f) * sqrt(2.0).toFloat() // RMS = -14 dBFS
        val l = sine(1000.0, amp, 2.0, sr)
        val r = l.copyOf()
        val (lufs, tp) = LoudnessMeter.measureIntegrated(l, r, sr)
        // ITU-R BS.1770-4 stereo dual-channel 1 kHz sine RMS -14 dBFS reads ~ -11.0 LUFS (+3 dB dual-channel sum)
        assertTrue(lufs in -11.6f..-10.4f, "Expected ~-11.0 LUFS for dual -14 dBFS 1kHz sine, got $lufs")
        assertTrue(tp in -11.6f..-10.3f, "Expected reasonable dBTP, got $tp")
    }

    @Test
    fun `auto balance, auto master, and offline wav export work end to end`() {
        val tracks = DemoSessionGenerator.generate(44_100)
        assertEquals(4, tracks.size)
        val balanced = AutoAssistant.autoBalanceMix(
            tracks.map { AutoTrackInput(it.id, it.role, it.left, it.right, it.settings) },
            44_100
        )
        assertEquals(4, balanced.size)

        val balancedTracks = tracks.map { it.copy(settings = balanced[it.id] ?: it.settings) }
        val (preL, preR) = OfflineRenderer.renderPreMaster(balancedTracks, 44_100)
        val report = AutoAssistant.autoMaster(preL, preR, 44_100, MASTER_PRESETS.first { it.id == "streaming" }.settings)
        assertTrue(
            abs(report.predictedLufs - (-14.0f)) <= 0.7f,
            "Auto-Master predicted ${report.predictedLufs} LUFS, expected near -14.0"
        )

        val tmpDir = Files.createTempDirectory("lucense-mixer-test-").toFile()
        try {
            for (fmt in listOf(ExportFormat.WAV_24, ExportFormat.WAV_16)) {
                val outFile = File(tmpDir, "out-${fmt.name}.wav")
                val res = OfflineRenderer.renderAndExport(
                    tracks = balancedTracks,
                    masterSettings = report.settings,
                    outputFile = outFile,
                    format = fmt,
                    exportSampleRate = 44_100,
                    normalizeToTarget = true
                )
                assertTrue(outFile.isFile && outFile.length() > 100_000L, "Exported ${fmt.label} should be valid non-empty file")
                val decoded = AudioFileIo.decode(outFile, 44_100)
                assertTrue(decoded.frames > 44_100 * 10, "Decoded duration should match demo track")
                assertTrue(abs(res.integratedLufs - (-14.0f)) <= 0.8f, "Final LUFS ${res.integratedLufs} off target")
                assertTrue(res.truePeakDbtp <= -0.8f, "Final True Peak ${res.truePeakDbtp} exceeded safe margin")
            }
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun `role guessing detects stems accurately`() {
        assertEquals(TrackRole.VOCALS, TrackRole.guessFromName("01_Lead_Vocals_Dry"))
        assertEquals(TrackRole.DRUMS, TrackRole.guessFromName("drum_bus_stem"))
        assertEquals(TrackRole.BASS, TrackRole.guessFromName("808_sub_bass"))
        assertEquals(TrackRole.KEYS, TrackRole.guessFromName("warm_synth_pad"))
        assertEquals(TrackRole.GUITAR, TrackRole.guessFromName("acoustic_gtr_L"))
    }
}
