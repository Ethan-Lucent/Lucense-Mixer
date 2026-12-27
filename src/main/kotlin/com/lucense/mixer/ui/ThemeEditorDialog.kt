package com.lucense.mixer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.rememberDialogState
import java.awt.Dimension
import kotlin.math.roundToInt

private enum class EditorSlot(val label: String, val note: String) {
    PRIMARY("Primary / Custom theme", "Highlights, buttons, active tabs, and generated surfaces."),
    BACKGROUND("Background effect", "Stars, aurora, fireflies, and snow. Works on every theme.")
}

/** Live HSV colour editor in its own window so the main studio stays visible while tweaking. */
@Composable
fun ThemeEditorDialog(
    appearance: AppearanceConfig,
    palette: MixerPalette,
    onUpdateCustomAccent: (Color) -> Unit,
    onToggleCustomLight: (Boolean) -> Unit,
    onUpdateBackdropColor: (Color?) -> Unit,
    onClose: () -> Unit
) {
    DialogWindow(
        onCloseRequest = onClose,
        title = "Colours · Lucense Mixer",
        state = rememberDialogState(size = DpSize(600.dp, 540.dp))
    ) {
        LaunchedEffect(Unit) { window.minimumSize = Dimension(460, 420) }
        LucenseMixerTheme(palette, appearance.uiScale) {
            var slot by remember { mutableStateOf(EditorSlot.PRIMARY) }
            val activeColor = when (slot) {
                EditorSlot.PRIMARY -> appearance.customAccent
                EditorSlot.BACKGROUND -> appearance.backdropColorOverride ?: palette.accent
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.bg)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Colours", color = palette.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Editing Primary switches to the Custom theme immediately. Background effect overrides work on any theme.",
                        color = palette.textMuted,
                        fontSize = 11.5.sp
                    )
                }

                Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Column(modifier = Modifier.width(220.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditorSlot.entries.forEach { s ->
                            val selected = slot == s
                            val swatch = when (s) {
                                EditorSlot.PRIMARY -> appearance.customAccent
                                EditorSlot.BACKGROUND -> appearance.backdropColorOverride ?: palette.accent
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) palette.accent.copy(alpha = 0.14f) else palette.surface)
                                    .border(1.dp, if (selected) palette.accent.copy(alpha = 0.55f) else palette.line, RoundedCornerShape(8.dp))
                                    .clickable { slot = s }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    Modifier
                                        .size(24.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(swatch)
                                        .border(1.dp, palette.lineStrong, RoundedCornerShape(6.dp))
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(s.label, color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(s.note, color = palette.textMuted, fontSize = 10.sp, lineHeight = 13.sp)
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        Text("Custom mode", color = palette.textDim, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .background(palette.surface)
                                .border(1.dp, palette.line, RoundedCornerShape(7.dp))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            listOf(false to "Dark", true to "Light").forEach { (isLight, label) ->
                                val active = appearance.customLight == isLight
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(if (active) palette.accent else Color.Transparent)
                                        .clickable { onToggleCustomLight(isLight) }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        label,
                                        color = if (active) palette.accentInk else palette.textDim,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .background(palette.surfaceRaised)
                                .border(1.dp, palette.lineStrong, RoundedCornerShape(7.dp))
                                .clickable { onUpdateBackdropColor(null) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Background follows theme", color = palette.text, fontSize = 11.5.sp)
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        HsvPicker(
                            key = slot,
                            colour = activeColor,
                            palette = palette,
                            onChange = { next ->
                                when (slot) {
                                    EditorSlot.PRIMARY -> onUpdateCustomAccent(next)
                                    EditorSlot.BACKGROUND -> onUpdateBackdropColor(next)
                                }
                            }
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(palette.accent)
                            .clickable(onClick = onClose)
                            .padding(horizontal = 18.dp, vertical = 8.dp)
                    ) {
                        Text("Done", color = palette.accentInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private fun hsbOf(colour: Color): FloatArray = java.awt.Color.RGBtoHSB(
    (colour.red * 255).roundToInt(),
    (colour.green * 255).roundToInt(),
    (colour.blue * 255).roundToInt(),
    null
)

@Composable
private fun HsvPicker(
    key: Any,
    colour: Color,
    palette: MixerPalette,
    onChange: (Color) -> Unit
) {
    val emit by rememberUpdatedState(onChange)
    val start = remember(key) { hsbOf(colour) }
    var hue by remember(key) { mutableFloatStateOf(start[0]) }
    var saturation by remember(key) { mutableFloatStateOf(start[1]) }
    var brightness by remember(key) { mutableFloatStateOf(start[2]) }
    var hexText by remember(key) { mutableStateOf(formatHexColor(colour)) }

    fun send() {
        val next = Color(java.awt.Color.HSBtoRGB(hue, saturation, brightness))
        hexText = formatHexColor(next)
        emit(next)
    }

    fun pickSquare(at: Offset, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        saturation = (at.x / width).coerceIn(0f, 1f)
        brightness = 1f - (at.y / height).coerceIn(0f, 1f)
        send()
    }

    fun pickHue(at: Offset, width: Int) {
        if (width <= 0) return
        hue = (at.x / width).coerceIn(0f, 0.999f)
        send()
    }

    // Saturation / Brightness square
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(230.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.horizontalGradient(listOf(Color.White, Color(java.awt.Color.HSBtoRGB(hue, 1f, 1f)))))
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            .border(1.dp, palette.lineStrong, RoundedCornerShape(10.dp))
            .pointerInput(key) { detectTapGestures { pickSquare(it, size.width, size.height) } }
            .pointerInput(key) {
                detectDragGestures(onDragStart = { pickSquare(it, size.width, size.height) }) { change, _ ->
                    pickSquare(change.position, size.width, size.height)
                }
            }
            .drawBehind {
                val at = Offset(saturation * size.width, (1f - brightness) * size.height)
                drawCircle(Color.Black.copy(alpha = 0.55f), 8.dp.toPx(), at, style = Stroke(3.dp.toPx()))
                drawCircle(Color.White, 8.dp.toPx(), at, style = Stroke(1.5.dp.toPx()))
            }
    )

    // Hue bar
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(Brush.horizontalGradient(List(7) { Color(java.awt.Color.HSBtoRGB(it / 6f, 1f, 1f)) }))
            .border(1.dp, palette.lineStrong, RoundedCornerShape(11.dp))
            .pointerInput(key) { detectTapGestures { pickHue(it, size.width) } }
            .pointerInput(key) {
                detectDragGestures(onDragStart = { pickHue(it, size.width) }) { change, _ ->
                    pickHue(change.position, size.width)
                }
            }
            .drawBehind {
                drawCircle(
                    Color.White,
                    8.dp.toPx(),
                    Offset(hue * size.width, size.height / 2f),
                    style = Stroke(2.dp.toPx())
                )
            }
    )

    // Preview swatch + Hex input
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colour)
                .border(1.dp, palette.lineStrong, RoundedCornerShape(8.dp))
        )
        Box(
            modifier = Modifier
                .width(136.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.surface)
                .border(1.dp, palette.lineStrong, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            BasicTextField(
                value = hexText,
                onValueChange = { typed ->
                    hexText = typed.take(9)
                    val clean = typed.trim().removePrefix("#")
                    if (clean.length == 6 || clean.length == 8) {
                        parseHexColor(typed)?.let { parsed ->
                            val hsb = hsbOf(parsed)
                            hue = hsb[0]
                            saturation = hsb[1]
                            brightness = hsb[2]
                            emit(parsed)
                        }
                    }
                },
                singleLine = true,
                textStyle = TextStyle(
                    color = palette.text,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                ),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            "Contrast ${"%.1f".format(contrastRatio(contrastingInk(colour), colour))}:1",
            color = palette.textMuted,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
