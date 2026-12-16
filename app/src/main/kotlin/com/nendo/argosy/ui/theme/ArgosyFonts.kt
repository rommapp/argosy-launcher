package com.nendo.argosy.ui.theme

import androidx.annotation.FontRes
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.nendo.argosy.R

private const val WEIGHT_STEP = 100
private const val SANS_MIN_WEIGHT = 100
private const val SANS_MAX_WEIGHT = 900
private const val MONO_MIN_WEIGHT = 100
private const val MONO_MAX_WEIGHT = 700

/**
 * The two bundled faces. [Sans] is Hanken Grotesk, for names, titles, labels and body.
 * [Mono] is Victor Mono, for fact lines. Both are defaults that a player's custom fonts replace.
 */
object ArgosyFonts {
    val Sans: FontFamily = variableFamily(
        upright = R.font.hanken_grotesk,
        italic = R.font.hanken_grotesk_italic,
        weights = SANS_MIN_WEIGHT..SANS_MAX_WEIGHT step WEIGHT_STEP
    )

    val Mono: FontFamily = variableFamily(
        upright = R.font.victor_mono,
        italic = R.font.victor_mono_italic,
        weights = MONO_MIN_WEIGHT..MONO_MAX_WEIGHT step WEIGHT_STEP
    )
}

private fun variableFamily(
    @FontRes upright: Int,
    @FontRes italic: Int,
    weights: IntProgression
): FontFamily = FontFamily(
    weights.flatMap { weight ->
        listOf(
            variableFont(upright, weight, FontStyle.Normal),
            variableFont(italic, weight, FontStyle.Italic)
        )
    }
)

@OptIn(ExperimentalTextApi::class)
private fun variableFont(@FontRes resId: Int, weight: Int, style: FontStyle): Font = Font(
    resId = resId,
    weight = FontWeight(weight),
    style = style,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight))
)
