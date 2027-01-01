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
import com.nendo.argosy.domain.model.PatternGrid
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

internal typealias Light = ColorTokens.Domain.RetroInkLight

/**
 * What is written and laid on windows and on the pattern: pale in dark mode, dark in light mode.
 */
data class RetroInk(
    val text: Color,
    val signal: Color,
    val good: Color,
    val low: Color,
    val card: Color,
    val cardWell: Color,
    val tile: Color,
    val strip: Color,
    val track: Color,
    val dimmed: Color
)

private val darkInk = RetroInk(
    text = RetroColors.white,
    signal = RetroColors.signal,
    good = RetroColors.good,
    low = RetroColors.low,
    card = RetroColors.card,
    cardWell = RetroColors.cardWell,
    tile = RetroColors.dimmed,
    strip = RetroColors.strip,
    track = RetroColors.track,
    dimmed = RetroColors.dimmed
)

private val lightInk = RetroInk(
    text = Light.text,
    signal = Light.signal,
    good = Light.good,
    low = Light.low,
    card = Light.card,
    cardWell = Light.cardWell,
    tile = Light.card,
    strip = Light.strip,
    track = Light.track,
    dimmed = Light.dimmed
)

private const val DARK_TEXT_BELOW = 0.17f

/**
 * The shadow under text of [color]: black, or a faint one under dark text.
 */
fun shadowUnder(color: Color): Color = if (color.luminance() < DARK_TEXT_BELOW) Light.shadow else RetroColors.shadow

/**
 * Colors that follow the accent. Each keeps its own brightness whatever the accent's hue, so text on
 * them stays readable. [ring] is the pulse around the focused thing and [onRing] what is written on
 * it, [bar] lies under a focused row, and [block] is for lights and drawings.
 */
data class RetroAccent(
    val ink: RetroInk,
    val ring: List<Color>,
    val onRing: Color,
    val bar: Color,
    val block: Color,
    val blockLight: Color,
    val chipText: Color,
    val fill: Color,
    val deep: Color,
    val well: Color,
    val button: Color,
    val chip: Color,
    val chipInk: Color,
    val quiet: Color
)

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

internal fun luminanceOf(color: Color): Float = color.luminance()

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

private const val LIGHT_BAR = 0.44f
private const val LIGHT_QUIET = 0.065f

fun retroAccent(accent: Color, config: RetroConfig, isDark: Boolean = true): RetroAccent {
    val hue = hueOf(accent)
    val share = colorShare(accent, config)
    fun shade(base: Color) = recolored(base, hue, share)
    val bright = shade(Blues.ring)
    val low = shade(Blues.ringLow)
    val high = shade(Blues.ringHigh)
    val fill = shade(Blues.fill)
    val deep = shade(Blues.deep)
    val button = shade(Blues.button)
    val quiet = shade(Blues.quiet)
    return RetroAccent(
        ink = if (isDark) darkInk else lightInk,
        ring = if (isDark) listOf(low, bright, high, bright) else listOf(button, fill, deep, fill),
        onRing = if (isDark) deep else RetroColors.white,
        bar = if (isDark) fill else shadeAt(hue, saturationOf(Blues.button) * share, LIGHT_BAR),
        block = low,
        blockLight = high,
        chipText = quiet,
        fill = fill,
        deep = deep,
        well = shade(Blues.well),
        button = button,
        chip = shade(Blues.chip),
        chipInk = shade(Blues.chipInk),
        quiet = if (isDark) quiet else shadeAt(hue, saturationOf(Blues.fill) * share, LIGHT_QUIET)
    )
}

@Composable
fun rememberRetroAccent(): RetroAccent {
    val theme = LocalArgosyTheme.current
    val config = PixelLook.config
    return remember(theme.accent, theme.isDark, config) { retroAccent(theme.accent, config, theme.isDark) }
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
 * The console around the screen, and the pattern behind everything on it. A [stripe] runs along the
 * edge of its bars, and what the player has [drawn] takes the place of its [motif].
 */
data class RetroSkin(
    val bright: Color,
    val shell: Color,
    val low: Color,
    val ink: Color,
    val ground: Color,
    val pattern: Color,
    val patternHigh: Color,
    val motif: RetroMotif,
    val stripe: Color? = null,
    val drawn: PatternGrid? = null
)

private val superSkin = with(ColorTokens.Domain.RetroSkinSuper) {
    RetroSkin(bright, shell, low, ink, ground, pattern, patternHigh, RetroMotif.RINGS)
}
private val plainSkin = with(ColorTokens.Domain.RetroSkinPlain) {
    RetroSkin(bright, shell, low, ink, ground, pattern, patternHigh, RetroMotif.BARS)
}

private val genesisSkin = with(ColorTokens.Domain.RetroSkinGenesis) {
    RetroSkin(bright, shell, low, ink, ground, pattern, patternHigh, RetroMotif.BARS, stripe)
}

private const val QUIET_PATTERN = 0.45f
private const val LIGHT_GROUND = 0.72f
private const val LIGHT_PATTERN = 0.63f
private const val LIGHT_PATTERN_HIGH = 0.58f
private const val LIGHT_PATTERN_SATURATION = 0.4f

/**
 * This skin with a pale screen, for light mode. The shell stays as it is.
 */
fun RetroSkin.inLight(): RetroSkin {
    val hue = hueOf(patternHigh)
    val saturation = if (isGrey(patternHigh)) 0f else LIGHT_PATTERN_SATURATION
    return copy(
        ground = shadeAt(hue, saturation, LIGHT_GROUND),
        pattern = shadeAt(hue, saturation, LIGHT_PATTERN),
        patternHigh = shadeAt(hue, saturation, LIGHT_PATTERN_HIGH)
    )
}

private fun RetroSkin.quiet(): RetroSkin = copy(
    pattern = lerp(ground, pattern, QUIET_PATTERN),
    patternHigh = lerp(ground, patternHigh, QUIET_PATTERN)
)

private fun chosenSkin(shell: RetroShell, isDark: Boolean): RetroSkin? = when (shell) {
    RetroShell.MATCH_GAME -> null
    RetroShell.MATCH_MODE -> if (isDark) genesisSkin else superSkin
    RetroShell.SNES -> superSkin
    RetroShell.GENESIS -> genesisSkin
}

/**
 * The shell of screens that belong to no console, such as Settings. Its pattern is faint, as their
 * text lies right on it.
 */
fun menuSkin(shell: RetroShell, isDark: Boolean): RetroSkin {
    val skin = chosenSkin(shell, isDark) ?: if (isDark) plainSkin else superSkin
    return (if (isDark) skin else skin.inLight()).quiet()
}

@Composable
fun rememberMenuSkin(): RetroSkin {
    val shell = PixelLook.config.shell
    val isDark = LocalArgosyTheme.current.isDark
    return remember(shell, isDark) { menuSkin(shell, isDark) }
}

private val platformSkins = mapOf(
    "genesis" to genesisSkin,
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
 * The accent that goes with the shell [retroSkinFor] gives [platformSlug], or null for a grey one and
 * for no platform.
 */
fun consoleAccent(platformSlug: String?): Color? = platformSlug
    ?.let { retroSkinFor(it).patternHigh }
    ?.takeUnless(::isGrey)
    ?.let { Color.hsl(hueOf(it), CONSOLE_SATURATION, CONSOLE_LIGHTNESS) }

private const val LEAST_COVER_COLOR = 0.1f

/**
 * The accent a cover of [color] gives, or null when it is too close to grey, black or white to show
 * one.
 */
fun coverAccent(color: Color): Color? {
    val spread = maxOf(color.red, color.green, color.blue) - minOf(color.red, color.green, color.blue)
    return color.takeIf { spread >= LEAST_COVER_COLOR }
}

/**
 * The skin of a page about [platformSlug], or of one for games of every platform.
 */
fun pageSkin(platformSlug: String?, shell: RetroShell, isDark: Boolean): RetroSkin {
    val skin = chosenSkin(shell, isDark) ?: retroSkinFor(platformSlug)
    return if (isDark) skin else skin.inLight()
}

@Composable
fun rememberPageSkin(platformSlug: String?): RetroSkin {
    val shell = PixelLook.config.shell
    val isDark = LocalArgosyTheme.current.isDark
    return remember(platformSlug, shell, isDark) { pageSkin(platformSlug, shell, isDark) }
}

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
