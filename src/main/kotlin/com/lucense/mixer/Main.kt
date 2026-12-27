package com.lucense.mixer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.lucense.mixer.audio.AppPage
import com.lucense.mixer.audio.MixerEngine
import com.lucense.mixer.audio.TimelineTool
import com.lucense.mixer.ui.BottomTransportBar
import com.lucense.mixer.ui.ExportPage
import com.lucense.mixer.ui.HomePage
import com.lucense.mixer.ui.LucenseMixerTheme
import com.lucense.mixer.ui.MIXER_THEMES
import com.lucense.mixer.ui.MasterPage
import com.lucense.mixer.ui.MixerConsole
import com.lucense.mixer.ui.MixerSidebar
import com.lucense.mixer.ui.SettingsPage
import com.lucense.mixer.ui.SfxBrowserPage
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
    val version = System.getProperty("lucense.mixer.version") ?: "0.3.0-alpha.1"
    val prefs = remember { Preferences.userNodeForPackage(MixerEngine::class.java) }
    val savedThemeId = remember { prefs.get("theme", "ember") }
    val savedProMode = remember { prefs.getBoolean("proMode", false) }
    var palette by remember { mutableStateOf(MIXER_THEMES.firstOrNull { it.id == savedThemeId } ?: MIXER_THEMES.first()) }
    val engine = remember {
        MixerEngine().apply {
            if (savedProMode) setProMode(true)
        }
    }
    val appIcon = remember { loadAppIcon() }

    DisposableEffect(Unit) {
        onDispose { engine.close() }
    }

    val winState = rememberWindowState(width = 1380.dp, height = 840.dp)
    Window(
        onCloseRequest = ::exitApplication,
        state = winState,
        title = "Lucense Mixer — Easy Voice, FX & Mix Studio",
        icon = appIcon,
        onPreviewKeyEvent = { ev ->
            if (ev.type == KeyEventType.KeyDown) {
                val mod = ev.isCtrlPressed || ev.isMetaPressed
                val curPage = engine.state.value.activePage
                val allowBareKeys = curPage != AppPage.SFX && curPage != AppPage.SETTINGS
                when {
                    mod && ev.key == Key.Z && ev.isShiftPressed -> { engine.redo(); true }
                    mod && ev.key == Key.Z -> { engine.undo(); true }
                    mod && ev.key == Key.Y -> { engine.redo(); true }
                    mod && ev.key == Key.K -> { engine.splitAtPlayhead(); true }
                    mod && ev.key == Key.D -> { engine.duplicateSelectedClip(); true }
                    mod && ev.key == Key.S -> { pickSaveProject(engine.state.value.projectName) { engine.saveProject(it) }; true }
                    allowBareKeys && !mod && ev.key == Key.Spacebar -> { engine.togglePlay(); true }
                    allowBareKeys && !mod && ev.key == Key.V -> { engine.setTool(TimelineTool.SELECT); true }
                    allowBareKeys && !mod && ev.key == Key.C -> { engine.setTool(TimelineTool.RAZOR); true }
                    allowBareKeys && !mod && ev.key == Key.S -> { engine.toggleSnap(); true }
                    allowBareKeys && !mod && ev.key == Key.M -> { engine.addMarkerAtPlayhead(); true }
                    allowBareKeys && !mod && (ev.key == Key.Delete || ev.key == Key.Backspace) -> { engine.deleteSelectedClip(ev.isShiftPressed); true }
                    allowBareKeys && !mod && ev.key == Key.B -> { engine.toggleMasterBypass(); true }
                    allowBareKeys && !mod && ev.key == Key.L -> { engine.toggleLoop(); true }
                    allowBareKeys && !mod && ev.key == Key.MoveHome -> { engine.returnToZero(); true }
                    allowBareKeys && !mod && (ev.key == Key.Equals || ev.key == Key.NumPadAdd) -> { engine.zoomIn(); true }
                    allowBareKeys && !mod && (ev.key == Key.Minus || ev.key == Key.NumPadSubtract) -> { engine.zoomOut(); true }
                    else -> false
                }
            } else false
        }
    ) {
        DisposableEffect(window) {
            window.minimumSize = Dimension(960, 640)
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
                                if (audio.isNotEmpty()) {
                                    engine.addAudioFiles(audio)
                                    if (engine.state.value.activePage == AppPage.HOME) {
                                        engine.setPage(AppPage.MIXER)
                                    }
                                }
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
        val density = LocalDensity.current
        var windowWidthDp by remember { mutableStateOf(1380.dp) }
        val compact = windowWidthDp < 1100.dp

        LucenseMixerTheme(palette) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.bg)
                    .onSizeChanged { windowWidthDp = with(density) { it.width.toDp() } }
            ) {
                // Main Lucense Desktop Shell: left NavigationRail + glowing content pane
                Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    MixerSidebar(
                        state = state,
                        palette = palette,
                        compact = compact,
                        onSelectPage = engine::setPage,
                        onImportTracks = { pickAudioFiles { engine.addAudioFiles(it) } },
                        onSelectTrack = engine::selectTrack
                    )

                    val glowColor = palette.accent.copy(alpha = if (palette.isLight) 0.06f else 0.11f)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(palette.bg)
                            .drawWithCache {
                                val radius = maxOf(size.width * 0.65f, 360.dp.toPx())
                                val brush = Brush.radialGradient(
                                    colors = listOf(glowColor, Color.Transparent),
                                    center = Offset(size.width * 0.22f, 0f),
                                    radius = radius
                                )
                                onDrawBehind { drawRect(brush) }
                            }
                    ) {
                        AnimatedContent(
                            targetState = state.activePage,
                            transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(110)) },
                            label = "page"
                        ) { page ->
                            when (page) {
                                AppPage.HOME -> HomePage(
                                    state = state,
                                    palette = palette,
                                    onImportTracks = { pickAudioFiles { engine.addAudioFiles(it); engine.setPage(AppPage.MIXER) } },
                                    onOpenProject = { pickOpenProject { engine.loadProject(it) } },
                                    onLoadVoiceDemo = engine::loadVoiceDemoSession,
                                    onLoadMusicDemo = engine::loadDemoSession,
                                    onFixMyMix = {
                                        engine.runAutoBalance()
                                        engine.runAutoMaster()
                                    },
                                    onAutoDuck = { engine.applyAutoDucking() },
                                    onNavigate = engine::setPage,
                                    onSelectTrack = engine::selectTrack
                                )

                                AppPage.VOICE -> VoiceTimelineWorkspace(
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
                                    onClearDucking = engine::clearAutoDucking,
                                    onOpenSfxBrowser = { engine.setPage(AppPage.SFX) }
                                )

                                AppPage.SFX -> SfxBrowserPage(
                                    state = state,
                                    palette = palette,
                                    onImportFiles = { pickAudioFiles { engine.addAudioFiles(it) } },
                                    onPreviewSfx = engine::previewSfx,
                                    onStitchSfx = { presetId -> engine.stitchSfxAtPlayhead(presetId) },
                                    onInsertSource = { srcId -> engine.stitchMediaSourceAtPlayhead(srcId) }
                                )

                                AppPage.MIXER -> MixerConsole(
                                    state = state,
                                    meters = meters,
                                    palette = palette,
                                    onAddTracks = { pickAudioFiles { engine.addAudioFiles(it) } },
                                    onLoadDemo = engine::loadDemoSession,
                                    onAutoBalance = engine::runAutoBalance,
                                    onSelectTrack = engine::selectTrack,
                                    onRemoveTrack = engine::removeTrack,
                                    onRoleChange = engine::updateTrackRole,
                                    onSettingsChange = engine::updateTrackSettings
                                )

                                AppPage.MASTER -> MasterPage(
                                    state = state,
                                    meters = meters,
                                    palette = palette,
                                    onApplyPreset = engine::applyMasterPreset,
                                    onAutoMaster = { engine.runAutoMaster() },
                                    onToggleBypass = engine::toggleMasterBypass,
                                    onUpdateMaster = engine::updateMaster
                                )

                                AppPage.EXPORT -> ExportPage(
                                    state = state,
                                    palette = palette
                                )

                                AppPage.SETTINGS -> SettingsPage(
                                    state = state,
                                    palette = palette,
                                    version = version,
                                    onToggleProMode = { enabled ->
                                        engine.setProMode(enabled)
                                        prefs.putBoolean("proMode", enabled)
                                    },
                                    onToggleSnap = engine::toggleSnap,
                                    onToggleLoop = engine::toggleLoop,
                                    onSelectTheme = { next ->
                                        palette = next
                                        prefs.put("theme", next.id)
                                    },
                                    onOpenProject = { pickOpenProject { engine.loadProject(it) } },
                                    onSaveProject = { pickSaveProject(state.projectName) { engine.saveProject(it) } }
                                )
                            }
                        }
                    }
                }

                // Fixed Lucense-style bottom playback & transport bar
                BottomTransportBar(
                    state = state,
                    palette = palette,
                    onTogglePlay = engine::togglePlay,
                    onReturnToZero = engine::returnToZero,
                    onToggleLoop = engine::toggleLoop,
                    onSeekFraction = engine::seekFraction,
                    onToggleBypass = engine::toggleMasterBypass,
                    onUndo = engine::undo,
                    onRedo = engine::redo,
                    onOpenProject = { pickOpenProject { engine.loadProject(it) } },
                    onSaveProject = { pickSaveProject(state.projectName) { engine.saveProject(it) } },
                    onOpenExport = { engine.setPage(AppPage.EXPORT) },
                    onOpenSettings = { engine.setPage(AppPage.SETTINGS) }
                )
            }
        }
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
