package com.nendo.argosy.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import com.nendo.argosy.ui.retro.pixelTypeSet
import com.nendo.argosy.ui.retro.rememberPixelFamilies
import com.nendo.argosy.ui.theme.generated.TypographyTokens

private const val UNSCALED_PERCENT = 100

/**
 * The seven steps of the type scale plus the group-header style, resolved for the player's fonts
 * and font scales. [groupHeader] carries the spacing only; the component that renders a group
 * header capitalises its text.
 */
data class ArgosyType(
    val hero: TextStyle,
    val screenTitle: TextStyle,
    val sectionTitle: TextStyle,
    val row: TextStyle,
    val body: TextStyle,
    val fact: TextStyle,
    val caption: TextStyle,
    val groupHeader: TextStyle
)

/**
 * The Material slots and the named steps built from one set of inputs.
 */
data class ArgosyTypeSet(
    val material: Typography,
    val named: ArgosyType
)

private fun TextStyle.withSlot(family: FontFamily?, scalePercent: Int): TextStyle {
    val styled = if (family != null) copy(fontFamily = family) else this
    if (scalePercent == UNSCALED_PERCENT) return styled
    val factor = scalePercent / UNSCALED_PERCENT.toFloat()
    return styled.copy(fontSize = styled.fontSize * factor, lineHeight = styled.lineHeight * factor)
}

/**
 * Typography for the player's settings. [displayScale] and [bodyScale] are percentages of font
 * size and line height for the display steps and the body steps; a custom body font also
 * replaces the mono face on fact lines, and a null font keeps the bundled face.
 */
fun argosyTypeSet(
    fonts: CustomFontFamilies,
    displayScale: Int = UNSCALED_PERCENT,
    bodyScale: Int = UNSCALED_PERCENT
): ArgosyTypeSet {
    fun display(style: TextStyle) = style.withSlot(fonts.display, displayScale)
    fun body(style: TextStyle) = style.withSlot(fonts.body, bodyScale)
    return ArgosyTypeSet(
        material = Typography(
            displayLarge = display(TypographyTokens.displayLarge),
            displayMedium = display(TypographyTokens.displayMedium),
            displaySmall = display(TypographyTokens.displaySmall),
            headlineLarge = display(TypographyTokens.headlineLarge),
            headlineMedium = display(TypographyTokens.headlineMedium),
            headlineSmall = display(TypographyTokens.headlineSmall),
            titleLarge = display(TypographyTokens.titleLarge),
            titleMedium = display(TypographyTokens.titleMedium),
            titleSmall = display(TypographyTokens.titleSmall),
            bodyLarge = body(TypographyTokens.bodyLarge),
            bodyMedium = body(TypographyTokens.bodyMedium),
            bodySmall = body(TypographyTokens.bodySmall),
            labelLarge = body(TypographyTokens.labelLarge),
            labelMedium = body(TypographyTokens.labelMedium),
            labelSmall = body(TypographyTokens.labelSmall)
        ),
        named = ArgosyType(
            hero = display(TypographyTokens.hero),
            screenTitle = display(TypographyTokens.screenTitle),
            sectionTitle = display(TypographyTokens.sectionTitle),
            row = body(TypographyTokens.row),
            body = body(TypographyTokens.body),
            fact = body(TypographyTokens.fact),
            caption = body(TypographyTokens.caption),
            groupHeader = body(TypographyTokens.groupHeader)
        )
    )
}

val LocalArgosyType = staticCompositionLocalOf { argosyTypeSet(CustomFontFamilies()).named }

@Composable
fun rememberArgosyTypeSet(
    fonts: CustomFontFamilies,
    displayScale: Int,
    bodyScale: Int
): ArgosyTypeSet = remember(fonts, displayScale, bodyScale) {
    argosyTypeSet(fonts, displayScale, bodyScale)
}

/**
 * MaterialTheme with [type] behind both `MaterialTheme.typography` and [LocalArgosyType]: the
 * single entry point for an Argosy theme root. The 16-bit look brings its own type.
 */
@Composable
fun ArgosyMaterialTheme(
    colorScheme: ColorScheme,
    type: ArgosyTypeSet,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current.density
    val families = if (PixelLook.isOn) rememberPixelFamilies() else null
    val shown = remember(type, density, families) { families?.let { pixelTypeSet(density, it) } ?: type }
    CompositionLocalProvider(LocalArgosyType provides shown.named) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = shown.material,
            content = content
        )
    }
}
