package com.nendo.argosy.ui.navigation

import com.nendo.argosy.data.remote.romm.ServerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavAvailabilityTest {

    private val syncRoutes = listOf(Screen.SyncMonitor.route, Screen.SaveSync.route)

    @Test
    fun `sync pages are hidden without a configured server`() {
        val availability = NavAvailability(serverState = ServerState.NOT_CONFIGURED)

        syncRoutes.forEach { assertFalse(it, availability.allows(it)) }
    }

    @Test
    fun `sync pages stay listed while the server is offline`() {
        val availability = NavAvailability(serverState = ServerState.CONFIGURED_OFFLINE)

        syncRoutes.forEach { assertTrue(it, availability.allows(it)) }
    }

    @Test
    fun `sync pages are listed while the server is online`() {
        val availability = NavAvailability(serverState = ServerState.ONLINE)

        syncRoutes.forEach { assertTrue(it, availability.allows(it)) }
    }

    @Test
    fun `media library follows the media sign-in`() {
        assertFalse(NavAvailability(mediaSignedIn = false).allows(Screen.MediaLibrary.route))
        assertTrue(NavAvailability(mediaSignedIn = true).allows(Screen.MediaLibrary.route))
    }

    @Test
    fun `music follows whether any music source is configured`() {
        assertFalse(NavAvailability(hasMusicSources = false).allows(Screen.Music.route))
        assertTrue(NavAvailability(hasMusicSources = true).allows(Screen.Music.route))
    }

    @Test
    fun `social follows the social connection`() {
        assertFalse(NavAvailability(socialConnected = false).allows(Screen.Social.route))
        assertTrue(NavAvailability(socialConnected = true).allows(Screen.Social.route))
    }

    @Test
    fun `pages with no condition are always listed`() {
        val availability = NavAvailability()

        listOf(Screen.Home.route, Screen.Library.route, Screen.Settings.route)
            .forEach { assertTrue(it, availability.allows(it)) }
    }

    @Test
    fun `hidden tokens are exactly the pages the availability refuses`() {
        val availability = NavAvailability(
            socialConnected = true,
            mediaSignedIn = true,
            hasMusicSources = true,
            serverState = ServerState.NOT_CONFIGURED
        )

        assertEquals(syncRoutes.map { NavRing.token(it) }.toSet(), NavRing.hiddenTokens(availability))
    }
}
