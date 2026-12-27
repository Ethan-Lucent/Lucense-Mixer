package com.lucense.mixer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** WCAG contrast ratio between two colours (1.0 to 21.0). */
fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

/** Near-black or near-white foreground, whichever has higher WCAG contrast on [colour]. */
fun contrastingInk(colour: Color): Color {
    val dark = Color(0xFF10101A)
    val light = Color(0xFFF6F6FB)
    return if (contrastRatio(dark, colour) >= contrastRatio(light, colour)) dark else light
}

/** Formats an RGB hex string like `#FF742E`. */
fun formatHexColor(color: Color): String = "#%06X".format(color.toArgb() and 0xFFFFFF)

/** Parses `#RRGGBB`, `RRGGBB`, `#AARRGGBB`, or `AARRGGBB` into a [Color]. */
fun parseHexColor(text: String?): Color? {
    val digits = text?.trim()?.removePrefix("#") ?: return null
    val value = digits.toLongOrNull(16) ?: return null
    return when (digits.length) {
        6 -> Color(0xFF000000L or value)
        8 -> Color(value)
        else -> null
    }
}

private fun ensureReadableText(candidate: Color, surface: Color, fallbackDark: Color, fallbackLight: Color): Color {
    if (contrastRatio(candidate, surface) >= 4.5f) return candidate
    return if (contrastRatio(fallbackDark, surface) >= contrastRatio(fallbackLight, surface)) fallbackDark else fallbackLight
}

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
    val isLight: Boolean = false,
    val ok: Color = if (isLight) Color(0xFF1F7A73) else Color(0xFF2AA198),
    val warn: Color = if (isLight) Color(0xFF9A6800) else Color(0xFFE09F3E),
    val danger: Color = if (isLight) Color(0xFFC53030) else Color(0xFFE55365),
    val family: String = name,
    val credit: String = "",
    val sidebar: Color = surface
) {
    /** Switches to the matching dark/light variant inside the same family. */
    fun toggleLightMode(light: Boolean, customAccent: Color = accent): MixerPalette {
        if (id == "custom") return buildCustomPalette(customAccent, light)
        if (this.isLight == light) return this
        return MIXER_THEMES.firstOrNull { it.family == family && it.isLight == light } ?: this
    }
}

/** A paired theme family with dark and light variants (or single Custom entry). */
data class ThemeFamily(
    val name: String,
    val dark: MixerPalette,
    val light: MixerPalette
) {
    val hasModes: Boolean get() = dark.id != light.id
}

/** Interface scale presets mirroring Lucense Desktop. */
val UI_SCALES: List<Pair<String, Float>> = listOf(
    "Small" to 0.9f,
    "Normal" to 1.0f,
    "Large" to 1.15f,
    "Larger" to 1.3f
)

/** Persistent user appearance preferences matching Lucense Desktop's Appearance tab. */
data class AppearanceConfig(
    val themeId: String = "ember",
    val customAccent: Color = Color(0xFFC87DFF),
    val customLight: Boolean = false,
    val uiScale: Float = 1.0f,
    val glassEnabled: Boolean = false,
    val glassSeeThrough: Float = 0.5f,
    val glassColourful: Boolean = false,
    val backdropStyle: MixerBackdropStyle = MixerBackdropStyle.NONE,
    val backdropColorOverride: Color? = null,
    val wallpaperPath: String? = null,
    val wallpaperDim: Float = 0.55f
)

private fun presetPalette(
    id: String,
    name: String,
    family: String,
    isLight: Boolean,
    credit: String,
    accent: Color,
    base: Color,
    sidebar: Color,
    content: Color,
    raised: Color,
    hover: Color,
    line: Color,
    text: Color,
    textDim: Color,
    textFaint: Color
): MixerPalette = MixerPalette(
    id = id,
    name = name,
    bg = base,
    surface = content,
    surfaceRaised = raised,
    surfaceHover = hover,
    line = line.copy(alpha = if (isLight) 0.75f else 0.60f),
    lineStrong = line,
    text = text,
    textDim = textDim,
    textMuted = textFaint,
    accent = accent,
    accentInk = contrastingInk(accent),
    isLight = isLight,
    family = family,
    credit = credit,
    sidebar = sidebar
)

/** Generates a full WCAG-readable dark or light palette derived from a custom primary hue. */
fun buildCustomPalette(primary: Color, isLight: Boolean = false): MixerPalette {
    val hsb = java.awt.Color.RGBtoHSB(
        (primary.red * 255).roundToInt(),
        (primary.green * 255).roundToInt(),
        (primary.blue * 255).roundToInt(),
        null
    )
    val hue = (hsb[0] * 360f) % 360f
    val tint = hsb[1].coerceIn(0.08f, 0.75f)

    fun surface(saturation: Float, lightness: Float): Color =
        Color.hsl(hue, (saturation * tint).coerceIn(0f, 1f), lightness)

    val bg: Color
    val sidebar: Color
    val content: Color
    val raised: Color
    val hover: Color
    val line: Color
    val text: Color
    val textDim: Color
    val textMuted: Color
    if (isLight) {
        bg = surface(0.28f, 0.925f)
        sidebar = surface(0.30f, 0.955f)
        content = surface(0.22f, 0.980f)
        raised = surface(0.26f, 0.935f)
        hover = surface(0.28f, 0.895f)
        line = surface(0.24f, 0.820f)
        text = ensureReadableText(surface(0.25f, 0.130f), content, Color(0xFF141418), Color(0xFFF6F6FB))
        textDim = surface(0.18f, 0.340f)
        textMuted = surface(0.14f, 0.440f)
    } else {
        bg = surface(0.30f, 0.061f)
        sidebar = surface(0.33f, 0.094f)
        content = surface(0.24f, 0.098f)
        raised = surface(0.24f, 0.129f)
        hover = surface(0.26f, 0.169f)
        line = surface(0.22f, 0.220f)
        text = ensureReadableText(surface(0.18f, 0.967f), content, Color(0xFF141418), Color(0xFFF6F6FB))
        textDim = surface(0.13f, 0.820f)
        textMuted = surface(0.10f, 0.660f)
    }

    return MixerPalette(
        id = "custom",
        name = if (isLight) "Custom Light" else "Custom",
        bg = bg,
        surface = content,
        surfaceRaised = raised,
        surfaceHover = hover,
        line = line.copy(alpha = if (isLight) 0.72f else 0.58f),
        lineStrong = line,
        text = text,
        textDim = textDim,
        textMuted = textMuted,
        accent = primary,
        accentInk = contrastingInk(primary),
        isLight = isLight,
        family = "Custom",
        credit = "Custom theme — generated from ${formatHexColor(primary)}",
        sidebar = sidebar
    )
}

/** All 20 authentic Lucense dark/light theme families (40 presets), Ember first as default. */
val MIXER_THEMES: List<MixerPalette> = listOf(
    // 1. Ember (default)
    presetPalette(
        "ember", "Ember", "Ember", false, "Lucent Ember · github.com/joshuadav86/Lucid",
        Color(0xFFFF742E),
        Color(0xFF130B08), Color(0xFF1C120E), Color(0xFF1F1510), Color(0xFF2B1F1A),
        Color(0xFF392A24), Color(0xFF4C3931),
        Color(0xFFFFF1EA), Color(0xFFD3B4A6), Color(0xFFA7897B)
    ),
    presetPalette(
        "ember_light", "Ember Light", "Ember", true, "Lucent Ember (light) · github.com/joshuadav86/Lucid",
        Color(0xFFBB3F00),
        Color(0xFFF4E9E3), Color(0xFFFBF2ED), Color(0xFFFFF9F6), Color(0xFFF6EAE4),
        Color(0xFFEBDCD4), Color(0xFFDCC8BE),
        Color(0xFF2C1B14), Color(0xFF624A3F), Color(0xFF775E53)
    ),
    // 2. Black / White
    presetPalette(
        "black", "Black", "Black", false, "Lucense Black: pure obsidian and vivid violet · radix-ui.com/colors",
        Color(0xFFB078FF),
        Color(0xFF000000), Color(0xFF0A0A0A), Color(0xFF101010), Color(0xFF191919),
        Color(0xFF232323), Color(0xFF353535),
        Color(0xFFF5F5F5), Color(0xFFB4B4B4), Color(0xFF828282)
    ),
    presetPalette(
        "white", "White", "Black", true, "Lucense White: Radix gray and violet · radix-ui.com/colors",
        Color(0xFF5F38BF),
        Color(0xFFF0F0F0), Color(0xFFF9F9F9), Color(0xFFFFFFFF), Color(0xFFF0F0F0),
        Color(0xFFE8E8E8), Color(0xFFD9D9D9),
        Color(0xFF202020), Color(0xFF626262), Color(0xFF757575)
    ),
    // 3. Slate
    presetPalette(
        "slate", "Slate", "Slate", false, "Radix slate and electric blue · radix-ui.com/colors",
        Color(0xFF2E9BFF),
        Color(0xFF0A0D12), Color(0xFF0F131B), Color(0xFF121720), Color(0xFF1A212D),
        Color(0xFF242C3B), Color(0xFF343F51),
        Color(0xFFEEF4FC), Color(0xFFAEB9CA), Color(0xFF7E8A9E)
    ),
    presetPalette(
        "slate_light", "Slate Light", "Slate", true, "Radix slate and blue · radix-ui.com/colors",
        Color(0xFF006DCF),
        Color(0xFFF0F0F3), Color(0xFFF9F9FB), Color(0xFFFCFCFD), Color(0xFFF0F0F3),
        Color(0xFFE8E8EC), Color(0xFFD9D9E0),
        Color(0xFF1C2024), Color(0xFF5D6169), Color(0xFF71747D)
    ),
    // 4. Ocean
    presetPalette(
        "ocean", "Ocean", "Ocean", false, "Radix cyan over a slate ladder · radix-ui.com/colors",
        Color(0xFF00E2FF),
        Color(0xFF0B161A), Color(0xFF101B20), Color(0xFF101B20), Color(0xFF17242B),
        Color(0xFF1E2C32), Color(0xFF2E3C43),
        Color(0xFFE6F5FC), Color(0xFFA6B7BF), Color(0xFF74858C)
    ),
    presetPalette(
        "ocean_light", "Ocean Light", "Ocean", true, "Radix cyan over a slate ladder · radix-ui.com/colors",
        Color(0xFF027892),
        Color(0xFFE6F3F5), Color(0xFFF2FAFB), Color(0xFFFAFDFE), Color(0xFFE6F3F5),
        Color(0xFFDEEBED), Color(0xFFD0DDDE),
        Color(0xFF0D3C48), Color(0xFF586365), Color(0xFF6A7677)
    ),
    // 5. Sunset
    presetPalette(
        "sunset", "Sunset", "Sunset", false, "Radix orange over a sand ladder · radix-ui.com/colors",
        Color(0xFFFF881A),
        Color(0xFF17120E), Color(0xFF1E160F), Color(0xFF1E160F), Color(0xFF28201A),
        Color(0xFF302822), Color(0xFF403832),
        Color(0xFFF8EEE6), Color(0xFFBBB1A9), Color(0xFF897F77)
    ),
    presetPalette(
        "sunset_light", "Sunset Light", "Sunset", true, "Radix orange over a sand ladder · radix-ui.com/colors",
        Color(0xFFBA4900),
        Color(0xFFF7EFE5), Color(0xFFFFF7ED), Color(0xFFFEFCFB), Color(0xFFF7EFE5),
        Color(0xFFEFE7DD), Color(0xFFE0D8CE),
        Color(0xFF251F18), Color(0xFF676058), Color(0xFF7B736A)
    ),
    // 6. Catppuccin
    presetPalette(
        "catppuccin", "Mocha", "Catppuccin", false, "Catppuccin Mocha · github.com/catppuccin/palette",
        Color(0xFFC87DFF),
        Color(0xFF0E0C15), Color(0xFF14121D), Color(0xFF171422), Color(0xFF211E2E),
        Color(0xFF2B273A), Color(0xFF3C384E),
        Color(0xFFECE8FF), Color(0xFFBDB6DC), Color(0xFF8E86B4)
    ),
    presetPalette(
        "latte", "Latte", "Catppuccin", true, "Catppuccin Latte · github.com/catppuccin/palette",
        Color(0xFF8250D4),
        Color(0xFFDCE0E8), Color(0xFFE6E9EF), Color(0xFFEFF1F5), Color(0xFFE6E9EF),
        Color(0xFFDCE0E8), Color(0xFFCCD0DA),
        Color(0xFF42455F), Color(0xFF565971), Color(0xFF696C82)
    ),
    // 7. Dracula
    presetPalette(
        "dracula", "Dracula", "Dracula", false, "Dracula · draculatheme.com/spec",
        Color(0xFFBE74FF),
        Color(0xFF0E0D15), Color(0xFF14131D), Color(0xFF171622), Color(0xFF21202F),
        Color(0xFF2B293C), Color(0xFF3C3A50),
        Color(0xFFF8F6FF), Color(0xFFC3BDD8), Color(0xFF9089B0)
    ),
    presetPalette(
        "alucard", "Alucard", "Dracula", true, "Alucard, Dracula's light · draculatheme.com/spec",
        Color(0xFF644AC9),
        Color(0xFFDEDCCF), Color(0xFFECE9DF), Color(0xFFFFFBEB), Color(0xFFEFEDDC),
        Color(0xFFDEDCCF), Color(0xFFCECCC0),
        Color(0xFF1F1F1F), Color(0xFF4D4A39), Color(0xFF6C664B)
    ),
    // 8. Tokyo Night
    presetPalette(
        "tokyo", "Tokyo Night", "Tokyo Night", false, "Tokyo Night · github.com/folke/tokyonight.nvim",
        Color(0xFF559AFF),
        Color(0xFF0A0D14), Color(0xFF0F131D), Color(0xFF121723), Color(0xFF1A2131),
        Color(0xFF242C40), Color(0xFF353E53),
        Color(0xFFE4ECFF), Color(0xFFA8B5D8), Color(0xFF7C8AB4)
    ),
    presetPalette(
        "tokyo_day", "Tokyo Day", "Tokyo Night", true, "Tokyo Night Light · github.com/enkia/tokyo-night-vscode-theme",
        Color(0xFF2959AA),
        Color(0xFFD6D8DF), Color(0xFFD6D8DF), Color(0xFFE6E7ED), Color(0xFFE0E0E6),
        Color(0xFFD6D8DF), Color(0xFFC1C2C7),
        Color(0xFF343B59), Color(0xFF4F5369), Color(0xFF646674)
    ),
    // 9. Rosé Pine
    presetPalette(
        "rose_pine", "Rosé Pine", "Rosé Pine", false, "Rosé Pine · rosepinetheme.com/palette",
        Color(0xFFCF7EFF),
        Color(0xFF110D16), Color(0xFF17121D), Color(0xFF1A1521), Color(0xFF241E2D),
        Color(0xFF2F273A), Color(0xFF41384E),
        Color(0xFFF3ECFF), Color(0xFFC3B5D4), Color(0xFF9585AC)
    ),
    presetPalette(
        "rose_pine_dawn", "Rosé Pine Dawn", "Rosé Pine", true, "Rosé Pine Dawn · rosepinetheme.com/palette",
        Color(0xFF907AA9),
        Color(0xFFF2E9E1), Color(0xFFFAF4ED), Color(0xFFFFFAF3), Color(0xFFF4EDE8),
        Color(0xFFDFDAD9), Color(0xFFCECACD),
        Color(0xFF464261), Color(0xFF605C79), Color(0xFF757182)
    ),
    // 10. Nord
    presetPalette(
        "nord", "Nord", "Nord", false, "Nord: Polar Night and Frost · nordtheme.com",
        Color(0xFF3CCDF2),
        Color(0xFF0C1219), Color(0xFF111922), Color(0xFF141D27), Color(0xFF1D2835),
        Color(0xFF263443), Color(0xFF374759),
        Color(0xFFECF5FC), Color(0xFFB2C4D6), Color(0xFF8095AA)
    ),
    presetPalette(
        "snow", "Snow Storm", "Nord", true, "Nord: Snow Storm and Frost · nordtheme.com",
        Color(0xFF5C7FAA),
        Color(0xFFD8DEE9), Color(0xFFE5E9F0), Color(0xFFECEFF4), Color(0xFFE5E8F0),
        Color(0xFFD8DEE9), Color(0xFFCED3DE),
        Color(0xFF2E3440), Color(0xFF4C566A), Color(0xFF5F6C86)
    ),
    // 11. Gruvbox
    presetPalette(
        "gruvbox", "Gruvbox", "Gruvbox", false, "Gruvbox dark · github.com/morhetz/gruvbox",
        Color(0xFFFFC830),
        Color(0xFF12100C), Color(0xFF1A1711), Color(0xFF1D1A13), Color(0xFF27231A),
        Color(0xFF322D22), Color(0xFF453E30),
        Color(0xFFFCF2D2), Color(0xFFD4C6A4), Color(0xFF9E9172)
    ),
    presetPalette(
        "gruvbox_light", "Gruvbox Light", "Gruvbox", true, "Gruvbox light · github.com/morhetz/gruvbox",
        Color(0xFFB07108),
        Color(0xFFE6DBC0), Color(0xFFEEE5C9), Color(0xFFF8F1D4), Color(0xFFEEE5C9),
        Color(0xFFE6DBC0), Color(0xFFD1C4AA),
        Color(0xFF3C3836), Color(0xFF504945), Color(0xFF786B60)
    ),
    // 12. Everforest
    presetPalette(
        "everforest", "Everforest", "Everforest", false, "Everforest dark, hard · github.com/sainnhe/everforest",
        Color(0xFF6EE655),
        Color(0xFF0A120D), Color(0xFF0F1A13), Color(0xFF121E17), Color(0xFF1B2A20),
        Color(0xFF24362A), Color(0xFF354A3C),
        Color(0xFFEBF7EC), Color(0xFFAAC4B0), Color(0xFF7D9A84)
    ),
    presetPalette(
        "everforest_light", "Everforest Light", "Everforest", true, "Everforest light, hard · github.com/sainnhe/everforest",
        Color(0xFF7B8D07),
        Color(0xFFF2EFDF), Color(0xFFF8F5E4), Color(0xFFFFFBEF), Color(0xFFF8F5E4),
        Color(0xFFEDEADA), Color(0xFFBEC5B2),
        Color(0xFF445159), Color(0xFF566455), Color(0xFF6B7669)
    ),
    // 13. Solarized
    presetPalette(
        "solar", "Solarized", "Solarized", false, "Solarized dark · ethanschoonover.com/solarized",
        Color(0xFF229EF0),
        Color(0xFF05252D), Color(0xFF0B2A33), Color(0xFF0B2A33), Color(0xFF17353E),
        Color(0xFF1D3B44), Color(0xFF4B6167),
        Color(0xFFEEE8D5), Color(0xFF99A7A7), Color(0xFF839496)
    ),
    presetPalette(
        "solar_light", "Solarized Light", "Solarized", true, "Solarized light · ethanschoonover.com/solarized",
        Color(0xFF2187CE),
        Color(0xFFEEE8D5), Color(0xFFEEE8D5), Color(0xFFFDF6E3), Color(0xFFEEE8D5),
        Color(0xFFE7E2CF), Color(0xFFD2CCB9),
        Color(0xFF073642), Color(0xFF4C6168), Color(0xFF5E747C)
    ),
    // 14. One
    presetPalette(
        "one_dark", "One Dark", "One", false, "Atom One Dark · github.com/atom/atom (one-dark-syntax)",
        Color(0xFF3BA8FF),
        Color(0xFF0B0F15), Color(0xFF11161E), Color(0xFF141A24), Color(0xFF1D2532),
        Color(0xFF273040), Color(0xFF374254),
        Color(0xFFEAF1FA), Color(0xFFAAB7CB), Color(0xFF7D8CA3)
    ),
    presetPalette(
        "one_light", "One Light", "One", true, "Atom One Light · github.com/atom/atom (one-light-syntax)",
        Color(0xFF4078F2),
        Color(0xFFEAEAEB), Color(0xFFEAEAEB), Color(0xFFFAFAFA), Color(0xFFF0F0F1),
        Color(0xFFE5E5E6), Color(0xFFDBDBDC),
        Color(0xFF383A42), Color(0xFF5D5F6A), Color(0xFF717278)
    ),
    // 15. Ayu
    presetPalette(
        "ayu", "Ayu Mirage", "Ayu", false, "Ayu Mirage · github.com/ayu-theme/ayu-colors",
        Color(0xFFFFCA38),
        Color(0xFF0C0F16), Color(0xFF121620), Color(0xFF151A25), Color(0xFF1E2433),
        Color(0xFF272F41), Color(0xFF384257),
        Color(0xFFF2EFE4), Color(0xFFAEB8CC), Color(0xFF828DA6)
    ),
    presetPalette(
        "ayu_light", "Ayu Light", "Ayu", true, "Ayu Light · github.com/ayu-theme/ayu-colors",
        Color(0xFFBF7507),
        Color(0xFFEBEEF0), Color(0xFFF8F9FA), Color(0xFFFCFCFC), Color(0xFFF6F5F6),
        Color(0xFFEDEFF1), Color(0xFFDCDFE3),
        Color(0xFF4A4F54), Color(0xFF536175), Color(0xFF6A7585)
    ),
    // 16. Ultraviolet
    presetPalette(
        "ultraviolet", "Ultraviolet", "Ultraviolet", false, "Lucent Ultraviolet · github.com/joshuadav86/Lucid",
        Color(0xFFB66EFF),
        Color(0xFF0C0914), Color(0xFF130F1D), Color(0xFF151120), Color(0xFF201A2F),
        Color(0xFF2B2638), Color(0xFF3A3449),
        Color(0xFFF3EAFF), Color(0xFFC2B4DA), Color(0xFF9889B3)
    ),
    presetPalette(
        "ultraviolet_light", "Ultraviolet Light", "Ultraviolet", true, "Lucent Ultraviolet (light) · github.com/joshuadav86/Lucid",
        Color(0xFF632CB3),
        Color(0xFFEBE6F4), Color(0xFFF5F1FA), Color(0xFFFCF9FF), Color(0xFFEFEAF7),
        Color(0xFFE2DBEE), Color(0xFFD1C7E2),
        Color(0xFF20172E), Color(0xFF524566), Color(0xFF675A7B)
    ),
    // 17. Emerald
    presetPalette(
        "emerald", "Emerald", "Emerald", false, "Lucent Emerald · github.com/joshuadav86/Lucid",
        Color(0xFF00E699),
        Color(0xFF07110E), Color(0xFF0E1A16), Color(0xFF101E19), Color(0xFF192B25),
        Color(0xFF233831), Color(0xFF324B42),
        Color(0xFFE8FFF6), Color(0xFFA8C8BC), Color(0xFF7F9F93)
    ),
    presetPalette(
        "emerald_light", "Emerald Light", "Emerald", true, "Lucent Emerald (light) · github.com/joshuadav86/Lucid",
        Color(0xFF007D54),
        Color(0xFFE3EFEA), Color(0xFFEFF7F3), Color(0xFFF8FCFA), Color(0xFFEBF4F0),
        Color(0xFFDCEAE4), Color(0xFFC8DCD4),
        Color(0xFF12261F), Color(0xFF415E54), Color(0xFF547268)
    ),
    // 18. Velvet
    presetPalette(
        "velvet", "Velvet", "Velvet", false, "Lucent Rosé · github.com/joshuadav86/Lucid",
        Color(0xFFFF5CA8),
        Color(0xFF120B0E), Color(0xFF1B1216), Color(0xFF1E1418), Color(0xFF2A1E23),
        Color(0xFF37282F), Color(0xFF49373F),
        Color(0xFFFFEFF5), Color(0xFFD0B0BC), Color(0xFFA48591)
    ),
    presetPalette(
        "velvet_light", "Velvet Light", "Velvet", true, "Lucent Rosé (light) · github.com/joshuadav86/Lucid",
        Color(0xFFA90065),
        Color(0xFFF3E6EC), Color(0xFFFAF0F4), Color(0xFFFFF9FB), Color(0xFFF5E9EE),
        Color(0xFFE9DAE1), Color(0xFFDAC6CF),
        Color(0xFF2C1720), Color(0xFF624552), Color(0xFF775966)
    ),
    // 19. Ivory
    presetPalette(
        "ivory", "Ivory", "Ivory", false, "Lucent Ivory · github.com/joshuadav86/Lucid",
        Color(0xFFF2EFE8),
        Color(0xFF060605), Color(0xFF10100E), Color(0xFF131311), Color(0xFF1F1F1C),
        Color(0xFF2B2B27), Color(0xFF3C3C37),
        Color(0xFFF5F1E9), Color(0xFFC2BEB6), Color(0xFF96928A)
    ),
    presetPalette(
        "ivory_light", "Ivory Light", "Ivory", true, "Lucent Ivory (light) · github.com/joshuadav86/Lucid",
        Color(0xFF474239),
        Color(0xFFEAE6DE), Color(0xFFF4F0E8), Color(0xFFFAF7F1), Color(0xFFEEEAE2),
        Color(0xFFE2DDD3), Color(0xFFD1CBC0),
        Color(0xFF1D1B17), Color(0xFF545047), Color(0xFF68635A)
    ),
    // 20. Christmas
    presetPalette(
        "christmas", "Christmas", "Christmas", false, "Lucense Festive · Pine evergreen & holly crimson",
        Color(0xFFEC404A),
        Color(0xFF07120C), Color(0xFF0D1D13), Color(0xFF102217), Color(0xFF1A2F22),
        Color(0xFF243C2E), Color(0xFF364D3F),
        Color(0xFFFFFBF2), Color(0xFFC0D4C5), Color(0xFF8CA593)
    ),
    presetPalette(
        "christmas_light", "Christmas Light", "Christmas", true, "Lucense Festive (light) · Warm candlelight snow & cranberry",
        Color(0xFFC42030),
        Color(0xFFECE9E0), Color(0xFFF5F2EA), Color(0xFFFDFBF5), Color(0xFFF1EEE6),
        Color(0xFFE5E1D7), Color(0xFFD2CEC3),
        Color(0xFF14291D), Color(0xFF435D4E), Color(0xFF5A7364)
    )
)

/** All 20 preset families plus the editable Custom family. */
val MIXER_THEME_FAMILIES: List<ThemeFamily> by lazy {
    val presetFamilies = MIXER_THEMES.groupBy { it.family }.map { (name, members) ->
        val dark = members.first { !it.isLight }
        val light = members.firstOrNull { it.isLight } ?: dark
        ThemeFamily(name, dark, light)
    }
    val customDefault = buildCustomPalette(Color(0xFFC87DFF), isLight = false)
    val customLight = buildCustomPalette(Color(0xFFC87DFF), isLight = true)
    presetFamilies + ThemeFamily("Custom", customDefault, customLight)
}

/** Resolves a theme ID (preserving legacy IDs and falling back to Ember). */
fun resolveTheme(id: String?, customAccent: Color = Color(0xFFC87DFF), customLight: Boolean = false): MixerPalette {
    if (id == "custom") return buildCustomPalette(customAccent, customLight)
    return MIXER_THEMES.firstOrNull { it.id == id } ?: MIXER_THEMES.first()
}

val LocalPalette = staticCompositionLocalOf { MIXER_THEMES.first() }

val MonoNumStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontFeatureSettings = "tnum",
    fontSize = 11.sp
)

@Composable
fun LucenseMixerTheme(palette: MixerPalette, uiScale: Float = 1f, content: @Composable () -> Unit) {
    val scheme = if (palette.isLight) {
        lightColorScheme(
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
    } else {
        darkColorScheme(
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
    }
    val typo = Typography(
        titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
        titleSmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
        bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal),
        bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal),
        labelMedium = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
        labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium)
    )
    val baseDensity = LocalDensity.current
    val scale = uiScale.coerceIn(0.85f, 1.35f)
    val scaledDensity = Density(density = baseDensity.density * scale, fontScale = baseDensity.fontScale)
    CompositionLocalProvider(LocalPalette provides palette, LocalDensity provides scaledDensity) {
        MaterialTheme(colorScheme = scheme, typography = typo, content = content)
    }
}
