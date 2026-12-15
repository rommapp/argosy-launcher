package com.nendo.argosy.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import com.nendo.argosy.ui.theme.Dimens

val OverlayReadout.icon: ImageVector
    get() = when (this) {
        OverlayReadout.BATTERY -> Icons.Default.BatteryFull
        OverlayReadout.CLOCK -> Icons.Default.Schedule
        OverlayReadout.SESSION_TIME -> Icons.Default.Timer
        OverlayReadout.FPS -> Icons.Default.Speed
        OverlayReadout.LAST_SAVE -> Icons.Default.Save
        OverlayReadout.CPU_GPU -> Icons.Default.Memory
        OverlayReadout.FRAME_PACING -> Icons.Default.BarChart
    }

private const val VIEWPORT = 24f
private const val SCREEN_LEFT = 3f
private const val SCREEN_TOP = 5f
private const val SCREEN_RIGHT = 21f
private const val SCREEN_BOTTOM = 19f
private const val SCREEN_STROKE = 1.6f
private const val DOT_INSET = 5f
private const val DOT_RADIUS = 3f
private const val BAR_WIDTH = 4f
private const val BAR_INSET = 1.5f
private const val BAR_LENGTH = 7f

private val placeGlyphs: Map<OverlayPlace, ImageVector> by lazy {
    OverlayPlace.entries.associateWith(::buildPlaceGlyph)
}

/**
 * An outline of the screen marking [OverlayPlace]: a dot in the corner for a floating place, a bar
 * against the side wall for a wall place. Mirrors in right-to-left layouts.
 */
val OverlayPlace.glyph: ImageVector get() = placeGlyphs.getValue(this)

private fun buildPlaceGlyph(place: OverlayPlace): ImageVector {
    val start = place.corner.isStart
    val top = place.corner.isTop
    return ImageVector.Builder(
        name = "OverlayPlace.${place.name}",
        defaultWidth = Dimens.iconMd,
        defaultHeight = Dimens.iconMd,
        viewportWidth = VIEWPORT,
        viewportHeight = VIEWPORT,
        autoMirror = true
    ).apply {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = SCREEN_STROKE) {
            moveTo(SCREEN_LEFT, SCREEN_TOP)
            lineTo(SCREEN_RIGHT, SCREEN_TOP)
            lineTo(SCREEN_RIGHT, SCREEN_BOTTOM)
            lineTo(SCREEN_LEFT, SCREEN_BOTTOM)
            close()
        }
        path(fill = SolidColor(Color.Black)) {
            if (place.floating) {
                dot(
                    x = if (start) SCREEN_LEFT + DOT_INSET else SCREEN_RIGHT - DOT_INSET,
                    y = if (top) SCREEN_TOP + DOT_INSET else SCREEN_BOTTOM - DOT_INSET
                )
            } else {
                bar(
                    left = if (start) SCREEN_LEFT else SCREEN_RIGHT - BAR_WIDTH,
                    top = if (top) SCREEN_TOP + BAR_INSET else SCREEN_BOTTOM - BAR_INSET - BAR_LENGTH
                )
            }
        }
    }.build()
}

private fun PathBuilder.dot(x: Float, y: Float) {
    moveTo(x - DOT_RADIUS, y)
    arcTo(DOT_RADIUS, DOT_RADIUS, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = x + DOT_RADIUS, y1 = y)
    arcTo(DOT_RADIUS, DOT_RADIUS, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = x - DOT_RADIUS, y1 = y)
    close()
}

private fun PathBuilder.bar(left: Float, top: Float) {
    moveTo(left, top)
    lineTo(left + BAR_WIDTH, top)
    lineTo(left + BAR_WIDTH, top + BAR_LENGTH)
    lineTo(left, top + BAR_LENGTH)
    close()
}
