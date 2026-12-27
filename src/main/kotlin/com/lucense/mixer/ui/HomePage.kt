package com.lucense.mixer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucense.mixer.audio.AppPage
import com.lucense.mixer.audio.MixerUiState
import com.lucense.mixer.audio.formatTime

@Composable
fun HomePage(
    state: MixerUiState,
    palette: MixerPalette,
    onImportTracks: () -> Unit,
    onOpenProject: () -> Unit,
    onLoadVoiceDemo: () -> Unit,
    onLoadMusicDemo: () -> Unit,
    onFixMyMix: () -> Unit,
    onAutoDuck: () -> Unit,
    onNavigate: (AppPage) -> Unit,
    onSelectTrack: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Hero Header
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Lucense Mixer",
                    color = palette.text,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.6).sp
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (state.proMode) palette.accent.copy(alpha = 0.2f) else palette.surfaceRaised)
                        .border(1.dp, if (state.proMode) palette.accent.copy(alpha = 0.55f) else palette.lineStrong, RoundedCornerShape(6.dp))
                        .clickable { onNavigate(AppPage.SETTINGS) }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        if (state.proMode) "PRO MODE" else "EASY MODE",
                        color = if (state.proMode) palette.accent else palette.textDim,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Text(
                if (state.proMode) {
                    "Full studio controls are unlocked — EQ bands, dynamics, limiter, LUFS metering, and advanced timeline tools."
                } else {
                    "Easy voice cutting, sound effects, mixing & mastering — zero DAW clutter. Switch to Professional Mode anytime in Settings."
                },
                color = palette.textDim,
                fontSize = 13.5.sp
            )
        }

        // Quick Start Actions (3-column row)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Start a session", color = palette.textMuted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StartCard(
                    icon = Icons.Rounded.Add,
                    title = "Import Audio",
                    subtitle = "Drop WAV, MP3, FLAC, OGG or M4A tracks, voice takes, or Lucense stems.",
                    primary = true,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = onImportTracks
                )
                StartCard(
                    icon = Icons.Rounded.ContentCut,
                    title = "Voice & FX Demo",
                    subtitle = "Try razor cuts, stitched whoosh & vinyl ambience, and 1-click auto-ducking.",
                    primary = false,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = onLoadVoiceDemo
                )
                StartCard(
                    icon = Icons.Rounded.PlayArrow,
                    title = "4-Stem Music Demo",
                    subtitle = "Test instant Auto-Balance, Auto-Master, and A/B loudness comparison.",
                    primary = false,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = onLoadMusicDemo
                )
            }
        }

        // One-Click Magic Strip (visible when tracks exist)
        if (state.tracks.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surfaceRaised)
                    .border(1.dp, palette.accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val dur = state.totalFrames.toDouble() / state.sampleRate.coerceAtLeast(1)
                val clips = state.tracks.sumOf { it.clips.size }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(state.projectName, color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${state.tracks.size} track(s) · $clips clip(s) · ${formatTime(dur)}",
                            color = palette.textMuted,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MagicBtn(Icons.Rounded.AutoAwesome, "Fix My Mix", true, palette, onClick = onFixMyMix)
                        MagicBtn(Icons.Rounded.Tune, "Duck Under Voice", false, palette, onClick = onAutoDuck)
                        MagicBtn(Icons.Rounded.Download, "Export", false, palette) { onNavigate(AppPage.EXPORT) }
                    }
                }
            }

            // Quick Track Chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("In this session", color = palette.textMuted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                state.tracks.forEach { t ->
                    val roleColor = Color(t.role.colorHex)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.line, RoundedCornerShape(9.dp))
                            .clickable {
                                onSelectTrack(t.id)
                                onNavigate(if (t.clips.size > 1) AppPage.VOICE else AppPage.MIXER)
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(roleColor))
                        Text(t.name, color = palette.text, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(t.role.label, color = roleColor, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (t.clips.size == 1) "1 clip" else "${t.clips.size} clips",
                            color = palette.textMuted,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        // Jump-to shortcuts row
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Quick tools", color = palette.textMuted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniNavCard(Icons.Rounded.AutoAwesome, "Browse 16 SFX", palette, Modifier.weight(1f)) { onNavigate(AppPage.SFX) }
                MiniNavCard(Icons.Rounded.GraphicEq, "Master Audio", palette, Modifier.weight(1f)) { onNavigate(AppPage.MASTER) }
                MiniNavCard(Icons.Rounded.FolderOpen, "Open .lmix", palette, Modifier.weight(1f), onClick = onOpenProject)
                MiniNavCard(
                    Icons.Rounded.Settings,
                    if (state.proMode) "Pro Settings" else "Try Pro Mode",
                    palette,
                    Modifier.weight(1f)
                ) { onNavigate(AppPage.SETTINGS) }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun StartCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    primary: Boolean,
    palette: MixerPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (primary) palette.accent.copy(alpha = 0.14f) else palette.surface)
            .border(1.dp, if (primary) palette.accent.copy(alpha = 0.55f) else palette.line, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(9.dp))
                .background(if (primary) palette.accent else palette.surfaceRaised),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = if (primary) palette.accentInk else palette.accent, modifier = Modifier.size(19.dp))
        }
        Text(title, color = palette.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = palette.textDim, fontSize = 11.5.sp, lineHeight = 16.sp)
    }
}

@Composable
private fun MagicBtn(
    icon: ImageVector,
    label: String,
    primary: Boolean,
    palette: MixerPalette,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (primary) palette.accent else palette.bg)
            .border(1.dp, if (primary) palette.accent else palette.lineStrong, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = if (primary) palette.accentInk else palette.accent, modifier = Modifier.size(15.dp))
        Text(label, color = if (primary) palette.accentInk else palette.text, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MiniNavCard(
    icon: ImageVector,
    label: String,
    palette: MixerPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(palette.surface)
            .border(1.dp, palette.line, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
        Text(label, color = palette.text, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
