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
    fun `audiobooks follow whether a server is signed in`() {
        assertFalse(NavAvailability(hasAudiobooks = false).allows(Screen.Audiobooks.route))
        assertTrue(NavAvailability(hasAudiobooks = true).allows(Screen.Audiobooks.route))
    }

    @Test
    fun `social and check-in follow the social connection`() {
        listOf(Screen.Social.route, Screen.QuayPass.route).forEach { route ->
            assertFalse(route, NavAvailability(socialConnected = false).allows(route))
            assertTrue(route, NavAvailability(socialConnected = true).allows(route))
        }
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
            serverState = ServerState.NOT_CONFIGURED,
            hasAudiobooks = true
        )

        assertEquals(syncRoutes.map { NavRing.token(it) }.toSet(), NavRing.hiddenTokens(availability))
    }

    @Test
    fun `a page the player hid is not listed even when its feature is set up`() {
        val availability = NavAvailability(
            socialConnected = true,
            hasMusicSources = true,
            hiddenPages = setOf(NavRing.token(Screen.Music.route), NavRing.token(Screen.QuayPass.route))
        )

        assertFalse(availability.allows(Screen.Music.route))
        assertFalse(availability.allows(Screen.QuayPass.route))
        assertTrue(availability.allows(Screen.Social.route))
    }

    @Test
    fun `pages that can never be hidden stay listed when stored as hidden`() {
        val fixed = listOf(Screen.Home.route, Screen.Library.route, Screen.Apps.route, Screen.Settings.route)
        val availability = NavAvailability(hiddenPages = fixed.map { NavRing.token(it) }.toSet())

        fixed.forEach { assertTrue(it, availability.allows(it)) }
    }

    @Test
    fun `the shared page list drops hidden pages and keeps drawer order`() {
        val availability = NavAvailability(
            socialConnected = true,
            mediaSignedIn = true,
            hasMusicSources = true,
            serverState = ServerState.ONLINE,
            hiddenPages = setOf(NavRing.token(Screen.Music.route)),
            hasAudiobooks = true
        )

        assertEquals(NavRing.PAGES.filterNot { it.route == Screen.Music.route }, availability.pages())
    }

    @Test
    fun `hidden tokens include the pages the player hid`() {
        val availability = NavAvailability(
            socialConnected = true,
            mediaSignedIn = true,
            hasMusicSources = true,
            serverState = ServerState.ONLINE,
            hiddenPages = setOf(NavRing.token(Screen.Downloads.route)),
            hasAudiobooks = true
        )

        assertEquals(setOf(NavRing.token(Screen.Downloads.route)), NavRing.hiddenTokens(availability))
    }
}
