package com.nendo.argosy.ui.retro

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.domain.model.RetroConfig
import com.nendo.argosy.domain.model.RetroShell
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.loopingFloat
import com.nendo.argosy.ui.theme.reducedMotion
import kotlin.math.abs

typealias RetroColors = ColorTokens.Domain.Retro

private typealias Blues = ColorTokens.Domain.RetroAccent

/**
 * Colors that follow the accent. Each keeps its own brightness whatever the accent's hue, so text on
 * them stays readable. [ring] is the pulse around the focused thing.
 */
data class RetroAccent(
    val ring: List<Color>,
    val fill: Color,
    val deep: Color,
    val well: Color,
    val button: Color,
    val chip: Color,
    val chipInk: Color,
    val quiet: Color
) {
    val block: Color get() = ring[0]
    val blockLight: Color get() = ring[2]
}

private const val SEARCH_STEPS = 14
private const val GREY_BELOW = 0.08f

/**
 * [base] in another [hue], as bright as before, keeping [share] of its color.
 */
fun recolored(base: Color, hue: Float, share: Float): Color =
    shadeAt(hue, saturationOf(base) * share, base.luminance())

internal fun colorShare(accent: Color, config: RetroConfig): Float =
    if (isGrey(accent)) 0f else config.accentStrength / RetroConfig.PERCENT.last.toFloat()

internal fun shadeAt(hue: Float, saturation: Float, goal: Float): Color {
    var low = 0f
    var high = 1f
    repeat(SEARCH_STEPS) {
        val middle = (low + high) / 2
        if (Color.hsl(hue, saturation, middle).luminance() < goal) low = middle else high = middle
    }
    return Color.hsl(hue, saturation, low)
}

private fun saturationOf(color: Color): Float {
    val high = maxOf(color.red, color.green, color.blue)
    val low = minOf(color.red, color.green, color.blue)
    if (high == low) return 0f
    return ((high - low) / (1 - abs(high + low - 1))).coerceIn(0f, 1f)
}

internal fun isGrey(color: Color): Boolean = saturationOf(color) < GREY_BELOW

internal fun hueOf(color: Color): Float {
    val high = maxOf(color.red, color.green, color.blue)
    val range = high - minOf(color.red, color.green, color.blue)
    if (range == 0f) return 0f
    val sector = when (high) {
        color.red -> ((color.green - color.blue) / range).mod(6f)
        color.green -> (color.blue - color.red) / range + 2
        else -> (color.red - color.green) / range + 4
    }
    return (sector * 60).mod(360f)
}

fun retroAccent(accent: Color, config: RetroConfig): RetroAccent {
    val hue = hueOf(accent)
    val share = colorShare(accent, config)
    fun shade(base: Color) = recolored(base, hue, share)
    val bright = shade(Blues.ring)
    return RetroAccent(
        ring = listOf(shade(Blues.ringLow), bright, shade(Blues.ringHigh), bright),
        fill = shade(Blues.fill),
        deep = shade(Blues.deep),
        well = shade(Blues.well),
        button = shade(Blues.button),
        chip = shade(Blues.chip),
        chipInk = shade(Blues.chipInk),
        quiet = shade(Blues.quiet)
    )
}

@Composable
fun rememberRetroAccent(): RetroAccent {
    val accent = LocalArgosyTheme.current.accent
    val config = PixelLook.config
    return remember(accent, config) { retroAccent(accent, config) }
}

val LocalRetroAccent = compositionLocalOf<RetroAccent> { error("No retro accent provided") }

private const val PULSE_STEP_MS = 133

/**
 * The color of the ring around the focused thing, stepping through [accent]'s four shades. It holds
 * the brighter one while not [active], and is dim while the top bar has focus over the page.
 */
@Composable
fun rememberRetroPulse(accent: RetroAccent, active: Boolean): () -> Color {
    if (LocalRetroBarOver.current.slot != null) return { accent.quiet }
    if (!active || reducedMotion()) return { accent.ring[1] }
    val turn by rememberInfiniteTransition(label = "retro-pulse").loopingFloat(
        initialValue = 0f,
        targetValue = accent.ring.size.toFloat(),
        animationSpec = infiniteRepeatable(tween(accent.ring.size * PULSE_STEP_MS, easing = LinearEasing)),
        label = "retro-pulse"
    )
    val shade by remember { derivedStateOf { turn.toInt() } }
    return { accent.ring[shade.mod(accent.ring.size)] }
}

enum class RetroMotif { RINGS, BARS, TRIANGLES, CUBES, PLUS, DOTS }

/**
 * The console around the screen, and the pattern behind everything on it.
 */
data class RetroSkin(
    val bright: Color,
    val shell: Color,
    val low: Color,
    val ink: Color,
    val ground: Color,
    val pattern: Color,
    val patternHigh: Color,
    val motif: RetroMotif
)

private val superSkin = with(ColorTokens.Domain.RetroSkinSuper) {
    RetroSkin(bright, shell, low, ink, ground, pattern, patternHigh, RetroMotif.RINGS)
}
private val plainSkin = with(ColorTokens.Domain.RetroSkinPlain) {
    RetroSkin(bright, shell, low, ink, ground, pattern, patternHigh, RetroMotif.BARS)
}

private const val QUIET_PATTERN = 0.45f

/**
 * The dark shell of screens that belong to no console, such as Settings. Its pattern is faint, as
 * their text lies right on it.
 */
val menuSkin: RetroSkin = plainSkin.copy(
    pattern = lerp(plainSkin.ground, plainSkin.pattern, QUIET_PATTERN),
    patternHigh = lerp(plainSkin.ground, plainSkin.patternHigh, QUIET_PATTERN)
)

private val platformSkins = mapOf(
    "snes" to superSkin,
    "nes" to with(ColorTokens.Domain.RetroSkinNes) {
        RetroSkin(bright, shell, low, ink, ground, pattern, patternHigh, RetroMotif.BARS)
    },
    "n64" to with(ColorTokens.Domain.RetroSkinN64) {
        RetroSkin(bright, shell, low, ink, ground, pattern, patternHigh, RetroMotif.TRIANGLES)
    },
    "gc" to with(ColorTokens.Domain.RetroSkinGamecube) {
        RetroSkin(bright, shell, low, ink, ground, pattern, patternHigh, RetroMotif.CUBES)
    },
    "psx" to with(ColorTokens.Domain.RetroSkinPsx) {
        RetroSkin(bright, shell, low, ink, ground, pattern, patternHigh, RetroMotif.PLUS)
    },
    "ps2" to with(ColorTokens.Domain.RetroSkinPs2) {
        RetroSkin(bright, shell, low, ink, ground, pattern, patternHigh, RetroMotif.CUBES)
    },
    "gba" to with(ColorTokens.Domain.RetroSkinGba) {
        RetroSkin(bright, shell, low, ink, ground, pattern, patternHigh, RetroMotif.TRIANGLES)
    },
    "gb" to with(ColorTokens.Domain.RetroSkinGb) {
        RetroSkin(bright, shell, low, ink, ground, pattern, patternHigh, RetroMotif.DOTS)
    },
    "gbc" to with(ColorTokens.Domain.RetroSkinGbc) {
        RetroSkin(bright, shell, low, ink, ground, pattern, patternHigh, RetroMotif.DOTS)
    },
    "nds" to with(ColorTokens.Domain.RetroSkinNds) {
        RetroSkin(bright, shell, low, ink, ground, pattern, patternHigh, RetroMotif.PLUS)
    },
    "wii" to with(ColorTokens.Domain.RetroSkinWii) {
        RetroSkin(bright, shell, low, ink, ground, pattern, patternHigh, RetroMotif.DOTS)
    },
    "dreamcast" to with(ColorTokens.Domain.RetroSkinDreamcast) {
        RetroSkin(bright, shell, low, ink, ground, pattern, patternHigh, RetroMotif.RINGS)
    },
    "arcade" to with(ColorTokens.Domain.RetroSkinArcade) {
        RetroSkin(bright, shell, low, ink, ground, pattern, patternHigh, RetroMotif.BARS)
    }
)

/**
 * The shell for a platform, or a plain dark one for a platform without its own. No platform at all
 * gets the 16-bit console's.
 */
fun retroSkinFor(platformSlug: String?): RetroSkin =
    if (platformSlug == null) superSkin
    else platformSkins[PlatformDefinitions.getCanonicalSlug(platformSlug)] ?: plainSkin

private const val CONSOLE_SATURATION = 0.8f
private const val CONSOLE_LIGHTNESS = 0.6f

/**
 * The accent that goes with the shell [retroSkinFor] gives [platformSlug].
 */
fun consoleAccent(platformSlug: String?): Color =
    Color.hsl(hueOf(retroSkinFor(platformSlug).patternHigh), CONSOLE_SATURATION, CONSOLE_LIGHTNESS)

/**
 * The shell drawn around a page that belongs to [skin], which is always the same one when the
 * player asked for that.
 */
@Composable
fun rememberShell(skin: RetroSkin): RetroSkin =
    rememberFadedSkin(if (PixelLook.config.shell == RetroShell.ALWAYS_ONE) superSkin else skin)

/**
 * What a page on screen has in view: a platform, or null for games of every platform.
 */
class ConsoleInView(val platformSlug: String?)

/**
 * Gives an accent that follows the consoles this one for as long as the page is open.
 */
@Composable
fun ReportConsole(platformSlug: String?) {
    DisposableEffect(platformSlug) {
        val console = ConsoleInView(platformSlug)
        PixelLook.console.value = console
        onDispose { PixelLook.console.compareAndSet(console, null) }
    }
}
