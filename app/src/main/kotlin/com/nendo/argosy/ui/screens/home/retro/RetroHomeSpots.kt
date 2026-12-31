package com.nendo.argosy.ui.screens.home.retro

import com.nendo.argosy.ui.retro.PIXEL_GRID_HEIGHT
import com.nendo.argosy.ui.retro.RETRO_BOTTOM_BAR_HEIGHT
import com.nendo.argosy.ui.retro.RetroCardSize

private const val TITLE_TOP = 56
private const val CARDS_CENTER = 191
private const val LIST_TOP = 275
private const val HINTS_TOP = 306
private const val HEAD_LIFT = 72
private const val CARDS_LIFT = 65
private const val TITLE_ROOM = 58
private const val LIST_GAP = 8
private const val HINTS_BELOW_LIST = 31
private const val HINTS_ROOM = 17

/**
 * Where the parts of the 16-bit Home stand on a screen [height] grid pixels tall. [titleLift] and
 * [cardsLift] are how far an open drawer raises the title and the cards.
 */
data class RetroHomeSpots(val height: Int) {
    val size: RetroCardSize = RetroCardSize.on(height)
    private val isTall = size == RetroCardSize.TALL
    private val spare = height - PIXEL_GRID_HEIGHT
    private val drop = spare.coerceAtLeast(0) / 2
    private val squeeze = spare.coerceAtMost(0)
    private val tallHeight = TITLE_ROOM + size.height + LIST_GAP + HINTS_BELOW_LIST + HINTS_ROOM
    private val tallTop = (TITLE_TOP + height - RETRO_BOTTOM_BAR_HEIGHT - tallHeight) / 2

    val titleTop: Int = if (isTall) tallTop else TITLE_TOP + drop
    val cardsCenter: Int = if (isTall) tallTop + TITLE_ROOM + size.height / 2 else CARDS_CENTER + drop + squeeze / 2
    val listTop: Int = if (isTall) cardsCenter + size.height / 2 + LIST_GAP else LIST_TOP + drop + squeeze
    val hintsTop: Int = if (isTall) listTop + HINTS_BELOW_LIST else HINTS_TOP + drop + squeeze
    val titleLift: Int = if (isTall) 0 else HEAD_LIFT + drop
    val cardsLift: Int = if (isTall) 0 else CARDS_LIFT

    /**
     * Whether a preview moves the cards aside, which takes a screen with room beside them.
     */
    val movesAside: Boolean = !isTall
}
