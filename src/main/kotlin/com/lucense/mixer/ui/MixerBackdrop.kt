package com.lucense.mixer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Background effects mirroring Lucense Desktop's Appearance tab. */
enum class MixerBackdropStyle(val label: String, val note: String) {
    NONE("None", "A clean background."),
    STARS("Stars", "A slow, gentle twinkle drifting behind the workspace."),
    AURORA("Aurora", "Soft curtains of light sweeping slowly across the window."),
    FIREFLIES("Fireflies", "Warm specks of light wandering and glowing."),
    SNOW("Snow", "Flakes falling gently down the screen.");

    companion object {
        fun fromName(name: String?): MixerBackdropStyle =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NONE
    }
}

private const val TAU = (2 * PI).toFloat()
private const val SEE_THROUGH_DEFAULT = 0.5f

/** Computes frosted glass pane tint alpha for a given see-through slider (0..1). */
fun glassPaneAlpha(seeThrough: Float, baseAlpha: Float): Float {
    val at = seeThrough.coerceIn(0f, 1f)
    val solid = 0.92f
    val clearest = (baseAlpha * 0.14f).coerceAtLeast(0.08f)
    val raw = if (at <= SEE_THROUGH_DEFAULT) {
        val f = at / SEE_THROUGH_DEFAULT
        solid + (baseAlpha - solid) * f
    } else {
        val f = (at - SEE_THROUGH_DEFAULT) / (1f - SEE_THROUGH_DEFAULT)
        baseAlpha + (clearest - baseAlpha) * f
    }
    return raw.coerceIn(clearest, solid)
}

/** Directional glass edge highlight brush (subtle white on dark themes, subtle ink on light). */
fun glassEdgeBrush(isLight: Boolean, strength: Float = 1f): Brush {
    val ink = if (isLight) Color.Black else Color.White
    val scale = if (isLight) 0.45f * strength else strength
    return Brush.linearGradient(
        0f to ink.copy(alpha = 0.30f * scale),
        0.45f to ink.copy(alpha = 0.07f * scale),
        1f to ink.copy(alpha = 0.16f * scale),
        start = Offset.Zero,
        end = Offset.Infinite
    )
}

/** Loads a wallpaper image safely off-UI-thread, downscaling very large images to 2560 px max. */
fun loadWallpaperBitmap(path: String?): ImageBitmap? {
    if (path.isNullOrBlank()) return null
    val file = File(path)
    if (!file.isFile) return null
    return runCatching {
        val raw = ImageIO.read(file) ?: return null
        val longest = max(raw.width, raw.height)
        val scaled = if (longest > 2560) {
            val factor = 2560.0 / longest
            val w = (raw.width * factor).roundToInt().coerceAtLeast(1)
            val h = (raw.height * factor).roundToInt().coerceAtLeast(1)
            BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB).apply {
                val g = createGraphics()
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                g.drawImage(raw, 0, 0, w, h, null)
                g.dispose()
            }
        } else {
            raw
        }
        scaled.toComposeImageBitmap()
    }.getOrNull()
}

/**
 * Root window backdrop supporting solid accent glow, custom wallpaper + dim veil,
 * Liquid Glass drifting OKLCH colour field, and optional animated backdrop effects.
 */
@Composable
fun MixerWindowBackdrop(
    palette: MixerPalette,
    appearance: AppearanceConfig,
    wallpaper: ImageBitmap?,
    modifier: Modifier = Modifier
) {
    val effectColor = appearance.backdropColorOverride ?: palette.accent
    Box(modifier.background(palette.bg)) {
        when {
            wallpaper != null -> {
                Image(
                    bitmap = wallpaper,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                val dimAlpha = if (appearance.glassEnabled) {
                    (appearance.wallpaperDim * 0.6f).coerceIn(0f, 0.9f)
                } else {
                    appearance.wallpaperDim.coerceIn(0f, 0.9f)
                }
                if (dimAlpha > 0f) {
                    Box(Modifier.fillMaxSize().background(palette.bg.copy(alpha = dimAlpha)))
                }
            }
            appearance.glassEnabled -> {
                DriftingColourField(
                    accent = palette.accent,
                    base = palette.bg,
                    colourful = appearance.glassColourful,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                val glowColor = palette.accent.copy(alpha = if (palette.isLight) 0.06f else 0.11f)
                Spacer(
                    Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val radius = maxOf(size.width * 0.65f, 360.dp.toPx())
                            val brush = Brush.radialGradient(
                                colors = listOf(glowColor, Color.Transparent),
                                center = Offset(size.width * 0.28f, 0f),
                                radius = radius
                            )
                            onDrawBehind { drawRect(brush) }
                        }
                )
            }
        }

        when (appearance.backdropStyle) {
            MixerBackdropStyle.NONE -> Unit
            MixerBackdropStyle.STARS -> StarfieldBackdrop(effectColor, Modifier.fillMaxSize())
            MixerBackdropStyle.AURORA -> AuroraBackdrop(effectColor, palette.isLight, Modifier.fillMaxSize())
            MixerBackdropStyle.FIREFLIES -> FirefliesBackdrop(effectColor, Modifier.fillMaxSize())
            MixerBackdropStyle.SNOW -> SnowBackdrop(effectColor, palette.isLight, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun DriftingColourField(
    accent: Color,
    base: Color,
    colourful: Boolean,
    modifier: Modifier
) {
    val focused = LocalWindowInfo.current.isWindowFocused
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(focused) {
        if (!focused) return@LaunchedEffect
        while (isActive) {
            delay(80L)
            phase.floatValue = (phase.floatValue + 0.00133f) % 1f
        }
    }
    val light = base.luminance() > 0.5f
    val lights = remember(accent, base, light, colourful) {
        glassLights(accent, base, light, colourful)
    }
    Spacer(
        modifier
            .graphicsLayer()
            .drawBehind {
                drawRect(base)
                val w = size.width
                val h = size.height
                val reach = max(w, h)
                val t = phase.floatValue * 2.0 * PI
                val lift = if (light) 1.0f else 1.35f
                fun glow(c: Color, x: Double, y: Double, radius: Float, strength: Float) {
                    val center = Offset((w * x).toFloat(), (h * y).toFloat())
                    drawCircle(
                        Brush.radialGradient(
                            0f to c.copy(alpha = strength),
                            0.45f to c.copy(alpha = strength * 0.45f),
                            1f to Color.Transparent,
                            center = center,
                            radius = radius
                        ),
                        radius = radius,
                        center = center
                    )
                }
                glow(lights[0], 0.18 + 0.12 * sin(t), 0.22 + 0.10 * cos(t * 2), reach * 0.55f, (0.55f * lift).coerceAtMost(0.85f))
                glow(lights[1], 0.86 + 0.08 * cos(t), 0.30 + 0.14 * sin(t * 2 + 1), reach * 0.50f, (0.45f * lift).coerceAtMost(0.85f))
                glow(lights[2], 0.55 + 0.16 * sin(t + 2), 0.92 + 0.07 * cos(t * 3), reach * 0.60f, (0.50f * lift).coerceAtMost(0.85f))
                glow(lights[3], 0.04 + 0.06 * cos(t * 2 + 2), 0.96 + 0.05 * sin(t), reach * 0.40f, (0.35f * lift).coerceAtMost(0.85f))
            }
    )
}

private class BackdropMote(
    val x: Float,
    val y: Float,
    val size: Float,
    val phase: Float,
    val speed: Float,
    val baseAlpha: Float,
    val drift: Float
)

private fun generateMotes(count: Int, seed: Int): List<BackdropMote> {
    val r = Random(seed)
    return List(count) {
        BackdropMote(
            x = r.nextFloat(),
            y = r.nextFloat(),
            size = if (r.nextFloat() > 0.9f) 1.4f + r.nextFloat() * 1.2f else 0.6f + r.nextFloat() * 0.8f,
            phase = r.nextFloat() * TAU,
            speed = 0.6f + r.nextFloat() * 1.4f,
            baseAlpha = 0.26f + r.nextFloat() * 0.46f,
            drift = 0.15f + r.nextFloat() * 0.5f
        )
    }
}

@Composable
private fun rememberBackdropClock(stepMs: Long = 66L): androidx.compose.runtime.FloatState {
    val focused = LocalWindowInfo.current.isWindowFocused
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(focused) {
        if (!focused) return@LaunchedEffect
        val origin = System.nanoTime() - (seconds.floatValue * 1e9f).toLong()
        while (isActive) {
            seconds.floatValue = (System.nanoTime() - origin) / 1e9f
            delay(stepMs)
        }
    }
    return seconds
}

@Composable
private fun StarfieldBackdrop(color: Color, modifier: Modifier) {
    val stars = remember { generateMotes(92, seed = 7) }
    val seconds = rememberBackdropClock(66L)
    Spacer(
        modifier
            .graphicsLayer()
            .drawBehind {
                val time = seconds.floatValue * TAU / 9f
                for (s in stars) {
                    val twinkle = sin(time * s.speed + s.phase)
                    val alpha = (s.baseAlpha + twinkle * 0.28f).coerceIn(0.05f, 0.90f)
                    val y = ((s.y - time / TAU * s.drift * 0.12f) % 1f + 1f) % 1f
                    val radius = s.size * density
                    val center = Offset(s.x * size.width, y * size.height)
                    if (s.size > 1.4f) {
                        val halo = radius * 3.4f
                        drawCircle(
                            Brush.radialGradient(
                                0f to color.copy(alpha = alpha * 0.42f),
                                1f to Color.Transparent,
                                center = center,
                                radius = halo
                            ),
                            radius = halo,
                            center = center
                        )
                    }
                    drawCircle(color.copy(alpha = alpha), radius = radius, center = center)
                }
            }
    )
}

@Composable
private fun AuroraBackdrop(color: Color, isLight: Boolean, modifier: Modifier) {
    val seconds = rememberBackdropClock(50L)
    val edge = remember(color) { lerp(color, Color(0xFF3DF2A6), 0.50f) }
    val violet = remember(color) { lerp(color, Color(0xFFB36BFF), 0.45f) }
    Spacer(
        modifier
            .graphicsLayer()
            .drawBehind {
                val t = seconds.floatValue * 0.18f
                val w = size.width
                val h = size.height
                val scale = if (isLight) 0.14f else 0.24f
                fun ribbon(cx: Float, cy: Float, rx: Float, c: Color, a: Float) {
                    val center = Offset(cx, cy)
                    drawCircle(
                        Brush.radialGradient(
                            0f to c.copy(alpha = a),
                            0.5f to c.copy(alpha = a * 0.35f),
                            1f to Color.Transparent,
                            center = center,
                            radius = rx
                        ),
                        radius = rx,
                        center = center
                    )
                }
                ribbon(w * (0.25f + 0.12f * sin(t)), h * (0.22f + 0.08f * cos(t * 0.9f)), w * 0.42f, edge, scale)
                ribbon(w * (0.58f + 0.14f * cos(t * 0.7f + 1.2f)), h * (0.30f + 0.10f * sin(t)), w * 0.46f, color, scale * 1.1f)
                ribbon(w * (0.82f + 0.10f * sin(t * 0.8f + 2.4f)), h * (0.18f + 0.09f * cos(t * 1.1f)), w * 0.38f, violet, scale * 0.95f)
            }
    )
}

@Composable
private fun FirefliesBackdrop(color: Color, modifier: Modifier) {
    val motes = remember { generateMotes(42, seed = 23) }
    val seconds = rememberBackdropClock(50L)
    Spacer(
        modifier
            .graphicsLayer()
            .drawBehind {
                val t = seconds.floatValue
                for (m in motes) {
                    val x = ((m.x + sin(t * 0.28f * m.speed + m.phase) * 0.06f) % 1f + 1f) % 1f
                    val y = ((m.y + cos(t * 0.22f * m.speed + m.phase * 1.3f) * 0.05f) % 1f + 1f) % 1f
                    val pulse = (0.5f + 0.5f * sin(t * 1.6f * m.speed + m.phase)).coerceIn(0f, 1f)
                    val alpha = (0.12f + pulse * 0.65f) * m.baseAlpha.coerceAtLeast(0.45f)
                    val center = Offset(x * size.width, y * size.height)
                    val r = (1.6f + m.size * 1.4f) * density
                    drawCircle(
                        Brush.radialGradient(
                            0f to color.copy(alpha = alpha * 0.9f),
                            0.35f to color.copy(alpha = alpha * 0.35f),
                            1f to Color.Transparent,
                            center = center,
                            radius = r * 4.5f
                        ),
                        radius = r * 4.5f,
                        center = center
                    )
                    drawCircle(color.copy(alpha = alpha), radius = r * 0.7f, center = center)
                }
            }
    )
}

@Composable
private fun SnowBackdrop(color: Color, isLight: Boolean, modifier: Modifier) {
    val flakes = remember { generateMotes(74, seed = 37) }
    val seconds = rememberBackdropClock(50L)
    val flakeColor = if (isLight) color.copy(alpha = 0.55f) else lerp(color, Color.White, 0.72f)
    Spacer(
        modifier
            .graphicsLayer()
            .drawBehind {
                val t = seconds.floatValue
                for (f in flakes) {
                    val fall = (f.y + t * (0.025f + f.speed * 0.022f)) % 1f
                    val sway = (f.x + sin(t * (0.4f + f.drift) + f.phase) * 0.025f + 1f) % 1f
                    val r = (1.1f + f.size * 1.1f) * density
                    val alpha = (0.20f + f.baseAlpha * 0.55f).coerceIn(0.12f, 0.75f)
                    drawCircle(
                        flakeColor.copy(alpha = alpha),
                        radius = r,
                        center = Offset(sway * size.width, fall * size.height)
                    )
                }
            }
    )
}

/** Ported from Lucense Desktop's OKLCH glow palette generator. */
internal fun glassLights(accent: Color, base: Color, light: Boolean, colourful: Boolean): List<Color> {
    val (_, accentChroma, hue) = toOklch(accent)
    val baseLightness = toOklch(base).first
    val cap = when {
        colourful -> if (light) 0.128 else 0.165
        else -> if (light) 0.098 else 0.138
    }
    val chroma = (accentChroma * 0.95).coerceIn(min(accentChroma, 0.04), cap)
    val bright = if (light) (baseLightness - 0.08).coerceIn(0.8, 0.9) else 0.50
    val soft = if (light) (bright + 0.03).coerceAtMost(0.93) else 0.44
    if (colourful) {
        return listOf(
            fromOklch(bright, chroma, hue),
            fromOklch(bright, chroma, hue + 55),
            fromOklch(soft, chroma, hue + 130),
            fromOklch(soft, chroma, hue - 60)
        )
    }
    val surface = if (light) (baseLightness - 0.05).coerceIn(0.8, 0.95) else (baseLightness + 0.24).coerceIn(0.32, 0.5)
    return listOf(
        fromOklch(bright, chroma, hue),
        fromOklch(bright - 0.04, chroma * 0.8, hue + 22),
        fromOklch(surface, chroma * 0.55, hue),
        fromOklch(soft, chroma * 0.8, hue - 22)
    )
}

private fun linearChannel(v: Float): Double = if (v <= 0.04045f) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)

private fun gammaChannel(v: Double): Float {
    val c = v.coerceIn(0.0, 1.0)
    return (if (c <= 0.0031308) c * 12.92 else 1.055 * Math.pow(c, 1 / 2.4) - 0.055).toFloat()
}

private fun toOklch(c: Color): Triple<Double, Double, Double> {
    val r = linearChannel(c.red)
    val g = linearChannel(c.green)
    val b = linearChannel(c.blue)
    val l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
    val m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
    val s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
    val lightness = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s
    val a = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
    val bb = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
    return Triple(lightness, Math.hypot(a, bb), (Math.toDegrees(Math.atan2(bb, a)) + 360.0) % 360.0)
}

private fun fromOklch(lightness: Double, chroma: Double, hue: Double): Color {
    fun at(c: Double): DoubleArray {
        val a = c * Math.cos(Math.toRadians(hue))
        val b = c * Math.sin(Math.toRadians(hue))
        val l = Math.pow(lightness + 0.3963377774 * a + 0.2158037573 * b, 3.0)
        val m = Math.pow(lightness - 0.1055613458 * a - 0.0638541728 * b, 3.0)
        val s = Math.pow(lightness - 0.0894841775 * a - 1.2914855480 * b, 3.0)
        return doubleArrayOf(
            4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
            -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s
        )
    }
    var c = chroma
    var rgb = at(c)
    var tries = 0
    while (rgb.any { it < -0.0005 || it > 1.0005 } && tries++ < 40) {
        c *= 0.93
        rgb = at(c)
    }
    return Color(gammaChannel(rgb[0]), gammaChannel(rgb[1]), gammaChannel(rgb[2]))
}
