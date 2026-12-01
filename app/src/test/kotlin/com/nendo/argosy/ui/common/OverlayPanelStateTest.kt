package com.nendo.argosy.ui.common

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayPanelStateTest {

    private val owners = mutableListOf<Any>()

    private fun owner(): Any = Any().also { owners += it }

    @After
    fun releaseEveryOwner() {
        owners.forEach(OverlayPanelState::close)
    }

    @Test
    fun `an open panel holds its display until it closes`() {
        val panel = owner()
        OverlayPanelState.open(panel, 701)
        assertTrue(701 in OverlayPanelState.openDisplays.value)
        OverlayPanelState.close(panel)
        assertFalse(701 in OverlayPanelState.openDisplays.value)
    }

    @Test
    fun `a display stays held while any of its panels is open`() {
        val quickMenu = owner()
        val quickPanel = owner()
        OverlayPanelState.open(quickMenu, 702)
        OverlayPanelState.open(quickPanel, 702)
        OverlayPanelState.close(quickMenu)
        assertTrue(702 in OverlayPanelState.openDisplays.value)
        OverlayPanelState.close(quickPanel)
        assertFalse(702 in OverlayPanelState.openDisplays.value)
    }

    @Test
    fun `a panel on one display leaves the others free`() = runTest {
        val panel = owner()
        OverlayPanelState.open(panel, 703)
        assertTrue(OverlayPanelState.isOpenOn(703).first())
        assertFalse(OverlayPanelState.isOpenOn(704).first())
    }

    @Test
    fun `reopening an owner on another display moves its claim`() {
        val panel = owner()
        OverlayPanelState.open(panel, 705)
        OverlayPanelState.open(panel, 706)
        assertFalse(705 in OverlayPanelState.openDisplays.value)
        assertTrue(706 in OverlayPanelState.openDisplays.value)
    }

    @Test
    fun `closing an owner that holds nothing changes nothing`() {
        val panel = owner()
        OverlayPanelState.open(panel, 707)
        val before = OverlayPanelState.openDisplays.value
        OverlayPanelState.close(owner())
        assertEquals(before, OverlayPanelState.openDisplays.value)
    }
}
