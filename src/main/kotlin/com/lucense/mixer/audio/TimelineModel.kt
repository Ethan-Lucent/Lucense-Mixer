package com.lucense.mixer.audio

import com.lucense.mixer.dsp.AutoDucking
import com.lucense.mixer.dsp.AutomationPoint
import com.lucense.mixer.dsp.dbToLinear
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class FadeCurve(val label: String) {
    CONSTANT_POWER("Const Power"),
    LINEAR("Linear")
}

enum class TimelineTool(val label: String, val shortcut: String) {
    SELECT("Select", "V"),
    RAZOR("Razor", "C")
}

enum class WorkspaceMode(val label: String) {
    TIMELINE("Voice & Timeline"),
    MIXER("Mix & Master")
}

enum class AppPage(val label: String) {
    HOME("Home"),
    VOICE("Voice & Cuts"),
    SFX("Sound FX"),
    MIXER("Mixer"),
    MASTER("Master"),
    EXPORT("Export"),
    SETTINGS("Settings")
}

/**
 * Shared decoded audio source stored once in the session Media & SFX Bin and referenced
 * non-destructively by one or more [TimelineClip] instances.
 */
data class ClipSource(
    val id: String,
    val name: String,
    val filePath: String?,
    val sfxPresetId: String?,
    val sampleRate: Int,
    val left: FloatArray,
    val right: FloatArray,
    val waveformPeaks: FloatArray,
    val sourceLabel: String
) {
    val frames: Int get() = min(left.size, right.size)
    val durationSec: Double get() = frames.toDouble() / sampleRate.coerceAtLeast(1)
}

/**
 * Non-linear timeline clip using exact integer sample-frame coordinates so edits never drift.
 */
data class TimelineClip(
    val id: String,
    val sourceId: String,
    val name: String,
    val startFrame: Int,
    val sourceInFrame: Int = 0,
    val durationFrames: Int,
    val gainDb: Float = 0f,
    val fadeInFrames: Int = 0,
    val fadeOutFrames: Int = 0,
    val fadeCurve: FadeCurve = FadeCurve.CONSTANT_POWER,
    val muted: Boolean = false,
    val colorHex: Long? = null,
    val automation: List<AutomationPoint> = emptyList()
) {
    val endFrame: Int get() = startFrame + durationFrames
}

data class TimelineMarker(
    val id: String,
    val frame: Int,
    val label: String,
    val colorHex: Long = 0xFFFF742E
)

/**
 * Pure, deterministic NLE timeline editing commands inspired by FilmCraft's exact-tick editing model.
 */
object TimelineEditor {
    private const val MIN_SPLIT_EDGE_FRAMES = 64
    private const val MIN_CLIP_FRAMES = 441 // 10 ms at 44.1 kHz

    /**
     * Splits [clipId] on [trackId] into two contiguous clips at [splitFrame], preserving exact
     * source continuity and clamping fade handles cleanly.
     */
    fun splitClipAt(
        tracks: List<MixerTrack>,
        trackId: String,
        clipId: String,
        splitFrame: Int
    ): List<MixerTrack> = tracks.map { track ->
        if (track.id != trackId || track.locked) return@map track
        val idx = track.clips.indexOfFirst { it.id == clipId }
        if (idx < 0) return@map track
        val clip = track.clips[idx]
        val rel = splitFrame - clip.startFrame
        if (rel < MIN_SPLIT_EDGE_FRAMES || clip.durationFrames - rel < MIN_SPLIT_EDGE_FRAMES) {
            return@map track
        }
        val leftFadeOut = 0
        val leftClip = clip.copy(
            durationFrames = rel,
            fadeInFrames = clip.fadeInFrames.coerceAtMost(rel),
            fadeOutFrames = leftFadeOut,
            automation = clip.automation.filter { it.frame <= splitFrame }
        )
        val rightDur = clip.durationFrames - rel
        val rightClip = clip.copy(
            id = UUID.randomUUID().toString(),
            startFrame = splitFrame,
            sourceInFrame = clip.sourceInFrame + rel,
            durationFrames = rightDur,
            fadeInFrames = 0,
            fadeOutFrames = clip.fadeOutFrames.coerceAtMost(rightDur),
            automation = clip.automation.filter { it.frame >= splitFrame }
        )
        val nextClips = ArrayList<TimelineClip>(track.clips.size + 1)
        nextClips.addAll(track.clips.subList(0, idx))
        nextClips.add(leftClip)
        nextClips.add(rightClip)
        nextClips.addAll(track.clips.subList(idx + 1, track.clips.size))
        track.copy(clips = nextClips.sortedBy { it.startFrame })
    }

    /**
     * Splits clip(s) intersecting [playheadFrame] on [selectedTrackId] (if unlocked and intersecting),
     * otherwise on every unlocked track that crosses [playheadFrame].
     */
    fun splitAtPlayhead(
        tracks: List<MixerTrack>,
        playheadFrame: Int,
        selectedTrackId: String?
    ): List<MixerTrack> {
        val targetHit = selectedTrackId != null && tracks.any { t ->
            t.id == selectedTrackId && !t.locked && t.clips.any {
                playheadFrame > it.startFrame + MIN_SPLIT_EDGE_FRAMES &&
                    playheadFrame < it.endFrame - MIN_SPLIT_EDGE_FRAMES
            }
        }
        var current = tracks
        for (t in tracks) {
            if (t.locked) continue
            if (targetHit && t.id != selectedTrackId) continue
            val hit = t.clips.firstOrNull {
                playheadFrame > it.startFrame + MIN_SPLIT_EDGE_FRAMES &&
                    playheadFrame < it.endFrame - MIN_SPLIT_EDGE_FRAMES
            } ?: continue
            current = splitClipAt(current, t.id, hit.id, playheadFrame)
        }
        return current
    }

    /**
     * Moves [clipId] horizontally (with optional magnetic snapping) and optionally across unlocked lanes.
     */
    fun moveClip(
        tracks: List<MixerTrack>,
        clipId: String,
        targetTrackId: String,
        newStartFrame: Int,
        snapFrames: List<Int> = emptyList(),
        snapToleranceFrames: Int = 0
    ): List<MixerTrack> {
        val srcTrack = tracks.firstOrNull { t -> t.clips.any { it.id == clipId } } ?: return tracks
        val clip = srcTrack.clips.firstOrNull { it.id == clipId } ?: return tracks
        if (srcTrack.locked) return tracks
        val dstTrack = tracks.firstOrNull { it.id == targetTrackId && !it.locked } ?: srcTrack

        var start = max(0, newStartFrame)
        if (snapToleranceFrames > 0 && snapFrames.isNotEmpty()) {
            var bestDelta = snapToleranceFrames + 1
            var snapped = start
            for (snap in snapFrames) {
                val dStart = abs(start - snap)
                if (dStart < bestDelta) {
                    bestDelta = dStart
                    snapped = snap
                }
                val dEnd = abs((start + clip.durationFrames) - snap)
                if (dEnd < bestDelta) {
                    bestDelta = dEnd
                    snapped = max(0, snap - clip.durationFrames)
                }
            }
            if (bestDelta <= snapToleranceFrames) {
                start = max(0, snapped)
            }
        }

        val moved = clip.copy(startFrame = start)
        return tracks.map { t ->
            when {
                t.id == srcTrack.id && t.id == dstTrack.id ->
                    t.copy(clips = t.clips.map { if (it.id == clipId) moved else it }.sortedBy { it.startFrame })
                t.id == srcTrack.id ->
                    t.copy(clips = t.clips.filterNot { it.id == clipId })
                t.id == dstTrack.id ->
                    t.copy(clips = (t.clips + moved).sortedBy { it.startFrame })
                else -> t
            }
        }
    }

    /** Non-destructive left-edge trim clamped to `[0, sourceFrames]` and minimum duration. */
    fun trimClipLeft(
        tracks: List<MixerTrack>,
        clipId: String,
        newStartFrame: Int,
        sourceFrames: Int
    ): List<MixerTrack> = tracks.map { track ->
        if (track.locked) return@map track
        val idx = track.clips.indexOfFirst { it.id == clipId }
        if (idx < 0) return@map track
        val clip = track.clips[idx]
        val end = clip.endFrame
        val minStartBySource = clip.startFrame - clip.sourceInFrame
        val maxStartByDuration = end - MIN_CLIP_FRAMES
        val clampedStart = newStartFrame
            .coerceAtLeast(max(0, minStartBySource))
            .coerceAtMost(maxStartByDuration)
        val delta = clampedStart - clip.startFrame
        val newSourceIn = (clip.sourceInFrame + delta).coerceIn(0, (sourceFrames - MIN_CLIP_FRAMES).coerceAtLeast(0))
        val newDur = (end - clampedStart).coerceAtLeast(MIN_CLIP_FRAMES)
        val updated = clip.copy(
            startFrame = clampedStart,
            sourceInFrame = newSourceIn,
            durationFrames = newDur,
            fadeInFrames = clip.fadeInFrames.coerceAtMost(newDur / 2),
            fadeOutFrames = clip.fadeOutFrames.coerceAtMost(newDur / 2)
        )
        track.copy(clips = track.clips.map { if (it.id == clipId) updated else it }.sortedBy { it.startFrame })
    }

    /** Non-destructive right-edge trim clamped to source length and minimum duration. */
    fun trimClipRight(
        tracks: List<MixerTrack>,
        clipId: String,
        newEndFrame: Int,
        sourceFrames: Int
    ): List<MixerTrack> = tracks.map { track ->
        if (track.locked) return@map track
        val idx = track.clips.indexOfFirst { it.id == clipId }
        if (idx < 0) return@map track
        val clip = track.clips[idx]
        val maxEndBySource = clip.startFrame + (sourceFrames - clip.sourceInFrame).coerceAtLeast(MIN_CLIP_FRAMES)
        val minEnd = clip.startFrame + MIN_CLIP_FRAMES
        val clampedEnd = newEndFrame.coerceIn(minEnd, max(minEnd, maxEndBySource))
        val newDur = (clampedEnd - clip.startFrame).coerceAtLeast(MIN_CLIP_FRAMES)
        val updated = clip.copy(
            durationFrames = newDur,
            fadeInFrames = clip.fadeInFrames.coerceAtMost(newDur / 2),
            fadeOutFrames = clip.fadeOutFrames.coerceAtMost(newDur / 2)
        )
        track.copy(clips = track.clips.map { if (it.id == clipId) updated else it })
    }

    /** Deletes [clipId]. When [ripple] is true, subsequent clips on the same lane slide left to close the gap. */
    fun deleteClip(tracks: List<MixerTrack>, clipId: String, ripple: Boolean = false): List<MixerTrack> =
        tracks.map { track ->
            if (track.locked) return@map track
            val target = track.clips.firstOrNull { it.id == clipId } ?: return@map track
            val remaining = track.clips.filterNot { it.id == clipId }
            val next = if (ripple) {
                remaining.map { c ->
                    if (c.startFrame >= target.endFrame) {
                        val shift = target.durationFrames
                        c.copy(
                            startFrame = max(0, c.startFrame - shift),
                            automation = c.automation.map { pt -> pt.copy(frame = max(0, pt.frame - shift)) }
                        )
                    } else c
                }
            } else remaining
            track.copy(clips = next)
        }

    /** Duplicates [clipId] immediately after its end frame. */
    fun duplicateClip(tracks: List<MixerTrack>, clipId: String): Pair<List<MixerTrack>, String?> {
        var newId: String? = null
        val updated = tracks.map { track ->
            if (track.locked) return@map track
            val orig = track.clips.firstOrNull { it.id == clipId } ?: return@map track
            val copy = orig.copy(
                id = UUID.randomUUID().toString(),
                startFrame = orig.endFrame,
                automation = emptyList()
            )
            newId = copy.id
            track.copy(clips = (track.clips + copy).sortedBy { it.startFrame })
        }
        return updated to newId
    }

    fun updateClip(
        tracks: List<MixerTrack>,
        clipId: String,
        transform: (TimelineClip) -> TimelineClip
    ): List<MixerTrack> = tracks.map { track ->
        if (track.clips.none { it.id == clipId }) track
        else track.copy(clips = track.clips.map { if (it.id == clipId) transform(it) else it })
    }

    fun computeTotalFrames(tracks: List<MixerTrack>): Int =
        tracks.maxOfOrNull { t ->
            if (t.clips.isNotEmpty()) t.clips.maxOfOrNull { it.endFrame } ?: 0
            else t.frames
        } ?: 0

    /**
     * Collects magnetic snap targets from playhead, markers, and clip boundaries (excluding [excludeClipId]).
     */
    fun snapTargets(
        tracks: List<MixerTrack>,
        markers: List<TimelineMarker>,
        playheadFrame: Int,
        excludeClipId: String? = null
    ): List<Int> {
        val out = ArrayList<Int>(markers.size + 16)
        out.add(0)
        out.add(playheadFrame)
        markers.forEach { out.add(it.frame) }
        tracks.forEach { t ->
            t.clips.forEach { c ->
                if (c.id != excludeClipId) {
                    out.add(c.startFrame)
                    out.add(c.endFrame)
                }
            }
        }
        return out
    }

    /**
     * Renders samples `[startFrame, startFrame + frames)` of [track] into [outL]/[outR].
     * Uses multi-clip NLE playback when [track.clips] is non-empty, otherwise falls back
     * to legacy single-buffer playback with [track.settings.offsetMs].
     */
    fun renderTrackBlock(
        track: MixerTrack,
        sources: Map<String, ClipSource>,
        startFrame: Int,
        frames: Int,
        sampleRate: Int,
        outL: FloatArray,
        outR: FloatArray
    ) {
        outL.fill(0f, 0, frames)
        outR.fill(0f, 0, frames)
        if (track.clips.isEmpty()) {
            val offsetFrames = (track.settings.offsetMs * sampleRate / 1000L).toInt()
            val tf = track.frames
            for (i in 0 until frames) {
                val src = startFrame + i - offsetFrames
                if (src in 0 until tf) {
                    outL[i] = track.left[src]
                    outR[i] = track.right[src]
                }
            }
            return
        }

        val blockEnd = startFrame + frames
        for (clip in track.clips) {
            if (clip.muted || clip.durationFrames <= 0) continue
            val clipEnd = clip.endFrame
            if (clipEnd <= startFrame || clip.startFrame >= blockEnd) continue

            val src = sources[clip.sourceId]
            val srcL = src?.left ?: track.left
            val srcR = src?.right ?: track.right
            val srcLen = min(srcL.size, srcR.size)
            if (srcLen <= 0) continue

            val clipGain = dbToLinear(clip.gainDb)
            val fadeIn = clip.fadeInFrames.coerceIn(0, clip.durationFrames)
            val fadeOut = clip.fadeOutFrames.coerceIn(0, clip.durationFrames)
            val hasAuto = clip.automation.isNotEmpty()
            val overlapStart = max(startFrame, clip.startFrame)
            val overlapEnd = min(blockEnd, clipEnd)

            for (f in overlapStart until overlapEnd) {
                val rel = f - clip.startFrame
                val srcIdx = clip.sourceInFrame + rel
                if (srcIdx !in 0 until srcLen) continue

                var env = clipGain
                if (fadeIn > 0 && rel < fadeIn) {
                    val u = rel.toDouble() / fadeIn.toDouble()
                    env *= if (clip.fadeCurve == FadeCurve.CONSTANT_POWER) sin(u * PI * 0.5).toFloat() else u.toFloat()
                }
                val rem = clip.durationFrames - 1 - rel
                if (fadeOut > 0 && rem < fadeOut) {
                    val u = rem.toDouble() / fadeOut.toDouble()
                    env *= if (clip.fadeCurve == FadeCurve.CONSTANT_POWER) sin(u * PI * 0.5).toFloat() else u.toFloat()
                }
                if (hasAuto) {
                    env *= AutoDucking.evaluateAutomationGain(clip.automation, f)
                }

                val bufIdx = f - startFrame
                outL[bufIdx] += srcL[srcIdx] * env
                outR[bufIdx] += srcR[srcIdx] * env
            }
        }
    }
}
