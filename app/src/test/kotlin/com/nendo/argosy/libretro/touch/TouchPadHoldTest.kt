package com.nendo.argosy.libretro.touch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchPadHoldTest {

    private val sent = mutableListOf<Pair<Float, Float>>()
    private val hold = TouchPadHold { x, y -> sent += x to y }

    @Test
    fun `letting go of a held direction sends the middle once`() {
        hold.move(1f, 0f)
        hold.move(1f, 0f)
        hold.release()
        hold.release()
        assertEquals(listOf(1f to 0f, 0f to 0f), sent)
    }

    @Test
    fun `letting go of nothing sends nothing`() {
        hold.release()
        assertTrue(sent.isEmpty())
    }
}
