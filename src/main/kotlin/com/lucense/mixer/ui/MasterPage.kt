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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucense.mixer.audio.MixerMeters
import com.lucense.mixer.audio.MixerUiState
import com.lucense.mixer.dsp.MASTER_PRESETS
import com.lucense.mixer.dsp.MasterPreset
import com.lucense.mixer.dsp.MasterSettings
import kotlin.math.roundToInt

/**
 * Full-page Master studio that adapts cleanly to Easy Mode (default) vs Professional Mode:
 *  - Easy Mode: 1-click Auto-Master, target preset cards, and 3 plain-English sliders.
 *  - Pro Mode: complete EQ, Glue, Tape Warmth, Stereo Imager / Mono Bass, Limiter, LUFS & FFT.
 */
@Composable
fun MasterPage(
    state: MixerUiState,
    meters: MixerMeters,
    palette: MixerPalette,
    onApplyPreset: (MasterPreset) -> Unit,
    onAutoMaster: () -> Unit,
    onToggleBypass: () -> Unit,
    onUpdateMaster: ((MasterSettings) -> MasterSettings) -> Unit
) {
    val m = state.master

    if (!state.proMode) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Master Your Sound", color = palette.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
                    Text("Pick a goal and hit Auto-Master — Lucense Mixer handles loudness, warmth, and clipping protection automatically.", color = palette.textDim, fontSize = 13.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (state.masterBypassed) palette.warn.copy(alpha = 0.22f) else palette.surface)
                            .border(1.dp, if (state.masterBypassed) palette.warn else palette.lineStrong, RoundedCornerShape(8.dp))
                            .clickable(onClick = onToggleBypass)
                            .padding(horizontal = 13.dp, vertical = 9.dp)
                    ) {
                        Text(
                            if (state.masterBypassed) "Hearing Raw Mix" else "Hearing Master",
                            color = if (state.masterBypassed) palette.warn else palette.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (state.tracks.isNotEmpty()) palette.accent else palette.surfaceRaised)
                            .clickable(enabled = state.tracks.isNotEmpty(), onClick = onAutoMaster)
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = if (state.tracks.isNotEmpty()) palette.accentInk else palette.textMuted, modifier = Modifier.size(16.dp))
                        Text("Auto-Master", color = if (state.tracks.isNotEmpty()) palette.accentInk else palette.textMuted, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Target preset cards
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Choose a loudness goal", color = palette.textMuted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MASTER_PRESETS.forEach { preset ->
                        val active = m.presetId == preset.id
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.accent.copy(alpha = 0.16f) else palette.surface)
                                .border(1.dp, if (active) palette.accent else palette.line, RoundedCornerShape(10.dp))
                                .clickable { onApplyPreset(preset) }
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(preset.name, color = if (active) palette.accent else palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(preset.subtitle, color = palette.textDim, fontSize = 10.5.sp, lineHeight = 14.sp, maxLines = 2)
                        }
                    }
                }
            }

            // 3 friendly macro sliders
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.line, RoundedCornerShape(12.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Simple tone tweaks", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                CompactSlider("Loudness", "%+.1f dB".format(m.limiterDriveDb), m.limiterDriveDb, -6f..14f, palette) {
                    onUpdateMaster { s -> s.copy(limiterDriveDb = it, presetId = "custom") }
                }
                CompactSlider("Brightness", "%+.1f dB".format(m.tiltDb), m.tiltDb, -5f..5f, palette) {
                    onUpdateMaster { s -> s.copy(tiltDb = it, presetId = "custom") }
                }
                CompactSlider("Warmth & Polish", "${(m.warmthAmount * 100).roundToInt()}%", m.warmthAmount, 0f..1f, palette) {
                    onUpdateMaster { s -> s.copy(warmthAmount = it, glueAmount = (0.15f + it * 0.45f).coerceIn(0f, 0.8f), presetId = "custom") }
                }
            }

            // Friendly loudness summary
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.surfaceRaised)
                    .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (meters.integratedLufs <= -69f) "Press Play to measure loudness" else "Measured loudness: %.1f LUFS".format(meters.integratedLufs),
                        color = palette.text,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Target ${"%.1f".format(m.targetLufs)} LUFS · Safe peak ceiling ${"%.1f".format(m.limiterCeilingDb)} dBTP. Need EQ bands & FFT spectrum? Enable Pro Mode in Settings.",
                        color = palette.textMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }
    } else {
        // Professional Mode: full 2-column mastering console
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Studio Master Console (Pro)", color = palette.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MASTER_PRESETS.forEach { preset ->
                        val active = m.presetId == preset.id
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) palette.accent.copy(alpha = 0.2f) else palette.surface)
                                .border(1.dp, if (active) palette.accent else palette.line, RoundedCornerShape(7.dp))
                                .clickable { onApplyPreset(preset) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${preset.name} ${preset.targetLufs.toInt()}", color = if (active) palette.accent else palette.textDim, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                ProCard(palette, "Stereo Imager & Sub Control") {
                    CompactSlider("Stereo Width", "${(m.stereoWidth * 100).roundToInt()}%", m.stereoWidth, 0f..1.5f, palette) {
                        onUpdateMaster { s -> s.copy(stereoWidth = it, presetId = "custom") }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Mono Bass (<120 Hz)", color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text("Keeps low-end tight and phase-safe across speakers", color = palette.textMuted, fontSize = 10.5.sp)
                        }
                        Switch(
                            checked = m.monoBass,
                            onCheckedChange = { on -> onUpdateMaster { it.copy(monoBass = on) } },
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.accentInk, checkedTrackColor = palette.accent)
                        )
                    }
                }
                ProCard(palette, "Limiter & Loudness Summary") {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Target LUFS", color = palette.textDim, fontSize = 11.5.sp)
                        Text("%.1f LUFS".format(m.targetLufs), color = palette.accent, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("True-Peak Ceiling", color = palette.textDim, fontSize = 11.5.sp)
                        Text("%.1f dBTP".format(m.limiterCeilingDb), color = palette.text, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Current Gain Reduction", color = palette.textDim, fontSize = 11.5.sp)
                        Text("-%.1f dB".format(meters.limiterGrDb), color = palette.warn, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
            MasterRackPanel(
                state = state,
                meters = meters,
                palette = palette,
                onApplyPreset = onApplyPreset,
                onAutoMaster = onAutoMaster,
                onUpdateMaster = onUpdateMaster
            )
        }
    }
}

@Composable
private fun ProCard(palette: MixerPalette, title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(1.dp, palette.line, RoundedCornerShape(10.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        content()
    }
}
