package com.nendo.argosy.data.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Test

class TrophyBarTest {

    private fun bar(earned: Int, fresh: Int, total: Int) =
        TrophyBar.of(width = 400f, unit = 1f, part = earned.toFloat() / total, freshPart = fresh.toFloat() / total)

    @Test
    fun `the bar fills by the share earned and marks the share that is new`() {
        assertEquals(TrophyBar(filled = 200f, fresh = 100f), bar(earned = 50, fresh = 25, total = 100))
        assertEquals(TrophyBar(filled = 400f, fresh = 0f), bar(earned = 100, fresh = 0, total = 100))
    }

    @Test
    fun `an empty bar has no fill`() {
        assertEquals(TrophyBar(filled = 0f, fresh = 0f), bar(earned = 0, fresh = 0, total = 100))
    }

    @Test
    fun `a tiny share stays visible and the new part never starts before the bar`() {
        assertEquals(TrophyBar(filled = 6f, fresh = 0f), bar(earned = 1, fresh = 0, total = 400))
        assertEquals(TrophyBar(filled = 8f, fresh = 8f), bar(earned = 1, fresh = 1, total = 400))
    }
}
