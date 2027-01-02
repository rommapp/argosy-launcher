package com.nendo.argosy.ui.screens.audiobooks.retro

import com.nendo.argosy.ui.retro.PixelCoverSize
import com.nendo.argosy.ui.screens.music.retro.RetroShelfLayout

internal const val INFO_PAD = 12

private const val EDGE = 8
private const val GAP = 8
private const val WINDOWS_GAP = 4
private const val STACKED_BELOW = 440
private const val INFO_SHARE = 33
private const val PERCENT = 100
private const val THINNEST_INFO = 150
private const val WIDEST_INFO = 300
private const val PLAYER_HEIGHT = 78
private const val SHORT_INFO = 108
private const val TALL_INFO = 172
private const val TALL_FROM = 536
private const val TEXT_ROOM = 128
private const val STACKED_COVER_SHARE = 45

private val tallCovers = listOf(
    PixelCoverSize.BOOK_HUGE,
    PixelCoverSize.BOOK_TALL,
    PixelCoverSize.BOOK_MEDIUM,
    PixelCoverSize.BOOK_LARGE,
    PixelCoverSize.BOOK,
    PixelCoverSize.BOOK_SMALL,
    PixelCoverSize.BOOK_TINY
)
private val squareCovers = listOf(
    PixelCoverSize.SLEEVE_HUGE,
    PixelCoverSize.SLEEVE_LARGE,
    PixelCoverSize.SLEEVE,
    PixelCoverSize.SLEEVE_MEDIUM,
    PixelCoverSize.SLEEVE_SMALL
)

internal data class RetroBox(val x: Int, val y: Int, val width: Int, val height: Int)

internal class RetroBookLayout(width: Int, height: Int, square: Boolean) {
    private val margin = RetroShelfLayout.marginOf(width)
    private val room = width - 2 * margin
    private val bottom = height - EDGE
    val isStacked = width < STACKED_BELOW || height > width

    val info: RetroBox = if (isStacked) {
        RetroBox(margin, EDGE, room, if (height > TALL_FROM) TALL_INFO else SHORT_INFO)
    } else {
        RetroBox(margin, EDGE, (room * INFO_SHARE / PERCENT).coerceIn(THINNEST_INFO, WIDEST_INFO), bottom - EDGE)
    }

    private val side = if (isStacked) margin else info.x + info.width + GAP
    private val sideWidth = margin + room - side
    val player = RetroBox(side, if (isStacked) info.y + info.height + WINDOWS_GAP else EDGE, sideWidth, PLAYER_HEIGHT)
    private val chaptersTop = player.y + player.height + WINDOWS_GAP
    val chapters = RetroBox(side, chaptersTop, sideWidth, bottom - chaptersTop)

    val cover: PixelCoverSize = run {
        val covers = if (square) squareCovers else tallCovers
        val inner = info.width - 2 * INFO_PAD
        val widest = if (isStacked) inner * STACKED_COVER_SHARE / PERCENT else inner - PAGES_DEPTH
        val tallest = info.height - if (isStacked) 2 * INFO_PAD else TEXT_ROOM
        covers.firstOrNull { it.width <= widest && it.height <= tallest } ?: covers.last()
    }
    val coverLeft = if (isStacked) INFO_PAD else (info.width - cover.width - PAGES_DEPTH) / 2
    val textLeft = if (isStacked) INFO_PAD + cover.width + PAGES_DEPTH + GAP else INFO_PAD
    val textTop = if (isStacked) INFO_PAD - 2 else INFO_PAD + cover.height + GAP
    val textWidth = info.width - textLeft - INFO_PAD
}
