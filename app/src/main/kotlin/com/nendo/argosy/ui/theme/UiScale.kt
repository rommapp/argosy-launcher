package com.nendo.argosy.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

data class UiScaleConfig(
    val aspectRatioClass: AspectRatioClass = AspectRatioClass.STANDARD,
    val bottomReservedFraction: Float = 0f
)

enum class AspectRatioClass {
    ULTRA_WIDE,
    WIDE,
    STANDARD,
    TALL,
    ULTRA_TALL;

    val isWide: Boolean get() = this == WIDE || this == ULTRA_WIDE
}

fun aspectRatioClassOf(widthDp: Int, heightDp: Int): AspectRatioClass {
    val aspectRatio = widthDp.toFloat() / heightDp.coerceAtLeast(1).toFloat()
    return when {
        aspectRatio >= 2.0f -> AspectRatioClass.ULTRA_WIDE
        aspectRatio >= 1.6f -> AspectRatioClass.WIDE
        aspectRatio >= 0.5f -> AspectRatioClass.STANDARD
        aspectRatio >= 0.35f -> AspectRatioClass.TALL
        else -> AspectRatioClass.ULTRA_TALL
    }
}

val LocalUiScale = staticCompositionLocalOf { UiScaleConfig() }

/**
 * Whether a screen [heightUnits] tall, in canvas units, is too short for full page chrome.
 */
fun isShortHeight(heightUnits: Int): Boolean = heightUnits < ComponentDefaults.Canvas.shortHeightUnits

@Composable
@ReadOnlyComposable
fun isShortScreen(): Boolean = isShortHeight(LocalConfiguration.current.screenHeightDp)
