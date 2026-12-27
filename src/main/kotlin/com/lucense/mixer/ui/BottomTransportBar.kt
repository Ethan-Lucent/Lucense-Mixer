package com.lucense.mixer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucense.mixer.audio.MixerUiState
import com.lucense.mixer.audio.formatTime

/**
 * Fixed bottom transport & status bar mirroring Lucense Desktop's player bar.
 */
@Composable
fun BottomTransportBar(
    state: MixerUiState,
    palette: MixerPalette,
    glassEnabled: Boolean = false,
    glassSeeThrough: Float = 0.5f,
    onTogglePlay: () -> Unit,
    onReturnToZero: () -> Unit,
    onToggleLoop: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onToggleBypass: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOpenProject: () -> Unit,
    onSaveProject: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val curSec = if (state.sampleRate > 0) state.positionFrames.toDouble() / state.sampleRate else 0.0
    val totSec = if (state.sampleRate > 0) state.totalFrames.toDouble() / state.sampleRate else 0.0
    val fraction = if (state.totalFrames > 0) (state.positionFrames.toFloat() / state.totalFrames).coerceIn(0f, 1f) else 0f
    val paneShape = RoundedCornerShape(14.dp)
    val barMod = if (glassEnabled) {
        val tintAlpha = glassPaneAlpha(glassSeeThrough, 0.58f)
        Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(paneShape)
            .background(palette.surface.copy(alpha = tintAlpha))
            .drawBehind {
                val sheenH = size.height * 0.34f
                if (sheenH > 0f) {
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (palette.isLight) 0.14f else 0.06f),
                            1f to Color.Transparent,
                            endY = sheenH
                        ),
                        size = Size(size.width, sheenH)
                    )
                }
            }
            .border(1.dp, glassEdgeBrush(palette.isLight), paneShape)
    } else {
        Modifier
            .fillMaxWidth()
            .height(68.dp)
            .background(palette.surface)
    }

    Column(modifier = barMod) {
        if (!glassEnabled) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.line))
        }
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Left: Session title + live status message
            Column(
                modifier = Modifier.width(230.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        state.projectName,
                        color = palette.text,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (state.proMode) palette.accent.copy(alpha = 0.18f) else palette.surfaceRaised)
                            .border(1.dp, if (state.proMode) palette.accent.copy(alpha = 0.55f) else palette.line, RoundedCornerShape(4.dp))
                            .clickable(onClick = onOpenSettings)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            if (state.proMode) "PRO" else "EASY",
                            color = if (state.proMode) palette.accent else palette.textMuted,
                            fontSize = 8.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (state.busyMessage != null) {
                        CircularProgressIndicator(strokeWidth = 1.6.dp, color = palette.accent, modifier = Modifier.size(10.dp))
                    }
                    Text(
                        state.busyMessage ?: state.statusMessage,
                        color = palette.textMuted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Center: transport controls + compact waveform scrubber
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        formatTime(curSec),
                        color = palette.textMuted,
                        style = MonoNumStyle.copy(fontSize = 10.sp)
                    )
                    BarIconBtn(Icons.Rounded.SkipPrevious, "Start (Home)", palette, onClick = onReturnToZero)
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                            .clickable(onClick = onTogglePlay),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            tint = palette.accentInk,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    BarIconBtn(Icons.Rounded.Repeat, "Loop (L)", palette, active = state.loopEnabled, onClick = onToggleLoop)
                    Text(
                        formatTime(totSec),
                        color = palette.textMuted,
                        style = MonoNumStyle.copy(fontSize = 10.sp)
                    )
                }

                // Compact waveform seek bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.86f)
                        .height(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.bg)
                        .pointerInput(state.totalFrames) {
                            detectTapGestures { off ->
                                if (size.width > 0) onSeekFraction((off.x / size.width).coerceIn(0f, 1f))
                            }
                        }
                        .pointerInput(state.totalFrames) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                if (size.width > 0) onSeekFraction((change.position.x / size.width).coerceIn(0f, 1f))
                            }
                        }
                ) {
                    Canvas(Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 2.dp)) {
                        val midY = size.height / 2f
                        val peaks = state.mixWaveformPeaks
                        if (peaks.isEmpty()) {
                            drawLine(palette.lineStrong, Offset(0f, midY), Offset(size.width, midY), strokeWidth = 1.5f)
                        } else {
                            val step = (peaks.size / 140).coerceAtLeast(1)
                            val cols = peaks.size / step
                            val barW = size.width / cols
                            val playX = fraction * size.width
                            for (c in 0 until cols) {
                                val x = c * barW
                                val h = (peaks[c * step] * size.height * 0.9f).coerceAtLeast(1.5f)
                                val color = if (x <= playX) palette.accent else palette.textMuted.copy(alpha = 0.35f)
                                drawRect(color, Offset(x, midY - h / 2f), Size((barW * 0.65f).coerceAtLeast(1f), h))
                            }
                            drawLine(palette.text, Offset(playX, 0f), Offset(playX, size.height), strokeWidth = 1.5f)
                        }
                    }
                }
            }

            // Right: Undo/Redo, A/B Bypass, Open/Save, Export
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                BarIconBtn(Icons.AutoMirrored.Rounded.Undo, "Undo (Ctrl+Z)", palette, enabled = state.canUndo, onClick = onUndo)
                BarIconBtn(Icons.AutoMirrored.Rounded.Redo, "Redo (Ctrl+Y)", palette, enabled = state.canRedo, onClick = onRedo)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (state.masterBypassed) palette.warn.copy(alpha = 0.22f) else palette.surfaceRaised)
                        .border(1.dp, if (state.masterBypassed) palette.warn else palette.lineStrong, RoundedCornerShape(6.dp))
                        .clickable(onClick = onToggleBypass)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        if (state.masterBypassed) "RAW" else "MASTER",
                        color = if (state.masterBypassed) palette.warn else palette.text,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                BarIconBtn(Icons.Rounded.FolderOpen, "Open .lmix", palette, onClick = onOpenProject)
                BarIconBtn(Icons.Rounded.Save, "Save .lmix", palette, onClick = onSaveProject)
                Spacer(Modifier.width(2.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (state.tracks.isNotEmpty()) palette.accent else palette.surfaceRaised)
                        .clickable(onClick = onOpenExport)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Rounded.Download,
                        contentDescription = null,
                        tint = if (state.tracks.isNotEmpty()) palette.accentInk else palette.textMuted,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        "Export",
                        color = if (state.tracks.isNotEmpty()) palette.accentInk else palette.textMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun BarIconBtn(
    icon: ImageVector,
    tooltip: String,
    palette: MixerPalette,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) palette.accent.copy(alpha = 0.2f) else palette.surface.copy(alpha = 0f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = tooltip,
            tint = when {
                !enabled -> palette.textMuted.copy(alpha = 0.35f)
                active -> palette.accent
                else -> palette.textDim
            },
            modifier = Modifier.size(16.dp)
        )
    }
}
