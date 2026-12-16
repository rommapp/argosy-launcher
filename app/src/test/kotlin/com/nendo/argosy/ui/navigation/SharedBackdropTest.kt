package com.nendo.argosy.ui.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedBackdropTest {

    @Test
    fun `search draws the backdrop under the route the graph declares`() {
        assertTrue(drawsSharedBackdrop(Screen.Search.ROUTE_WITH_ARGS))
    }

    @Test
    fun `setup draws the backdrop`() {
        assertTrue(drawsSharedBackdrop(Screen.FirstRun.route))
    }

    @Test
    fun `home and settings draw their own`() {
        assertFalse(drawsSharedBackdrop(Screen.Home.route))
        assertFalse(drawsSharedBackdrop(Screen.Settings.route))
    }
}
