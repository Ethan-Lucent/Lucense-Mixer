package com.lucense.mixer.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MasterRackPanel(
    state: MixerUiState,
    meters: MixerMeters,
    palette: MixerPalette,
    onApplyPreset: (MasterPreset) -> Unit,
    onAutoMaster: () -> Unit,
    onUpdateMaster: ((MasterSettings) -> MasterSettings) -> Unit
) {
    val m = state.master

    Column(
        modifier = Modifier
            .width(340.dp)
            .fillMaxHeight()
            .background(palette.surface)
            .border(width = 1.dp, color = palette.line)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Master Rack", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (state.masterBypassed) "Bypassed (hearing raw mix)" else "Target ${"%.1f".format(m.targetLufs)} LUFS",
                    color = if (state.masterBypassed) palette.warn else palette.textMuted,
                    fontSize = 11.sp
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.accent)
                    .clickable(enabled = state.tracks.isNotEmpty(), onClick = onAutoMaster)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.accentInk, modifier = Modifier.size(14.dp))
                Text("Auto-Master", color = palette.accentInk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // 1-Click Master Presets
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MASTER_PRESETS.forEach { preset ->
                val active = m.presetId == preset.id
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) palette.accent.copy(alpha = 0.2f) else palette.bg)
                        .border(1.dp, if (active) palette.accent else palette.line, RoundedCornerShape(6.dp))
                        .clickable { onApplyPreset(preset) }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        "${preset.name} ${preset.targetLufs.toInt()}",
                        color = if (active) palette.accent else palette.textDim,
                        fontSize = 10.5.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        // Live LUFS + True Peak + Spectrum Card
        RackCard(palette) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MeterReadout("INT LUFS", if (meters.integratedLufs <= -69f) "—" else "%.1f".format(meters.integratedLufs), palette.accent, palette)
                MeterReadout("SHORT", if (meters.shortTermLufs <= -69f) "—" else "%.1f".format(meters.shortTermLufs), palette.text, palette)
                MeterReadout("MOM", if (meters.momentaryLufs <= -69f) "—" else "%.1f".format(meters.momentaryLufs), palette.textDim, palette)
                val tpColor = when {
                    meters.truePeakDbtp > -0.3f -> palette.danger
                    meters.truePeakDbtp > -0.9f -> palette.warn
                    else -> palette.ok
                }
                MeterReadout("dBTP", if (meters.truePeakDbtp <= -90f) "—" else "%.1f".format(meters.truePeakDbtp), tpColor, palette)
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpectrumCanvas(meters.spectrum, palette, Modifier.weight(1f).fillMaxHeight())
                StereoPeakMeter(meters.masterPeakL, meters.masterPeakR, palette, Modifier.width(18.dp).fillMaxHeight())
            }
        }

        // Master Tone EQ & Tilt
        RackCard(palette) {
            RackTitle("Tone EQ & Tilt", m.eqEnabled, palette) { on -> onUpdateMaster { it.copy(eqEnabled = on) } }
            CompactSlider("Low 80 Hz", "%+.1f dB".format(m.eqLowDb), m.eqLowDb, -6f..6f, palette) {
                onUpdateMaster { s -> s.copy(eqLowDb = it, presetId = "custom") }
            }
            CompactSlider("Body 350 Hz", "%+.1f dB".format(m.eqLowMidDb), m.eqLowMidDb, -6f..6f, palette) {
                onUpdateMaster { s -> s.copy(eqLowMidDb = it, presetId = "custom") }
            }
            CompactSlider("Presence 3k", "%+.1f dB".format(m.eqPresenceDb), m.eqPresenceDb, -6f..6f, palette) {
                onUpdateMaster { s -> s.copy(eqPresenceDb = it, presetId = "custom") }
            }
            CompactSlider("Air 12 kHz", "%+.1f dB".format(m.eqAirDb), m.eqAirDb, -6f..6f, palette) {
                onUpdateMaster { s -> s.copy(eqAirDb = it, presetId = "custom") }
            }
            CompactSlider("Warm ↔ Bright Tilt", "%+.1f dB".format(m.tiltDb), m.tiltDb, -5f..5f, palette) {
                onUpdateMaster { s -> s.copy(tiltDb = it, presetId = "custom") }
            }
        }

        // Glue + Analog Warmth
        RackCard(palette) {
            RackTitle("Glue & Analog Warmth", m.glueEnabled || m.warmthEnabled, palette) { on ->
                onUpdateMaster { it.copy(glueEnabled = on, warmthEnabled = on) }
            }
            CompactSlider(
                "Glue Comp",
                if (meters.glueGrDb > 0.1f) "${(m.glueAmount * 100).roundToInt()}% (-%.1f dB)".format(meters.glueGrDb) else "${(m.glueAmount * 100).roundToInt()}%",
                m.glueAmount, 0f..1f, palette
            ) { onUpdateMaster { s -> s.copy(glueAmount = it, presetId = "custom") } }
            GrBar(meters.glueGrDb, 8f, palette.accent, palette)
            CompactSlider("Tape Warmth", "${(m.warmthAmount * 100).roundToInt()}%", m.warmthAmount, 0f..1f, palette) {
                onUpdateMaster { s -> s.copy(warmthAmount = it, presetId = "custom") }
            }
        }

        // Stereo Imager + Mono Bass
        RackCard(palette) {
            RackTitle("Stereo Imager", m.imagerEnabled, palette) { on -> onUpdateMaster { it.copy(imagerEnabled = on) } }
            CompactSlider("Stereo Width", "${(m.stereoWidth * 100).roundToInt()}%", m.stereoWidth, 0f..1.5f, palette) {
                onUpdateMaster { s -> s.copy(stereoWidth = it, presetId = "custom") }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Mono Bass (<120 Hz)", color = palette.text, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    Text("Tightens sub-bass for clubs & speakers", color = palette.textMuted, fontSize = 10.sp)
                }
                Switch(
                    checked = m.monoBass,
                    onCheckedChange = { on -> onUpdateMaster { it.copy(monoBass = on) } },
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.accentInk, checkedTrackColor = palette.accent)
                )
            }
        }

        // Brickwall Limiter
        RackCard(palette) {
            RackTitle("Brickwall Limiter", m.limiterEnabled, palette) { on -> onUpdateMaster { it.copy(limiterEnabled = on) } }
            CompactSlider("Input Drive", "%+.1f dB".format(m.limiterDriveDb), m.limiterDriveDb, -12f..18f, palette) {
                onUpdateMaster { s -> s.copy(limiterDriveDb = it, presetId = "custom") }
            }
            CompactSlider("True-Peak Ceiling", "%.1f dBTP".format(m.limiterCeilingDb), m.limiterCeilingDb, -3.0f..-0.1f, palette) {
                onUpdateMaster { s -> s.copy(limiterCeilingDb = it, presetId = "custom") }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Gain Reduction", color = palette.textMuted, fontSize = 10.sp)
                Text("-%.1f dB".format(meters.limiterGrDb), color = palette.warn, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
            GrBar(meters.limiterGrDb, 12f, palette.warn, palette)
        }
    }
}

@Composable
private fun RackCard(palette: MixerPalette, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(palette.surfaceRaised)
            .border(1.dp, palette.line, RoundedCornerShape(9.dp))
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        content()
    }
}

@Composable
private fun RackTitle(title: String, enabled: Boolean, palette: MixerPalette, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = if (enabled) palette.text else palette.textMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(if (enabled) palette.accent.copy(alpha = 0.2f) else palette.bg)
                .border(1.dp, if (enabled) palette.accent else palette.line, RoundedCornerShape(4.dp))
                .clickable { onToggle(!enabled) }
                .padding(horizontal = 7.dp, vertical = 2.dp)
        ) {
            Text(if (enabled) "ON" else "OFF", color = if (enabled) palette.accent else palette.textMuted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun MeterReadout(label: String, value: String, color: androidx.compose.ui.graphics.Color, palette: MixerPalette) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        Text(label, color = palette.textMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun SpectrumCanvas(spectrum: FloatArray, palette: MixerPalette, modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(palette.bg)
            .border(1.dp, palette.line, RoundedCornerShape(6.dp))
            .padding(4.dp)
    ) {
        val n = spectrum.size
        if (n <= 0) return@Canvas
        val gap = 2f
        val barW = ((size.width - (n - 1) * gap) / n).coerceAtLeast(1f)
        for (i in 0 until n) {
            val v = spectrum[i].coerceIn(0f, 1f)
            val h = (v * size.height).coerceAtLeast(2f)
            val color = if (v > 0.85f) palette.warn else palette.accent.copy(alpha = 0.45f + v * 0.55f)
            drawRoundRect(color, Offset(i * (barW + gap), size.height - h), Size(barW, h), CornerRadius(2f, 2f))
        }
    }
}

@Composable
private fun GrBar(grDb: Float, maxDb: Float, color: androidx.compose.ui.graphics.Color, palette: MixerPalette) {
    val frac = (grDb / maxDb).coerceIn(0f, 1f)
    Canvas(modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(palette.bg)) {
        if (frac > 0.01f) {
            val w = size.width * frac
            drawRoundRect(color, Offset(size.width - w, 0f), Size(w, size.height), CornerRadius(3f, 3f))
        }
    }
}
