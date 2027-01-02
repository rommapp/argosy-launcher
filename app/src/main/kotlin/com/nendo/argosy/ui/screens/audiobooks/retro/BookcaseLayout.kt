package com.nendo.argosy.ui.screens.audiobooks.retro

import com.nendo.argosy.ui.retro.PixelCoverSize
import com.nendo.argosy.ui.screens.audiobooks.BookTile
import com.nendo.argosy.ui.screens.audiobooks.BookUi
import com.nendo.argosy.ui.screens.music.retro.RetroShelfLayout
import com.nendo.argosy.ui.screens.music.retro.ShelfSize

internal const val PAGES_DEPTH = 5
internal const val MOST_IN_STACK = 3

private const val FRONT_GAP = 14
private const val COVERS_GAP = 14
private const val GROUPS_GAP = 8
private const val STACK_ACROSS = 9
private const val THINNEST_SPINE = 23
private const val THICKEST_SPINE = 41
private const val SPINE_PER_HOUR = 0.85
private const val HUGE_SPINE = 1.4f
private const val SHORTEST_SPINE = 74
private const val SPINE_HEIGHTS = 17
private const val PERCENT = 100
private const val SECONDS_PER_HOUR = 3600
private val ARTICLES = setOf("The", "A", "An")

internal class BookCovers(val front: PixelCoverSize, val resting: PixelCoverSize) {
    companion object {
        fun of(size: ShelfSize, square: Boolean): BookCovers = when {
            square -> BookCovers(size.out, size.resting)
            size == ShelfSize.SMALL -> BookCovers(PixelCoverSize.BOOK, PixelCoverSize.BOOK_TINY)
            size == ShelfSize.LARGE -> BookCovers(PixelCoverSize.BOOK_LARGE, PixelCoverSize.BOOK_SMALL)
            else -> BookCovers(PixelCoverSize.BOOK_HUGE, PixelCoverSize.BOOK_MEDIUM)
        }
    }
}

internal data class ShelfStand(val index: Int, val left: Int, val width: Int) {
    fun holds(x: Int): Boolean = x in left until left + width
}

internal class BookcaseLayout(val shelf: RetroShelfLayout, square: Boolean) {
    val covers = BookCovers.of(shelf.size, square)
    val frontLeft = (shelf.width - covers.front.width) / 2
    val frontTop = shelf.plankTop - covers.front.height
    private val spineScale = if (shelf.size == ShelfSize.HUGE) HUGE_SPINE else 1f

    fun spineWidth(book: BookUi): Int {
        val hours = book.durationSeconds / SECONDS_PER_HOUR
        val width = (THINNEST_SPINE + hours * SPINE_PER_HOUR).toInt().coerceIn(THINNEST_SPINE, THICKEST_SPINE)
        return (width * spineScale).toInt()
    }

    fun spineHeight(book: BookUi): Int =
        covers.front.height * (SHORTEST_SPINE + book.title.hashCode().mod(SPINE_HEIGHTS)) / PERCENT

    fun stackOffset(behind: Int): Int = behind * STACK_ACROSS

    private fun widthOf(tile: BookTile, showsCovers: Boolean): Int = when (tile) {
        is BookTile.Book -> if (showsCovers) covers.resting.width + COVERS_GAP else spineWidth(tile.book) + 1
        is BookTile.Group -> tile.group.books.take(MOST_IN_STACK).sumOf { spineWidth(it) + 1 } + GROUPS_GAP
    }

    fun beside(tiles: List<BookTile>, focus: Int, showsCovers: Boolean): List<ShelfStand> {
        val stacked = (tiles.getOrNull(focus) as? BookTile.Group)?.group?.books?.size ?: 1
        val stack = stackOffset(minOf(stacked, MOST_IN_STACK) - 1)
        val stands = mutableListOf<ShelfStand>()
        var right = frontLeft + covers.front.width + PAGES_DEPTH + FRONT_GAP + stack
        for (index in focus + 1..tiles.lastIndex) {
            if (right >= shelf.width) break
            val width = widthOf(tiles[index], showsCovers)
            stands += ShelfStand(index, right, width)
            right += width
        }
        var left = frontLeft - FRONT_GAP
        for (index in focus - 1 downTo 0) {
            if (left <= 0) break
            val width = widthOf(tiles[index], showsCovers)
            left -= width
            stands += ShelfStand(index, left, width)
        }
        return stands
    }
}

internal fun spineTitle(book: BookUi): String {
    val end = book.sortTitle.substringAfterLast(", ", "")
    if (end in ARTICLES) return book.sortTitle.substringBeforeLast(", ")
    val start = book.title.substringBefore(' ')
    return if (start in ARTICLES) book.title.substringAfter(' ') else book.title
}
