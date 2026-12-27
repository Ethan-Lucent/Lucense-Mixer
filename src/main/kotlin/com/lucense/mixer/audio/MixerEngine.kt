package com.lucense.mixer.audio

import com.lucense.mixer.dsp.AutoAssistant
import com.lucense.mixer.dsp.AutoMasterReport
import com.lucense.mixer.dsp.AutoTrackInput
import com.lucense.mixer.dsp.ChannelDsp
import com.lucense.mixer.dsp.ChannelSettings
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
    val settings: ChannelSettings = ChannelSettings()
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
    val selectedTrackId: String? = null,
    val master: MasterSettings = MASTER_PRESETS.first().settings,
    val masterBypassed: Boolean = false,
    val isPlaying: Boolean = false,
    val loopEnabled: Boolean = true,
    val positionFrames: Int = 0,
    val totalFrames: Int = 0,
    val mixWaveformPeaks: FloatArray = FloatArray(0),
    val statusMessage: String = "Drop audio tracks or load the 4-stem demo session to start mixing.",
    val busyMessage: String? = null
)

/**
 * Lock-free real-time multi-track playback & mastering engine backed by Java Sound SourceDataLine.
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

    fun setStatus(msg: String) = updateState { it.copy(statusMessage = msg) }

    fun loadDemoSession() {
        val demoTracks = DemoSessionGenerator.generate(44_100)
        val total = demoTracks.maxOfOrNull { it.frames } ?: 0
        val mixPeaks = computeMixWaveform(demoTracks)
        resetDsp()
        seekRequest.set(0)
        updateState {
            it.copy(
                projectName = "Demo Synthwave Session",
                tracks = demoTracks,
                selectedTrackId = demoTracks.firstOrNull()?.id,
                positionFrames = 0,
                totalFrames = total,
                mixWaveformPeaks = mixPeaks,
                statusMessage = "Loaded 4-stem demo session. Press Space to play, try Auto-Balance or Auto-Master!"
            )
        }
    }

    fun addAudioFiles(files: List<File>) {
        if (files.isEmpty()) return
        updateState { it.copy(busyMessage = "Loading ${files.size} audio file(s)…") }
        Thread({
            val added = ArrayList<MixerTrack>()
            val errors = ArrayList<String>()
            val sr = _state.value.sampleRate
            for (f in files) {
                runCatching { AudioFileIo.decode(f, sr) }
                    .onSuccess { dec ->
                        val cleanName = f.nameWithoutExtension
                        added.add(
                            MixerTrack(
                                id = UUID.randomUUID().toString(),
                                name = cleanName,
                                role = TrackRole.guessFromName(cleanName),
                                filePath = f.absolutePath,
                                sampleRate = dec.sampleRate,
                                left = dec.left,
                                right = dec.right,
                                waveformPeaks = dec.waveformPeaks,
                                sourceLabel = dec.sourceLabel
                            )
                        )
                    }
                    .onFailure { errors.add("${f.name}: ${it.message}") }
            }
            val merged = _state.value.tracks + added
            val total = merged.maxOfOrNull { it.frames } ?: 0
            val mixPeaks = computeMixWaveform(merged)
            val msg = when {
                errors.isEmpty() -> "Added ${added.size} track(s). Press Space to audition."
                added.isEmpty() -> "Failed to load: ${errors.first()}"
                else -> "Added ${added.size} track(s); ${errors.size} skipped (${errors.first()})."
            }
            updateState {
                it.copy(
                    tracks = merged,
                    selectedTrackId = it.selectedTrackId ?: added.firstOrNull()?.id,
                    totalFrames = total,
                    mixWaveformPeaks = mixPeaks,
                    busyMessage = null,
                    statusMessage = msg
                )
            }
        }, "lucense-mixer-loader").apply { isDaemon = true; start() }
    }

    fun removeTrack(id: String) {
        val nextTracks = _state.value.tracks.filterNot { it.id == id }
        val total = nextTracks.maxOfOrNull { it.frames } ?: 0
        val mixPeaks = computeMixWaveform(nextTracks)
        updateState {
            it.copy(
                tracks = nextTracks,
                selectedTrackId = if (it.selectedTrackId == id) nextTracks.firstOrNull()?.id else it.selectedTrackId,
                totalFrames = total,
                positionFrames = it.positionFrames.coerceAtMost(total),
                mixWaveformPeaks = mixPeaks
            )
        }
        if (nextTracks.isEmpty()) pause()
    }

    fun selectTrack(id: String?) = updateState { it.copy(selectedTrackId = id) }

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
            setStatus("Add tracks or click Load Demo Session first.")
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
        seekToFrame((fraction.coerceIn(0f, 1f) * total).roundToInt().coerceIn(0, total - 1))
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
            val inputs = st.tracks.map { AutoTrackInput(it.id, it.role, it.left, it.right, it.settings) }
            val balanced = AutoAssistant.autoBalanceMix(inputs, st.sampleRate)
            updateState { cur ->
                cur.copy(
                    tracks = cur.tracks.map { t -> balanced[t.id]?.let { t.copy(settings = it) } ?: t },
                    busyMessage = null,
                    statusMessage = "Auto-Balance complete — faders & vocal/drum/bass presets tuned for clean headroom."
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
            val (preL, preR) = OfflineRenderer.renderPreMaster(st.tracks, st.sampleRate)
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
        val saved = SavedProject(
            name = file.nameWithoutExtension,
            sampleRate = st.sampleRate,
            master = st.master,
            tracks = st.tracks.map { SavedTrack(it.name, it.role, it.filePath, it.settings) }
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
                val loaded = ArrayList<MixerTrack>()
                val missing = ArrayList<String>()
                for (st in proj.tracks) {
                    val path = st.filePath
                    if (path != null && File(path).isFile) {
                        val dec = AudioFileIo.decode(File(path), proj.sampleRate)
                        loaded.add(
                            MixerTrack(
                                id = UUID.randomUUID().toString(),
                                name = st.name,
                                role = st.role,
                                filePath = path,
                                sampleRate = dec.sampleRate,
                                left = dec.left,
                                right = dec.right,
                                waveformPeaks = dec.waveformPeaks,
                                sourceLabel = dec.sourceLabel,
                                settings = st.settings
                            )
                        )
                    } else {
                        missing.add(st.name)
                    }
                }
                resetDsp()
                val total = loaded.maxOfOrNull { it.frames } ?: 0
                val mixPeaks = computeMixWaveform(loaded)
                updateState {
                    it.copy(
                        projectName = proj.name,
                        sampleRate = proj.sampleRate,
                        master = proj.master,
                        tracks = loaded,
                        selectedTrackId = loaded.firstOrNull()?.id,
                        positionFrames = 0,
                        totalFrames = total,
                        mixWaveformPeaks = mixPeaks,
                        busyMessage = null,
                        statusMessage = if (missing.isEmpty()) "Opened ${file.name}." else "Opened ${file.name} (${missing.size} missing file(s) skipped)."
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

    private fun computeMixWaveform(tracks: List<MixerTrack>, bars: Int = 512): FloatArray {
        val total = tracks.maxOfOrNull { it.frames } ?: 0
        if (total <= 0) return FloatArray(0)
        val out = FloatArray(bars)
        val step = total.toDouble() / bars
        var maxPeak = 1e-4f
        for (b in 0 until bars) {
            val s = (b * step).toInt().coerceIn(0, total - 1)
            val e = ((b + 1) * step).toInt().coerceIn(s + 1, total)
            val stride = max(1, (e - s) / 32)
            var p = 0f
            var i = s
            while (i < e) {
                var sum = 0f
                for (t in tracks) {
                    if (i < t.frames && !t.settings.muted) {
                        sum += max(abs(t.left[i]), abs(t.right[i]))
                    }
                }
                if (sum > p) p = sum
                i += stride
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
            open(fmt, 1024 * 4 * 4) // ~92 ms low-latency ring buffer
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
                val offsetFrames = (t.settings.offsetMs * st.sampleRate / 1000L).toInt()
                for (i in 0 until n) {
                    val src = pos + i - offsetFrames
                    if (src in 0 until t.frames) {
                        chL[i] = t.left[src]
                        chR[i] = t.right[src]
                    } else {
                        chL[i] = 0f
                        chR[i] = 0f
                    }
                }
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
                // Headless fallback pacing when no audio device exists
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
