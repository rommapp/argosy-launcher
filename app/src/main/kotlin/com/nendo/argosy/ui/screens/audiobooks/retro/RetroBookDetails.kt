package com.nendo.argosy.ui.screens.audiobooks.retro

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.audio.book.BookChapter
import com.nendo.argosy.ui.audio.book.chapterAt
import com.nendo.argosy.ui.common.groupedPluralResource
import com.nendo.argosy.ui.components.musicplayer.book.chapterTitle
import com.nendo.argosy.ui.components.nowplaying.formatPlaybackTime
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLine
import com.nendo.argosy.ui.retro.PixelMark
import com.nendo.argosy.ui.retro.pixelMark
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.retroGauge
import com.nendo.argosy.ui.retro.retroWindow
import com.nendo.argosy.ui.screens.audiobooks.BookTile
import com.nendo.argosy.ui.screens.audiobooks.BookUi
import com.nendo.argosy.ui.screens.audiobooks.components.bookLength
import com.nendo.argosy.ui.screens.audiobooks.components.bookState
import com.nendo.argosy.ui.screens.music.retro.RetroShelfLayout

private const val PAD = 13
private const val TOP = 8
private const val ROW = 16
private const val LIST_ROW = 18
private const val UPRIGHT_LIST_TOP = 104
private const val TEXT_SHARE = 48
private const val PERCENT = 100
private const val NUMBER_ROOM = 24
private const val TIME_GAP = 8
private const val MARK_GAP = 7
private const val MARK_DOWN = 5
private const val GAUGE_UP = 19
private const val RULE_ALPHA = 0.22f
private const val MS_PER_SECOND = 1000
private const val MOST_ROWS = 16

internal class BookListLine(val number: String?, val title: String, val value: String, val isCurrent: Boolean)

@Composable
private fun chapterLines(book: BookUi, chapters: List<BookChapter>, shown: Int): List<BookListLine> {
    val current = if (book.isStarted) chapters.chapterAt(book.positionSeconds)?.index else null
    val first = (current ?: 0).coerceIn(0, (chapters.size - shown).coerceAtLeast(0))
    return chapters.drop(first).take(shown).map { chapter ->
        BookListLine(
            number = (chapter.index + 1).toString(),
            title = chapterTitle(chapter),
            value = formatPlaybackTime((chapter.lengthSeconds * MS_PER_SECOND).toLong()),
            isCurrent = chapter.index == current
        )
    }
}

@Composable
private fun groupLines(books: List<BookUi>, shown: Int): List<BookListLine> =
    books.take(shown).map { BookListLine(number = null, title = it.title, value = bookState(it), isCurrent = false) }

@Composable
private fun tileText(tile: BookTile): List<String> = when (tile) {
    is BookTile.Book -> listOfNotNull(
        tile.book.title,
        tile.book.author,
        tile.book.narrator?.let { stringResource(R.string.book_page_narrator, it) },
        tile.book.serverName,
        bookState(tile.book)
    )
    is BookTile.Group -> listOf(
        tile.group.name,
        groupedPluralResource(R.plurals.books_count, tile.group.books.size, tile.group.books.size),
        bookLength(tile.group.durationSeconds)
    )
}

private class ListRow(val number: PixelLine?, val title: PixelLine, val value: PixelLine, val isCurrent: Boolean)

@Composable
internal fun RetroBookDetails(
    tile: BookTile,
    chapters: List<BookChapter>,
    layout: RetroShelfLayout,
    modifier: Modifier = Modifier
) {
    val lines = LocalPixelLines.current
    val accent = LocalRetroAccent.current
    val inner = layout.windowWidth - 2 * PAD
    val textWidth = if (layout.isUpright) inner else inner * TEXT_SHARE / PERCENT
    val rule = if (layout.isUpright) 0 else PAD + textWidth + PAD / 2
    val right = layout.windowWidth - PAD
    val listTop = if (layout.isUpright) UPRIGHT_LIST_TOP else TOP
    val shown = ((layout.windowHeight - listTop - TOP / 2) / LIST_ROW).coerceIn(0, MOST_ROWS)
    val text = tileText(tile)
    val entries = when (tile) {
        is BookTile.Book -> chapterLines(tile.book, chapters, shown)
        is BookTile.Group -> groupLines(tile.group.books, shown)
    }
    val numberRoom = if (tile is BookTile.Book) NUMBER_ROOM else 0
    val titleLeft = rule + numberRoom + PAD / 2
    val textRows = remember(lines, text, textWidth) { text.map { lines.fitting(it, PixelFont.BODY, textWidth) } }
    val rows = remember(lines, entries.map { Triple(it.title, it.value, it.isCurrent) }, right, titleLeft) {
        entries.map { entry ->
            val value = lines.line(entry.value, PixelFont.BODY)
            ListRow(
                number = entry.number?.let { lines.line(it, PixelFont.LABEL) },
                title = lines.fitting(entry.title, PixelFont.BODY, right - titleLeft - value.width - TIME_GAP),
                value = value,
                isCurrent = entry.isCurrent
            )
        }
    }
    val book = (tile as? BookTile.Book)?.book
    val textBottom = if (layout.isUpright) listTop - TOP else layout.windowHeight
    val gauge = book?.progressFraction?.takeIf { book.isStarted && textBottom - GAUGE_UP > TOP + (text.size - 1) * ROW }
    Canvas(modifier.retroWindow(layout.margin, layout.windowTop, layout.windowWidth, layout.windowHeight)) {
        val ink = accent.ink
        textRows.forEachIndexed { index, line ->
            val color = when (index) {
                0 -> ink.text
                textRows.lastIndex -> ink.signal
                else -> accent.quiet
            }
            line.drawShadowed(this, PAD, TOP - 1 + index * ROW, color)
        }
        if (book?.isOnDevice == true) {
            val stateRow = textRows.lastIndex
            pixelMark(
                PixelMark.DOWNLOAD,
                PAD + textRows[stateRow].width + MARK_GAP,
                TOP + MARK_DOWN + stateRow * ROW,
                ink.good
            )
        }
        if (gauge != null) retroGauge(PAD, textBottom - GAUGE_UP, textWidth - PAD, gauge, accent.blockLight, accent.block)
        val ruleInk = ink.text.copy(alpha = RULE_ALPHA)
        if (layout.isUpright) {
            pixelRect(PAD, listTop - TOP, inner, 1, ruleInk)
        } else {
            pixelRect(rule, TOP + 2, 1, layout.windowHeight - 2 * TOP - 4, ruleInk)
        }
        rows.forEachIndexed { index, row ->
            val top = listTop - 1 + index * LIST_ROW
            if (row.isCurrent) {
                pixelMark(PixelMark.PLAY, titleLeft - PAD / 2 - PixelMark.PLAY.width, top + 5, ink.signal)
            } else {
                row.number?.let { it.drawShadowed(this, titleLeft - PAD / 2 - it.width, top + 4, accent.quiet) }
            }
            row.title.drawShadowed(this, titleLeft, top, if (row.isCurrent) ink.signal else ink.text)
            row.value.drawShadowed(this, right - row.value.width, top, accent.quiet)
        }
    }
}
