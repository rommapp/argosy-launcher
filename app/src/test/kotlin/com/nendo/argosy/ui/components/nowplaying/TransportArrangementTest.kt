package com.nendo.argosy.ui.components.nowplaying

import org.junit.Assert.assertEquals
import org.junit.Test

class TransportArrangementTest {

    private val sevenButtons = 6 * 48 + 64
    private val floor = 8
    private val cap = 24

    @Test
    fun `seven buttons fit 400dp at the floor gap`() {
        assertEquals(floor, transportGapPx(400, sevenButtons, 7, floor, cap))
        assertEquals(400, sevenButtons + floor * 6)
    }

    @Test
    fun `the gap grows with the room between the floor and the cap`() {
        assertEquals(22, transportGapPx(488, sevenButtons, 7, floor, cap))
    }

    @Test
    fun `a wide row stops spreading at the cap`() {
        assertEquals(cap, transportGapPx(960, sevenButtons, 7, floor, cap))
    }

    @Test
    fun `a row too narrow for the floor still keeps the floor`() {
        assertEquals(floor, transportGapPx(300, sevenButtons, 7, floor, cap))
    }

    @Test
    fun `a single button has no gap`() {
        assertEquals(0, transportGapPx(400, 64, 1, floor, cap))
    }

    @Test
    fun `buttons keep full size when they fit at the floor gap`() {
        assertEquals(1f, transportScale(400f, sevenButtons.toFloat(), 7, floor.toFloat()), 0f)
        assertEquals(1f, transportScale(960f, sevenButtons.toFloat(), 7, floor.toFloat()), 0f)
    }

    @Test
    fun `buttons shrink so the row ends at the edge when it is too narrow`() {
        val scale = transportScale(300f, sevenButtons.toFloat(), 7, floor.toFloat())
        assertEquals(252f / sevenButtons, scale, 0.0001f)
        assertEquals(300f, sevenButtons * scale + floor * 6, 0.01f)
    }

    @Test
    fun `a row with no room left collapses to zero rather than a negative size`() {
        assertEquals(0f, transportScale(40f, sevenButtons.toFloat(), 7, floor.toFloat()), 0f)
    }
}
