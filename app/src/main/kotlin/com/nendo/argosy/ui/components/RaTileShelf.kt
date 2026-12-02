package com.nendo.argosy.ui.components

import com.nendo.argosy.domain.model.RA_NEXT_LOCKED_CAP
import com.nendo.argosy.domain.model.RA_RECENT_UNLOCK_CAP
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * The layout a RetroAchievements tile draws, chosen by its span: one cell is [SMALL], one row deep
 * is [WIDE], one column across is [TALL], and two or more both ways is [LARGE].
 */
enum class RaTileSize { SMALL, WIDE, TALL, LARGE }

fun raTileSizeOf(rect: TileRect): RaTileSize = when {
    rect.rowSpan <= 1 && rect.columnSpan <= 1 -> RaTileSize.SMALL
    rect.rowSpan <= 1 -> RaTileSize.WIDE
    rect.columnSpan <= 1 -> RaTileSize.TALL
    else -> RaTileSize.LARGE
}

/**
 * How many badges the shelf holds at this size. An account shelf holds recent unlocks and has none
 * at [RaTileSize.SMALL]; a followed game's shelf holds its latest unlock and the locked ones after.
 */
fun RaTileSize.shelfCapacity(followsGame: Boolean): Int = if (followsGame) {
    when (this) {
        RaTileSize.SMALL -> ComponentDefaults.RaTile.gameShelfSmall
        RaTileSize.WIDE -> ComponentDefaults.RaTile.gameShelfWide
        RaTileSize.TALL -> ComponentDefaults.RaTile.gameShelfTall
        RaTileSize.LARGE -> 1 + RA_NEXT_LOCKED_CAP
    }
} else {
    when (this) {
        RaTileSize.SMALL -> 0
        RaTileSize.WIDE -> ComponentDefaults.RaTile.accountShelfWide
        RaTileSize.TALL -> ComponentDefaults.RaTile.accountShelfTall
        RaTileSize.LARGE -> RA_RECENT_UNLOCK_CAP
    }
}

/**
 * The badges a shelf shows out of [entryCount] browse entries, which is also how far an engaged
 * tile's cursor can walk.
 */
fun raShelfCount(size: RaTileSize, followsGame: Boolean, entryCount: Int): Int =
    minOf(entryCount, size.shelfCapacity(followsGame)).coerceAtLeast(0)

fun raProgressUsesRail(total: Int): Boolean = total in 1..ComponentDefaults.RaTile.railMaxSegments
