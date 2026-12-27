package com.lucense.mixer

import androidx.compose.ui.graphics.Color
import com.lucense.mixer.ui.MIXER_THEMES
import com.lucense.mixer.ui.MIXER_THEME_FAMILIES
import com.lucense.mixer.ui.MixerBackdropStyle
import com.lucense.mixer.ui.UI_SCALES
import com.lucense.mixer.ui.buildCustomPalette
import com.lucense.mixer.ui.contrastRatio
import com.lucense.mixer.ui.formatHexColor
import com.lucense.mixer.ui.glassPaneAlpha
import com.lucense.mixer.ui.parseHexColor
import com.lucense.mixer.ui.resolveTheme
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ThemeOptionsTest {

    @Test
    fun `all 20 preset families and custom family are registered with ember default`() {
        assertEquals(40, MIXER_THEMES.size, "Expected 20 dark/light theme pairs")
        assertEquals(21, MIXER_THEME_FAMILIES.size, "Expected 20 preset families + Custom")
        assertEquals("ember", MIXER_THEMES.first().id)
        assertEquals("Ember", MIXER_THEMES.first().family)
        assertFalse(MIXER_THEMES.first().isLight)
        assertTrue(MIXER_THEME_FAMILIES.any { it.name == "Custom" })
        assertEquals(4, UI_SCALES.size)
    }

    @Test
    fun `legacy theme ids resolve and unknown falls back to ember`() {
        val expected = listOf("ember", "ember_light", "black", "slate", "solar", "nord", "catppuccin", "dracula", "tokyo", "rose_pine", "gruvbox", "everforest")
        expected.forEach { id ->
            assertEquals(id, resolveTheme(id).id)
        }
        assertEquals("ember", resolveTheme("does_not_exist").id)
        assertEquals("ember", resolveTheme(null).id)
    }

    @Test
    fun `dark and light toggle stays inside same theme family`() {
        MIXER_THEME_FAMILIES.filter { it.name != "Custom" }.forEach { family ->
            val toLight = family.dark.toggleLightMode(true)
            val toDark = toLight.toggleLightMode(false)
            assertEquals(family.name, toLight.family)
            assertTrue(toLight.isLight, "Expected light variant for ${family.name}")
            assertEquals(family.name, toDark.family)
            assertFalse(toDark.isLight, "Expected dark variant for ${family.name}")
        }
    }

    @Test
    fun `custom palette maintains wcag aa contrast in dark and light modes`() {
        val samples = listOf(Color(0xFFC87DFF), Color(0xFFFF742E), Color(0xFF00E2FF), Color(0xFF222222), Color(0xFFF5F542))
        samples.forEach { accent ->
            val dark = buildCustomPalette(accent, isLight = false)
            val light = buildCustomPalette(accent, isLight = true)
            assertTrue(contrastRatio(dark.text, dark.surface) >= 4.5f, "Dark text contrast low for ${formatHexColor(accent)}")
            assertTrue(contrastRatio(dark.accentInk, dark.accent) >= 4.5f, "Dark accent ink contrast low for ${formatHexColor(accent)}")
            assertTrue(contrastRatio(light.text, light.surface) >= 4.5f, "Light text contrast low for ${formatHexColor(accent)}")
            assertTrue(contrastRatio(light.accentInk, light.accent) >= 4.5f, "Light accent ink contrast low for ${formatHexColor(accent)}")
        }
    }

    @Test
    fun `hex color round trip and backdrop and glass alpha bounds`() {
        val original = Color(0xFFFF742E)
        val hex = formatHexColor(original)
        assertEquals("#FF742E", hex)
        val parsed = parseHexColor(hex)
        assertNotNull(parsed)
        assertEquals(hex, formatHexColor(parsed!!))
        assertEquals(Color(0xFF112233), parseHexColor("112233"))

        assertEquals(MixerBackdropStyle.AURORA, MixerBackdropStyle.fromName("aurora"))
        assertEquals(MixerBackdropStyle.NONE, MixerBackdropStyle.fromName("unknown"))

        assertTrue(glassPaneAlpha(0f, 0.54f) > glassPaneAlpha(0.5f, 0.54f))
        assertTrue(glassPaneAlpha(0.5f, 0.54f) > glassPaneAlpha(1f, 0.54f))
        assertTrue(glassPaneAlpha(-1f, 0.54f) in 0.08f..0.95f)
        assertTrue(glassPaneAlpha(2f, 0.54f) in 0.08f..0.95f)
    }
}
