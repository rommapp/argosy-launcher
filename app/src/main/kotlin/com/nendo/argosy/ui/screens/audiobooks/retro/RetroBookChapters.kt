package com.nendo.argosy.ui.screens.audiobooks.retro

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.nendo.argosy.ui.audio.book.BookChapter
import com.nendo.argosy.ui.components.musicplayer.book.chapterTitle
import com.nendo.argosy.ui.components.nowplaying.formatPlaybackTime
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLine
import com.nendo.argosy.ui.retro.PixelSprite
import com.nendo.argosy.ui.retro.RetroAccent
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.SpriteInk
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.pixelSprite
import com.nendo.argosy.ui.retro.retroScrollbar
import com.nendo.argosy.ui.retro.retroWindow
import com.nendo.argosy.ui.screens.audiobooks.page.BookPageUi
import com.nendo.argosy.ui.screens.audiobooks.page.BookPageZone
import com.nendo.argosy.ui.screens.music.retro.BARS_WIDTH
import com.nendo.argosy.ui.screens.music.retro.dragsRows
import com.nendo.argosy.ui.screens.music.retro.firstRow
import com.nendo.argosy.ui.screens.music.retro.playingBars
import com.nendo.argosy.ui.screens.music.retro.rememberRecordTurn
import com.nendo.argosy.ui.screens.music.retro.retroTaps

private const val TOP = 7
private const val ROW = 19
private const val NUMBER_RIGHT = 32
private const val TITLE_LEFT = 40
private const val RIGHT_ROOM = 18
private const val BAR_RIGHT = 10
private const val ROW_LEFT = 7
private const val ROW_RIGHT = 13
private const val HAND_LEFT = -4
private const val TIME_GAP = 8
private const val MS_PER_SECOND = 1000

private class ChapterLine(val chapter: BookChapter, val number: PixelLine, val title: PixelLine, val time: PixelLine)

@Composable
internal fun RetroBookChapters(state: BookPageUi, onChapter: (Int) -> Unit, box: RetroBox) {
    val accent = LocalRetroAccent.current
    val chapters = state.chapters
    val onList = state.zone == BookPageZone.CHAPTERS
    val current = state.currentChapter?.index
    val focus = if (onList) state.chapterFocus else current ?: 0
    val shown = ((box.height - 2 * TOP) / ROW).coerceAtLeast(1)
    val furthest = (chapters.size - shown).coerceAtLeast(0)
    val resting = firstRow(focus, shown, chapters.size)
    var dragged by remember(focus, chapters, shown) { mutableIntStateOf(0) }
    val first = (resting + dragged).coerceIn(0, furthest)
    val rows = chapterRows(chapters.drop(first).take(shown), box.width - RIGHT_ROOM)
    val turn = rememberRecordTurn(active = state.playback?.isPlaying == true)
    Canvas(
        Modifier
            .retroWindow(box.x, box.y, box.width, box.height)
            .retroTaps { _, y -> rows.getOrNull((y - TOP).floorDiv(ROW))?.let { onChapter(it.chapter.index) } }
            .dragsRows(ROW) { delta -> dragged = (resting + dragged + delta).coerceIn(0, furthest) - resting }
    ) {
        rows.forEachIndexed { row, line ->
            val index = line.chapter.index
            val isFocused = onList && index == focus
            val isHeard = current?.let { index < it } ?: (state.book?.isFinished == true)
            val ink = when {
                isFocused -> RetroColors.white
                index == current -> accent.ink.good
                isHeard -> accent.quiet
                else -> accent.ink.text
            }
            val step = if (index == current) turn() else null
            chapterRow(line, TOP + row * ROW, box.width, ChapterLook(isFocused, step, ink), accent)
        }
        retroScrollbar(box.width - BAR_RIGHT, TOP, shown * ROW, first, shown, chapters.size, accent.block)
    }
}

@Composable
private fun chapterRows(chapters: List<BookChapter>, right: Int): List<ChapterLine> {
    val lines = LocalPixelLines.current
    val titles = chapters.map { chapterTitle(it) }
    return remember(lines, chapters, titles, right) {
        chapters.mapIndexed { row, chapter ->
            val time = lines.line(formatPlaybackTime((chapter.lengthSeconds * MS_PER_SECOND).toLong()), PixelFont.BODY)
            ChapterLine(
                chapter = chapter,
                number = lines.line((chapter.index + 1).toString(), PixelFont.LABEL),
                title = lines.fitting(titles[row], PixelFont.BODY, right - TITLE_LEFT - time.width - TIME_GAP),
                time = time
            )
        }
    }
}

private class ChapterLook(val isFocused: Boolean, val playingStep: Int?, val ink: Color)

private fun DrawScope.chapterRow(line: ChapterLine, y: Int, width: Int, look: ChapterLook, accent: RetroAccent) {
    if (look.isFocused) pixelRound(ROW_LEFT, y, width - ROW_LEFT - ROW_RIGHT, ROW - 1, 3, accent.button)
    val quiet = if (look.isFocused) RetroColors.white else accent.quiet
    if (look.playingStep != null) {
        playingBars(NUMBER_RIGHT - BARS_WIDTH, y + 4, look.playingStep, if (look.isFocused) RetroColors.good else look.ink)
    } else {
        line.number.drawShadowed(this, NUMBER_RIGHT - line.number.width, y + 5, quiet)
    }
    line.title.drawShadowed(this, TITLE_LEFT, y + 1, look.ink)
    line.time.drawShadowed(this, width - RIGHT_ROOM - line.time.width, y + 1, quiet)
    if (look.isFocused) pixelSprite(PixelSprite.HAND, HAND_LEFT, y + 4, SpriteInk(accent = accent.block))
}
