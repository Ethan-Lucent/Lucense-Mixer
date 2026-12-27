package com.lucense.mixer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucense.mixer.audio.FadeCurve
import com.lucense.mixer.audio.MixerMeters
import com.lucense.mixer.audio.MixerUiState
import com.lucense.mixer.audio.TimelineClip
import com.lucense.mixer.audio.formatDb
import com.lucense.mixer.audio.formatTime
import com.lucense.mixer.dsp.CHANNEL_PRESETS
import com.lucense.mixer.dsp.ChannelSettings
import com.lucense.mixer.dsp.DuckingConfig
import com.lucense.mixer.dsp.VoiceFxMode
import kotlin.math.roundToInt

private enum class InspectorTab(val label: String) {
    FX("Clip & Voice FX"),
    DUCK("Auto-Duck")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EffectControlsPanel(
    state: MixerUiState,
    meters: MixerMeters,
    palette: MixerPalette,
    onUpdateClip: (String, (TimelineClip) -> TimelineClip) -> Unit,
    onNormalizeClip: () -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onDuplicateClip: () -> Unit,
    onDeleteClip: (Boolean) -> Unit,
    onUpdateTrackSettings: (String, (ChannelSettings) -> ChannelSettings) -> Unit,
    onUpdateDucking: ((DuckingConfig) -> DuckingConfig) -> Unit,
    onApplyDucking: () -> Unit,
    onClearDucking: () -> Unit
) {
    var tab by remember { mutableStateOf(InspectorTab.FX) }
    val selectedTrack = state.tracks.firstOrNull { it.id == state.selectedTrackId }
    val selectedClip = state.tracks.asSequence()
        .flatMap { it.clips.asSequence() }
        .firstOrNull { it.id == state.selectedClipId }

    Column(
        modifier = Modifier
            .width(292.dp)
            .fillMaxHeight()
            .background(palette.surface)
            .border(1.dp, palette.line)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Inspector tab bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(palette.bg)
                .border(1.dp, palette.line, RoundedCornerShape(6.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            InspectorTab.entries.forEach { t ->
                val sel = tab == t
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (sel) palette.surfaceRaised else palette.bg)
                        .clickable { tab = t }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        t.label,
                        color = if (sel) palette.accent else palette.textDim,
                        fontSize = 10.5.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (tab) {
                InspectorTab.FX -> {
                    if (selectedClip != null) {
                        InspectorCard(palette, "Clip Controls · ${selectedClip.name}") {
                            val sr = state.sampleRate.coerceAtLeast(1).toDouble()
                            Text(
                                "In ${formatTime(selectedClip.startFrame / sr)} · Dur ${"%.2fs".format(selectedClip.durationFrames / sr)}",
                                color = palette.textMuted,
                                fontSize = 9.5.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            CompactSlider(
                                "Clip Gain",
                                formatDb(selectedClip.gainDb),
                                selectedClip.gainDb,
                                -24f..18f,
                                palette
                            ) { g -> onUpdateClip(selectedClip.id) { it.copy(gainDb = g) } }

                            val maxFadeMs = ((selectedClip.durationFrames / sr) * 500.0).toFloat().coerceAtLeast(50f)
                            val fadeInMs = (selectedClip.fadeInFrames / sr * 1000.0).toFloat()
                            val fadeOutMs = (selectedClip.fadeOutFrames / sr * 1000.0).toFloat()

                            CompactSlider("Fade In", "${fadeInMs.roundToInt()} ms", fadeInMs, 0f..maxFadeMs.coerceAtMost(3000f), palette) { ms ->
                                onUpdateClip(selectedClip.id) { it.copy(fadeInFrames = (ms / 1000.0 * sr).roundToInt()) }
                            }
                            CompactSlider("Fade Out", "${fadeOutMs.roundToInt()} ms", fadeOutMs, 0f..maxFadeMs.coerceAtMost(3000f), palette) { ms ->
                                onUpdateClip(selectedClip.id) { it.copy(fadeOutFrames = (ms / 1000.0 * sr).roundToInt()) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                FadeCurve.entries.forEach { curve ->
                                    val active = selectedClip.fadeCurve == curve
                                    SmallChip(curve.label, active, palette, Modifier.weight(1f)) {
                                        onUpdateClip(selectedClip.id) { it.copy(fadeCurve = curve) }
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 2.dp)) {
                                SmallChip("Normalize", false, palette, Modifier.weight(1f), onClick = onNormalizeClip)
                                SmallChip(if (selectedClip.muted) "Unmute" else "Mute", selectedClip.muted, palette, Modifier.weight(1f)) {
                                    onUpdateClip(selectedClip.id) { it.copy(muted = !it.muted) }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                SmallChip("Split", false, palette, Modifier.weight(1f), onClick = onSplitAtPlayhead)
                                SmallChip("Duplicate", false, palette, Modifier.weight(1f), onClick = onDuplicateClip)
                                SmallChip("Ripple Del", false, palette, Modifier.weight(1f)) { onDeleteClip(true) }
                            }
                        }
                    } else {
                        InspectorCard(palette, "Clip Controls") {
                            Text("Select a clip on the timeline to trim fades, adjust gain, normalize, or split.", color = palette.textMuted, fontSize = 10.5.sp)
                        }
                    }

                    if (selectedTrack != null) {
                        val s = selectedTrack.settings
                        InspectorCard(palette, "Voice & Track FX · ${selectedTrack.name}") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                VoiceFxMode.entries.forEach { mode ->
                                    SmallChip(mode.label, s.voiceFx == mode, palette) {
                                        onUpdateTrackSettings(selectedTrack.id) { it.copy(voiceFx = mode, presetName = "Custom") }
                                    }
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            CompactSlider(
                                "Noise Gate",
                                if (s.gateThresholdDb <= -59f) "Off" else "%.0f dB".format(s.gateThresholdDb),
                                s.gateThresholdDb, -60f..-15f, palette
                            ) { v -> onUpdateTrackSettings(selectedTrack.id) { it.copy(gateThresholdDb = v, presetName = "Custom") } }
                            CompactSlider(
                                "De-Esser (6.8k)",
                                "${(s.deEsserAmount * 100).roundToInt()}%",
                                s.deEsserAmount, 0f..1f, palette
                            ) { v -> onUpdateTrackSettings(selectedTrack.id) { it.copy(deEsserAmount = v, presetName = "Custom") } }
                            CompactSlider(
                                "HPF Clean-up",
                                if (s.hpfHz < 18f) "Off" else "${s.hpfHz.roundToInt()} Hz",
                                s.hpfHz, 0f..260f, palette
                            ) { v -> onUpdateTrackSettings(selectedTrack.id) { it.copy(hpfHz = v, presetName = "Custom") } }
                            CompactSlider(
                                "Compressor",
                                "${(s.compAmount * 100).roundToInt()}%",
                                s.compAmount, 0f..1f, palette
                            ) { v -> onUpdateTrackSettings(selectedTrack.id) { it.copy(compAmount = v, presetName = "Custom") } }
                            CompactSlider(
                                "Reverb Send",
                                "${(s.reverbSend * 100).roundToInt()}%",
                                s.reverbSend, 0f..1f, palette
                            ) { v -> onUpdateTrackSettings(selectedTrack.id) { it.copy(reverbSend = v, presetName = "Custom") } }
                            Spacer(Modifier.height(2.dp))
                            Text("Quick Presets", color = palette.textMuted, fontSize = 9.5.sp)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                CHANNEL_PRESETS.take(5).forEach { p ->
                                    SmallChip(p.name, s.presetName == p.name, palette) {
                                        onUpdateTrackSettings(selectedTrack.id) { it.withPreset(p) }
                                    }
                                }
                            }
                        }
                    }
                }

                InspectorTab.DUCK -> {
                    val cfg = state.duckingConfig
                    InspectorCard(palette, "Essential Sound Auto-Ducking") {
                        Text(
                            "Automatically lowers Music/Beat lanes whenever Vocals are speaking. Ported from FilmCraft's ducking engine.",
                            color = palette.textDim,
                            fontSize = 10.sp,
                            lineHeight = 13.sp
                        )
                        CompactSlider("Sensitivity", "%.1f".format(cfg.sensitivity), cfg.sensitivity, 0f..10f, palette) { v ->
                            onUpdateDucking { it.copy(sensitivity = v) }
                        }
                        CompactSlider("Reduce By", "-%.1f dB".format(cfg.reduceDb), cfg.reduceDb, 3f..24f, palette) { v ->
                            onUpdateDucking { it.copy(reduceDb = v) }
                        }
                        CompactSlider("Fade Ramp", "${cfg.fadeMs.roundToInt()} ms", cfg.fadeMs, 50f..1200f, palette) { v ->
                            onUpdateDucking { it.copy(fadeMs = v) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(palette.accent)
                                    .clickable(onClick = onApplyDucking)
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Apply Auto-Duck", color = palette.accentInk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(palette.bg)
                                    .border(1.dp, palette.lineStrong, RoundedCornerShape(6.dp))
                                    .clickable(onClick = onClearDucking)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Clear", color = palette.textDim, fontSize = 11.sp)
                            }
                        }
                    }

                    if (selectedTrack != null) {
                        InspectorCard(palette, "Track Ducking Opt-In") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(selectedTrack.name, color = palette.text, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                SmallChip(if (selectedTrack.settings.duckingEnabled) "Duck ON" else "Duck OFF", selectedTrack.settings.duckingEnabled, palette) {
                                    onUpdateTrackSettings(selectedTrack.id) { it.copy(duckingEnabled = !it.duckingEnabled) }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Compact live loudness readout footer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(7.dp))
                .background(palette.bg)
                .border(1.dp, palette.line, RoundedCornerShape(7.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MiniStat("INT", if (meters.integratedLufs <= -69f) "—" else "%.1f".format(meters.integratedLufs), palette.accent, palette)
                MiniStat("SHORT", if (meters.shortTermLufs <= -69f) "—" else "%.1f".format(meters.shortTermLufs), palette.text, palette)
                val tpColor = when {
                    meters.truePeakDbtp > -0.3f -> palette.danger
                    meters.truePeakDbtp > -0.9f -> palette.warn
                    else -> palette.ok
                }
                MiniStat("dBTP", if (meters.truePeakDbtp <= -90f) "—" else "%.1f".format(meters.truePeakDbtp), tpColor, palette)
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val lv = ((meters.masterPeakL + meters.masterPeakR) * 0.5f).coerceIn(0f, 1f)
                Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(palette.surfaceRaised)) {
                    Box(Modifier.fillMaxWidth(lv).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (lv > 0.92f) palette.danger else palette.ok))
                }
                Text("GR -%.1f".format(meters.limiterGrDb), color = palette.textMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun InspectorCard(palette: MixerPalette, title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.surfaceRaised)
            .border(1.dp, palette.line, RoundedCornerShape(8.dp))
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, color = palette.text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        content()
    }
}

@Composable
private fun SmallChip(
    label: String,
    active: Boolean,
    palette: MixerPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (active) palette.accent.copy(alpha = 0.22f) else palette.bg)
            .border(1.dp, if (active) palette.accent else palette.line, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (active) palette.accent else palette.textDim,
            fontSize = 9.5.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: androidx.compose.ui.graphics.Color, palette: MixerPalette) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        Text(label, color = palette.textMuted, fontSize = 8.5.sp, fontFamily = FontFamily.Monospace)
    }
}
