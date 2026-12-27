package com.lucense.mixer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucense.mixer.audio.MixerUiState
import com.lucense.mixer.audio.WorkspaceMode
import com.lucense.mixer.audio.formatTime

@Composable
fun TopTransportBar(
    state: MixerUiState,
    palette: MixerPalette,
    version: String,
    onSelectWorkspace: (WorkspaceMode) -> Unit,
    onTogglePlay: () -> Unit,
    onReturnToZero: () -> Unit,
    onToggleLoop: () -> Unit,
    onToggleBypass: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onAddTracks: () -> Unit,
    onAutoBalance: () -> Unit,
    onAutoMaster: () -> Unit,
    onOpenProject: () -> Unit,
    onSaveProject: () -> Unit,
    onOpenCredits: () -> Unit,
    onExport: () -> Unit,
    onSelectTheme: (MixerPalette) -> Unit
) {
    val curSec = if (state.sampleRate > 0) state.positionFrames.toDouble() / state.sampleRate else 0.0
    val totSec = if (state.sampleRate > 0) state.totalFrames.toDouble() / state.sampleRate else 0.0
    var showThemes by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .background(palette.surface)
            .border(width = 1.dp, color = palette.line)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Brand
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(
                Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.accent.copy(alpha = 0.16f))
                    .border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
            }
            Text("Lucense Mixer", color = palette.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp)
        }

        // Workspace switcher (FilmCraft / Premiere style)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(palette.bg)
                .border(1.dp, palette.line, RoundedCornerShape(7.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            WorkspaceMode.entries.forEach { mode ->
                val active = state.workspace == mode
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (active) palette.accent else palette.bg)
                        .clickable { onSelectWorkspace(mode) }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        mode.label,
                        color = if (active) palette.accentInk else palette.textDim,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        // Transport controls
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(palette.bg)
                .border(1.dp, palette.line, RoundedCornerShape(8.dp))
                .padding(horizontal = 5.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconToolBtn(Icons.Rounded.SkipPrevious, "Start (Home)", palette, onClick = onReturnToZero)
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
                    .clickable(onClick = onTogglePlay),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                    tint = palette.accentInk,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconToolBtn(
                Icons.Rounded.Repeat,
                "Loop (L)",
                palette,
                active = state.loopEnabled,
                onClick = onToggleLoop
            )
            Text(
                "${formatTime(curSec)} / ${formatTime(totSec)}",
                color = palette.text,
                style = MonoNumStyle.copy(fontSize = 10.5.sp),
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }

        // Quick studio buttons
        ActionPill(Icons.Rounded.Add, "Import", palette, onClick = onAddTracks)
        ActionPill(Icons.Rounded.Tune, "Balance", palette, enabled = state.tracks.isNotEmpty(), onClick = onAutoBalance)
        ActionPill(Icons.Rounded.AutoAwesome, "Master", palette, enabled = state.tracks.isNotEmpty(), onClick = onAutoMaster)

        // A/B Master Bypass
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (state.masterBypassed) palette.warn.copy(alpha = 0.22f) else palette.surfaceRaised)
                .border(1.dp, if (state.masterBypassed) palette.warn else palette.lineStrong, RoundedCornerShape(6.dp))
                .clickable(onClick = onToggleBypass)
                .padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            Text(
                if (state.masterBypassed) "A: RAW" else "B: MASTER",
                color = if (state.masterBypassed) palette.warn else palette.text,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
        }

        Spacer(Modifier.weight(1f))

        // History + session actions
        IconToolBtn(Icons.AutoMirrored.Rounded.Undo, "Undo (Ctrl+Z)", palette, enabled = state.canUndo, onClick = onUndo)
        IconToolBtn(Icons.AutoMirrored.Rounded.Redo, "Redo (Ctrl+Y)", palette, enabled = state.canRedo, onClick = onRedo)
        Spacer(Modifier.width(2.dp))
        IconToolBtn(Icons.Rounded.FolderOpen, "Open .lmix", palette, onClick = onOpenProject)
        IconToolBtn(Icons.Rounded.Save, "Save .lmix", palette, onClick = onSaveProject)
        Box {
            IconToolBtn(Icons.Rounded.Palette, "Theme", palette, onClick = { showThemes = true })
            DropdownMenu(
                expanded = showThemes,
                onDismissRequest = { showThemes = false },
                modifier = Modifier.heightIn(max = 360.dp)
            ) {
                MIXER_THEMES.forEach { t ->
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(t.accent)
                                        .border(1.dp, t.lineStrong, CircleShape)
                                )
                                Text(
                                    t.name,
                                    fontWeight = if (t.id == palette.id) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 12.sp
                                )
                                if (t.isLight) {
                                    Text("Light", fontSize = 9.5.sp, color = palette.textMuted)
                                }
                            }
                        },
                        onClick = {
                            onSelectTheme(t)
                            showThemes = false
                        }
                    )
                }
            }
        }
        IconToolBtn(Icons.AutoMirrored.Rounded.HelpOutline, "Shortcuts & Credits (v$version)", palette, onClick = onOpenCredits)

        // Export CTA
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(if (state.tracks.isNotEmpty()) palette.accent else palette.surfaceRaised)
                .clickable(enabled = state.tracks.isNotEmpty(), onClick = onExport)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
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
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun IconToolBtn(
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
            .background(if (active) palette.accent.copy(alpha = 0.2f) else palette.surfaceRaised.copy(alpha = 0f))
            .border(
                width = if (active) 1.dp else 0.dp,
                color = if (active) palette.accent else palette.surface,
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = tooltip,
            tint = when {
                !enabled -> palette.textMuted.copy(alpha = 0.4f)
                active -> palette.accent
                else -> palette.textDim
            },
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    palette: MixerPalette,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(palette.surfaceRaised)
            .border(1.dp, palette.lineStrong, RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) palette.accent else palette.textMuted, modifier = Modifier.size(13.dp))
        Text(label, color = if (enabled) palette.text else palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}
