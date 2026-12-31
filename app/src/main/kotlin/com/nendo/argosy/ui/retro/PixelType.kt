package com.nendo.argosy.ui.retro

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.nendo.argosy.R
import com.nendo.argosy.ui.theme.ArgosyType
import com.nendo.argosy.ui.theme.ArgosyTypeSet
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.PixelLook
import kotlin.math.roundToInt

private const val BODY_STEPS_PER_UNIT = 1.35f
private const val TITLE_STEPS_PER_UNIT = 2f
private const val HERO_STEPS_PER_UNIT = 3.4f

private const val UI_EM = 11
private const val UI_LINE = 15
private const val HEADER_EM = 8
private const val HEADER_LINE = 12

/**
 * The two pixel families of the app's own type. With no [header], group headings look like body text.
 */
data class PixelFamilies(val ui: FontFamily, val header: FontFamily?)

@Composable
fun rememberPixelFamilies(): PixelFamilies {
    val ui = rememberPixelFamily(R.font.pixel_ui)
    val isChinese = chineseFormsOf(LocalConfiguration.current.locales[0]) != ChineseForms.NONE
    val header = if (isChinese) null else rememberPixelFamily(R.font.pixel_title)
    return remember(ui, header) { PixelFamilies(ui, header) }
}

private fun stepFor(density: Float, stepsPerUnit: Float): Int = (density * stepsPerUnit).roundToInt().coerceAtLeast(1)

/**
 * Device pixels per font pixel for body text on a canvas of [density] device pixels per unit.
 */
fun textStep(density: Float): Int = stepFor(density, BODY_STEPS_PER_UNIT)

/**
 * Device pixels per pixel of a frame, the grid the 16-bit Home is drawn on.
 */
fun frameStep(density: Float): Int = stepFor(density, TITLE_STEPS_PER_UNIT)

/**
 * The space over a tile's title: [normal], or in the 16-bit look what its taller line leaves.
 */
fun tileTitleTop(normal: Dp): Dp = if (PixelLook.isOn) Dimens.borderMedium else normal

/**
 * [size], or in the 16-bit look the nearest one at which the body font's pixels are whole.
 */
@Composable
fun sharpTextSize(size: TextUnit): TextUnit =
    if (PixelLook.isOn) nearestPixelSize(size, LocalDensity.current.density) else size

internal fun nearestPixelSize(size: TextUnit, density: Float): TextUnit {
    val step = (size.value * density / UI_EM).roundToInt().coerceAtLeast(1)
    return (UI_EM * step / density).sp
}

private fun pixelStyle(family: FontFamily, em: Int, line: Int, step: Int, density: Float) = TextStyle(
    fontFamily = family,
    fontWeight = FontWeight.Normal,
    fontSynthesis = FontSynthesis.None,
    fontSize = (em * step / density).sp,
    lineHeight = (line * step / density).sp
)

/**
 * The app's type scale in pixel fonts, on a canvas of [density] device pixels per unit. Every font
 * pixel is a whole number of device pixels, so the seven steps come down to three sizes.
 */
fun pixelTypeSet(density: Float, families: PixelFamilies): ArgosyTypeSet {
    fun ui(step: Int) = pixelStyle(families.ui, UI_EM, UI_LINE, step, density)
    val body = ui(textStep(density))
    val title = ui(stepFor(density, TITLE_STEPS_PER_UNIT))
    val hero = ui(stepFor(density, HERO_STEPS_PER_UNIT))
    return ArgosyTypeSet(
        material = Typography(
            displayLarge = hero,
            displayMedium = hero,
            displaySmall = hero,
            headlineLarge = title,
            headlineMedium = title,
            headlineSmall = title,
            titleLarge = title,
            titleMedium = body,
            titleSmall = body,
            bodyLarge = body,
            bodyMedium = body,
            bodySmall = body,
            labelLarge = body,
            labelMedium = body,
            labelSmall = body
        ),
        named = ArgosyType(
            hero = hero,
            screenTitle = title,
            sectionTitle = title,
            row = body,
            body = body,
            fact = body,
            caption = body,
            groupHeader = families.header
                ?.let { pixelStyle(it, HEADER_EM, HEADER_LINE, textStep(density), density) }
                ?: body
        )
    )
}
