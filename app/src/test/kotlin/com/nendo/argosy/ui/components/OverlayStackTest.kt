package com.nendo.argosy.ui.components

import com.nendo.argosy.ui.theme.LOWEST_OVERLAY_DEPTH
import com.nendo.argosy.ui.theme.isStackedOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayStackTest {

    @Test
    fun `the first overlay opens at the lowest depth and is not stacked`() {
        val stack = OverlayStack()

        assertEquals(LOWEST_OVERLAY_DEPTH, stack.nextDepth())
        assertFalse(isStackedOverlay(stack.nextDepth()))
    }

    @Test
    fun `each overlay opened over another is one deeper`() {
        val stack = OverlayStack()
        val drawer = Any()
        val picker = Any()

        stack.enter(drawer, stack.nextDepth())
        val pickerDepth = stack.nextDepth()
        stack.enter(picker, pickerDepth)

        assertEquals(LOWEST_OVERLAY_DEPTH + 1, pickerDepth)
        assertTrue(isStackedOverlay(pickerDepth))
        assertEquals(LOWEST_OVERLAY_DEPTH + 2, stack.nextDepth())
    }

    @Test
    fun `closing the upper overlay returns the next one to the depth it had`() {
        val stack = OverlayStack()
        val drawer = Any()
        val picker = Any()
        stack.enter(drawer, stack.nextDepth())
        stack.enter(picker, stack.nextDepth())

        stack.leave(picker)

        assertEquals(LOWEST_OVERLAY_DEPTH + 1, stack.nextDepth())
    }

    @Test
    fun `an overlay opened after the lower one closed still lands above the one left`() {
        val stack = OverlayStack()
        val drawer = Any()
        val modal = Any()
        stack.enter(drawer, stack.nextDepth())
        stack.enter(modal, stack.nextDepth())

        stack.leave(drawer)

        assertEquals(LOWEST_OVERLAY_DEPTH + 2, stack.nextDepth())
    }

    @Test
    fun `an empty stack starts over at the lowest depth`() {
        val stack = OverlayStack()
        val drawer = Any()
        stack.enter(drawer, stack.nextDepth())

        stack.leave(drawer)
        stack.leave(drawer)

        assertEquals(LOWEST_OVERLAY_DEPTH, stack.nextDepth())
    }

    @Test
    fun `the quick panel header gives up network, then the battery percentage, then the battery`() {
        val all = StatusBarItems(clock = true, battery = true, network = true, compact = false)

        val steps = quickHeaderStatusWidestFirst(all)

        assertEquals(
            listOf(
                all,
                all.copy(network = false),
                all.copy(network = false, compact = true),
                all.copy(network = false, compact = true, battery = false)
            ),
            steps
        )
    }

    @Test
    fun `header steps that change nothing are not tried twice`() {
        val clockOnly = StatusBarItems(clock = true, battery = false, network = false, compact = true)

        assertEquals(listOf(clockOnly), quickHeaderStatusWidestFirst(clockOnly))
    }
}
