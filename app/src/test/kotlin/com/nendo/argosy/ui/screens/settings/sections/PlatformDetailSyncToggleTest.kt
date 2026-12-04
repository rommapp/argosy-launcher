package com.nendo.argosy.ui.screens.settings.sections

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformDetailSyncToggleTest {

    private fun shown(serverRow: Boolean, serverConfigured: Boolean): Boolean =
        PlatformDetailItem.SyncToggle.visibleWhen(
            PlatformDetailVisibility(isServerRow = serverRow, serverConfigured = serverConfigured)
        )

    @Test
    fun `a local row keeps its library toggle with no server`() {
        assertTrue(shown(serverRow = false, serverConfigured = false))
    }

    @Test
    fun `a local row keeps its library toggle with a server`() {
        assertTrue(shown(serverRow = false, serverConfigured = true))
    }

    @Test
    fun `a server row shows its sync toggle while a server is configured`() {
        assertTrue(shown(serverRow = true, serverConfigured = true))
    }

    @Test
    fun `a server row hides its sync toggle with no server`() {
        assertFalse(shown(serverRow = true, serverConfigured = false))
    }
}
