package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.model.OverlayGroupPlacement
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.ui.input.InputDispatcher

/**
 * The eight places an overlay group can stand, in the order Left and Right step through them. A
 * wall place stands the group against the side wall of its [corner]; the others float in it.
 */
enum class OverlayPlace(val corner: NoticeCorner, val floating: Boolean, @StringRes val labelRes: Int) {
    LEFT_WALL_TOP(NoticeCorner.TOP_START, floating = false, R.string.overlay_place_left_wall_top),
    TOP_LEFT(NoticeCorner.TOP_START, floating = true, R.string.overlay_place_top_left),
    TOP_RIGHT(NoticeCorner.TOP_END, floating = true, R.string.overlay_place_top_right),
    RIGHT_WALL_TOP(NoticeCorner.TOP_END, floating = false, R.string.overlay_place_right_wall_top),
    RIGHT_WALL_BOTTOM(NoticeCorner.BOTTOM_END, floating = false, R.string.overlay_place_right_wall_bottom),
    BOTTOM_RIGHT(NoticeCorner.BOTTOM_END, floating = true, R.string.overlay_place_bottom_right),
    BOTTOM_LEFT(NoticeCorner.BOTTOM_START, floating = true, R.string.overlay_place_bottom_left),
    LEFT_WALL_BOTTOM(NoticeCorner.BOTTOM_START, floating = false, R.string.overlay_place_left_wall_bottom);

    val onStartSide: Boolean get() = corner.isStart

    val onEndSide: Boolean get() = !onStartSide

    /**
     * The place [delta] steps away, wrapping past either end only where [wrapMode] allows.
     */
    fun step(delta: Int, wrapMode: MenuWrapMode): OverlayPlace =
        entries[InputDispatcher.computeWrappedIndex(ordinal, delta, entries.lastIndex, wrapMode)]

    companion object {
        fun of(placement: OverlayGroupPlacement): OverlayPlace =
            entries.first { it.corner == placement.corner && it.floating == placement.floating }

        /**
         * The place under a point of the screen, given as fractions of its width ([x], from the
         * physical left) and height ([y], from the top). A point within [wallBand] of a side edge
         * picks that side's wall place; any other point picks its quarter's floating place. With
         * [rtl] set the start corners are on the right.
         */
        fun at(x: Float, y: Float, wallBand: Float, rtl: Boolean): OverlayPlace {
            val left = x < 0.5f
            val top = y < 0.5f
            val wall = if (left) x <= wallBand else x >= 1f - wallBand
            val start = left != rtl
            return entries.first { it.corner.isTop == top && it.corner.isStart == start && it.floating != wall }
        }
    }
}

fun OverlayGroupPlacement.atPlace(place: OverlayPlace): OverlayGroupPlacement =
    atCorner(place.corner).copy(floating = place.floating)
