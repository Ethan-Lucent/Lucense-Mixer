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
import androidx.compose.foundation.layout.fillMaxSize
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
import com.lucense.mixer.audio.MixerUiState
import com.lucense.mixer.audio.SFX_PRESETS
import com.lucense.mixer.audio.SfxCategory

private enum class SfxFilter(val label: String) {
    ALL("All"),
    TRANSITION("Transitions"),
    NOISE("Ambient & Noises"),
    VOICE_SFX("Voice & Utility"),
    MEDIA("Your Media")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SfxBrowserPage(
    state: MixerUiState,
    palette: MixerPalette,
    onImportFiles: () -> Unit,
    onPreviewSfx: (String) -> Unit,
    onStitchSfx: (String) -> Unit,
    onInsertSource: (String) -> Unit
) {
    var filter by remember { mutableStateOf(SfxFilter.ALL) }
    var query by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Sound FX & Ambience", color = palette.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
                Text("Preview any built-in sound and click Stitch to drop it right at the playhead.", color = palette.textDim, fontSize = 13.sp)
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.accent)
                    .clickable(onClick = onImportFiles)
                    .padding(horizontal = 13.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.accentInk, modifier = Modifier.size(16.dp))
                Text("Import Custom SFX", color = palette.accentInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Filter pills + search bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                SfxFilter.entries.forEach { f ->
                    val sel = filter == f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (sel) palette.accent.copy(alpha = 0.2f) else palette.surface)
                            .border(1.dp, if (sel) palette.accent else palette.line, RoundedCornerShape(7.dp))
                            .clickable { filter = f }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(f.label, color = if (sel) palette.accent else palette.textDim, fontSize = 11.5.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
            Row(
                modifier = Modifier
                    .width(230.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.lineStrong, RoundedCornerShape(7.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(14.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Search sounds…", color = palette.textMuted, fontSize = 11.5.sp)
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = palette.text, fontSize = 11.5.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        val q = query.trim().lowercase()
        if (filter == SfxFilter.MEDIA) {
            val media = state.clipSources.values.filter { q.isEmpty() || q in it.name.lowercase() }
            if (media.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(palette.surface).border(1.dp, palette.line, RoundedCornerShape(10.dp)).padding(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No custom media clips loaded yet. Import any audio file to drop it onto the timeline.", color = palette.textMuted, fontSize = 12.5.sp)
                }
            } else {
                media.chunked(2).forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        rowItems.forEach { src ->
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.surface)
                                    .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(src.name, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${src.sourceLabel} · %.1fs".format(src.durationSec), color = palette.textMuted, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                                }
                                Row(
                                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(palette.accent.copy(alpha = 0.2f)).border(1.dp, palette.accent.copy(alpha = 0.6f), RoundedCornerShape(6.dp)).clickable { onInsertSource(src.id) }.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.accent, modifier = Modifier.size(13.dp))
                                    Text("Stitch", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            val presets = SFX_PRESETS.filter { p ->
                val catOk = when (filter) {
                    SfxFilter.ALL -> true
                    SfxFilter.TRANSITION -> p.category == SfxCategory.TRANSITION
                    SfxFilter.NOISE -> p.category == SfxCategory.NOISE
                    SfxFilter.VOICE_SFX -> p.category == SfxCategory.VOICE_SFX
                    else -> false
                }
                catOk && (q.isEmpty() || q in p.name.lowercase() || q in p.description.lowercase())
            }
            presets.chunked(3).forEach { rowItems ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    rowItems.forEach { preset ->
                        val dot = Color(preset.colorHex)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surface)
                                .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.weight(1f)) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
                                    Text(preset.name, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("%.1fs".format(preset.defaultDurationSec), color = palette.textMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                            Text(preset.description, color = palette.textDim, fontSize = 11.sp, lineHeight = 15.sp, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(palette.bg).border(1.dp, palette.lineStrong, RoundedCornerShape(6.dp)).clickable { onPreviewSfx(preset.id) }.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = palette.textDim, modifier = Modifier.size(14.dp))
                                    Text("Preview", color = palette.textDim, fontSize = 11.sp)
                                }
                                Spacer(Modifier.weight(1f))
                                Row(
                                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(palette.accent.copy(alpha = 0.2f)).border(1.dp, palette.accent.copy(alpha = 0.65f), RoundedCornerShape(6.dp)).clickable { onStitchSfx(preset.id) }.padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                                    Text("Stitch", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
