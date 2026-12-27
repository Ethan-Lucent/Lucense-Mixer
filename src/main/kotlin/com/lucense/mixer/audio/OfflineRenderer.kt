package com.lucense.mixer.audio

import com.lucense.mixer.dsp.ChannelDsp
import com.lucense.mixer.dsp.LoudnessMeter
import com.lucense.mixer.dsp.MasterDsp
import com.lucense.mixer.dsp.MasterSettings
import com.lucense.mixer.dsp.StereoReverb
import java.io.File
import kotlin.math.abs

data class RenderResult(
    val outputFile: File,
    val sampleRate: Int,
    val durationSec: Double,
    val integratedLufs: Float,
    val truePeakDbtp: Float
)

/**
 * Faster-than-real-time renderer sharing the exact same TimelineEditor -> ChannelDsp ->
 * StereoReverb -> MasterDsp chain as live playback. Supports optional 2-pass target LUFS normalization.
 */
object OfflineRenderer {

    /** Renders the pre-master summed mix (used by Auto-Master & Auto-Ducking analysis). */
    fun renderPreMaster(
        tracks: List<MixerTrack>,
        sampleRate: Int,
        maxFrames: Int = Int.MAX_VALUE,
        clipSources: Map<String, ClipSource> = emptyMap()
    ): Pair<FloatArray, FloatArray> {
        val total = minOf(TimelineEditor.computeTotalFrames(tracks), maxFrames)
        if (total <= 0) return FloatArray(0) to FloatArray(0)
        val outL = FloatArray(total)
        val outR = FloatArray(total)
        val anySolo = tracks.any { it.settings.solo }
        val dsps = tracks.map { ChannelDsp(sampleRate) }
        val reverb = StereoReverb(sampleRate)

        val block = 1024
        val chL = FloatArray(block)
        val chR = FloatArray(block)
        val revL = FloatArray(block)
        val revR = FloatArray(block)

        var pos = 0
        while (pos < total) {
            val n = minOf(block, total - pos)
            revL.fill(0f, 0, n)
            revR.fill(0f, 0, n)
            for (ti in tracks.indices) {
                val t = tracks[ti]
                val audible = if (anySolo) t.settings.solo else true
                TimelineEditor.renderTrackBlock(t, clipSources, pos, n, sampleRate, chL, chR)
                dsps[ti].processBlock(chL, chR, n, t.settings, audible, revL, revR)
                for (i in 0 until n) {
                    outL[pos + i] += chL[i]
                    outR[pos + i] += chR[i]
                }
            }
            val blockOutL = FloatArray(n)
            val blockOutR = FloatArray(n)
            reverb.processAndAdd(revL, revR, blockOutL, blockOutR, n)
            for (i in 0 until n) {
                outL[pos + i] += blockOutL[i]
                outR[pos + i] += blockOutR[i]
            }
            pos += n
        }
        return outL to outR
    }

    fun renderAndExport(
        tracks: List<MixerTrack>,
        masterSettings: MasterSettings,
        outputFile: File,
        format: ExportFormat,
        exportSampleRate: Int,
        normalizeToTarget: Boolean,
        clipSources: Map<String, ClipSource> = emptyMap(),
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): RenderResult {
        val baseRate = tracks.firstOrNull()?.sampleRate ?: 44_100
        val total = TimelineEditor.computeTotalFrames(tracks)
        require(total > 0) { "Add at least one track before exporting." }

        onProgress(0.05f, "Summing timeline clips & applying voice/channel DSP…")
        val (preL, preR) = renderPreMaster(tracks, baseRate, clipSources = clipSources)

        var activeMaster = masterSettings
        if (normalizeToTarget && masterSettings.enabled) {
            onProgress(0.35f, "Matching target loudness (%.1f LUFS)…".format(masterSettings.targetLufs))
            for (pass in 0 until 4) {
                val (mL, mR) = applyMaster(preL, preR, baseRate, activeMaster)
                val (lufs, _) = LoudnessMeter.measureIntegrated(mL, mR, baseRate)
                val err = masterSettings.targetLufs - lufs
                if (abs(err) <= 0.25f) break
                val nextDrive = (activeMaster.limiterDriveDb + err * 0.9f).coerceIn(-12f, 18f)
                if (nextDrive == activeMaster.limiterDriveDb) break
                activeMaster = activeMaster.copy(limiterDriveDb = nextDrive)
            }
        }

        onProgress(0.65f, "Rendering master chain…")
        val (rawOutL, rawOutR) = applyMaster(preL, preR, baseRate, activeMaster)
        val (finalL, finalR) = AudioFileIo.resampleIfNeeded(rawOutL, rawOutR, baseRate, exportSampleRate)

        onProgress(0.82f, "Measuring final LUFS & True Peak…")
        val (finalLufs, finalTp) = LoudnessMeter.measureIntegrated(finalL, finalR, exportSampleRate)

        onProgress(0.90f, "Writing ${format.label}…")
        AudioFileIo.export(outputFile, finalL, finalR, exportSampleRate, format)

        onProgress(1f, "Export complete.")
        return RenderResult(
            outputFile = outputFile,
            sampleRate = exportSampleRate,
            durationSec = finalL.size.toDouble() / exportSampleRate,
            integratedLufs = finalLufs,
            truePeakDbtp = finalTp
        )
    }

    private fun applyMaster(
        preL: FloatArray,
        preR: FloatArray,
        sampleRate: Int,
        settings: MasterSettings
    ): Pair<FloatArray, FloatArray> {
        val total = preL.size
        val outL = preL.copyOf()
        val outR = preR.copyOf()
        val master = MasterDsp(sampleRate)
        val block = 1024
        val bL = FloatArray(block)
        val bR = FloatArray(block)
        var pos = 0
        while (pos < total) {
            val n = minOf(block, total - pos)
            System.arraycopy(outL, pos, bL, 0, n)
            System.arraycopy(outR, pos, bR, 0, n)
            master.processBlock(bL, bR, n, settings, bypassed = false)
            System.arraycopy(bL, 0, outL, pos, n)
            System.arraycopy(bR, 0, outR, pos, n)
            pos += n
        }
        return outL to outR
    }
}
