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
    fun `a page nobody listed gets the backdrop`() {
        assertTrue(drawsSharedBackdrop("a_page_added_later"))
    }

    @Test
    fun `nothing is drawn before a page is known`() {
        assertFalse(drawsSharedBackdrop(null))
    }

    @Test
    fun `the media library, genres, post editor and doodle pages draw the backdrop`() {
        listOf(
            Screen.MediaLibrary.ROUTE_WITH_ARGS,
            Screen.VirtualBrowser.route,
            Screen.PostEditor.route,
            Screen.Doodle.route,
            Screen.AvatarDoodle.route
        ).forEach { assertTrue(it, drawsSharedBackdrop(it)) }
    }

    @Test
    fun `home, settings and the music pages draw their own`() {
        listOf(
            Screen.Home.route,
            Screen.Settings.route,
            Screen.Music.route,
            Screen.MusicStats.route,
            Screen.NowPlaying.route
        ).forEach { assertFalse(it, drawsSharedBackdrop(it)) }
    }

    @Test
    fun `pages covered by art or their own pattern have none under them`() {
        listOf(
            Screen.GameDetail.ROUTE_WITH_ARGS,
            Screen.MediaDetail.route,
            Screen.Audiobook.route,
            Screen.SaveTimeline.route,
            Screen.BuildingLibrary.route
        ).forEach { assertFalse(it, drawsSharedBackdrop(it)) }
    }
}
