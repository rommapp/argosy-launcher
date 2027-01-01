package com.nendo.argosy.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class EntryMotionTest {

    private val last = DepthTracker(key = "theme", depth = 1)

    private fun motion(key: String, depth: Int, reduced: Boolean = false, pixelLook: Boolean = false) =
        entryMotion(last, key, depth, reduced, pixelLook)

    @Test
    fun `a page one level down comes from the end and one up from the start`() {
        assertEquals(EntryMotion.FromEnd, motion("colors", depth = 2))
        assertEquals(EntryMotion.FromStart, motion("root", depth = 0))
    }

    @Test
    fun `a page at the same level fades in`() {
        assertEquals(EntryMotion.Fade, motion("interface", depth = 1))
    }

    @Test
    fun `nothing slides across a framed window in the 16-bit look`() {
        for (depth in 0..2) assertEquals(EntryMotion.Fade, motion("other", depth, pixelLook = true))
    }

    @Test
    fun `the same page and reduced motion stay still`() {
        assertEquals(EntryMotion.None, motion("theme", depth = 1, pixelLook = true))
        assertEquals(EntryMotion.None, motion("colors", depth = 2, reduced = true))
    }
}
