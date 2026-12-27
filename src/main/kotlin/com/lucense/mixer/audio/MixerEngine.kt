package com.lucense.mixer.audio

import com.lucense.mixer.dsp.AutoAssistant
import com.lucense.mixer.dsp.AutoDucking
import com.lucense.mixer.dsp.AutoMasterReport
import com.lucense.mixer.dsp.AutoTrackInput
import com.lucense.mixer.dsp.AutomationPoint
import com.lucense.mixer.dsp.ChannelDsp
import com.lucense.mixer.dsp.ChannelSettings
import com.lucense.mixer.dsp.DuckingConfig
import com.lucense.mixer.dsp.LoudnessMeter
import com.lucense.mixer.dsp.MASTER_PRESETS
import com.lucense.mixer.dsp.MasterDsp
import com.lucense.mixer.dsp.MasterPreset
import com.lucense.mixer.dsp.MasterSettings
import com.lucense.mixer.dsp.SpectrumAnalyzer
import com.lucense.mixer.dsp.StereoReverb
import com.lucense.mixer.dsp.TrackRole
import com.lucense.mixer.dsp.linearToDb
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.ArrayDeque
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class MixerTrack(
    val id: String,
    val name: String,
    val role: TrackRole,
    val filePath: String?,
    val sampleRate: Int,
    val left: FloatArray,
    val right: FloatArray,
    val waveformPeaks: FloatArray,
    val sourceLabel: String,
    val settings: ChannelSettings = ChannelSettings(),
    val clips: List<TimelineClip> = emptyList(),
    val locked: Boolean = false
) {
    val frames: Int get() = minOf(left.size, right.size)
    val durationSec: Double get() = frames.toDouble() / sampleRate.coerceAtLeast(1)
}

data class ChannelMeter(
    val peakL: Float = 0f,
    val peakR: Float = 0f,
    val grDb: Float = 0f
)

data class MixerMeters(
    val channelMeters: Map<String, ChannelMeter> = emptyMap(),
    val masterPeakL: Float = 0f,
    val masterPeakR: Float = 0f,
    val momentaryLufs: Float = -70f,
    val shortTermLufs: Float = -70f,
    val integratedLufs: Float = -70f,
    val truePeakDbtp: Float = -96f,
    val glueGrDb: Float = 0f,
    val limiterGrDb: Float = 0f,
    val spectrum: FloatArray = FloatArray(48)
)

data class MixerUiState(
    val projectName: String = "Untitled Session",
    val sampleRate: Int = 44_100,
    val tracks: List<MixerTrack> = emptyList(),
    val clipSources: Map<String, ClipSource> = emptyMap(),
    val markers: List<TimelineMarker> = emptyList(),
    val selectedTrackId: String? = null,
    val selectedClipId: String? = null,
    val workspace: WorkspaceMode = WorkspaceMode.TIMELINE,
    val activePage: AppPage = AppPage.HOME,
    val proMode: Boolean = false,
    val activeTool: TimelineTool = TimelineTool.SELECT,
    val snapEnabled: Boolean = true,
    val zoomPxPerSec: Float = 72f,
    val duckingConfig: DuckingConfig = DuckingConfig(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val master: MasterSettings = MASTER_PRESETS.first().settings,
    val masterBypassed: Boolean = false,
    val isPlaying: Boolean = false,
    val loopEnabled: Boolean = true,
    val positionFrames: Int = 0,
    val totalFrames: Int = 0,
    val mixWaveformPeaks: FloatArray = FloatArray(0),
    val statusMessage: String = "Drop audio tracks, load the Voice & FX demo, or stitch sound effects from the bin.",
    val busyMessage: String? = null
)

private data class TimelineSnapshot(
    val tracks: List<MixerTrack>,
    val markers: List<TimelineMarker>,
    val selectedTrackId: String?,
    val selectedClipId: String?
)

/**
 * Lock-free real-time multi-track playback, NLE timeline editing & mastering engine
 * backed by Java Sound SourceDataLine.
 */
class MixerEngine : AutoCloseable {
    private val _state = MutableStateFlow(MixerUiState())
    val state: StateFlow<MixerUiState> = _state.asStateFlow()

    private val _meters = MutableStateFlow(MixerMeters())
    val meters: StateFlow<MixerMeters> = _meters.asStateFlow()

    private val running = AtomicBoolean(true)
    private val playing = AtomicBoolean(false)
    private val seekRequest = AtomicInteger(-1)
    private val snapshotRef = AtomicReference<MixerUiState>(_state.value)

    private val undoStack = ArrayDeque<TimelineSnapshot>()
    private val redoStack = ArrayDeque<TimelineSnapshot>()
    private val maxHistory = 60

    private val loudness = LoudnessMeter(44_100)
    private val spectrum = SpectrumAnalyzer(44_100, 48)
    private val reverb = StereoReverb(44_100)
    private val masterDsp = MasterDsp(44_100)
    private val channelDsps = HashMap<String, ChannelDsp>()

    private var audioLine: SourceDataLine? = null
    private val workerThread: Thread

    init {
        workerThread = Thread({ audioLoop() }, "lucense-mixer-audio").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY - 1
            start()
        }
    }

    private fun updateState(transform: (MixerUiState) -> MixerUiState) {
        val next = transform(_state.value)
        _state.value = next
        snapshotRef.set(next)
    }

    private fun pushUndoSnapshot(st: MixerUiState = _state.value) {
        undoStack.addLast(TimelineSnapshot(st.tracks, st.markers, st.selectedTrackId, st.selectedClipId))
        while (undoStack.size > maxHistory) undoStack.removeFirst()
        redoStack.clear()
    }

    private fun commitTracksAndTimeline(
        nextTracks: List<MixerTrack>,
        nextSources: Map<String, ClipSource> = _state.value.clipSources,
        nextMarkers: List<TimelineMarker> = _state.value.markers,
        nextSelectedTrackId: String? = _state.value.selectedTrackId,
        nextSelectedClipId: String? = _state.value.selectedClipId,
        status: String? = null
    ) {
        val total = TimelineEditor.computeTotalFrames(nextTracks)
        val mixPeaks = computeMixWaveform(nextTracks, nextSources)
        updateState { st ->
            st.copy(
                tracks = nextTracks,
                clipSources = nextSources,
                markers = nextMarkers,
                selectedTrackId = nextSelectedTrackId,
                selectedClipId = nextSelectedClipId,
                totalFrames = total,
                positionFrames = st.positionFrames.coerceAtMost(total),
                mixWaveformPeaks = mixPeaks,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                statusMessage = status ?: st.statusMessage
            )
        }
    }

    fun setStatus(msg: String) = updateState { it.copy(statusMessage = msg) }
    fun setWorkspace(mode: WorkspaceMode) = updateState {
        it.copy(
            workspace = mode,
            activePage = if (mode == WorkspaceMode.TIMELINE) AppPage.VOICE else AppPage.MIXER
        )
    }
    fun setPage(page: AppPage) = updateState {
        it.copy(
            activePage = page,
            workspace = when (page) {
                AppPage.VOICE, AppPage.SFX -> WorkspaceMode.TIMELINE
                AppPage.MIXER, AppPage.MASTER -> WorkspaceMode.MIXER
                else -> it.workspace
            }
        )
    }
    fun setProMode(enabled: Boolean) = updateState {
        it.copy(
            proMode = enabled,
            statusMessage = if (enabled) "Professional Mode ON — full studio controls unlocked." else "Easy Mode ON — clean, guided controls."
        )
    }
    fun setTool(tool: TimelineTool) = updateState {
        it.copy(activeTool = tool, statusMessage = "${tool.label} tool (${tool.shortcut}) active.")
    }
    fun toggleSnap() = updateState {
        val next = !it.snapEnabled
        it.copy(snapEnabled = next, statusMessage = if (next) "Magnetic snap ON." else "Magnetic snap OFF.")
    }
    fun setZoom(pxPerSec: Float) = updateState { it.copy(zoomPxPerSec = pxPerSec.coerceIn(18f, 320f)) }
    fun zoomIn() = setZoom(_state.value.zoomPxPerSec * 1.25f)
    fun zoomOut() = setZoom(_state.value.zoomPxPerSec / 1.25f)
    fun zoomFit(viewportPx: Float = 820f) {
        val st = _state.value
        val dur = (st.totalFrames.toFloat() / st.sampleRate.coerceAtLeast(1)).coerceAtLeast(4f)
        setZoom((viewportPx * 0.92f) / dur)
    }

    fun updateDuckingConfig(transform: (DuckingConfig) -> DuckingConfig) = updateState {
        it.copy(duckingConfig = transform(it.duckingConfig))
    }

    fun undo() {
        val snap = undoStack.pollLast() ?: return
        val cur = _state.value
        redoStack.addLast(TimelineSnapshot(cur.tracks, cur.markers, cur.selectedTrackId, cur.selectedClipId))
        commitTracksAndTimeline(
            nextTracks = snap.tracks,
            nextMarkers = snap.markers,
            nextSelectedTrackId = snap.selectedTrackId,
            nextSelectedClipId = snap.selectedClipId,
            status = "Undid last edit."
        )
    }

    fun redo() {
        val snap = redoStack.pollLast() ?: return
        val cur = _state.value
        undoStack.addLast(TimelineSnapshot(cur.tracks, cur.markers, cur.selectedTrackId, cur.selectedClipId))
        commitTracksAndTimeline(
            nextTracks = snap.tracks,
            nextMarkers = snap.markers,
            nextSelectedTrackId = snap.selectedTrackId,
            nextSelectedClipId = snap.selectedClipId,
            status = "Redid edit."
        )
    }

    fun loadDemoSession() {
        val rawTracks = DemoSessionGenerator.generate(44_100)
        val sources = HashMap<String, ClipSource>()
        val tracks = rawTracks.map { t ->
            val src = ClipSource(UUID.randomUUID().toString(), t.name, null, null, t.sampleRate, t.left, t.right, t.waveformPeaks, t.sourceLabel)
            sources[src.id] = src
            val clip = TimelineClip(UUID.randomUUID().toString(), src.id, t.name, startFrame = 0, durationFrames = src.frames, colorHex = t.role.colorHex)
            t.copy(clips = listOf(clip))
        }
        undoStack.clear(); redoStack.clear()
        resetDsp()
        seekRequest.set(0)
        val total = TimelineEditor.computeTotalFrames(tracks)
        updateState {
            it.copy(
                projectName = "Demo Synthwave Session",
                sampleRate = 44_100,
                tracks = tracks,
                clipSources = sources,
                markers = emptyList(),
                selectedTrackId = tracks.firstOrNull()?.id,
                selectedClipId = tracks.firstOrNull()?.clips?.firstOrNull()?.id,
                workspace = WorkspaceMode.MIXER,
                activePage = AppPage.MIXER,
                canUndo = false,
                canRedo = false,
                positionFrames = 0,
                totalFrames = total,
                mixWaveformPeaks = computeMixWaveform(tracks, sources),
                statusMessage = "Loaded 4-stem music demo. Press Space to play, try Auto-Balance or Auto-Master!"
            )
        }
    }

    fun loadVoiceDemoSession() {
        val bundle = DemoSessionGenerator.generateVoiceFxDemo(44_100)
        undoStack.clear(); redoStack.clear()
        resetDsp()
        seekRequest.set(0)
        val total = TimelineEditor.computeTotalFrames(bundle.tracks)
        updateState {
            it.copy(
                projectName = "Voice & FX Demo",
                sampleRate = 44_100,
                tracks = bundle.tracks,
                clipSources = bundle.sources,
                markers = bundle.markers,
                selectedTrackId = bundle.tracks.firstOrNull()?.id,
                selectedClipId = bundle.tracks.firstOrNull()?.clips?.firstOrNull()?.id,
                workspace = WorkspaceMode.TIMELINE,
                activePage = AppPage.VOICE,
                zoomPxPerSec = 68f,
                canUndo = false,
                canRedo = false,
                positionFrames = 0,
                totalFrames = total,
                mixWaveformPeaks = computeMixWaveform(bundle.tracks, bundle.sources),
                statusMessage = "Loaded Voice & FX demo! Press C for Razor cuts, stitch SFX from the left bin, or click Apply Auto-Duck."
            )
        }
    }

    fun addEmptyLane(name: String, role: TrackRole) {
        val st = _state.value
        pushUndoSnapshot(st)
        val id = UUID.randomUUID().toString()
        val lane = MixerTrack(
            id = id,
            name = name.ifBlank { role.label },
            role = role,
            filePath = null,
            sampleRate = st.sampleRate,
            left = FloatArray(0),
            right = FloatArray(0),
            waveformPeaks = FloatArray(0),
            sourceLabel = "Lane",
            settings = ChannelSettings(duckingEnabled = role == TrackRole.BEAT || role == TrackRole.KEYS)
        )
        commitTracksAndTimeline(
            nextTracks = st.tracks + lane,
            nextSelectedTrackId = id,
            status = "Added ${lane.name} (${role.label}) lane."
        )
    }

    fun toggleTrackLock(trackId: String) {
        updateState { st ->
            st.copy(tracks = st.tracks.map { if (it.id == trackId) it.copy(locked = !it.locked) else it })
        }
    }

    fun addAudioFiles(files: List<File>) {
        if (files.isEmpty()) return
        updateState { it.copy(busyMessage = "Loading ${files.size} audio file(s)…") }
        Thread({
            val addedTracks = ArrayList<MixerTrack>()
            val addedSources = HashMap<String, ClipSource>()
            val errors = ArrayList<String>()
            val sr = _state.value.sampleRate
            for (f in files) {
                runCatching { AudioFileIo.decode(f, sr) }
                    .onSuccess { dec ->
                        val cleanName = f.nameWithoutExtension
                        val role = TrackRole.guessFromName(cleanName)
                        val src = ClipSource(
                            id = UUID.randomUUID().toString(),
                            name = cleanName,
                            filePath = f.absolutePath,
                            sfxPresetId = null,
                            sampleRate = dec.sampleRate,
                            left = dec.left,
                            right = dec.right,
                            waveformPeaks = dec.waveformPeaks,
                            sourceLabel = dec.sourceLabel
                        )
                        addedSources[src.id] = src
                        val clip = TimelineClip(
                            id = UUID.randomUUID().toString(),
                            sourceId = src.id,
                            name = cleanName,
                            startFrame = 0,
                            durationFrames = src.frames,
                            colorHex = role.colorHex
                        )
                        addedTracks.add(
                            MixerTrack(
                                id = UUID.randomUUID().toString(),
                                name = cleanName,
                                role = role,
                                filePath = f.absolutePath,
                                sampleRate = dec.sampleRate,
                                left = dec.left,
                                right = dec.right,
                                waveformPeaks = dec.waveformPeaks,
                                sourceLabel = dec.sourceLabel,
                                settings = ChannelSettings(duckingEnabled = role == TrackRole.BEAT || role == TrackRole.KEYS),
                                clips = listOf(clip)
                            )
                        )
                    }
                    .onFailure { errors.add("${f.name}: ${it.message}") }
            }
            val cur = _state.value
            if (addedTracks.isNotEmpty()) pushUndoSnapshot(cur)
            val mergedTracks = cur.tracks + addedTracks
            val mergedSources = cur.clipSources + addedSources
            val total = TimelineEditor.computeTotalFrames(mergedTracks)
            val mixPeaks = computeMixWaveform(mergedTracks, mergedSources)
            val msg = when {
                errors.isEmpty() -> "Added ${addedTracks.size} track(s). Press Space to audition."
                addedTracks.isEmpty() -> "Failed to load: ${errors.first()}"
                else -> "Added ${addedTracks.size} track(s); ${errors.size} skipped (${errors.first()})."
            }
            updateState {
                it.copy(
                    tracks = mergedTracks,
                    clipSources = mergedSources,
                    selectedTrackId = it.selectedTrackId ?: addedTracks.firstOrNull()?.id,
                    selectedClipId = it.selectedClipId ?: addedTracks.firstOrNull()?.clips?.firstOrNull()?.id,
                    totalFrames = total,
                    mixWaveformPeaks = mixPeaks,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty(),
                    busyMessage = null,
                    statusMessage = msg
                )
            }
        }, "lucense-mixer-loader").apply { isDaemon = true; start() }
    }

    /** Synthesizes a built-in SFX or ambient noise preset and stitches it onto a lane at playhead. */
    fun stitchSfxAtPlayhead(presetId: String, targetTrackId: String? = null, durationSec: Double? = null) {
        val preset = SfxLibrary.findPreset(presetId) ?: return
        val st = _state.value
        val dec = SfxLibrary.synthesize(presetId, st.sampleRate, durationSec)
        val existingSrc = st.clipSources.values.firstOrNull { it.sfxPresetId == presetId && durationSec == null }
        val src = existingSrc ?: ClipSource(
            id = UUID.randomUUID().toString(),
            name = preset.name,
            filePath = null,
            sfxPresetId = preset.id,
            sampleRate = dec.sampleRate,
            left = dec.left,
            right = dec.right,
            waveformPeaks = dec.waveformPeaks,
            sourceLabel = dec.sourceLabel
        )
        val nextSources = if (existingSrc != null) st.clipSources else st.clipSources + (src.id to src)
        val desiredRole = if (preset.category == SfxCategory.NOISE) TrackRole.NOISE else TrackRole.SFX
        val fadeFrames = (if (preset.category == SfxCategory.NOISE) 0.35 else 0.02).let { (it * st.sampleRate).toInt() }
            .coerceAtMost(src.frames / 4)

        val clip = TimelineClip(
            id = UUID.randomUUID().toString(),
            sourceId = src.id,
            name = preset.name,
            startFrame = st.positionFrames.coerceAtLeast(0),
            durationFrames = src.frames,
            fadeInFrames = fadeFrames,
            fadeOutFrames = fadeFrames,
            colorHex = preset.colorHex
        )

        pushUndoSnapshot(st)
        val target = targetTrackId?.let { tid -> st.tracks.firstOrNull { it.id == tid && !it.locked } }
            ?: st.tracks.firstOrNull { it.role == desiredRole && !it.locked }

        val nextTracks: List<MixerTrack>
        val chosenTrackId: String
        if (target != null) {
            chosenTrackId = target.id
            nextTracks = st.tracks.map { t ->
                if (t.id == target.id) t.copy(clips = (t.clips + clip).sortedBy { it.startFrame }) else t
            }
        } else {
            chosenTrackId = UUID.randomUUID().toString()
            val laneName = if (desiredRole == TrackRole.NOISE) "Ambience & Noise" else "SFX Transitions"
            val defaultGain = if (desiredRole == TrackRole.NOISE) -14f else -4f
            nextTracks = st.tracks + MixerTrack(
                id = chosenTrackId,
                name = laneName,
                role = desiredRole,
                filePath = null,
                sampleRate = st.sampleRate,
                left = src.left,
                right = src.right,
                waveformPeaks = src.waveformPeaks,
                sourceLabel = src.sourceLabel,
                settings = ChannelSettings(gainDb = defaultGain),
                clips = listOf(clip)
            )
        }
        commitTracksAndTimeline(
            nextTracks = nextTracks,
            nextSources = nextSources,
            nextSelectedTrackId = chosenTrackId,
            nextSelectedClipId = clip.id,
            status = "Stitched \"${preset.name}\" at ${formatTime(st.positionFrames.toDouble() / st.sampleRate)}."
        )
    }

    /** Inserts an existing session Media Bin source as a new clip at the current playhead. */
    fun stitchMediaSourceAtPlayhead(sourceId: String, targetTrackId: String? = null) {
        val st = _state.value
        val src = st.clipSources[sourceId] ?: return
        val role = TrackRole.guessFromName(src.name)
        val clip = TimelineClip(
            id = UUID.randomUUID().toString(),
            sourceId = src.id,
            name = src.name,
            startFrame = st.positionFrames.coerceAtLeast(0),
            durationFrames = src.frames,
            fadeInFrames = (0.015 * st.sampleRate).toInt().coerceAtMost(src.frames / 4),
            fadeOutFrames = (0.015 * st.sampleRate).toInt().coerceAtMost(src.frames / 4),
            colorHex = role.colorHex
        )
        pushUndoSnapshot(st)
        val target = targetTrackId?.let { tid -> st.tracks.firstOrNull { it.id == tid && !it.locked } }
            ?: st.tracks.firstOrNull { it.id == st.selectedTrackId && !it.locked }
            ?: st.tracks.firstOrNull { !it.locked }

        val nextTracks: List<MixerTrack>
        val chosenId: String
        if (target != null) {
            chosenId = target.id
            nextTracks = st.tracks.map { t ->
                if (t.id == target.id) t.copy(clips = (t.clips + clip).sortedBy { it.startFrame }) else t
            }
        } else {
            chosenId = UUID.randomUUID().toString()
            nextTracks = st.tracks + MixerTrack(
                id = chosenId, name = src.name, role = role, filePath = src.filePath,
                sampleRate = st.sampleRate, left = src.left, right = src.right,
                waveformPeaks = src.waveformPeaks, sourceLabel = src.sourceLabel,
                clips = listOf(clip)
            )
        }
        commitTracksAndTimeline(
            nextTracks = nextTracks,
            nextSelectedTrackId = chosenId,
            nextSelectedClipId = clip.id,
            status = "Inserted \"${src.name}\" at playhead."
        )
    }

    /** Short non-disruptive audition of a built-in SFX or Noise preset. */
    fun previewSfx(presetId: String) {
        val preset = SfxLibrary.findPreset(presetId) ?: return
        setStatus("Previewing ${preset.name}…")
        Thread({
            val sr = _state.value.sampleRate
            val previewDur = preset.defaultDurationSec.coerceAtMost(2.4)
            val audio = SfxLibrary.synthesize(presetId, sr, previewDur)
            val fmt = AudioFormat(sr.toFloat(), 16, 2, true, false)
            val info = DataLine.Info(SourceDataLine::class.java, fmt)
            if (!AudioSystem.isLineSupported(info)) return@Thread
            val line = runCatching { (AudioSystem.getLine(info) as SourceDataLine).apply { open(fmt, 8192); start() } }.getOrNull()
                ?: return@Thread
            try {
                val n = audio.frames
                val bytes = ByteArray(1024 * 4)
                var pos = 0
                while (pos < n) {
                    val count = minOf(1024, n - pos)
                    var b = 0
                    for (i in 0 until count) {
                        val sL = (audio.left[pos + i].coerceIn(-1f, 1f) * 26_000f).roundToInt().coerceIn(-32_768, 32_767)
                        val sR = (audio.right[pos + i].coerceIn(-1f, 1f) * 26_000f).roundToInt().coerceIn(-32_768, 32_767)
                        bytes[b++] = sL.toByte(); bytes[b++] = (sL shr 8).toByte()
                        bytes[b++] = sR.toByte(); bytes[b++] = (sR shr 8).toByte()
                    }
                    line.write(bytes, 0, count * 4)
                    pos += count
                }
                line.drain()
            } finally {
                runCatching { line.stop(); line.close() }
            }
        }, "lucense-sfx-preview").apply { isDaemon = true; start() }
    }

    fun selectTrack(id: String?) = updateState { st ->
        val firstClip = if (id == null) null else st.tracks.firstOrNull { it.id == id }?.clips?.firstOrNull()?.id
        st.copy(selectedTrackId = id, selectedClipId = firstClip ?: st.selectedClipId)
    }

    fun selectClip(trackId: String, clipId: String?) = updateState {
        it.copy(selectedTrackId = trackId, selectedClipId = clipId)
    }

    fun splitClip(trackId: String, clipId: String, splitFrame: Int) {
        val st = _state.value
        val next = TimelineEditor.splitClipAt(st.tracks, trackId, clipId, splitFrame)
        if (next != st.tracks) {
            pushUndoSnapshot(st)
            commitTracksAndTimeline(nextTracks = next, status = "Split clip at ${formatTime(splitFrame.toDouble() / st.sampleRate)}.")
        }
    }

    fun splitAtPlayhead() {
        val st = _state.value
        val next = TimelineEditor.splitAtPlayhead(st.tracks, st.positionFrames, st.selectedTrackId)
        if (next != st.tracks) {
            pushUndoSnapshot(st)
            commitTracksAndTimeline(nextTracks = next, status = "Split at playhead (${formatTime(st.positionFrames.toDouble() / st.sampleRate)}).")
        } else {
            setStatus("Move the playhead inside an unlocked clip to split (Ctrl+K).")
        }
    }

    fun beginDragUndoSnapshot() {
        pushUndoSnapshot(_state.value)
        updateState { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty()) }
    }

    fun moveClip(clipId: String, targetTrackId: String, newStartFrame: Int, snap: Boolean = _state.value.snapEnabled) {
        val st = _state.value
        val tol = if (snap) ((10f / st.zoomPxPerSec) * st.sampleRate).toInt().coerceAtLeast(256) else 0
        val snaps = if (snap) TimelineEditor.snapTargets(st.tracks, st.markers, st.positionFrames, excludeClipId = clipId) else emptyList()
        val next = TimelineEditor.moveClip(st.tracks, clipId, targetTrackId, newStartFrame, snaps, tol)
        commitTracksAndTimeline(nextTracks = next, nextSelectedTrackId = targetTrackId, nextSelectedClipId = clipId)
    }

    fun trimClipLeft(clipId: String, newStartFrame: Int) {
        val st = _state.value
        val track = st.tracks.firstOrNull { t -> t.clips.any { it.id == clipId } } ?: return
        val clip = track.clips.firstOrNull { it.id == clipId } ?: return
        val srcFrames = st.clipSources[clip.sourceId]?.frames ?: track.frames
        commitTracksAndTimeline(nextTracks = TimelineEditor.trimClipLeft(st.tracks, clipId, newStartFrame, srcFrames))
    }

    fun trimClipRight(clipId: String, newEndFrame: Int) {
        val st = _state.value
        val track = st.tracks.firstOrNull { t -> t.clips.any { it.id == clipId } } ?: return
        val clip = track.clips.firstOrNull { it.id == clipId } ?: return
        val srcFrames = st.clipSources[clip.sourceId]?.frames ?: track.frames
        commitTracksAndTimeline(nextTracks = TimelineEditor.trimClipRight(st.tracks, clipId, newEndFrame, srcFrames))
    }

    fun deleteSelectedClip(ripple: Boolean = false) {
        val st = _state.value
        val cid = st.selectedClipId ?: return
        val next = TimelineEditor.deleteClip(st.tracks, cid, ripple)
        if (next != st.tracks) {
            pushUndoSnapshot(st)
            commitTracksAndTimeline(
                nextTracks = next,
                nextSelectedClipId = null,
                status = if (ripple) "Ripple deleted clip." else "Deleted clip."
            )
        }
    }

    fun duplicateSelectedClip() {
        val st = _state.value
        val cid = st.selectedClipId ?: return
        val (next, newId) = TimelineEditor.duplicateClip(st.tracks, cid)
        if (newId != null) {
            pushUndoSnapshot(st)
            commitTracksAndTimeline(nextTracks = next, nextSelectedClipId = newId, status = "Duplicated clip.")
        }
    }

    fun updateClip(clipId: String, recordUndo: Boolean = false, transform: (TimelineClip) -> TimelineClip) {
        val st = _state.value
        if (recordUndo) pushUndoSnapshot(st)
        commitTracksAndTimeline(nextTracks = TimelineEditor.updateClip(st.tracks, clipId, transform))
    }

    fun normalizeSelectedClip(targetPeakDbfs: Float = -1.5f) {
        val st = _state.value
        val cid = st.selectedClipId ?: return
        val track = st.tracks.firstOrNull { t -> t.clips.any { it.id == cid } } ?: return
        val clip = track.clips.firstOrNull { it.id == cid } ?: return
        val src = st.clipSources[clip.sourceId]
        val l = src?.left ?: track.left
        val r = src?.right ?: track.right
        val start = clip.sourceInFrame.coerceIn(0, l.size)
        val end = (clip.sourceInFrame + clip.durationFrames).coerceIn(start, minOf(l.size, r.size))
        var maxPk = 1e-5f
        for (i in start until end) {
            val pk = max(abs(l[i]), abs(r[i]))
            if (pk > maxPk) maxPk = pk
        }
        val gainDb = (targetPeakDbfs - linearToDb(maxPk)).coerceIn(-24f, 18f)
        pushUndoSnapshot(st)
        commitTracksAndTimeline(
            nextTracks = TimelineEditor.updateClip(st.tracks, cid) { it.copy(gainDb = gainDb) },
            status = "Normalized \"${clip.name}\" to ${"%.1f".format(targetPeakDbfs)} dBFS (%+.1f dB).".format(gainDb)
        )
    }

    fun addMarkerAtPlayhead(label: String? = null) {
        val st = _state.value
        pushUndoSnapshot(st)
        val idx = st.markers.size + 1
        val mk = TimelineMarker(
            id = UUID.randomUUID().toString(),
            frame = st.positionFrames.coerceAtLeast(0),
            label = label?.ifBlank { null } ?: "M$idx"
        )
        commitTracksAndTimeline(
            nextTracks = st.tracks,
            nextMarkers = (st.markers + mk).sortedBy { it.frame },
            status = "Added marker \"${mk.label}\" at ${formatTime(mk.frame.toDouble() / st.sampleRate)}."
        )
    }

    fun removeMarker(id: String) {
        val st = _state.value
        pushUndoSnapshot(st)
        commitTracksAndTimeline(
            nextTracks = st.tracks,
            nextMarkers = st.markers.filterNot { it.id == id },
            status = "Removed marker."
        )
    }

    fun jumpToMarker(id: String) {
        val mk = _state.value.markers.firstOrNull { it.id == id } ?: return
        seekToFrame(mk.frame)
        setStatus("Jumped to marker \"${mk.label}\".")
    }

    /**
     * Applies FilmCraft-ported Essential Sound auto-ducking: detects speech regions across
     * all VOCALS lanes and writes smooth volume ducking keyframes onto Music/Beat/Keys/Noise lanes.
     */
    fun applyAutoDucking(config: DuckingConfig = _state.value.duckingConfig) {
        val st = _state.value
        val sr = st.sampleRate
        val total = TimelineEditor.computeTotalFrames(st.tracks)
        val voiceTracks = st.tracks.filter { it.role == TrackRole.VOCALS && !it.settings.muted }
        if (voiceTracks.isEmpty() || total <= 0) {
            setStatus("Add at least one Vocals lane to detect speech for Auto-Ducking.")
            return
        }
        val trigL = FloatArray(total)
        val trigR = FloatArray(total)
        val blockL = FloatArray(1024)
        val blockR = FloatArray(1024)
        for (vt in voiceTracks) {
            var pos = 0
            while (pos < total) {
                val n = minOf(1024, total - pos)
                TimelineEditor.renderTrackBlock(vt, st.clipSources, pos, n, sr, blockL, blockR)
                for (i in 0 until n) {
                    trigL[pos + i] += blockL[i]
                    trigR[pos + i] += blockR[i]
                }
                pos += n
            }
        }
        val hopSec = 0.01f
        val env = AutoDucking.envelopeDb(trigL, trigR, sr, hopSec = hopSec, windowSec = 0.05f)
        val thresh = AutoDucking.sensitivityThresholdDb(config.sensitivity)
        val regions = AutoDucking.activity(
            envDb = env,
            hopSec = hopSec,
            thresholdDb = thresh,
            minOnSec = config.minOnMs / 1000f,
            bridgeSec = config.bridgeMs / 1000f
        )
        if (regions.isEmpty()) {
            setStatus("No voice activity detected above %.0f dBFS — try raising Sensitivity.".format(thresh))
            return
        }
        pushUndoSnapshot(st)
        var duckedClips = 0
        val nextTracks = st.tracks.map { t ->
            val shouldDuck = t.settings.duckingEnabled ||
                (t.role in setOf(TrackRole.BEAT, TrackRole.KEYS, TrackRole.GUITAR) && !t.locked)
            if (!shouldDuck || t.locked || t.role == TrackRole.VOCALS) return@map t
            t.copy(clips = t.clips.map { clip ->
                val startSec = clip.startFrame.toDouble() / sr
                val endSec = clip.endFrame.toDouble() / sr
                val kfs = AutoDucking.duckKeyframes(
                    regions = regions,
                    clipStartSec = startSec,
                    clipEndSec = endSec,
                    baseDb = 0.0,
                    reduceDb = config.reduceDb.toDouble(),
                    fadeSec = config.fadeMs.toDouble() / 1000.0
                )
                val pts = kfs.map { (sec, db) -> AutomationPoint((sec * sr).roundToInt(), db.toFloat()) }
                if (pts.isNotEmpty()) duckedClips++
                clip.copy(automation = pts)
            })
        }
        commitTracksAndTimeline(
            nextTracks = nextTracks,
            status = "Auto-Duck applied: ${regions.size} voice region(s), $duckedClips music clip(s) ducked by -%.1f dB.".format(config.reduceDb)
        )
    }

    fun clearAutoDucking() {
        val st = _state.value
        pushUndoSnapshot(st)
        val next = st.tracks.map { t -> t.copy(clips = t.clips.map { it.copy(automation = emptyList()) }) }
        commitTracksAndTimeline(nextTracks = next, status = "Cleared all auto-ducking keyframes.")
    }

    fun removeTrack(id: String) {
        val cur = _state.value
        pushUndoSnapshot(cur)
        val nextTracks = cur.tracks.filterNot { it.id == id }
        val nextSelTrack = if (cur.selectedTrackId == id) nextTracks.firstOrNull()?.id else cur.selectedTrackId
        val nextSelClip = if (cur.selectedTrackId == id) nextTracks.firstOrNull()?.clips?.firstOrNull()?.id else cur.selectedClipId
        commitTracksAndTimeline(
            nextTracks = nextTracks,
            nextSelectedTrackId = nextSelTrack,
            nextSelectedClipId = nextSelClip,
            status = "Removed lane."
        )
        if (nextTracks.isEmpty()) pause()
    }

    fun updateTrackRole(id: String, role: TrackRole) = updateState { st ->
        st.copy(tracks = st.tracks.map { if (it.id == id) it.copy(role = role) else it })
    }

    fun updateTrackSettings(id: String, transform: (ChannelSettings) -> ChannelSettings) = updateState { st ->
        st.copy(tracks = st.tracks.map { if (it.id == id) it.copy(settings = transform(it.settings)) else it })
    }

    fun updateMaster(transform: (MasterSettings) -> MasterSettings) = updateState { st ->
        st.copy(master = transform(st.master))
    }

    fun applyMasterPreset(preset: MasterPreset) = updateState { st ->
        st.copy(
            master = preset.settings.copy(
                reverbRoomSize = st.master.reverbRoomSize,
                reverbDamping = st.master.reverbDamping
            ),
            statusMessage = "Applied ${preset.name} preset (${preset.subtitle})."
        )
    }

    fun toggleMasterBypass() = updateState { st ->
        val next = !st.masterBypassed
        st.copy(
            masterBypassed = next,
            statusMessage = if (next) "A/B Bypass ON — hearing raw unmastered mix." else "Master Rack ACTIVE."
        )
    }

    fun toggleLoop() = updateState { it.copy(loopEnabled = !it.loopEnabled) }

    fun togglePlay() {
        val st = _state.value
        if (st.tracks.isEmpty()) {
            setStatus("Add tracks, stitch an SFX, or load a demo session first.")
            return
        }
        if (playing.get()) {
            pause()
        } else {
            if (st.positionFrames >= st.totalFrames - 64 && st.totalFrames > 0) {
                seekToFrame(0)
            }
            playing.set(true)
            updateState { it.copy(isPlaying = true) }
        }
    }

    fun pause() {
        playing.set(false)
        updateState { it.copy(isPlaying = false) }
    }

    fun returnToZero() {
        seekToFrame(0)
        loudness.reset()
        reverb.reset()
        masterDsp.reset()
    }

    fun seekFraction(fraction: Float) {
        val total = _state.value.totalFrames
        if (total <= 0) return
        seekToFrame((fraction.coerceIn(0f, 1f) * total).roundToInt().coerceIn(0, max(0, total - 1)))
    }

    fun seekToFrame(frame: Int) {
        val total = _state.value.totalFrames
        val clamped = frame.coerceIn(0, max(0, total))
        seekRequest.set(clamped)
        updateState { it.copy(positionFrames = clamped) }
    }

    fun runAutoBalance() {
        val st = _state.value
        if (st.tracks.isEmpty()) {
            setStatus("Add audio tracks first to Auto-Balance.")
            return
        }
        updateState { it.copy(busyMessage = "Analyzing tracks for Auto-Balance…") }
        Thread({
            val inputs = st.tracks.map { t ->
                val (l, r) = if (t.clips.isEmpty()) t.left to t.right else {
                    val len = (t.clips.maxOfOrNull { it.endFrame } ?: 0).coerceAtMost(st.sampleRate * 30)
                    val outL = FloatArray(len); val outR = FloatArray(len)
                    val bL = FloatArray(1024); val bR = FloatArray(1024)
                    var p = 0
                    while (p < len) {
                        val n = minOf(1024, len - p)
                        TimelineEditor.renderTrackBlock(t, st.clipSources, p, n, st.sampleRate, bL, bR)
                        System.arraycopy(bL, 0, outL, p, n)
                        System.arraycopy(bR, 0, outR, p, n)
                        p += n
                    }
                    outL to outR
                }
                AutoTrackInput(t.id, t.role, l, r, t.settings)
            }
            val balanced = AutoAssistant.autoBalanceMix(inputs, st.sampleRate)
            updateState { cur ->
                cur.copy(
                    tracks = cur.tracks.map { t -> balanced[t.id]?.let { t.copy(settings = it) } ?: t },
                    busyMessage = null,
                    statusMessage = "Auto-Balance complete — faders & vocal/SFX/drum/bass presets tuned for clean headroom."
                )
            }
        }, "lucense-mixer-autobalance").apply { isDaemon = true; start() }
    }

    fun runAutoMaster(onReport: (AutoMasterReport) -> Unit = {}) {
        val st = _state.value
        if (st.tracks.isEmpty()) {
            setStatus("Add audio tracks first to Auto-Master.")
            return
        }
        updateState { it.copy(busyMessage = "Analyzing mix for Auto-Master…") }
        Thread({
            val (preL, preR) = OfflineRenderer.renderPreMaster(st.tracks, st.sampleRate, clipSources = st.clipSources)
            val report = AutoAssistant.autoMaster(preL, preR, st.sampleRate, st.master)
            loudness.reset()
            updateState { cur ->
                cur.copy(
                    master = report.settings,
                    masterBypassed = false,
                    busyMessage = null,
                    statusMessage = "Auto-Master: ${report.summary}"
                )
            }
            onReport(report)
        }, "lucense-mixer-automaster").apply { isDaemon = true; start() }
    }

    fun saveProject(file: File) {
        val st = _state.value
        val savedSources = st.clipSources.values.map { src ->
            SavedClipSource(src.id, src.name, src.filePath, src.sfxPresetId, src.durationSec)
        }
        val saved = SavedProject(
            name = file.nameWithoutExtension,
            sampleRate = st.sampleRate,
            master = st.master,
            tracks = st.tracks.map { SavedTrack(it.name, it.role, it.filePath, it.settings, it.locked, it.clips) },
            clipSources = savedSources,
            markers = st.markers,
            duckingConfig = st.duckingConfig
        )
        runCatching { ProjectIo.save(file, saved) }
            .onSuccess { updateState { it.copy(projectName = file.nameWithoutExtension, statusMessage = "Saved project to ${file.name}") } }
            .onFailure { setStatus("Save failed: ${it.message}") }
    }

    fun loadProject(file: File) {
        updateState { it.copy(busyMessage = "Opening ${file.name}…") }
        Thread({
            runCatching {
                val proj = ProjectIo.load(file)
                val loadedSources = HashMap<String, ClipSource>()
                val missing = ArrayList<String>()

                for (ss in proj.clipSources) {
                    val sfxId = ss.sfxPresetId
                    val fp = ss.filePath
                    when {
                        sfxId != null -> {
                            val dec = SfxLibrary.synthesize(sfxId, proj.sampleRate, ss.durationSec)
                            loadedSources[ss.id] = ClipSource(ss.id, ss.name, null, sfxId, dec.sampleRate, dec.left, dec.right, dec.waveformPeaks, dec.sourceLabel)
                        }
                        fp != null && File(fp).isFile -> {
                            val dec = AudioFileIo.decode(File(fp), proj.sampleRate)
                            loadedSources[ss.id] = ClipSource(ss.id, ss.name, fp, null, dec.sampleRate, dec.left, dec.right, dec.waveformPeaks, dec.sourceLabel)
                        }
                        else -> missing.add(ss.name)
                    }
                }

                val loadedTracks = ArrayList<MixerTrack>()
                for (st in proj.tracks) {
                    val resolvedClips = st.clips.filter { it.sourceId in loadedSources }
                    val primarySrc = resolvedClips.firstOrNull()?.let { loadedSources[it.sourceId] }
                    if (primarySrc != null) {
                        loadedTracks.add(
                            MixerTrack(
                                id = UUID.randomUUID().toString(),
                                name = st.name,
                                role = st.role,
                                filePath = primarySrc.filePath,
                                sampleRate = proj.sampleRate,
                                left = primarySrc.left,
                                right = primarySrc.right,
                                waveformPeaks = primarySrc.waveformPeaks,
                                sourceLabel = primarySrc.sourceLabel,
                                settings = st.settings,
                                clips = resolvedClips,
                                locked = st.locked
                            )
                        )
                    } else if (st.filePath != null && File(st.filePath).isFile) {
                        // Backwards-compatible v1 `.lmix` load path
                        val dec = AudioFileIo.decode(File(st.filePath), proj.sampleRate)
                        val src = ClipSource(UUID.randomUUID().toString(), st.name, st.filePath, null, dec.sampleRate, dec.left, dec.right, dec.waveformPeaks, dec.sourceLabel)
                        loadedSources[src.id] = src
                        val clip = TimelineClip(UUID.randomUUID().toString(), src.id, st.name, startFrame = 0, durationFrames = src.frames, colorHex = st.role.colorHex)
                        loadedTracks.add(
                            MixerTrack(
                                id = UUID.randomUUID().toString(),
                                name = st.name,
                                role = st.role,
                                filePath = st.filePath,
                                sampleRate = dec.sampleRate,
                                left = dec.left,
                                right = dec.right,
                                waveformPeaks = dec.waveformPeaks,
                                sourceLabel = dec.sourceLabel,
                                settings = st.settings,
                                clips = listOf(clip),
                                locked = st.locked
                            )
                        )
                    } else if (st.clips.isEmpty() && st.filePath == null) {
                        loadedTracks.add(
                            MixerTrack(
                                id = UUID.randomUUID().toString(),
                                name = st.name,
                                role = st.role,
                                filePath = null,
                                sampleRate = proj.sampleRate,
                                left = FloatArray(0),
                                right = FloatArray(0),
                                waveformPeaks = FloatArray(0),
                                sourceLabel = "Lane",
                                settings = st.settings,
                                locked = st.locked
                            )
                        )
                    } else {
                        missing.add(st.name)
                    }
                }
                undoStack.clear(); redoStack.clear()
                resetDsp()
                val total = TimelineEditor.computeTotalFrames(loadedTracks)
                updateState {
                    it.copy(
                        projectName = proj.name,
                        sampleRate = proj.sampleRate,
                        master = proj.master,
                        duckingConfig = proj.duckingConfig,
                        tracks = loadedTracks,
                        clipSources = loadedSources,
                        markers = proj.markers,
                        selectedTrackId = loadedTracks.firstOrNull()?.id,
                        selectedClipId = loadedTracks.firstOrNull()?.clips?.firstOrNull()?.id,
                        canUndo = false,
                        canRedo = false,
                        positionFrames = 0,
                        totalFrames = total,
                        mixWaveformPeaks = computeMixWaveform(loadedTracks, loadedSources),
                        busyMessage = null,
                        statusMessage = if (missing.isEmpty()) "Opened ${file.name}." else "Opened ${file.name} (${missing.size} missing item(s) skipped)."
                    )
                }
            }.onFailure { err ->
                updateState { it.copy(busyMessage = null, statusMessage = "Open failed: ${err.message}") }
            }
        }, "lucense-mixer-open").apply { isDaemon = true; start() }
    }

    private fun resetDsp() {
        loudness.reset()
        spectrum.reset()
        reverb.reset()
        masterDsp.reset()
        channelDsps.values.forEach { it.reset() }
    }

    private fun computeMixWaveform(
        tracks: List<MixerTrack>,
        sources: Map<String, ClipSource>,
        bars: Int = 512
    ): FloatArray {
        val total = TimelineEditor.computeTotalFrames(tracks)
        if (total <= 0) return FloatArray(0)
        val out = FloatArray(bars)
        val step = total.toDouble() / bars
        var maxPeak = 1e-4f
        for (b in 0 until bars) {
            val s = (b * step).toInt().coerceIn(0, total - 1)
            val e = ((b + 1) * step).toInt().coerceIn(s + 1, total)
            val stride = max(1, (e - s) / 24)
            var p = 0f
            var f = s
            while (f < e) {
                var sum = 0f
                for (t in tracks) {
                    if (t.settings.muted) continue
                    if (t.clips.isEmpty()) {
                        if (f < t.frames) sum += max(abs(t.left[f]), abs(t.right[f]))
                    } else {
                        for (c in t.clips) {
                            if (c.muted || f < c.startFrame || f >= c.endFrame) continue
                            val src = sources[c.sourceId]
                            val l = src?.left ?: t.left
                            val r = src?.right ?: t.right
                            val idx = c.sourceInFrame + (f - c.startFrame)
                            if (idx in 0 until minOf(l.size, r.size)) {
                                sum += max(abs(l[idx]), abs(r[idx]))
                            }
                        }
                    }
                }
                if (sum > p) p = sum
                f += stride
            }
            out[b] = p
            if (p > maxPeak) maxPeak = p
        }
        val norm = 1f / maxPeak
        for (b in 0 until bars) out[b] = (out[b] * norm).coerceIn(0f, 1f)
        return out
    }

    private fun openAudioLine(sampleRate: Int): SourceDataLine? = runCatching {
        val fmt = AudioFormat(sampleRate.toFloat(), 16, 2, true, false)
        val info = DataLine.Info(SourceDataLine::class.java, fmt)
        if (!AudioSystem.isLineSupported(info)) return null
        (AudioSystem.getLine(info) as SourceDataLine).apply {
            open(fmt, 1024 * 4 * 4)
            start()
        }
    }.getOrNull()

    private fun audioLoop() {
        val block = 1024
        val chL = FloatArray(block)
        val chR = FloatArray(block)
        val mixL = FloatArray(block)
        val mixR = FloatArray(block)
        val revL = FloatArray(block)
        val revR = FloatArray(block)
        val pcmBytes = ByteArray(block * 4)
        var pos = 0
        var uiTick = 0

        while (running.get()) {
            val req = seekRequest.getAndSet(-1)
            if (req >= 0) {
                pos = req
                reverb.reset()
                masterDsp.reset()
            }

            if (!playing.get()) {
                audioLine?.flush()
                decayMeters()
                Thread.sleep(24)
                continue
            }

            val st = snapshotRef.get()
            val total = st.totalFrames
            if (total <= 0 || st.tracks.isEmpty()) {
                playing.set(false)
                updateState { it.copy(isPlaying = false) }
                continue
            }

            if (pos >= total) {
                if (st.loopEnabled) {
                    pos = 0
                    reverb.reset()
                    loudness.reset()
                } else {
                    playing.set(false)
                    updateState { it.copy(isPlaying = false, positionFrames = 0) }
                    pos = 0
                    continue
                }
            }

            val line = audioLine ?: openAudioLine(st.sampleRate).also { audioLine = it }
            val n = minOf(block, total - pos)
            mixL.fill(0f, 0, n)
            mixR.fill(0f, 0, n)
            revL.fill(0f, 0, n)
            revR.fill(0f, 0, n)

            val anySolo = st.tracks.any { it.settings.solo }
            val activeIds = HashSet<String>(st.tracks.size)
            val chMeters = HashMap<String, ChannelMeter>(st.tracks.size)

            for (t in st.tracks) {
                activeIds.add(t.id)
                val dsp = channelDsps.getOrPut(t.id) { ChannelDsp(st.sampleRate) }
                val audible = if (anySolo) t.settings.solo else true
                TimelineEditor.renderTrackBlock(t, st.clipSources, pos, n, st.sampleRate, chL, chR)
                val (pkL, pkR) = dsp.processBlock(chL, chR, n, t.settings, audible, revL, revR)
                for (i in 0 until n) {
                    mixL[i] += chL[i]
                    mixR[i] += chR[i]
                }
                chMeters[t.id] = ChannelMeter(pkL, pkR, dsp.lastGainReductionDb)
            }
            channelDsps.keys.retainAll(activeIds)

            reverb.processAndAdd(revL, revR, mixL, mixR, n, st.master.reverbRoomSize, st.master.reverbDamping)
            masterDsp.processBlock(mixL, mixR, n, st.master, bypassed = st.masterBypassed)

            loudness.processBlock(mixL, mixR, n, trackIntegrated = true)
            spectrum.push(mixL, mixR, n)

            var mPkL = 0f
            var mPkR = 0f
            var b = 0
            for (i in 0 until n) {
                val l = mixL[i]
                val r = mixR[i]
                val al = abs(l); val ar = abs(r)
                if (al > mPkL) mPkL = al
                if (ar > mPkR) mPkR = ar
                val sL = (l.coerceIn(-1f, 1f) * 32_767f).roundToInt().coerceIn(-32_768, 32_767)
                val sR = (r.coerceIn(-1f, 1f) * 32_767f).roundToInt().coerceIn(-32_768, 32_767)
                pcmBytes[b++] = sL.toByte(); pcmBytes[b++] = (sL shr 8).toByte()
                pcmBytes[b++] = sR.toByte(); pcmBytes[b++] = (sR shr 8).toByte()
            }

            if (line != null) {
                line.write(pcmBytes, 0, n * 4)
            } else {
                Thread.sleep((n * 1000L / st.sampleRate).coerceAtLeast(1L))
            }

            pos += n
            uiTick++
            if (uiTick % 2 == 0) {
                val nextPos = pos
                _meters.value = MixerMeters(
                    channelMeters = chMeters,
                    masterPeakL = mPkL,
                    masterPeakR = mPkR,
                    momentaryLufs = loudness.momentaryLufs,
                    shortTermLufs = loudness.shortTermLufs,
                    integratedLufs = loudness.integratedLufs,
                    truePeakDbtp = loudness.recentTruePeakDbtp,
                    glueGrDb = masterDsp.lastGlueGrDb,
                    limiterGrDb = masterDsp.lastLimiterGrDb,
                    spectrum = spectrum.snapshot()
                )
                updateState { it.copy(positionFrames = nextPos) }
            }
        }
        runCatching {
            audioLine?.stop()
            audioLine?.close()
        }
        audioLine = null
    }

    private fun decayMeters() {
        val cur = _meters.value
        if (cur.masterPeakL < 0.002f && cur.masterPeakR < 0.002f && cur.spectrum.all { it < 0.01f }) return
        val decayedSpec = FloatArray(cur.spectrum.size) { cur.spectrum[it] * 0.85f }
        val decayedCh = cur.channelMeters.mapValues { (_, m) ->
            ChannelMeter(m.peakL * 0.78f, m.peakR * 0.78f, m.grDb * 0.8f)
        }
        _meters.value = cur.copy(
            channelMeters = decayedCh,
            masterPeakL = cur.masterPeakL * 0.78f,
            masterPeakR = cur.masterPeakR * 0.78f,
            glueGrDb = cur.glueGrDb * 0.8f,
            limiterGrDb = cur.limiterGrDb * 0.8f,
            spectrum = decayedSpec
        )
    }

    override fun close() {
        running.set(false)
        playing.set(false)
        runCatching { workerThread.join(1_500) }
    }
}

fun formatDb(db: Float): String = when {
    db <= -59.5f -> "-∞"
    db >= 0f -> "+%.1f dB".format(db)
    else -> "%.1f dB".format(db)
}

fun formatTime(seconds: Double): String {
    val s = seconds.coerceAtLeast(0.0)
    val mins = (s / 60.0).toInt()
    val rem = s - mins * 60.0
    return "%02d:%04.1f".format(mins, rem)
}
