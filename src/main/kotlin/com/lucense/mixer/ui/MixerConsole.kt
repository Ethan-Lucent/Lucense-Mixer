package com.lucense.mixer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucense.mixer.audio.ChannelMeter
import com.lucense.mixer.audio.MixerMeters
import com.lucense.mixer.audio.MixerTrack
import com.lucense.mixer.audio.MixerUiState
import com.lucense.mixer.audio.formatDb
import com.lucense.mixer.dsp.CHANNEL_PRESETS
import com.lucense.mixer.dsp.ChannelSettings
import com.lucense.mixer.dsp.TrackRole
import com.lucense.mixer.dsp.linearToDb
import kotlin.math.roundToInt

@Composable
fun MixerConsole(
    state: MixerUiState,
    meters: MixerMeters,
    palette: MixerPalette,
    modifier: Modifier = Modifier,
    onAddTracks: () -> Unit,
    onLoadDemo: () -> Unit,
    onAutoBalance: () -> Unit = {},
    onSelectTrack: (String) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onRoleChange: (String, TrackRole) -> Unit,
    onSettingsChange: (String, (ChannelSettings) -> ChannelSettings) -> Unit
) {
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp)) {
        if (state.tracks.isEmpty()) {
            EmptyDropZone(palette = palette, onAddTracks = onAddTracks, onLoadDemo = onLoadDemo)
            return@Column
        }

        // Clean page header with 1-click Auto-Balance
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (state.proMode) "Studio Mixer (Pro)" else "Easy Mixer",
                    color = palette.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp
                )
                Text(
                    if (state.proMode) "Full channel strip with HPF, 3-band EQ, compression, stereo width, and reverb send."
                    else "Slide volumes to taste or hit Auto-Balance for clean headroom instantly.",
                    color = palette.textDim,
                    fontSize = 11.5.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.accent)
                        .clickable(onClick = onAutoBalance)
                        .padding(horizontal = 13.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text("Auto-Balance", color = palette.accentInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.lineStrong, RoundedCornerShape(8.dp))
                        .clickable(onClick = onAddTracks)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                    Text("Add Track", color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // Horizontal mixer fader bank
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            state.tracks.forEach { track ->
                val meter = meters.channelMeters[track.id] ?: ChannelMeter()
                ChannelStripCard(
                    track = track,
                    meter = meter,
                    selected = track.id == state.selectedTrackId,
                    palette = palette,
                    onSelect = { onSelectTrack(track.id) },
                    onRemove = { onRemoveTrack(track.id) },
                    onRoleChange = { onRoleChange(track.id, it) },
                    onSettingsChange = { fn -> onSettingsChange(track.id, fn) }
                )
            }
            // Add track tile
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.surface.copy(alpha = 0.6f))
                    .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                    .clickable(onClick = onAddTracks),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add Track", tint = palette.accent, modifier = Modifier.size(26.dp))
                    Text("Add Stem", color = palette.textDim, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // Selected Track Simple FX Strip (adapts to Easy vs Pro Mode)
        val selected = state.tracks.firstOrNull { it.id == state.selectedTrackId } ?: state.tracks.first()
        val selMeter = meters.channelMeters[selected.id] ?: ChannelMeter()
        SelectedTrackFxBar(
            track = selected,
            grDb = selMeter.grDb,
            proMode = state.proMode,
            palette = palette,
            onChange = { fn -> onSettingsChange(selected.id, fn) }
        )
    }
}

@Composable
private fun EmptyDropZone(
    palette: MixerPalette,
    onAddTracks: () -> Unit,
    onLoadDemo: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surface)
            .border(1.dp, palette.lineStrong, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            Box(
                Modifier
                    .size(62.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.accent.copy(alpha = 0.14f))
                    .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = palette.accent, modifier = Modifier.size(30.dp))
            }
            Text("Drop audio tracks or Lucense AI stems here", color = palette.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Supports WAV, MP3, FLAC, OGG, AIFF (plus M4A, Opus & AAC with ffmpeg). Zero learning curve — balance, master, and export in seconds.",
                color = palette.textDim,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.accent)
                        .clickable(onClick = onAddTracks)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.accentInk, modifier = Modifier.size(18.dp))
                    Text("Add Audio Files", color = palette.accentInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surfaceRaised)
                        .border(1.dp, palette.lineStrong, RoundedCornerShape(8.dp))
                        .clickable(onClick = onLoadDemo)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                    Text("Load Demo Session (4 Stems)", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun ChannelStripCard(
    track: MixerTrack,
    meter: ChannelMeter,
    selected: Boolean,
    palette: MixerPalette,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
    onRoleChange: (TrackRole) -> Unit,
    onSettingsChange: ((ChannelSettings) -> ChannelSettings) -> Unit
) {
    val roleColor = Color(track.role.colorHex)
    var showRoles by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .width(136.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) palette.surfaceRaised else palette.surface)
            .border(1.dp, if (selected) palette.accent else palette.line, RoundedCornerShape(10.dp))
            .clickable(onClick = onSelect)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // Role badge + remove button
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(roleColor.copy(alpha = 0.18f))
                        .border(1.dp, roleColor.copy(alpha = 0.55f), RoundedCornerShape(5.dp))
                        .clickable { showRoles = true }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(roleColor))
                    Text(track.role.label, color = roleColor, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
                DropdownMenu(expanded = showRoles, onDismissRequest = { showRoles = false }) {
                    TrackRole.entries.forEach { r ->
                        DropdownMenuItem(
                            text = { Text(r.label) },
                            onClick = { onRoleChange(r); showRoles = false }
                        )
                    }
                }
            }
            Icon(
                Icons.Rounded.Close,
                contentDescription = "Remove",
                tint = palette.textMuted,
                modifier = Modifier.size(15.dp).clickable(onClick = onRemove)
            )
        }

        // Track name
        Text(
            track.name,
            color = palette.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )

        // Mini waveform preview
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(palette.bg)
        ) {
            val peaks = track.waveformPeaks
            val midY = size.height / 2f
            val step = (peaks.size / 44).coerceAtLeast(1)
            val cols = peaks.size / step
            if (cols > 0) {
                val w = size.width / cols
                for (c in 0 until cols) {
                    val p = peaks[c * step]
                    val h = (p * size.height * 0.85f).coerceAtLeast(1.5f)
                    drawRect(roleColor.copy(alpha = 0.7f), Offset(c * w, midY - h / 2f), Size((w * 0.7f).coerceAtLeast(1f), h))
                }
            }
        }

        // Fader + Stereo LED Meter
        Row(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            VerticalFader(
                gainDb = track.settings.gainDb,
                accent = roleColor,
                palette = palette,
                modifier = Modifier.width(42.dp).fillMaxHeight(),
                onChange = { db -> onSettingsChange { it.copy(gainDb = db) } }
            )
            Spacer(Modifier.width(10.dp))
            StereoPeakMeter(
                peakL = meter.peakL,
                peakR = meter.peakR,
                palette = palette,
                modifier = Modifier.width(18.dp).fillMaxHeight()
            )
        }

        // dB readout
        Text(
            formatDb(track.settings.gainDb),
            color = palette.text,
            style = MonoNumStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium)
        )

        // Pan slider
        val panLabel = when {
            track.settings.pan < -0.04f -> "L ${(-track.settings.pan * 100).roundToInt()}"
            track.settings.pan > 0.04f -> "R ${(track.settings.pan * 100).roundToInt()}"
            else -> "C"
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text("PAN $panLabel", color = palette.textMuted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
            Slider(
                value = track.settings.pan,
                onValueChange = { p -> onSettingsChange { it.copy(pan = p) } },
                valueRange = -1f..1f,
                modifier = Modifier.fillMaxWidth().height(20.dp),
                colors = SliderDefaults.colors(
                    thumbColor = palette.text,
                    activeTrackColor = roleColor,
                    inactiveTrackColor = palette.lineStrong
                )
            )
        }

        // Mute / Solo buttons
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TogglePill("M", track.settings.muted, palette.danger, palette, Modifier.weight(1f)) {
                onSettingsChange { it.copy(muted = !it.muted) }
            }
            TogglePill("S", track.settings.solo, palette.warn, palette, Modifier.weight(1f)) {
                onSettingsChange { it.copy(solo = !it.solo) }
            }
        }
    }
}

@Composable
private fun VerticalFader(
    gainDb: Float,
    accent: Color,
    palette: MixerPalette,
    modifier: Modifier = Modifier,
    onChange: (Float) -> Unit
) {
    // Map -60..+6 dB non-linearly (0 dB sits ~80% up)
    fun dbToFrac(db: Float): Float = ((db.coerceIn(-60f, 6f) + 60f) / 66f)
    fun fracToDb(f: Float): Float = (f.coerceIn(0f, 1f) * 66f - 60f)
    val frac = dbToFrac(gainDb)

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { onChange(0f) },
                    onTap = { off ->
                        if (size.height > 0) {
                            val f = 1f - (off.y / size.height).coerceIn(0f, 1f)
                            onChange(fracToDb(f))
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    if (size.height > 0) {
                        val f = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                        onChange(fracToDb(f))
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val padY = 12f
            val trackH = (size.height - padY * 2f).coerceAtLeast(10f)
            val y0 = padY + (1f - frac) * trackH
            val zeroY = padY + (1f - dbToFrac(0f)) * trackH

            // Tick at 0 dB
            drawLine(palette.textMuted.copy(alpha = 0.6f), Offset(4f, zeroY), Offset(size.width - 4f, zeroY), strokeWidth = 1f)
            // Track slot
            drawRoundRect(palette.bg, Offset(cx - 4f, padY), Size(8f, trackH), CornerRadius(4f, 4f))
            // Active fill
            drawRoundRect(accent.copy(alpha = 0.85f), Offset(cx - 3f, y0), Size(6f, (padY + trackH - y0).coerceAtLeast(0f)), CornerRadius(3f, 3f))
            // Fader cap
            drawRoundRect(palette.text, Offset(cx - 17f, y0 - 8f), Size(34f, 16f), CornerRadius(4f, 4f))
            drawLine(accent, Offset(cx - 10f, y0), Offset(cx + 10f, y0), strokeWidth = 2.5f)
        }
    }
}

@Composable
fun StereoPeakMeter(
    peakL: Float,
    peakR: Float,
    palette: MixerPalette,
    modifier: Modifier = Modifier
) {
    fun norm(p: Float): Float {
        val db = linearToDb(p)
        return ((db + 54f) / 57f).coerceIn(0f, 1f)
    }
    val l = norm(peakL)
    val r = norm(peakR)

    Canvas(modifier = modifier) {
        val barW = (size.width - 3f) / 2f
        val segs = 20
        val gap = 2f
        val segH = (size.height - (segs - 1) * gap) / segs
        for (ch in 0..1) {
            val lvl = if (ch == 0) l else r
            val x = ch * (barW + 3f)
            for (s in 0 until segs) {
                val frac = (s + 1).toFloat() / segs
                val y = size.height - (s + 1) * segH - s * gap
                val on = lvl >= frac - 0.02f
                val color = when {
                    !on -> palette.bg
                    frac > 0.90f -> palette.danger
                    frac > 0.72f -> palette.warn
                    else -> palette.ok
                }
                drawRoundRect(color, Offset(x, y), Size(barW, segH.coerceAtLeast(1f)), CornerRadius(1.5f, 1.5f))
            }
        }
    }
}

@Composable
private fun TogglePill(
    label: String,
    active: Boolean,
    activeColor: Color,
    palette: MixerPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(26.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) activeColor.copy(alpha = 0.25f) else palette.bg)
            .border(1.dp, if (active) activeColor else palette.lineStrong, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (active) activeColor else palette.textDim,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SelectedTrackFxBar(
    track: MixerTrack,
    grDb: Float,
    proMode: Boolean,
    palette: MixerPalette,
    onChange: ((ChannelSettings) -> ChannelSettings) -> Unit
) {
    val s = track.settings
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(1.dp, palette.line, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Track Strip · ${track.name}",
                color = palette.text,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(4.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CHANNEL_PRESETS.forEach { p ->
                    val sel = s.presetName == p.name
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (sel) palette.accent.copy(alpha = 0.2f) else palette.surfaceRaised)
                            .border(1.dp, if (sel) palette.accent else palette.line, RoundedCornerShape(5.dp))
                            .clickable { onChange { it.withPreset(p) } }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(p.name, color = if (sel) palette.accent else palette.textDim, fontSize = 10.5.sp)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!proMode) {
                CompactSlider("Warmth (Bass)", "%+.1f dB".format(s.eqLowDb), s.eqLowDb, -10f..10f, palette, Modifier.weight(1f)) {
                    onChange { st -> st.copy(eqLowDb = it, presetName = "Custom") }
                }
                CompactSlider("Clarity (Voice)", "%+.1f dB".format(s.eqMidDb), s.eqMidDb, -10f..10f, palette, Modifier.weight(1f)) {
                    onChange { st -> st.copy(eqMidDb = it, eqHighDb = (it * 0.6f).coerceIn(-8f, 8f), presetName = "Custom") }
                }
                CompactSlider("Punch (Comp)", "${(s.compAmount * 100).roundToInt()}%", s.compAmount, 0f..1f, palette, Modifier.weight(1f)) {
                    onChange { st -> st.copy(compAmount = it, presetName = "Custom") }
                }
                CompactSlider("Space (Reverb)", "${(s.reverbSend * 100).roundToInt()}%", s.reverbSend, 0f..1f, palette, Modifier.weight(1f)) {
                    onChange { st -> st.copy(reverbSend = it, presetName = "Custom") }
                }
            } else {
                CompactSlider("HPF", if (s.hpfHz < 18f) "Off" else "${s.hpfHz.toInt()} Hz", s.hpfHz, 0f..260f, palette, Modifier.weight(1f)) {
                    onChange { st -> st.copy(hpfHz = it, presetName = "Custom") }
                }
                CompactSlider("Low 100Hz", "%+.1f dB".format(s.eqLowDb), s.eqLowDb, -12f..12f, palette, Modifier.weight(1f)) {
                    onChange { st -> st.copy(eqLowDb = it, presetName = "Custom") }
                }
                CompactSlider("Mid 1.2k", "%+.1f dB".format(s.eqMidDb), s.eqMidDb, -12f..12f, palette, Modifier.weight(1f)) {
                    onChange { st -> st.copy(eqMidDb = it, presetName = "Custom") }
                }
                CompactSlider("Air 8kHz", "%+.1f dB".format(s.eqHighDb), s.eqHighDb, -12f..12f, palette, Modifier.weight(1f)) {
                    onChange { st -> st.copy(eqHighDb = it, presetName = "Custom") }
                }
                CompactSlider(
                    "Comp",
                    if (grDb > 0.2f) "${(s.compAmount * 100).roundToInt()}% (-%.1f)".format(grDb) else "${(s.compAmount * 100).roundToInt()}%",
                    s.compAmount, 0f..1f, palette, Modifier.weight(1f)
                ) { onChange { st -> st.copy(compAmount = it, presetName = "Custom") } }
                CompactSlider("Width", "${(s.stereoWidth * 100).roundToInt()}%", s.stereoWidth, 0f..1.6f, palette, Modifier.weight(1f)) {
                    onChange { st -> st.copy(stereoWidth = it, presetName = "Custom") }
                }
                CompactSlider("Reverb", "${(s.reverbSend * 100).roundToInt()}%", s.reverbSend, 0f..1f, palette, Modifier.weight(1f)) {
                    onChange { st -> st.copy(reverbSend = it, presetName = "Custom") }
                }
            }
        }
    }
}

@Composable
fun CompactSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    palette: MixerPalette,
    modifier: Modifier = Modifier,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = palette.textDim, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            Text(valueText, color = palette.text, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth().height(18.dp),
            colors = SliderDefaults.colors(
                thumbColor = palette.text,
                activeTrackColor = palette.accent,
                inactiveTrackColor = palette.lineStrong
            )
        )
    }
}
