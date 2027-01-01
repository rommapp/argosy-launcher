package com.nendo.argosy.ui.components.musicplayer.book

import com.nendo.argosy.ui.audio.book.BookChapter
import com.nendo.argosy.ui.audio.book.BookPlaybackState
import com.nendo.argosy.ui.audio.book.SleepTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickBooksUiTest {

    private val chapters = (0..3).map { BookChapter(it, "Chapter $it", it * 100.0, it * 100.0 + 100.0) }

    private fun ui(isInGame: Boolean = false, chapters: List<BookChapter> = this.chapters) = QuickBooksUi(
        book = BookPlaybackState("s", "b", "Book", null, null, 400.0, chapters, chapterIndex = 2, isInGame = isInGame)
    )

    private fun QuickBooksUi.stepDown(times: Int): QuickBooksUi = (1..times).fold(this) { ui, _ -> ui.afterRowStep(1) }

    @Test
    fun `the game volume row is there only in a game`() {
        assertEquals(QuickBookRow.BOOKS, ui().stepDown(3).row)
        assertEquals(QuickBookRow.GAME_VOLUME, ui(isInGame = true).stepDown(3).row)
    }

    @Test
    fun `stepping down reaches the chapters at the one playing and back up again`() {
        val atChapters = ui().stepDown(5)

        assertEquals(QuickBookRow.CHAPTERS, atChapters.row)
        assertEquals(2, atChapters.chapterFocus)
        assertEquals(3, atChapters.stepDown(5).chapterFocus)
        assertEquals(QuickBookRow.MUSIC, (1..3).fold(atChapters) { ui, _ -> ui.afterRowStep(-1) }.row)
    }

    @Test
    fun `a book without chapters ends at the music row`() {
        assertEquals(QuickBookRow.MUSIC, ui(chapters = emptyList()).stepDown(9).row)
    }

    @Test
    fun `sleep timers step in order and wrap`() {
        assertEquals(SleepTimer.Countdown(900), null.stepped(1))
        assertEquals(SleepTimer.EndOfChapter, null.stepped(-1))
        assertNull(SleepTimer.EndOfChapter.stepped(1))
    }

    @Test
    fun `a running countdown steps from the time it was set to`() {
        assertEquals(SleepTimer.Countdown(2700), SleepTimer.Countdown(1790).stepped(1))
        assertEquals(SleepTimer.Countdown(900), SleepTimer.Countdown(1790).stepped(-1))
    }
}
