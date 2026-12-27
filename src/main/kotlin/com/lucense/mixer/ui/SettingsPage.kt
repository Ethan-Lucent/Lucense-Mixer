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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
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
import com.lucense.mixer.audio.MixerUiState

private enum class SettingsSection(val label: String) {
    GENERAL("General"),
    APPEARANCE("Appearance"),
    SHORTCUTS("Keys"),
    ABOUT("About")
}

@Composable
fun SettingsPage(
    state: MixerUiState,
    palette: MixerPalette,
    version: String,
    onToggleProMode: (Boolean) -> Unit,
    onToggleSnap: () -> Unit,
    onToggleLoop: () -> Unit,
    onSelectTheme: (MixerPalette) -> Unit,
    onOpenProject: () -> Unit,
    onSaveProject: () -> Unit
) {
    var section by remember { mutableStateOf(SettingsSection.GENERAL) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Settings", color = palette.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
            Text("Customize workflow complexity, themes, and session preferences.", color = palette.textDim, fontSize = 13.sp)
        }

        // Lucense-style horizontal tab strip
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(palette.surface)
                .border(1.dp, palette.line, RoundedCornerShape(8.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            SettingsSection.entries.forEach { s ->
                val sel = section == s
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) palette.accent else palette.surface)
                        .clickable { section = s }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        s.label,
                        color = if (sel) palette.accentInk else palette.textDim,
                        fontSize = 12.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        when (section) {
            SettingsSection.GENERAL -> {
                // Hero Professional Mode card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (state.proMode) palette.accent.copy(alpha = 0.12f) else palette.surface)
                        .border(1.dp, if (state.proMode) palette.accent.copy(alpha = 0.55f) else palette.lineStrong, RoundedCornerShape(12.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f).padding(end = 16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Professional Mode", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Box(
                                    Modifier.clip(RoundedCornerShape(4.dp))
                                        .background(if (state.proMode) palette.accent else palette.surfaceRaised)
                                        .padding(horizontal = 6.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        if (state.proMode) "ON" else "EASY",
                                        color = if (state.proMode) palette.accentInk else palette.textDim,
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Text(
                                "Keep Lucense Mixer simple and guided (default), or turn this ON to unlock full parametric EQ bands, Noise Gate dB, De-Esser %, compressor GR, Stereo Imager / Mono Bass, Limiter Drive & True-Peak Ceiling, live LUFS & 48-band FFT spectrum, track locks, markers, and ripple delete.",
                                color = palette.textDim,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                        Switch(
                            checked = state.proMode,
                            onCheckedChange = onToggleProMode,
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.accentInk, checkedTrackColor = palette.accent)
                        )
                    }
                }

                SettingsRow(
                    title = "Magnetic snap on timeline",
                    subtitle = "Automatically align clips to the playhead, markers, and nearby cuts.",
                    palette = palette
                ) {
                    Switch(
                        checked = state.snapEnabled,
                        onCheckedChange = { onToggleSnap() },
                        colors = SwitchDefaults.colors(checkedThumbColor = palette.accentInk, checkedTrackColor = palette.accent)
                    )
                }

                SettingsRow(
                    title = "Loop playback",
                    subtitle = "Restart from the beginning automatically when playback reaches the end.",
                    palette = palette
                ) {
                    Switch(
                        checked = state.loopEnabled,
                        onCheckedChange = { onToggleLoop() },
                        colors = SwitchDefaults.colors(checkedThumbColor = palette.accentInk, checkedTrackColor = palette.accent)
                    )
                }

                SettingsRow(
                    title = "Session files (.lmix)",
                    subtitle = "Save or open lightweight project files including cuts, SFX, ducking, and theme-agnostic settings.",
                    palette = palette
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(palette.surfaceRaised).border(1.dp, palette.lineStrong, RoundedCornerShape(7.dp)).clickable(onClick = onOpenProject).padding(horizontal = 12.dp, vertical = 7.dp)
                        ) { Text("Open", color = palette.text, fontSize = 11.5.sp) }
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(palette.surfaceRaised).border(1.dp, palette.lineStrong, RoundedCornerShape(7.dp)).clickable(onClick = onSaveProject).padding(horizontal = 12.dp, vertical = 7.dp)
                        ) { Text("Save", color = palette.text, fontSize = 11.5.sp) }
                    }
                }
            }

            SettingsSection.APPEARANCE -> {
                Text("12 Lucense color families (Ember default)", color = palette.textMuted, fontSize = 12.sp)
                MIXER_THEMES.chunked(3).forEach { rowThemes ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        rowThemes.forEach { t ->
                            val active = t.id == palette.id
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(t.surface)
                                    .border(if (active) 2.dp else 1.dp, if (active) t.accent else palette.line, RoundedCornerShape(10.dp))
                                    .clickable { onSelectTheme(t) }
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(16.dp).clip(CircleShape).background(t.bg).border(1.dp, t.lineStrong, CircleShape))
                                        Box(Modifier.size(16.dp).clip(CircleShape).background(t.surfaceRaised).border(1.dp, t.lineStrong, CircleShape))
                                        Box(Modifier.size(16.dp).clip(CircleShape).background(t.accent))
                                    }
                                    if (active) {
                                        Icon(Icons.Rounded.Check, contentDescription = "Active", tint = t.accent, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(t.name, color = t.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    Text(if (t.isLight) "Light" else "Dark", color = t.textMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                        repeat(3 - rowThemes.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            SettingsSection.SHORTCUTS -> {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(palette.surface).border(1.dp, palette.line, RoundedCornerShape(10.dp)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "Space" to "Play / Pause",
                        "V / C" to "Select Tool / Cut (Razor) Tool",
                        "Ctrl + K" to "Split Clip at Playhead",
                        "Ctrl + D" to "Duplicate Selected Clip",
                        "Delete / Shift+Del" to "Delete / Ripple Delete Clip",
                        "S" to "Toggle Magnetic Snap",
                        "M" to "Add Marker at Playhead",
                        "Ctrl + Z / Ctrl + Y" to "Undo / Redo",
                        "B / L / Home" to "Raw vs Master / Loop / Start",
                        "+ / -" to "Zoom Timeline In / Out",
                        "Ctrl + S" to "Save .lmix Project"
                    ).forEach { (k, d) ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(k, color = palette.accent, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
                            Text(d, color = palette.textDim, fontSize = 11.5.sp)
                        }
                    }
                }
            }

            SettingsSection.ABOUT -> {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.surface).border(1.dp, palette.line, RoundedCornerShape(12.dp)).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Lucense Mixer v$version", color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("Free, open-source voice, SFX, and mix/master studio by Ethan Lucent · MIT License.", color = palette.textDim, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("Open-Source Credits", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "• FilmCraft (https://github.com/storytold/filmcraft) — Copyright (c) 2026 ArtCraft Team & contributors, dual-licensed MIT / Apache-2.0. AutoDucking.kt is ported from crates/audio-dsp/src/ducking.rs under the MIT option, and the timeline/workspace UX draws inspiration from FilmCraft. See THIRD_PARTY_NOTICES.md.",
                        color = palette.textDim,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                    Text(
                        "• Lucense (https://github.com/Ethan-Lucent/Lucense) — MIT License. Sidebar design language, theme families, and companion audio workflow.",
                        color = palette.textDim,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String,
    palette: MixerPalette,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(1.dp, palette.line, RoundedCornerShape(10.dp))
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = palette.textMuted, fontSize = 11.sp)
        }
        trailing()
    }
}
