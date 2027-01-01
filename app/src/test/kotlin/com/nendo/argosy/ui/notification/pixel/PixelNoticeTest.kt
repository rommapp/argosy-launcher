package com.nendo.argosy.ui.notification.pixel

import com.nendo.argosy.domain.model.RetroNotices
import com.nendo.argosy.ui.notification.BarSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelNoticeTest {

    private fun filled(span: BarSpan, count: Int) = (0 until count).filter { span.fills(it, count) }

    @Test
    fun `a bar is whole blocks with a gap between them`() {
        assertEquals(0, blocksIn(0))
        assertEquals(1, blocksIn(4))
        assertEquals(20, blocksIn(99))
    }

    @Test
    fun `a bar loses its blocks one at a time from the end`() {
        assertEquals((0..9).toList(), filled(BarSpan(0f, 1f), 10))
        assertEquals((0..4).toList(), filled(BarSpan(0f, 0.5f), 10))
        assertTrue(filled(BarSpan(0f, 0f), 10).isEmpty())
        assertEquals(listOf(3, 4), filled(BarSpan(0.3f, 0.5f), 10))
    }

    @Test
    fun `art bars and words stay inside every look`() {
        for (style in RetroNotices.entries) {
            for (place in PixelNoticePlace.entries) {
                val shape = noticeShape(style, place)
                assertTrue(shape.artTop + shape.art < shape.height)
                assertTrue(shape.raisedTop + shape.raisedArt < shape.height)
                assertTrue(shape.barTop + shape.barHeight < shape.height)
                assertTrue(shape.wordsTop < shape.barTop)
            }
        }
    }

    @Test
    fun `a plate turns around at the other side of the screen`() {
        val right = noticeShape(RetroNotices.PLATE, PixelNoticePlace.RIGHT)
        val left = noticeShape(RetroNotices.PLATE, PixelNoticePlace.LEFT)

        assertEquals(right.start, left.end)
        assertEquals(right.end, left.start)
    }
}
