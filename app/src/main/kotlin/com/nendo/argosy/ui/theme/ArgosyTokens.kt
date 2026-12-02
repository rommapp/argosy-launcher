package com.nendo.argosy.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * Resolved V2 surface/text ramp; every field is user-theme value falling back to token.
 * [accentInk] is the accent as text or a glyph on a surface, and [focusLabel] is a label on a
 * focused row; in light themes both are the accent darkened until it reads on every surface.
 */
data class ArgosyThemeTokens(
    val isDark: Boolean,
    val focusAccent: Color,
    val accentInk: Color,
    val focusLabel: Color,
    val destructive: Color,
    val surfaceBase: Color,
    val surfaceRaised: Color,
    val surfaceElevated: Color,
    val hairlineLow: Color,
    val hairlineHigh: Color,
    val textPrimary: Color,
    val textDim: Color,
    val textMute: Color,
)

fun argosyThemeTokens(
    isDark: Boolean,
    focusAccent: Color? = null,
    tintHue: Float = 0f,
    tintBleed: Int = 0
): ArgosyThemeTokens {
    return if (isDark) {
        val accent = focusAccent ?: ColorTokens.Scheme.Dark.primary
        ArgosyThemeTokens(
            isDark = true,
            focusAccent = accent,
            accentInk = accent,
            focusLabel = lightenedFocusLabel(accent),
            destructive = lerp(ColorTokens.Domain.difficulty, Color.White, 0.25f),
            surfaceBase = tintSurface(ColorTokens.Scheme.Dark.surface, tintHue, tintBleed),
            surfaceRaised = tintSurface(ColorTokens.Scheme.Dark.surfaceVariant, tintHue, tintBleed),
            surfaceElevated = tintSurface(ColorTokens.Scheme.Dark.surfaceElevated, tintHue, tintBleed),
            hairlineLow = tintSurface(ColorTokens.Scheme.Dark.outlineVariant, tintHue, tintBleed),
            hairlineHigh = tintSurface(ColorTokens.Scheme.Dark.outline, tintHue, tintBleed),
            textPrimary = ColorTokens.Scheme.Dark.onSurface,
            textDim = ColorTokens.Scheme.Dark.onSurface.copy(alpha = 0.7f),
            textMute = ColorTokens.Scheme.Dark.onSurface.copy(alpha = 0.45f),
        )
    } else {
        val accent = focusAccent ?: ColorTokens.Scheme.Light.primary
        val surfaceBase = tintSurface(ColorTokens.Scheme.Light.surface, tintHue, tintBleed)
        val surfaceRaised = tintSurface(ColorTokens.Scheme.Light.surfaceVariant, tintHue, tintBleed)
        val surfaceElevated = tintSurface(ColorTokens.Scheme.Light.surfaceElevated, tintHue, tintBleed)
        val focusFill = accent.copy(alpha = ComponentDefaults.SurfaceMaterial.focusMaxAlpha)
        val ink = accentInkOn(
            accent = accent,
            grounds = listOf(surfaceBase, surfaceRaised, surfaceElevated).flatMap { listOf(it, focusFill.compositeOver(it)) }
        )
        ArgosyThemeTokens(
            isDark = false,
            focusAccent = accent,
            accentInk = ink,
            focusLabel = ink,
            destructive = ColorTokens.Domain.difficulty,
            surfaceBase = surfaceBase,
            surfaceRaised = surfaceRaised,
            surfaceElevated = surfaceElevated,
            hairlineLow = tintSurface(ColorTokens.Scheme.Light.outlineVariant, tintHue, tintBleed),
            hairlineHigh = tintSurface(ColorTokens.Scheme.Light.outline, tintHue, tintBleed),
            textPrimary = ColorTokens.Scheme.Light.onSurface,
            textDim = ColorTokens.Scheme.Light.onSurface.copy(alpha = 0.7f),
            textMute = ColorTokens.Scheme.Light.onSurface.copy(alpha = 0.55f),
        )
    }
}

/**
 * The label colour for a focused element drawn in a caller-chosen [tint] over [ground], the
 * focused background it sits on. Dark themes lighten [tint] exactly as [ArgosyThemeTokens.focusLabel]
 * lightens the accent; light themes darken it until it reads on [ground].
 */
fun ArgosyThemeTokens.focusLabelFor(tint: Color, ground: Color): Color =
    if (isDark) lightenedFocusLabel(tint) else accentInkOn(tint, listOf(ground))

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
    argosyThemeTokens(
        isDark = palette.isDarkTheme,
        focusAccent = palette.effectivePrimary,
        tintHue = palette.surfaceTintHue,
        tintBleed = palette.surfaceTintBleed
    )

val LocalArgosyTheme = staticCompositionLocalOf { argosyThemeTokens(isDark = true) }

val LocalActiveGamePalette = compositionLocalOf<List<Color>> { emptyList() }

/** Gradient end for track fills: value shifted by [ratio] (up in dark, down in light), saturation dropped by [ratio]. */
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
