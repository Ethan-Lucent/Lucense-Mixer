package com.lucense.mixer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Icon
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
import com.lucense.mixer.audio.AudioFileIo
import com.lucense.mixer.audio.ExportFormat
import com.lucense.mixer.audio.MixerUiState
import com.lucense.mixer.audio.OfflineRenderer
import com.lucense.mixer.audio.RenderResult
import java.io.File
import javax.swing.JFileChooser

@Composable
fun ExportPage(
    state: MixerUiState,
    palette: MixerPalette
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Export Audio", color = palette.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
            Text("Render your timeline, sound effects, voice FX, and master rack into a release-ready file.", color = palette.textDim, fontSize = 13.sp)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(palette.surface)
                .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Format", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ExportFormat.entries.forEach { f ->
                        val enabled = !f.requiresFfmpeg || ffmpegAvailable
                        val selected = format == f
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) palette.accent.copy(alpha = 0.18f) else palette.bg)
                                .border(1.dp, if (selected) palette.accent else palette.line, RoundedCornerShape(9.dp))
                                .clickable(enabled = enabled && !rendering) { format = f }
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                f.label.substringBefore(" ("),
                                color = when {
                                    !enabled -> palette.textMuted.copy(alpha = 0.45f)
                                    selected -> palette.accent
                                    else -> palette.text
                                },
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                if (!enabled) "Needs ffmpeg" else if (f == ExportFormat.WAV_24) "Studio quality" else f.ext.uppercase(),
                                color = palette.textMuted,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            if (state.proMode) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Sample Rate", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("44.1 kHz for music streaming, 48 kHz for video & podcasts", color = palette.textMuted, fontSize = 11.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(44_100, 48_000).forEach { sr ->
                            val sel = sampleRate == sr
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (sel) palette.accent.copy(alpha = 0.2f) else palette.bg)
                                    .border(1.dp, if (sel) palette.accent else palette.line, RoundedCornerShape(7.dp))
                                    .clickable(enabled = !rendering) { sampleRate = sr }
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text("${sr / 1000.0} kHz", color = if (sel) palette.accent else palette.textDim, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Match target loudness (${"%.1f".format(state.master.targetLufs)} LUFS)", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text("2-pass loudness matching that keeps peaks safely below clipping", color = palette.textMuted, fontSize = 11.sp)
                }
                Switch(
                    checked = normalize,
                    onCheckedChange = { if (!rendering) normalize = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.accentInk, checkedTrackColor = palette.accent)
                )
            }

            if (rendering) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stage, color = palette.textDim, fontSize = 12.sp)
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = palette.accent,
                        trackColor = palette.bg
                    )
                }
            }

            error?.let {
                Text(it, color = palette.danger, fontSize = 12.sp)
            }

            result?.let { r ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(palette.ok.copy(alpha = 0.14f))
                        .border(1.dp, palette.ok.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Export complete!", color = palette.ok, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${r.outputFile.absolutePath}\n%.1f LUFS · %.1f dBTP · %.1f s".format(r.integratedLufs, r.truePeakDbtp, r.durationSec),
                        color = palette.text,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                val canExport = state.tracks.isNotEmpty() && !rendering
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (canExport) palette.accent else palette.surfaceRaised)
                        .clickable(enabled = canExport) {
                            val chooser = JFileChooser().apply {
                                dialogTitle = "Export Audio"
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
                        .padding(horizontal = 20.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, tint = if (canExport) palette.accentInk else palette.textMuted, modifier = Modifier.size(16.dp))
                    Text(
                        if (state.tracks.isEmpty()) "Add tracks to export" else "Export ${format.ext.uppercase()}",
                        color = if (canExport) palette.accentInk else palette.textMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
