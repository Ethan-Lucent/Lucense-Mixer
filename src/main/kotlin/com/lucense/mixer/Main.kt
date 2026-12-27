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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.lucense.mixer.audio.MixerEngine
import com.lucense.mixer.ui.ExportDialog
import com.lucense.mixer.ui.LucenseMixerTheme
import com.lucense.mixer.ui.MIXER_THEMES
import com.lucense.mixer.ui.MasterRackPanel
import com.lucense.mixer.ui.MixerConsole
import com.lucense.mixer.ui.TimelineStrip
import com.lucense.mixer.ui.TopTransportBar
import java.awt.Dimension
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetDropEvent
import java.io.File
import java.util.prefs.Preferences
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

private val AUDIO_EXTS = setOf("wav", "wave", "mp3", "flac", "ogg", "m4a", "aac", "opus", "aif", "aiff", "webm")

fun main() = application {
    val version = System.getProperty("lucense.mixer.version") ?: "0.1.0-alpha.1"
    val prefs = remember { Preferences.userNodeForPackage(MixerEngine::class.java) }
    val savedThemeId = remember { prefs.get("theme", "ember") }
    var palette by remember { mutableStateOf(MIXER_THEMES.firstOrNull { it.id == savedThemeId } ?: MIXER_THEMES.first()) }
    val engine = remember { MixerEngine() }
    var showExport by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { engine.close() }
    }

    val winState = rememberWindowState(width = 1360.dp, height = 840.dp)
    Window(
        onCloseRequest = ::exitApplication,
        state = winState,
        title = "Lucense Mixer — Mix & Master Studio",
        icon = runCatching { painterResource("icon.png") }.getOrNull(),
        onPreviewKeyEvent = { ev ->
            if (ev.type == KeyEventType.KeyDown) {
                when (ev.key) {
                    Key.Spacebar -> { engine.togglePlay(); true }
                    Key.B -> { engine.toggleMasterBypass(); true }
                    Key.L -> { engine.toggleLoop(); true }
                    Key.MoveHome -> { engine.returnToZero(); true }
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
                        onTogglePlay = engine::togglePlay,
                        onReturnToZero = engine::returnToZero,
                        onToggleLoop = engine::toggleLoop,
                        onToggleBypass = engine::toggleMasterBypass,
                        onAddTracks = { pickAudioFiles { engine.addAudioFiles(it) } },
                        onAutoBalance = engine::runAutoBalance,
                        onAutoMaster = { engine.runAutoMaster() },
                        onOpenProject = { pickOpenProject { engine.loadProject(it) } },
                        onSaveProject = { pickSaveProject(state.projectName) { engine.saveProject(it) } },
                        onExport = { if (state.tracks.isNotEmpty()) showExport = true },
                        onSelectTheme = { next ->
                            palette = next
                            prefs.put("theme", next.id)
                        }
                    )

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

                    StatusFooter(
                        message = state.busyMessage ?: state.statusMessage,
                        busy = state.busyMessage != null,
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
            }
        }
    }
}

@Composable
private fun StatusFooter(message: String, busy: Boolean, palette: com.lucense.mixer.ui.MixerPalette) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .background(palette.surface)
            .border(1.dp, palette.line)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (busy) {
            CircularProgressIndicator(strokeWidth = 2.dp, color = palette.accent, modifier = Modifier.size(12.dp))
        }
        Text(message, color = palette.textDim, fontSize = 11.sp, maxLines = 1)
    }
}

private fun pickAudioFiles(onPicked: (List<File>) -> Unit) {
    val chooser = JFileChooser().apply {
        dialogTitle = "Add Audio Tracks or Stems"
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
