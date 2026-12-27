package com.lucense.mixer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lucense.mixer.audio.AudioFileIo
import com.lucense.mixer.audio.ExportFormat
import com.lucense.mixer.audio.MixerUiState
import com.lucense.mixer.audio.OfflineRenderer
import com.lucense.mixer.audio.RenderResult
import java.io.File
import javax.swing.JFileChooser

@Composable
fun ExportDialog(
    state: MixerUiState,
    palette: MixerPalette,
    onDismiss: () -> Unit
) {
    val ffmpegAvailable = remember { AudioFileIo.hasFfmpeg() }
    var format by remember { mutableStateOf(ExportFormat.WAV_24) }
    var sampleRate by remember { mutableStateOf(44_100) }
    var normalize by remember { mutableStateOf(true) }
    var rendering by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var stage by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<RenderResult?>(null) }

    Dialog(onDismissRequest = { if (!rendering) onDismiss() }) {
        Column(
            modifier = Modifier
                .width(460.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.surface)
                .border(1.dp, palette.lineStrong, RoundedCornerShape(14.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Export Master", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)

            // Format selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Format", color = palette.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    ExportFormat.entries.forEach { f ->
                        val enabled = !f.requiresFfmpeg || ffmpegAvailable
                        val selected = format == f
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (selected) palette.accent.copy(alpha = 0.22f) else palette.bg)
                                .border(1.dp, if (selected) palette.accent else palette.line, RoundedCornerShape(7.dp))
                                .clickable(enabled = enabled && !rendering) { format = f }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                f.label.substringBefore(" ("),
                                color = when {
                                    !enabled -> palette.textMuted.copy(alpha = 0.5f)
                                    selected -> palette.accent
                                    else -> palette.textDim
                                },
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                if (!ffmpegAvailable) {
                    Text(
                        "FLAC & MP3 require ffmpeg on PATH. WAV 24-bit & 16-bit are built in.",
                        color = palette.textMuted,
                        fontSize = 10.5.sp
                    )
                }
            }

            // Sample rate
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Sample Rate", color = palette.textDim, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(44_100, 48_000).forEach { sr ->
                        val sel = sampleRate == sr
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (sel) palette.accent.copy(alpha = 0.22f) else palette.bg)
                                .border(1.dp, if (sel) palette.accent else palette.line, RoundedCornerShape(6.dp))
                                .clickable(enabled = !rendering) { sampleRate = sr }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("${sr / 1000.0} kHz", color = if (sel) palette.accent else palette.textDim, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }

            // Normalize toggle
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Normalize to target (${"%.1f".format(state.master.targetLufs)} LUFS)", color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text("2-pass loudness matching while respecting True-Peak ceiling", color = palette.textMuted, fontSize = 10.5.sp)
                }
                Switch(
                    checked = normalize,
                    onCheckedChange = { if (!rendering) normalize = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.accentInk, checkedTrackColor = palette.accent)
                )
            }

            if (rendering) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stage, color = palette.textDim, fontSize = 11.5.sp)
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                        color = palette.accent,
                        trackColor = palette.bg
                    )
                }
            }

            error?.let {
                Text(it, color = palette.danger, fontSize = 11.5.sp)
            }

            result?.let { r ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.ok.copy(alpha = 0.14f))
                        .border(1.dp, palette.ok.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text("Master exported successfully!", color = palette.ok, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${r.outputFile.name} · %.1f LUFS · %.1f dBTP · %.1f s".format(r.integratedLufs, r.truePeakDbtp, r.durationSec),
                        color = palette.text,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            // Actions
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(enabled = !rendering) { onDismiss() }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(if (result != null) "Done" else "Cancel", color = palette.textDim, fontSize = 12.5.sp)
                }
                Box(
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (!rendering) palette.accent else palette.surfaceRaised)
                        .clickable(enabled = !rendering) {
                            val chooser = JFileChooser().apply {
                                dialogTitle = "Export Master"
                                val clean = state.projectName.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "master" }
                                selectedFile = File(System.getProperty("user.home"), "$clean - Master.${format.ext}")
                            }
                            if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                                val chosen = chooser.selectedFile
                                val outFile = if (chosen.extension.equals(format.ext, ignoreCase = true)) chosen else File("${chosen.absolutePath}.${format.ext}")
                                rendering = true
                                error = null
                                result = null
                                Thread({
                                    runCatching {
                                        OfflineRenderer.renderAndExport(
                                            tracks = state.tracks,
                                            masterSettings = state.master,
                                            outputFile = outFile,
                                            format = format,
                                            exportSampleRate = sampleRate,
                                            normalizeToTarget = normalize,
                                            clipSources = state.clipSources
                                        ) { p, msg ->
                                            progress = p
                                            stage = msg
                                        }
                                    }.onSuccess { res ->
                                        result = res
                                        rendering = false
                                    }.onFailure { err ->
                                        error = err.message ?: "Export failed."
                                        rendering = false
                                    }
                                }, "lucense-mixer-export").apply { isDaemon = true; start() }
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text("Export ${format.ext.uppercase()}", color = palette.accentInk, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
