package com.lucense.mixer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@Composable
fun CreditsDialog(
    version: String,
    palette: MixerPalette,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(500.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.surface)
                .border(1.dp, palette.lineStrong, RoundedCornerShape(14.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Lucense Mixer", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text("v$version · MIT License · Ethan Lucent", color = palette.textMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(palette.surfaceRaised)
                    .border(1.dp, palette.line, RoundedCornerShape(9.dp))
                    .padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Keyboard Shortcuts", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                val shortcuts = listOf(
                    "Space" to "Play / Pause",
                    "V / C" to "Select Tool / Razor Tool",
                    "Ctrl + K" to "Split Clip at Playhead",
                    "Ctrl + D" to "Duplicate Selected Clip",
                    "Delete / Shift+Del" to "Delete / Ripple Delete Clip",
                    "S" to "Toggle Magnetic Snap",
                    "M" to "Add Marker at Playhead",
                    "Ctrl + Z / Ctrl + Y" to "Undo / Redo",
                    "B / L / Home" to "A/B Bypass / Loop / Return to Zero",
                    "+ / -" to "Zoom Timeline In / Out"
                )
                shortcuts.forEach { (key, desc) ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(key, color = palette.text, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        Text(desc, color = palette.textDim, fontSize = 10.sp)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(palette.bg)
                    .border(1.dp, palette.line, RoundedCornerShape(9.dp))
                    .padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Open-Source Credits & Attribution", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "• FilmCraft (https://github.com/storytold/filmcraft) — Copyright (c) 2026 ArtCraft Team & contributors, dual-licensed MIT / Apache-2.0. AutoDucking.kt is ported from crates/audio-dsp/src/ducking.rs under the MIT option, and the Premiere-style timeline/workspace UX draws inspiration from FilmCraft. See THIRD_PARTY_NOTICES.md.",
                    color = palette.textDim,
                    fontSize = 10.sp,
                    lineHeight = 14.sp
                )
                Text(
                    "• Lucense (https://github.com/Ethan-Lucent/Lucense) — MIT License. Color theme families and audio-studio design heritage.",
                    color = palette.textDim,
                    fontSize = 10.sp,
                    lineHeight = 14.sp
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(palette.accent)
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 16.dp, vertical = 7.dp)
                ) {
                    Text("Close", color = palette.accentInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
