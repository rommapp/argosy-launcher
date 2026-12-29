package com.nendo.argosy.libretro.touch

import android.content.res.Configuration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize

/**
 * The [area] the controls of one orientation have in the game, and the [zoom] that fits it on the
 * screen. [zoom] is 1 on a screen held in that orientation.
 */
data class TouchStageFit(val area: DpSize, val zoom: Float)

/**
 * Fits the controls for [orientation] on a [screen] whose cutout and system bars take [insets] off
 * its width and height.
 */
fun fitTouchStage(screen: DpSize, insets: DpSize, orientation: Int): TouchStageFit {
    val upright = orientation == Configuration.ORIENTATION_PORTRAIT
    if (screenOrientation(screen) == orientation) {
        return TouchStageFit(controlsArea(screen, insets, upright), zoom = 1f)
    }
    val area = controlsArea(screen.turned(), insets.turned(), upright)
    val room = if (upright) {
        DpSize(screen.width * SIDE_STAGE_SHARE, screen.height - insets.height)
    } else {
        DpSize(screen.width - insets.width, screen.height * LOWER_STAGE_SHARE)
    }
    return TouchStageFit(area, minOf(1f, room.width / area.width, room.height / area.height))
}

fun screenOrientation(screen: DpSize): Int =
    if (screen.height > screen.width) Configuration.ORIENTATION_PORTRAIT else Configuration.ORIENTATION_LANDSCAPE

private const val SIDE_STAGE_SHARE = 0.6f
private const val LOWER_STAGE_SHARE = 0.5f

private fun DpSize.turned() = DpSize(height, width)

private fun controlsArea(screen: DpSize, insets: DpSize, upright: Boolean): DpSize {
    val height: Dp = if (upright) screen.height / 2 else screen.height
    return DpSize(screen.width - insets.width, height - insets.height)
}
