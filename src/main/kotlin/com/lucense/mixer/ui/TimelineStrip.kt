package com.lucense.mixer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucense.mixer.audio.MixerUiState
import com.lucense.mixer.audio.formatTime

@Composable
fun TimelineStrip(
    state: MixerUiState,
    palette: MixerPalette,
    onSeek: (Float) -> Unit
) {
    val fraction = if (state.totalFrames > 0) {
        (state.positionFrames.toFloat() / state.totalFrames).coerceIn(0f, 1f)
    } else 0f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .background(palette.bg)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(7.dp))
                .background(palette.surface)
                .border(1.dp, palette.line, RoundedCornerShape(7.dp))
                .pointerInput(state.totalFrames) {
                    detectTapGestures { off ->
                        if (size.width > 0) onSeek((off.x / size.width).coerceIn(0f, 1f))
                    }
                }
                .pointerInput(state.totalFrames) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        if (size.width > 0) onSeek((change.position.x / size.width).coerceIn(0f, 1f))
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp)) {
                val peaks = state.mixWaveformPeaks
                val midY = size.height / 2f
                if (peaks.isEmpty()) {
                    drawLine(palette.line, Offset(0f, midY), Offset(size.width, midY), strokeWidth = 1f)
                } else {
                    val barW = size.width / peaks.size
                    val playX = fraction * size.width
                    for (i in peaks.indices) {
                        val x = i * barW
                        val h = (peaks[i] * size.height * 0.86f).coerceAtLeast(2f)
                        val color = if (x <= playX) palette.accent.copy(alpha = 0.85f) else palette.textMuted.copy(alpha = 0.4f)
                        drawRect(color, Offset(x, midY - h / 2f), Size((barW * 0.72f).coerceAtLeast(1f), h))
                    }
                    // Playhead
                    drawLine(palette.text, Offset(playX, 0f), Offset(playX, size.height), strokeWidth = 2f)
                }
            }
            if (state.totalFrames > 0) {
                Text(
                    state.projectName,
                    color = palette.textMuted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = 2.dp)
                )
                Text(
                    formatTime(state.totalFrames.toDouble() / state.sampleRate),
                    color = palette.textMuted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 10.dp, top = 2.dp)
                )
            }
        }
    }
}
