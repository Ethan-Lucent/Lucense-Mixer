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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucense.mixer.audio.ClipSource
import com.lucense.mixer.audio.MixerUiState
import com.lucense.mixer.audio.SFX_PRESETS
import com.lucense.mixer.audio.SfxCategory
import com.lucense.mixer.audio.SfxPreset

private enum class BinTab(val label: String) {
    SFX("SFX"),
    NOISE("Noise"),
    MEDIA("Media")
}

@Composable
fun SfxBinPanel(
    state: MixerUiState,
    palette: MixerPalette,
    onImportFiles: () -> Unit,
    onPreviewSfx: (String) -> Unit,
    onStitchSfx: (String) -> Unit,
    onInsertSource: (String) -> Unit
) {
    var activeTab by remember { mutableStateOf(BinTab.SFX) }
    var query by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .width(248.dp)
            .fillMaxHeight()
            .background(palette.surface)
            .border(1.dp, palette.line)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Media & SFX Bin", color = palette.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(palette.surfaceRaised)
                    .border(1.dp, palette.lineStrong, RoundedCornerShape(5.dp))
                    .clickable(onClick = onImportFiles)
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Import audio", tint = palette.accent, modifier = Modifier.size(13.dp))
                Text("File", color = palette.text, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            }
        }

        // Category tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(palette.bg)
                .border(1.dp, palette.line, RoundedCornerShape(6.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            BinTab.entries.forEach { tab ->
                val sel = activeTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (sel) palette.surfaceRaised else palette.bg)
                        .clickable { activeTab = tab }
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        tab.label,
                        color = if (sel) palette.accent else palette.textDim,
                        fontSize = 10.5.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        // Search filter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(palette.bg)
                .border(1.dp, palette.line, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(13.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text("Filter ${activeTab.label.lowercase()}…", color = palette.textMuted, fontSize = 10.5.sp)
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = palette.text, fontSize = 10.5.sp),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Scrollable items
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val q = query.trim().lowercase()
            when (activeTab) {
                BinTab.SFX -> {
                    val items = SFX_PRESETS.filter {
                        it.category != SfxCategory.NOISE && (q.isEmpty() || q in it.name.lowercase() || q in it.description.lowercase())
                    }
                    items.forEach { preset ->
                        SfxCard(preset, palette, onPreview = { onPreviewSfx(preset.id) }, onStitch = { onStitchSfx(preset.id) })
                    }
                    if (items.isEmpty()) {
                        Text("No matching SFX.", color = palette.textMuted, fontSize = 11.sp, modifier = Modifier.padding(8.dp))
                    }
                }
                BinTab.NOISE -> {
                    val items = SFX_PRESETS.filter {
                        it.category == SfxCategory.NOISE && (q.isEmpty() || q in it.name.lowercase() || q in it.description.lowercase())
                    }
                    items.forEach { preset ->
                        SfxCard(preset, palette, onPreview = { onPreviewSfx(preset.id) }, onStitch = { onStitchSfx(preset.id) })
                    }
                    if (items.isEmpty()) {
                        Text("No matching ambience presets.", color = palette.textMuted, fontSize = 11.sp, modifier = Modifier.padding(8.dp))
                    }
                }
                BinTab.MEDIA -> {
                    val items = state.clipSources.values.filter {
                        q.isEmpty() || q in it.name.lowercase() || q in it.sourceLabel.lowercase()
                    }
                    if (items.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(22.dp))
                            Text(
                                "Drop audio files or click + File to stock your Media Bin.",
                                color = palette.textMuted,
                                fontSize = 10.5.sp
                            )
                        }
                    } else {
                        items.forEach { src ->
                            MediaSourceCard(src, palette, onInsert = { onInsertSource(src.id) })
                        }
                    }
                }
            }
        }

        Text(
            "Clicks stitch at the playhead.",
            color = palette.textMuted,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun SfxCard(
    preset: SfxPreset,
    palette: MixerPalette,
    onPreview: () -> Unit,
    onStitch: () -> Unit
) {
    val dotColor = Color(preset.colorHex)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(palette.surfaceRaised)
            .border(1.dp, palette.line, RoundedCornerShape(7.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                Text(
                    preset.name,
                    color = palette.text,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                "%.1fs".format(preset.defaultDurationSec),
                color = palette.textMuted,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        Text(
            preset.description,
            color = palette.textDim,
            fontSize = 9.5.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 12.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 2.dp)) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(palette.bg)
                    .border(1.dp, palette.lineStrong, RoundedCornerShape(4.dp))
                    .clickable(onClick = onPreview)
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Preview", tint = palette.textDim, modifier = Modifier.size(12.dp))
                Text("Play", color = palette.textDim, fontSize = 9.5.sp)
            }
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(palette.accent.copy(alpha = 0.18f))
                    .border(1.dp, palette.accent.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                    .clickable(onClick = onStitch)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Stitch", tint = palette.accent, modifier = Modifier.size(12.dp))
                Text("Stitch", color = palette.accent, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun MediaSourceCard(
    src: ClipSource,
    palette: MixerPalette,
    onInsert: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(palette.surfaceRaised)
            .border(1.dp, palette.line, RoundedCornerShape(7.dp))
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
        Column(Modifier.weight(1f)) {
            Text(src.name, color = palette.text, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${src.sourceLabel} · %.1fs".format(src.durationSec),
                color = palette.textMuted,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(palette.accent.copy(alpha = 0.18f))
                .border(1.dp, palette.accent.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                .clickable(onClick = onInsert)
                .padding(horizontal = 6.dp, vertical = 3.dp)
        ) {
            Text("+ Drop", color = palette.accent, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
