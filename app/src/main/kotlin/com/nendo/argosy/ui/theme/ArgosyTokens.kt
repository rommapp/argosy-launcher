package com.nendo.argosy.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.nendo.argosy.ui.retro.pixelThemeTokens
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * The colour roles of the active theme. [onAccent] is text on an accent fill, [accentInk] the
 * accent as text or a glyph on a surface, and [focusLabel] a label on a focused row.
 */
data class ArgosyThemeTokens(
    val isDark: Boolean,
    val accent: Color,
    val accentInk: Color,
    val onAccent: Color,
    val focusLabel: Color,
    val surfaceBase: Color,
    val surfaceRaised: Color,
    val surfaceOverlay: Color,
    val surfaceSunken: Color,
    val hairlineLow: Color,
    val hairlineHigh: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textFaint: Color,
    val textDisabled: Color,
    val statusGood: Color,
    val statusWarning: Color,
    val statusCritical: Color,
    val statusInfo: Color,
)

private data class ThemeSeed(
    val primary: Color,
    val onAccent: Color,
    val base: Color,
    val raised: Color,
    val overlay: Color,
    val sunken: Color,
    val text: Color,
    val outline: Color,
    val outlineVariant: Color,
    val good: Color,
    val warning: Color,
    val critical: Color,
    val info: Color,
)

private val DarkSeed = ThemeSeed(
    primary = ColorTokens.Scheme.Dark.primary,
    onAccent = ColorTokens.Scheme.Dark.onAccent,
    base = ColorTokens.Scheme.Dark.base,
    raised = ColorTokens.Scheme.Dark.raised,
    overlay = ColorTokens.Scheme.Dark.overlay,
    sunken = ColorTokens.Scheme.Dark.sunken,
    text = ColorTokens.Scheme.Dark.onSurface,
    outline = ColorTokens.Scheme.Dark.outline,
    outlineVariant = ColorTokens.Scheme.Dark.outlineVariant,
    good = ColorTokens.Status.Dark.good,
    warning = ColorTokens.Status.Dark.warning,
    critical = ColorTokens.Status.Dark.critical,
    info = ColorTokens.Status.Dark.info,
)

private val LightSeed = ThemeSeed(
    primary = ColorTokens.Scheme.Light.primary,
    onAccent = ColorTokens.Scheme.Light.onAccent,
    base = ColorTokens.Scheme.Light.base,
    raised = ColorTokens.Scheme.Light.raised,
    overlay = ColorTokens.Scheme.Light.overlay,
    sunken = ColorTokens.Scheme.Light.sunken,
    text = ColorTokens.Scheme.Light.onSurface,
    outline = ColorTokens.Scheme.Light.outline,
    outlineVariant = ColorTokens.Scheme.Light.outlineVariant,
    good = ColorTokens.Status.Light.good,
    warning = ColorTokens.Status.Light.warning,
    critical = ColorTokens.Status.Light.critical,
    info = ColorTokens.Status.Light.info,
)

/**
 * The theme roles for [isDark]. A null [accent] resolves to the token accent passed through
 * [readableAccent]; a caller that supplies one supplies it already resolved.
 */
fun argosyThemeTokens(
    isDark: Boolean,
    accent: Color? = null,
    tintHue: Float = 0f,
    tintBleed: Int = 0
): ArgosyThemeTokens {
    val seed = if (isDark) DarkSeed else LightSeed
    val base = tintSurface(seed.base, tintHue, tintBleed)
    val raised = tintSurface(seed.raised, tintHue, tintBleed)
    val overlay = tintSurface(seed.overlay, tintHue, tintBleed)
    val resolvedAccent = accent ?: readableAccent(seed.primary, isDark, raised)
    val ink = if (isDark) resolvedAccent else accentInkOn(resolvedAccent, inkGrounds(resolvedAccent, listOf(base, raised, overlay)))
    return ArgosyThemeTokens(
        isDark = isDark,
        accent = resolvedAccent,
        accentInk = ink,
        onAccent = seed.onAccent,
        focusLabel = if (isDark) lightenedFocusLabel(resolvedAccent) else ink,
        surfaceBase = base,
        surfaceRaised = raised,
        surfaceOverlay = overlay,
        surfaceSunken = tintSurface(seed.sunken, tintHue, tintBleed),
        hairlineLow = tintSurface(seed.outlineVariant, tintHue, tintBleed),
        hairlineHigh = tintSurface(seed.outline, tintHue, tintBleed),
        textPrimary = seed.text.atStrength(ColorTokens.Text.primaryAlpha),
        textSecondary = seed.text.atStrength(ColorTokens.Text.secondaryAlpha),
        textFaint = seed.text.atStrength(ColorTokens.Text.faintAlpha),
        textDisabled = seed.text.atStrength(ColorTokens.Text.disabledAlpha),
        statusGood = seed.good,
        statusWarning = seed.warning,
        statusCritical = seed.critical,
        statusInfo = seed.info,
    )
}

private fun Color.atStrength(strength: Float): Color = copy(alpha = alpha * strength)

private fun inkGrounds(accent: Color, surfaces: List<Color>): List<Color> {
    val focusFill = accent.copy(alpha = ComponentDefaults.SurfaceMaterial.focusMaxAlpha)
    return surfaces.flatMap { listOf(it, focusFill.compositeOver(it)) }
}

/**
 * The label colour for a focused element drawn in a caller-chosen [tint] over [ground], the
 * focused background it sits on. Dark themes lighten [tint] exactly as [ArgosyThemeTokens.focusLabel]
 * lightens the accent; light themes darken it until it reads on [ground].
 */
fun ArgosyThemeTokens.focusLabelFor(tint: Color, ground: Color): Color =
    if (isDark) lightenedFocusLabel(tint) else accentInkOn(tint, listOf(ground))

val ArgosyThemeTokens.progressColor: Color
    get() = if (isDark) ColorTokens.Semantic.Dark.progress else ColorTokens.Semantic.Light.progress

val ArgosyThemeTokens.cautionColor: Color
    get() = if (isDark) ColorTokens.Semantic.Dark.caution else ColorTokens.Semantic.Light.caution

val ArgosyThemeTokens.focusGlow: Color
    get() = accent.copy(alpha = ComponentDefaults.Launcher.focusGlowAlpha)

private fun lightenedFocusLabel(tint: Color): Color =
    lerp(tint, Color.White, ComponentDefaults.Launcher.focusLabelLightenRatio)

/**
 * [accent] stepped toward black until its contrast against every one of [grounds] reaches
 * [ComponentDefaults.Launcher.accentInkContrastRatio], or black when no step does.
 */
fun accentInkOn(accent: Color, grounds: List<Color>): Color {
    val target = ComponentDefaults.Launcher.accentInkContrastRatio
    val step = ComponentDefaults.Launcher.accentInkDarkenStep
    var darkened = 0f
    var ink = accent
    while (darkened < 1f && grounds.any { contrastRatio(ink, it) < target }) {
        darkened = (darkened + step).coerceAtMost(1f)
        ink = lerp(accent, Color.Black, darkened)
    }
    return ink
}

/**
 * The WCAG contrast ratio between two opaque colours, from 1 for identical to 21 for black on white.
 */
fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

fun argosyThemeTokens(palette: ArgosyPalette): ArgosyThemeTokens =
    palette.pixels?.let { pixelThemeTokens(palette.effectivePrimary, it, palette.isDarkTheme) } ?: argosyThemeTokens(
        isDark = palette.isDarkTheme,
        accent = palette.effectivePrimary,
        tintHue = palette.surfaceTintHue,
        tintBleed = palette.surfaceTintBleed
    )

val LocalArgosyTheme = staticCompositionLocalOf { argosyThemeTokens(isDark = true) }


/**
 * Gradient end for track fills: value shifted by [ratio] (up in dark, down in light), saturation
 * dropped by [ratio].
 */
fun trackGradientEnd(base: Color, isDark: Boolean, ratio: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(
        android.graphics.Color.argb(
            (base.alpha * 255).toInt(),
            (base.red * 255).toInt(),
            (base.green * 255).toInt(),
            (base.blue * 255).toInt()
        ),
        hsv
    )
    hsv[1] = (hsv[1] * (1f - ratio)).coerceIn(0f, 1f)
    hsv[2] = (hsv[2] * if (isDark) 1f + ratio else 1f - ratio).coerceIn(0f, 1f)
    return Color(android.graphics.Color.HSVToColor((base.alpha * 255).toInt(), hsv))
}
