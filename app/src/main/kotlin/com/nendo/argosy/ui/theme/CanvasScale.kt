package com.nendo.argosy.ui.theme

import com.nendo.argosy.data.preferences.UiScaleStep
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MM_PER_INCH = 25.4f

val UiScaleStep.canvasFactor: Float
    get() = when (this) {
        UiScaleStep.COMPACT -> ComponentDefaults.Canvas.compactScale
        UiScaleStep.DEFAULT -> ComponentDefaults.Canvas.defaultScale
        UiScaleStep.LARGE -> ComponentDefaults.Canvas.largeScale
        UiScaleStep.EXTRA_LARGE -> ComponentDefaults.Canvas.extraLargeScale
    }

/**
 * Pixels per canvas unit for a window of [widthPx] by [heightPx]: the shorter side spans the
 * reference canvas height, never below the physical floor for [ydpi]. Other steps scale from
 * [UiScaleStep.DEFAULT], and one past [largestUiScaleStep] draws at that step. A [ydpi] that is
 * not a usable reading is replaced by [densityDpi].
 */
fun canvasPxPerUnit(
    widthPx: Int,
    heightPx: Int,
    ydpi: Float,
    densityDpi: Int,
    step: UiScaleStep
): Float = stepPxPerUnit(
    widthPx,
    heightPx,
    ydpi,
    densityDpi,
    minOf(step, largestUiScaleStep(widthPx, heightPx, ydpi, densityDpi))
)

/**
 * The largest step that leaves both sides of a window their minimum canvas units.
 * [UiScaleStep.DEFAULT] is always allowed.
 */
fun largestUiScaleStep(widthPx: Int, heightPx: Int, ydpi: Float, densityDpi: Int): UiScaleStep =
    UiScaleStep.entries.last { step ->
        val pxPerUnit = stepPxPerUnit(widthPx, heightPx, ydpi, densityDpi, step)
        step <= UiScaleStep.DEFAULT || (
            minOf(widthPx, heightPx) / pxPerUnit >= ComponentDefaults.Canvas.minShorterSideUnits &&
                maxOf(widthPx, heightPx) / pxPerUnit >= ComponentDefaults.Canvas.minLongerSideUnits
            )
    }

private fun stepPxPerUnit(widthPx: Int, heightPx: Int, ydpi: Float, densityDpi: Int, step: UiScaleStep): Float {
    val shorterSidePx = minOf(widthPx, heightPx).coerceAtLeast(1)
    val base = shorterSidePx / ComponentDefaults.Canvas.referenceHeightUnits.toFloat()
    val floor = canvasFloorPxPerUnit(plausibleYdpi(ydpi, densityDpi))
    val computed = maxOf(base, floor)
    return maxOf(computed * step.canvasFactor, floor)
}

internal fun canvasFloorPxPerUnit(dpi: Float): Float =
    ComponentDefaults.Canvas.floorMm / MM_PER_INCH * dpi / ComponentDefaults.Canvas.captionUnits

internal fun plausibleYdpi(ydpi: Float, densityDpi: Int): Float {
    val fallback = densityDpi.coerceAtLeast(1).toFloat()
    if (ydpi.isNaN() || ydpi.isInfinite() || ydpi <= 0f) return fallback
    val ratio = ydpi / fallback
    val limit = ComponentDefaults.Canvas.ydpiPlausibleRatio
    return if (ratio > limit || ratio < 1f / limit) fallback else ydpi
}

/**
 * A length a Configuration reports in dp, restated in canvas units.
 *
 * [configDp] is a whole number of dp at [configDensity]. A length within one dp of
 * [windowPx] is taken as the whole window and restated from the exact pixel count.
 */
fun canvasUnitsFor(configDp: Int, configDensity: Float, windowPx: Int, pxPerUnit: Float): Int {
    val configPx = configDp * configDensity
    val px = if (abs(windowPx - configPx) < configDensity) windowPx.toFloat() else configPx
    return (px / pxPerUnit).roundToInt()
}
