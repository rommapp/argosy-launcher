package com.nendo.argosy.ui

import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.ui.navigation.NavAvailability
import com.nendo.argosy.ui.navigation.NavRing
import com.nendo.argosy.ui.navigation.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class DrawerHiddenPageFocusTest {

    private val everythingSetUp = NavAvailability(
        socialConnected = true,
        mediaSignedIn = true,
        hasMusicSources = true,
        serverState = ServerState.ONLINE
    )

    @Test
    fun `focus past a hidden page lands on the next listed page`() {
        val items = everythingSetUp.copy(hiddenPages = setOf(NavRing.token(Screen.Music.route))).pages()
        val mediaFocus = drawerFocusIndexOf(items, Screen.MediaLibrary.route)!!

        assertEquals(Screen.Downloads.route, drawerRouteAt(items, mediaFocus + 1))
    }

    @Test
    fun `a hidden page has no drawer focus index and no route maps to it`() {
        val items = everythingSetUp.copy(hiddenPages = setOf(NavRing.token(Screen.Music.route))).pages()

        assertNull(drawerFocusIndexOf(items, Screen.Music.route))
        assertFalse(
            (DRAWER_NAV_ITEM_OFFSET until items.size + DRAWER_NAV_ITEM_OFFSET)
                .any { drawerRouteAt(items, it) == Screen.Music.route }
        )
    }

    @Test
    fun `the last focus index still maps to settings with pages hidden`() {
        val hidden = listOf(Screen.Social.route, Screen.QuayPass.route, Screen.Music.route, Screen.Running.route)
        val items = everythingSetUp.copy(hiddenPages = hidden.map { NavRing.token(it) }.toSet()).pages()

        assertEquals(Screen.Settings.route, drawerRouteAt(items, items.size))
        assertNull(drawerRouteAt(items, items.size + DRAWER_NAV_ITEM_OFFSET))
    }
}
