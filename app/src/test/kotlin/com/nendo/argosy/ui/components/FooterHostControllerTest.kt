package com.nendo.argosy.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FooterHostControllerTest {

    private fun entry(vararg buttons: InputButton, forced: Boolean = false) = FooterEntry(
        hints = buttons.map { FooterHintItem(it, it.name) },
        onHintClick = null,
        forced = forced
    )

    private fun FooterHostController.push(entry: FooterEntry): Long = allocateId().also { set(it, entry) }

    @Test
    fun `the most recently registered entry is the one drawn`() {
        val controller = FooterHostController()
        controller.push(entry(InputButton.Y))
        val overlay = entry(InputButton.B)
        val overlayId = controller.push(overlay)

        assertEquals(overlay, controller.top)
        assertFalse(controller.showsClusters)

        controller.remove(overlayId)
        assertTrue(controller.showsClusters)
    }

    @Test
    fun `clusters show only for a hint the rules allow`() {
        val controller = FooterHostController()
        assertFalse(controller.showsClusters)

        val screen = controller.push(entry(InputButton.Y))
        assertTrue(controller.showsClusters)

        controller.set(screen, entry(InputButton.A, InputButton.B, InputButton.DPAD, InputButton.LB, InputButton.RT))
        assertFalse(controller.showsClusters)

        controller.set(screen, entry())
        assertFalse(controller.showsClusters)

        controller.set(screen, entry(forced = true))
        assertFalse(controller.showsClusters)

        controller.set(screen, entry(InputButton.A, forced = true))
        assertTrue(controller.showsClusters)

        controller.set(screen, entry(InputButton.LB, InputButton.RT, forced = true))
        assertFalse(controller.showsClusters)

        controller.remove(screen)
        assertFalse(controller.showsClusters)
    }

    @Test
    fun `leading or trailing content keeps the corner in use without a hint`() {
        val controller = FooterHostController()
        controller.push(FooterEntry(hints = emptyList(), onHintClick = null, trailingContent = {}))

        assertTrue(controller.showsClusters)
    }
}
