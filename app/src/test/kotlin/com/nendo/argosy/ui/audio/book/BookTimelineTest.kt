package com.nendo.argosy.ui.audio.book

import com.nendo.argosy.data.local.entity.AudiobookChapterEntity
import com.nendo.argosy.data.local.entity.AudiobookFileEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookTimelineTest {

    private fun file(index: Int, seconds: Double) =
        AudiobookFileEntity("s", "b", "$index", index, "audio/mpeg", seconds, 0.0, null)

    private fun chapter(index: Int, start: Double, end: Double) =
        AudiobookChapterEntity("s", "b", index, start, end, "Chapter $index")

    private val files = listOf(file(1, 120.0), file(2, 240.0), file(3, 360.0))

    @Test
    fun `a place in the book is a place in one of its files`() {
        val book = BookTimeline(files, emptyList())

        assertEquals(720.0, book.durationSeconds, 0.0)
        assertEquals(FilePosition(0, 0), book.locate(-5.0))
        assertEquals(FilePosition(0, 119_500), book.locate(119.5))
        assertEquals(FilePosition(1, 0), book.locate(120.0))
        assertEquals(FilePosition(2, 140_000), book.locate(500.0))
        assertEquals(FilePosition(2, 360_000), book.locate(9_000.0))
    }

    @Test
    fun `a place found in a file is the same place in the book`() {
        val book = BookTimeline(files, emptyList())

        listOf(0.0, 60.0, 120.0, 359.25, 360.0, 719.0).forEach { seconds ->
            assertEquals(seconds, book.secondsAt(book.locate(seconds)), 0.001)
        }
    }

    @Test
    fun `chapters run across files`() {
        val book = BookTimeline(files, listOf(chapter(1, 100.0, 400.0), chapter(0, 0.0, 100.0), chapter(2, 400.0, 720.0)))

        assertEquals(listOf("Chapter 0", "Chapter 1", "Chapter 2"), book.chapters.map { it.title })
        assertEquals(0, book.chapterAt(99.9)?.index)
        assertEquals(1, book.chapterAt(100.0)?.index)
        assertEquals(2, book.chapterAt(720.0)?.index)
    }

    @Test
    fun `a place in the book is a chapter and the time into it`() {
        val chapters = BookTimeline(files, listOf(chapter(0, 0.0, 100.0), chapter(1, 100.0, 400.0))).chapters

        assertEquals(ChapterPlace(0, 99_500), chapters.placeOf(99.5))
        assertEquals(ChapterPlace(1, 0), chapters.placeOf(100.0))
        assertEquals(ChapterPlace(1, 300_000), chapters.placeOf(700.0))
        assertEquals(ChapterPlace(0, 0), emptyList<BookChapter>().placeOf(50.0))
    }

    @Test
    fun `a book without chapters has one for each file, without a title`() {
        val book = BookTimeline(files, emptyList())

        assertEquals(listOf(0.0, 120.0, 360.0), book.chapters.map { it.startSeconds })
        assertNull(book.chapters.first().title)
        assertEquals(1, book.chapterAt(200.0)?.index)
    }
}
