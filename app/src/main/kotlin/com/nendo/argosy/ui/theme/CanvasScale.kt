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
 * Pixels per canvas unit for a window of [widthPx] by [heightPx].
 *
 * The shorter side spans the reference canvas height. The result never falls below the
 * physical floor, the scale at which the caption type step is the floor size in millimetres
 * on a display of [ydpi]. [UiScaleStep.DEFAULT] is the larger of the two, and the other steps
 * are measured from it. A [ydpi] that is not a usable reading is replaced by [densityDpi].
 */
fun canvasPxPerUnit(
    widthPx: Int,
    heightPx: Int,
    ydpi: Float,
    densityDpi: Int,
    step: UiScaleStep
): Float {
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
