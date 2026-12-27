package com.lucense.mixer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucense.mixer.audio.MixerUiState
import com.lucense.mixer.update.MixerUpdates
import com.lucense.mixer.update.UpdateController
import com.lucense.mixer.update.UpdateState
import com.lucense.mixer.update.UpdateText
import kotlin.math.roundToInt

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
    updater: UpdateController? = null,
    autoUpdateCheck: Boolean = true,
    onToggleAutoUpdate: (Boolean) -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    appearance: AppearanceConfig = AppearanceConfig(themeId = palette.id),
    wallpaperFileName: String? = null,
    onUpdateAppearance: (AppearanceConfig) -> Unit = {},
    onChooseWallpaper: () -> Unit = {},
    onClearWallpaper: () -> Unit = {},
    onToggleProMode: (Boolean) -> Unit,
    onToggleSnap: () -> Unit,
    onToggleLoop: () -> Unit,
    onSelectTheme: (MixerPalette) -> Unit,
    onOpenProject: () -> Unit,
    onSaveProject: () -> Unit
) {
    var section by remember { mutableStateOf(SettingsSection.GENERAL) }
    var editingColours by remember { mutableStateOf(false) }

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
                val activeCustomDark = remember(appearance.customAccent) { buildCustomPalette(appearance.customAccent, isLight = false) }
                val activeCustomLight = remember(appearance.customAccent) { buildCustomPalette(appearance.customAccent, isLight = true) }

                // 1. Theme family swatches + Dark/Light toggle + colour editor
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Theme", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Every Lucense family comes in paired dark and light palettes, with surfaces and text tuned together.",
                            color = palette.textDim,
                            fontSize = 11.5.sp
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MIXER_THEME_FAMILIES.chunked(6).forEach { rowFamilies ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                rowFamilies.forEach { family ->
                                    val isCustom = !family.hasModes || family.name == "Custom"
                                    val darkHalf = if (isCustom) activeCustomDark else family.dark
                                    val lightHalf = if (isCustom) activeCustomLight else family.light
                                    val selected = family.name == palette.family
                                    FamilySwatchCard(
                                        name = family.name,
                                        dark = darkHalf,
                                        light = lightHalf,
                                        selected = selected,
                                        palette = palette,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        if (family.name == "Custom") {
                                            val next = appearance.copy(themeId = "custom")
                                            onUpdateAppearance(next)
                                            onSelectTheme(buildCustomPalette(next.customAccent, next.customLight))
                                            editingColours = true
                                        } else {
                                            val chosen = if (palette.isLight) family.light else family.dark
                                            onUpdateAppearance(appearance.copy(themeId = chosen.id))
                                            onSelectTheme(chosen)
                                        }
                                    }
                                }
                                repeat(6 - rowFamilies.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SegmentedControl(
                            options = listOf(false, true),
                            selected = palette.isLight,
                            label = { if (it) "Light" else "Dark" },
                            palette = palette,
                            onSelect = { wantLight ->
                                if (palette.id == "custom") {
                                    val next = appearance.copy(customLight = wantLight)
                                    onUpdateAppearance(next)
                                    onSelectTheme(buildCustomPalette(next.customAccent, wantLight))
                                } else {
                                    val nextPalette = palette.toggleLightMode(wantLight, appearance.customAccent)
                                    onUpdateAppearance(appearance.copy(themeId = nextPalette.id))
                                    onSelectTheme(nextPalette)
                                }
                            }
                        )

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(palette.surfaceRaised)
                                .border(1.dp, palette.lineStrong, RoundedCornerShape(7.dp))
                                .clickable { editingColours = true }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.ColorLens, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                                Text("Edit colours", color = palette.text, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }

                    if (palette.credit.isNotBlank()) {
                        Text(palette.credit, color = palette.textMuted, fontSize = 10.5.sp)
                    }
                }

                // 2. Interface size
                SettingsRow(
                    title = "Interface size",
                    subtitle = "Scale controls, typography, and spacing to fit your display.",
                    palette = palette
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UI_SCALES.forEach { (label, factor) ->
                            val active = kotlin.math.abs(appearance.uiScale - factor) < 0.02f
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (active) palette.accent else palette.surfaceRaised)
                                    .border(1.dp, if (active) palette.accent else palette.lineStrong, RoundedCornerShape(7.dp))
                                    .clickable { onUpdateAppearance(appearance.copy(uiScale = factor)) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    "$label ${(factor * 100).roundToInt()}%",
                                    color = if (active) palette.accentInk else palette.textDim,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // 3. Liquid glass
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Liquid glass", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(
                                "Float sidebar, workspace, and transport bar as rounded translucent panes over a drifting glow or wallpaper.",
                                color = palette.textMuted,
                                fontSize = 11.sp
                            )
                        }
                        Switch(
                            checked = appearance.glassEnabled,
                            onCheckedChange = { onUpdateAppearance(appearance.copy(glassEnabled = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.accentInk, checkedTrackColor = palette.accent)
                        )
                    }
                    if (appearance.glassEnabled) {
                        Column(modifier = Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("See-through", color = palette.textDim, fontSize = 11.5.sp)
                                Text(
                                    "${(appearance.glassSeeThrough * 100).roundToInt()}%",
                                    color = palette.accent,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Slider(
                                value = appearance.glassSeeThrough,
                                onValueChange = { onUpdateAppearance(appearance.copy(glassSeeThrough = it)) },
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(
                                    thumbColor = palette.accent,
                                    activeTrackColor = palette.accent,
                                    inactiveTrackColor = palette.lineStrong
                                )
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Colourful glow", color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Text("Drift through several harmonized hues instead of staying close to your theme accent.", color = palette.textMuted, fontSize = 10.5.sp)
                            }
                            Switch(
                                checked = appearance.glassColourful,
                                onCheckedChange = { onUpdateAppearance(appearance.copy(glassColourful = it)) },
                                colors = SwitchDefaults.colors(checkedThumbColor = palette.accentInk, checkedTrackColor = palette.accent)
                            )
                        }
                    }
                }

                // 4. Animated background effect
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Background", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    SegmentedControl(
                        options = MixerBackdropStyle.entries,
                        selected = appearance.backdropStyle,
                        label = { it.label },
                        palette = palette,
                        onSelect = { onUpdateAppearance(appearance.copy(backdropStyle = it)) }
                    )
                    Text(appearance.backdropStyle.note, color = palette.textMuted, fontSize = 11.sp)
                }

                // 5. Custom wallpaper
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Wallpaper", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(
                                wallpaperFileName ?: "Show a picture of your own behind the workspace.",
                                color = palette.textMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(palette.surfaceRaised)
                                    .border(1.dp, palette.lineStrong, RoundedCornerShape(7.dp))
                                    .clickable(onClick = onChooseWallpaper)
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Rounded.Image, contentDescription = null, tint = palette.textDim, modifier = Modifier.size(14.dp))
                                    Text(
                                        if (appearance.wallpaperPath == null) "Choose picture" else "Change picture",
                                        color = palette.text,
                                        fontSize = 11.5.sp
                                    )
                                }
                            }
                            if (appearance.wallpaperPath != null) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(palette.surfaceRaised)
                                        .border(1.dp, palette.lineStrong, RoundedCornerShape(7.dp))
                                        .clickable(onClick = onClearWallpaper)
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text("Remove", color = palette.textDim, fontSize = 11.5.sp)
                                }
                            }
                        }
                    }

                    if (appearance.wallpaperPath != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Dim", color = palette.textDim, fontSize = 11.5.sp)
                                Text(
                                    "${(appearance.wallpaperDim * 100).roundToInt()}%",
                                    color = palette.accent,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Slider(
                                value = appearance.wallpaperDim,
                                onValueChange = { onUpdateAppearance(appearance.copy(wallpaperDim = it)) },
                                valueRange = 0f..0.9f,
                                colors = SliderDefaults.colors(
                                    thumbColor = palette.accent,
                                    activeTrackColor = palette.accent,
                                    inactiveTrackColor = palette.lineStrong
                                )
                            )
                        }
                    }
                }

                if (editingColours) {
                    ThemeEditorDialog(
                        appearance = appearance,
                        palette = palette,
                        onUpdateCustomAccent = { nextColor ->
                            val next = appearance.copy(themeId = "custom", customAccent = nextColor)
                            onUpdateAppearance(next)
                            onSelectTheme(buildCustomPalette(nextColor, next.customLight))
                        },
                        onToggleCustomLight = { wantLight ->
                            val next = appearance.copy(themeId = "custom", customLight = wantLight)
                            onUpdateAppearance(next)
                            onSelectTheme(buildCustomPalette(next.customAccent, wantLight))
                        },
                        onUpdateBackdropColor = { nextColor ->
                            onUpdateAppearance(appearance.copy(backdropColorOverride = nextColor))
                        },
                        onClose = { editingColours = false }
                    )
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
                if (updater != null) {
                    UpdatesCard(
                        version = version,
                        updater = updater,
                        autoUpdateCheck = autoUpdateCheck,
                        onToggleAutoUpdate = onToggleAutoUpdate,
                        onOpenUrl = onOpenUrl,
                        palette = palette
                    )
                }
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

@Composable
private fun UpdatesCard(
    version: String,
    updater: UpdateController,
    autoUpdateCheck: Boolean,
    onToggleAutoUpdate: (Boolean) -> Unit,
    onOpenUrl: (String) -> Unit,
    palette: MixerPalette
) {
    val st = updater.state
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surface)
            .border(1.dp, palette.lineStrong, RoundedCornerShape(12.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                Text("Updates", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                val statusLine = when (st) {
                    UpdateState.Idle -> updater.note ?: "Installed: v$version"
                    UpdateState.Checking -> "Checking GitHub for updates…"
                    is UpdateState.Available -> st.whyNot ?: st.summary?.let {
                        "v${st.release.version} is ready (${UpdateText.transfer(it.transferBytes, it.transferExact)} delta)."
                    } ?: "Calculating changed files for v${st.release.version}…"
                    is UpdateState.Downloading -> UpdateText.downloading(st.done, st.total, st.bytesDone, st.bytesTotal)
                    is UpdateState.Ready -> st.note ?: "v${st.version} is downloaded and ready to install."
                    UpdateState.Applying -> "Installing update and restarting Lucense Mixer…"
                    is UpdateState.Failed -> st.message
                }
                Text(statusLine, color = palette.textDim, fontSize = 11.5.sp)
            }
            Text("v$version", color = palette.textMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }

        if (st is UpdateState.Downloading) {
            val frac = if (st.bytesTotal > 0) (st.bytesDone.toFloat() / st.bytesTotal).coerceIn(0f, 1f) else null
            if (frac != null) {
                LinearProgressIndicator(
                    progress = { frac },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = palette.accent,
                    trackColor = palette.bg
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = palette.accent,
                    trackColor = palette.bg
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            when (st) {
                UpdateState.Idle -> {
                    SettingsActionBtn("Check now", primary = true, palette = palette) { updater.check() }
                    if (updater.newer) {
                        SettingsActionBtn("Open Releases", primary = false, palette = palette) {
                            onOpenUrl(updater.release?.page ?: MixerUpdates.RELEASES_PAGE)
                        }
                    }
                }
                UpdateState.Checking -> {
                    SettingsActionBtn("Checking…", primary = false, palette = palette, enabled = false) {}
                }
                is UpdateState.Available -> {
                    if (st.canDelta && st.summary != null) {
                        SettingsActionBtn(
                            UpdateText.updateButton(st.release.version, st.summary.transferBytes, st.summary.transferExact),
                            primary = true,
                            palette = palette
                        ) { updater.updateNow() }
                    }
                    SettingsActionBtn("Releases page", primary = false, palette = palette) { onOpenUrl(st.release.page) }
                }
                is UpdateState.Downloading -> {
                    SettingsActionBtn("Cancel", primary = false, palette = palette) { updater.cancel() }
                }
                is UpdateState.Ready -> {
                    SettingsActionBtn("Restart to update", primary = true, palette = palette) { updater.applyAndRestart() }
                    SettingsActionBtn("Later", primary = false, palette = palette) { updater.later() }
                }
                UpdateState.Applying -> {
                    SettingsActionBtn("Installing…", primary = false, palette = palette, enabled = false) {}
                }
                is UpdateState.Failed -> {
                    if (st.canRetry) {
                        SettingsActionBtn("Try again", primary = true, palette = palette) { updater.retry() }
                    }
                    SettingsActionBtn("Releases page", primary = false, palette = palette) {
                        onOpenUrl(updater.release?.page ?: MixerUpdates.RELEASES_PAGE)
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Check for updates at startup", color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text("Only downloads changed files via verified SHA-256 delta updates.", color = palette.textMuted, fontSize = 10.5.sp)
            }
            Switch(
                checked = autoUpdateCheck,
                onCheckedChange = onToggleAutoUpdate,
                colors = SwitchDefaults.colors(checkedThumbColor = palette.accentInk, checkedTrackColor = palette.accent)
            )
        }
    }
}

@Composable
private fun SettingsActionBtn(
    label: String,
    primary: Boolean,
    palette: MixerPalette,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (primary && enabled) palette.accent else palette.surfaceRaised)
            .border(1.dp, if (primary && enabled) palette.accent else palette.lineStrong, RoundedCornerShape(7.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp)
    ) {
        Text(
            label,
            color = when {
                !enabled -> palette.textMuted
                primary -> palette.accentInk
                else -> palette.text
            },
            fontSize = 11.5.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun FamilySwatchCard(
    name: String,
    dark: MixerPalette,
    light: MixerPalette,
    selected: Boolean,
    palette: MixerPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .border(2.dp, if (selected) palette.text else Color.Transparent, RoundedCornerShape(11.dp))
                .padding(3.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, palette.lineStrong, RoundedCornerShape(8.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Row(Modifier.fillMaxSize()) {
                listOf(dark, light).forEach { half ->
                    Box(
                        Modifier.weight(1f).fillMaxHeight().background(half.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.size(11.dp).clip(CircleShape).background(half.accent))
                    }
                }
            }
            if (selected) {
                Box(
                    Modifier.size(20.dp).clip(CircleShape).background(palette.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "Active", tint = palette.accentInk, modifier = Modifier.size(13.dp))
                }
            }
        }
        Text(
            name,
            color = if (selected) palette.text else palette.textMuted,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun <T> SegmentedControl(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    palette: MixerPalette,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.bg)
            .border(1.dp, palette.line, RoundedCornerShape(8.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEach { option ->
            val active = option == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (active) palette.accent else Color.Transparent)
                    .clickable { onSelect(option) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    label(option),
                    color = if (active) palette.accentInk else palette.textDim,
                    fontSize = 11.5.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }
    }
}
