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

    val onEndSide: Boolean get() = !corner.isStart

    /**
     * The place [delta] steps away, wrapping past either end only where [wrapMode] allows.
     */
    fun step(delta: Int, wrapMode: MenuWrapMode): OverlayPlace =
        entries[InputDispatcher.computeWrappedIndex(ordinal, delta, entries.lastIndex, wrapMode)]

    companion object {
        fun of(placement: OverlayGroupPlacement): OverlayPlace =
            entries.first { it.corner == placement.corner && it.floating == placement.floating }
    }
}

fun OverlayGroupPlacement.atPlace(place: OverlayPlace): OverlayGroupPlacement =
    atCorner(place.corner).copy(floating = place.floating)
