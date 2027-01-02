package com.nendo.argosy.ui.screens.audiobooks.page

import com.nendo.argosy.ui.audio.book.BookChapter
import com.nendo.argosy.ui.audio.book.BookPlaybackState
import com.nendo.argosy.ui.screens.audiobooks.book
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookPageUiTest {

    private val chapters = List(3) { BookChapter(it, "Chapter $it", it * 100.0, (it + 1) * 100.0) }
    private val playing = BookPlaybackState("s", "Ash", "Ash", null, null, 300.0, chapters, chapterIndex = 2)

    private fun page(position: Double = 0.0, isFinished: Boolean = false, playback: BookPlaybackState? = null) =
        BookPageUi(book = book("Ash", position = position, isFinished = isFinished), chapters = chapters, playback = playback)

    @Test
    fun `the page has player buttons only while the player holds its book`() {
        assertEquals(listOf(BookControl.PLAY_PAUSE, BookControl.OPTIONS), page().controls)
        assertEquals(BookControl.entries, page(playback = playing).controls)
    }

    @Test
    fun `focus goes back to play when the player lets go of the book`() {
        val onSpeed = page(playback = playing).copy(control = BookControl.SPEED, picker = BookPagePicker.SPEED)
        val closed = onSpeed.copy(playback = null).settled()

        assertEquals(BookControl.PLAY_PAUSE, closed.control)
        assertNull(closed.picker)
    }

    @Test
    fun `down lands on the chapter the book is on and up from the first goes to the buttons`() {
        assertEquals(1, page(position = 150.0).movedDown(1)?.chapterFocus)
        assertEquals(2, page(playback = playing).movedDown(1)?.chapterFocus)
        val first = page().movedDown(1)!!

        assertEquals(0, first.chapterFocus)
        assertEquals(BookPageZone.CONTROLS, first.movedDown(-1)?.zone)
        assertNull(first.copy(chapterFocus = 2).movedDown(1))
    }

    @Test
    fun `options fit what has been heard`() {
        assertEquals(listOf(BookOption.MARK_FINISHED), page().options)
        assertEquals(
            listOf(BookOption.START_OVER, BookOption.MARK_FINISHED, BookOption.REMOVE_FROM_LISTENING),
            page(position = 50.0).options
        )
        assertEquals(listOf(BookOption.MARK_NOT_FINISHED), page(isFinished = true).options)
        assertEquals(listOf(BookOption.START_OVER, BookOption.MARK_FINISHED), page(50.0, playback = playing).options)
    }

    @Test
    fun `every speed has its place`() {
        assertEquals(0.5f, BOOK_SPEEDS.first(), 0.001f)
        assertEquals(3f, BOOK_SPEEDS.last(), 0.001f)
        BOOK_SPEEDS.forEachIndexed { index, speed -> assertEquals(index, speedPlace(speed)) }
    }
}
