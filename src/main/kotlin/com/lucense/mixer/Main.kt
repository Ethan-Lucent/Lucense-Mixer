package com.lucense.mixer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.lucense.mixer.audio.MixerEngine
import com.lucense.mixer.audio.TimelineTool
import com.lucense.mixer.audio.WorkspaceMode
import com.lucense.mixer.ui.CreditsDialog
import com.lucense.mixer.ui.ExportDialog
import com.lucense.mixer.ui.LucenseMixerTheme
import com.lucense.mixer.ui.MIXER_THEMES
import com.lucense.mixer.ui.MasterRackPanel
import com.lucense.mixer.ui.MixerConsole
import com.lucense.mixer.ui.TimelineStrip
import com.lucense.mixer.ui.TopTransportBar
import com.lucense.mixer.ui.VoiceTimelineWorkspace
import java.awt.Dimension
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetDropEvent
import java.io.File
import java.util.prefs.Preferences
import javax.imageio.ImageIO
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

private val AUDIO_EXTS = setOf("wav", "wave", "mp3", "flac", "ogg", "m4a", "aac", "opus", "aif", "aiff", "webm")

private fun loadAppIcon(): Painter? = runCatching {
    val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("icon.png") ?: return null
    val buffered = stream.use(ImageIO::read) ?: return null
    BitmapPainter(buffered.toComposeImageBitmap())
}.getOrNull()

fun main() = application {
    val version = System.getProperty("lucense.mixer.version") ?: "0.2.0-alpha.1"
    val prefs = remember { Preferences.userNodeForPackage(MixerEngine::class.java) }
    val savedThemeId = remember { prefs.get("theme", "ember") }
    var palette by remember { mutableStateOf(MIXER_THEMES.firstOrNull { it.id == savedThemeId } ?: MIXER_THEMES.first()) }
    val engine = remember { MixerEngine() }
    val appIcon = remember { loadAppIcon() }
    var showExport by remember { mutableStateOf(false) }
    var showCredits by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { engine.close() }
    }

    val winState = rememberWindowState(width = 1400.dp, height = 860.dp)
    Window(
        onCloseRequest = ::exitApplication,
        state = winState,
        title = "Lucense Mixer — Voice, FX & Mix Studio",
        icon = appIcon,
        onPreviewKeyEvent = { ev ->
            if (ev.type == KeyEventType.KeyDown) {
                val mod = ev.isCtrlPressed || ev.isMetaPressed
                when {
                    mod && ev.key == Key.Z && ev.isShiftPressed -> { engine.redo(); true }
                    mod && ev.key == Key.Z -> { engine.undo(); true }
                    mod && ev.key == Key.Y -> { engine.redo(); true }
                    mod && ev.key == Key.K -> { engine.splitAtPlayhead(); true }
                    mod && ev.key == Key.D -> { engine.duplicateSelectedClip(); true }
                    mod && ev.key == Key.S -> { pickSaveProject(engine.state.value.projectName) { engine.saveProject(it) }; true }
                    !mod && ev.key == Key.Spacebar -> { engine.togglePlay(); true }
                    !mod && ev.key == Key.V -> { engine.setTool(TimelineTool.SELECT); true }
                    !mod && ev.key == Key.C -> { engine.setTool(TimelineTool.RAZOR); true }
                    !mod && ev.key == Key.S -> { engine.toggleSnap(); true }
                    !mod && ev.key == Key.M -> { engine.addMarkerAtPlayhead(); true }
                    !mod && (ev.key == Key.Delete || ev.key == Key.Backspace) -> { engine.deleteSelectedClip(ev.isShiftPressed); true }
                    !mod && ev.key == Key.B -> { engine.toggleMasterBypass(); true }
                    !mod && ev.key == Key.L -> { engine.toggleLoop(); true }
                    !mod && ev.key == Key.MoveHome -> { engine.returnToZero(); true }
                    !mod && (ev.key == Key.Equals || ev.key == Key.NumPadAdd) -> { engine.zoomIn(); true }
                    !mod && (ev.key == Key.Minus || ev.key == Key.NumPadSubtract) -> { engine.zoomOut(); true }
                    else -> false
                }
            } else false
        }
    ) {
        DisposableEffect(window) {
            window.minimumSize = Dimension(1080, 680)
            window.dropTarget = object : DropTarget() {
                @Suppress("UNCHECKED_CAST")
                override fun drop(evt: DropTargetDropEvent) {
                    runCatching {
                        evt.acceptDrop(DnDConstants.ACTION_COPY)
                        val files = evt.transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<File>
                        if (!files.isNullOrEmpty()) {
                            val lmix = files.firstOrNull { it.extension.equals("lmix", ignoreCase = true) }
                            if (lmix != null) {
                                engine.loadProject(lmix)
                            } else {
                                val audio = files.filter { it.isFile && it.extension.lowercase() in AUDIO_EXTS }
                                if (audio.isNotEmpty()) engine.addAudioFiles(audio)
                            }
                        }
                        evt.dropComplete(true)
                    }.onFailure { evt.dropComplete(false) }
                }
            }
            onDispose { window.dropTarget = null }
        }

        val state by engine.state.collectAsState()
        val meters by engine.meters.collectAsState()

        LucenseMixerTheme(palette) {
            Box(Modifier.fillMaxSize().background(palette.bg)) {
                Column(Modifier.fillMaxSize()) {
                    TopTransportBar(
                        state = state,
                        palette = palette,
                        version = version,
                        onSelectWorkspace = engine::setWorkspace,
                        onTogglePlay = engine::togglePlay,
                        onReturnToZero = engine::returnToZero,
                        onToggleLoop = engine::toggleLoop,
                        onToggleBypass = engine::toggleMasterBypass,
                        onUndo = engine::undo,
                        onRedo = engine::redo,
                        onAddTracks = { pickAudioFiles { engine.addAudioFiles(it) } },
                        onAutoBalance = engine::runAutoBalance,
                        onAutoMaster = { engine.runAutoMaster() },
                        onOpenProject = { pickOpenProject { engine.loadProject(it) } },
                        onSaveProject = { pickSaveProject(state.projectName) { engine.saveProject(it) } },
                        onOpenCredits = { showCredits = true },
                        onExport = { if (state.tracks.isNotEmpty()) showExport = true },
                        onSelectTheme = { next ->
                            palette = next
                            prefs.put("theme", next.id)
                        }
                    )

                    when (state.workspace) {
                        WorkspaceMode.TIMELINE -> {
                            VoiceTimelineWorkspace(
                                state = state,
                                meters = meters,
                                palette = palette,
                                onAddTracks = { pickAudioFiles { engine.addAudioFiles(it) } },
                                onLoadVoiceDemo = engine::loadVoiceDemoSession,
                                onLoadMusicDemo = engine::loadDemoSession,
                                onPreviewSfx = engine::previewSfx,
                                onStitchSfx = { presetId -> engine.stitchSfxAtPlayhead(presetId) },
                                onInsertSource = { srcId -> engine.stitchMediaSourceAtPlayhead(srcId) },
                                onSetTool = engine::setTool,
                                onToggleSnap = engine::toggleSnap,
                                onZoomIn = engine::zoomIn,
                                onZoomOut = engine::zoomOut,
                                onZoomFit = { engine.zoomFit() },
                                onSeekFrame = engine::seekToFrame,
                                onSelectTrack = engine::selectTrack,
                                onSelectClip = engine::selectClip,
                                onToggleLock = engine::toggleTrackLock,
                                onRemoveTrack = engine::removeTrack,
                                onRoleChange = engine::updateTrackRole,
                                onUpdateTrackSettings = engine::updateTrackSettings,
                                onAddLane = engine::addEmptyLane,
                                onBeginDragUndo = engine::beginDragUndoSnapshot,
                                onMoveClip = { cid, tid, start -> engine.moveClip(cid, tid, start) },
                                onTrimClipLeft = engine::trimClipLeft,
                                onTrimClipRight = engine::trimClipRight,
                                onSplitClip = engine::splitClip,
                                onSplitAtPlayhead = engine::splitAtPlayhead,
                                onDuplicateClip = engine::duplicateSelectedClip,
                                onDeleteClip = engine::deleteSelectedClip,
                                onUpdateClip = { cid, fn -> engine.updateClip(cid, recordUndo = false, transform = fn) },
                                onNormalizeClip = { engine.normalizeSelectedClip() },
                                onAddMarker = { engine.addMarkerAtPlayhead() },
                                onJumpMarker = engine::jumpToMarker,
                                onRemoveMarker = engine::removeMarker,
                                onUpdateDucking = engine::updateDuckingConfig,
                                onApplyDucking = { engine.applyAutoDucking() },
                                onClearDucking = engine::clearAutoDucking
                            )
                        }

                        WorkspaceMode.MIXER -> {
                            TimelineStrip(state = state, palette = palette, onSeek = engine::seekFraction)
                            Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                MixerConsole(
                                    state = state,
                                    meters = meters,
                                    palette = palette,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    onAddTracks = { pickAudioFiles { engine.addAudioFiles(it) } },
                                    onLoadDemo = engine::loadDemoSession,
                                    onSelectTrack = engine::selectTrack,
                                    onRemoveTrack = engine::removeTrack,
                                    onRoleChange = engine::updateTrackRole,
                                    onSettingsChange = engine::updateTrackSettings
                                )
                                MasterRackPanel(
                                    state = state,
                                    meters = meters,
                                    palette = palette,
                                    onApplyPreset = engine::applyMasterPreset,
                                    onAutoMaster = { engine.runAutoMaster() },
                                    onUpdateMaster = engine::updateMaster
                                )
                            }
                        }
                    }

                    StatusFooter(
                        message = state.busyMessage ?: state.statusMessage,
                        busy = state.busyMessage != null,
                        version = version,
                        palette = palette
                    )
                }

                if (showExport) {
                    ExportDialog(
                        state = state,
                        palette = palette,
                        onDismiss = { showExport = false }
                    )
                }
                if (showCredits) {
                    CreditsDialog(
                        version = version,
                        palette = palette,
                        onDismiss = { showCredits = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusFooter(message: String, busy: Boolean, version: String, palette: com.lucense.mixer.ui.MixerPalette) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .background(palette.surface)
            .border(1.dp, palette.line)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (busy) {
            CircularProgressIndicator(strokeWidth = 2.dp, color = palette.accent, modifier = Modifier.size(11.dp))
        }
        Text(message, color = palette.textDim, fontSize = 10.5.sp, maxLines = 1, modifier = Modifier.weight(1f))
        Text("v$version", color = palette.textMuted, fontSize = 10.sp)
    }
}

private fun pickAudioFiles(onPicked: (List<File>) -> Unit) {
    val chooser = JFileChooser().apply {
        dialogTitle = "Add Audio Tracks, Voice Takes, or SFX"
        isMultiSelectionEnabled = true
        fileFilter = FileNameExtensionFilter("Audio files (WAV, MP3, FLAC, OGG, M4A, Opus)", *AUDIO_EXTS.toTypedArray())
    }
    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
        val list = chooser.selectedFiles?.toList().orEmpty()
        if (list.isNotEmpty()) onPicked(list)
    }
}

private fun pickOpenProject(onPicked: (File) -> Unit) {
    val chooser = JFileChooser().apply {
        dialogTitle = "Open Lucense Mixer Project"
        fileFilter = FileNameExtensionFilter("Lucense Mixer Project (*.lmix)", "lmix")
    }
    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
        chooser.selectedFile?.let(onPicked)
    }
}

private fun pickSaveProject(defaultName: String, onPicked: (File) -> Unit) {
    val clean = defaultName.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "session" }
    val chooser = JFileChooser().apply {
        dialogTitle = "Save Lucense Mixer Project"
        selectedFile = File(System.getProperty("user.home"), "$clean.lmix")
        fileFilter = FileNameExtensionFilter("Lucense Mixer Project (*.lmix)", "lmix")
    }
    if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
        val chosen = chooser.selectedFile ?: return
        val file = if (chosen.extension.equals("lmix", ignoreCase = true)) chosen else File("${chosen.absolutePath}.lmix")
        onPicked(file)
    }
}
