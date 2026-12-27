package com.lucense.mixer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

data class MixerPalette(
    val id: String,
    val name: String,
    val bg: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceHover: Color,
    val line: Color,
    val lineStrong: Color,
    val text: Color,
    val textDim: Color,
    val textMuted: Color,
    val accent: Color,
    val accentInk: Color,
    val ok: Color = Color(0xFF2AA198),
    val warn: Color = Color(0xFFE09F3E),
    val danger: Color = Color(0xFFE55365)
)

val MIXER_THEMES = listOf(
    MixerPalette(
        id = "ember", name = "Ember",
        bg = Color(0xFF130B08),
        surface = Color(0xFF1F1510),
        surfaceRaised = Color(0xFF2B1F1A),
        surfaceHover = Color(0xFF392A24),
        line = Color(0x33D3B4A6),
        lineStrong = Color(0x57D3B4A6),
        text = Color(0xFFFFF1EA),
        textDim = Color(0xFFD3B4A6),
        textMuted = Color(0xFFA7897B),
        accent = Color(0xFFFF742E),
        accentInk = Color(0xFF0B0D0F)
    ),
    MixerPalette(
        id = "black", name = "Black",
        bg = Color(0xFF000000),
        surface = Color(0xFF111111),
        surfaceRaised = Color(0xFF191919),
        surfaceHover = Color(0xFF242424),
        line = Color(0x33B4B4B4),
        lineStrong = Color(0x55B4B4B4),
        text = Color(0xFFEEEEEE),
        textDim = Color(0xFFB4B4B4),
        textMuted = Color(0xFF7D7D7D),
        accent = Color(0xFFBAA7FF),
        accentInk = Color(0xFF0B0D0F)
    ),
    MixerPalette(
        id = "slate", name = "Slate",
        bg = Color(0xFF111113),
        surface = Color(0xFF18191B),
        surfaceRaised = Color(0xFF212225),
        surfaceHover = Color(0xFF2B2D32),
        line = Color(0x33B0B4BA),
        lineStrong = Color(0x55B0B4BA),
        text = Color(0xFFEDEEF0),
        textDim = Color(0xFFB0B4BA),
        textMuted = Color(0xFF7E828B),
        accent = Color(0xFF70B8FF),
        accentInk = Color(0xFF0B0D0F)
    ),
    MixerPalette(
        id = "solar", name = "Solarized",
        bg = Color(0xFF05252D),
        surface = Color(0xFF0B2A33),
        surfaceRaised = Color(0xFF17353E),
        surfaceHover = Color(0xFF1D3B44),
        line = Color(0x3899A7A7),
        lineStrong = Color(0x6199A7A7),
        text = Color(0xFFEEE8D5),
        textDim = Color(0xFF99A7A7),
        textMuted = Color(0xFF839496),
        accent = Color(0xFF268BD2),
        accentInk = Color(0xFF05252D)
    ),
    MixerPalette(
        id = "nord", name = "Nord",
        bg = Color(0xFF282E39),
        surface = Color(0xFF2E3440),
        surfaceRaised = Color(0xFF3B4252),
        surfaceHover = Color(0xFF434C5E),
        line = Color(0x33D8DEE9),
        lineStrong = Color(0x55D8DEE9),
        text = Color(0xFFECEFF4),
        textDim = Color(0xFFD8DEE9),
        textMuted = Color(0xFF8F9DB8),
        accent = Color(0xFF88C0D0),
        accentInk = Color(0xFF1B2028)
    )
)

val LocalPalette = staticCompositionLocalOf { MIXER_THEMES.first() }

val MonoNumStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontFeatureSettings = "tnum",
    fontSize = 11.sp
)

@Composable
fun LucenseMixerTheme(palette: MixerPalette, content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = palette.accent,
        onPrimary = palette.accentInk,
        background = palette.bg,
        onBackground = palette.text,
        surface = palette.surface,
        onSurface = palette.text,
        surfaceVariant = palette.surfaceRaised,
        onSurfaceVariant = palette.textDim,
        outline = palette.lineStrong,
        error = palette.danger
    )
    val typo = Typography(
        titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
        titleSmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
        bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal),
        bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal),
        labelMedium = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
        labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium)
    )
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = scheme, typography = typo, content = content)
    }
}
