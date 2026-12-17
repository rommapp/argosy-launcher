package com.nendo.argosy.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavRingHiddenPagesTest {

    private val home = NavRing.token(Screen.Home.route)
    private val library = NavRing.token(Screen.Library.route)
    private val apps = NavRing.token(Screen.Apps.route)
    private val settings = NavRing.token(Screen.Settings.route)
    private val music = NavRing.token(Screen.Music.route)
    private val checkIn = NavRing.token(Screen.QuayPass.route)

    @Test
    fun `home library apps and settings can never be hidden`() {
        listOf(home, library, apps, settings).forEach { assertFalse(it, NavRing.isHideable(it)) }
    }

    @Test
    fun `every other drawer page can be hidden`() {
        val fixed = setOf(home, library, apps, settings)

        NavRing.PAGES.map { NavRing.token(it.route) }
            .filterNot { it in fixed }
            .forEach { assertTrue(it, NavRing.isHideable(it)) }
    }

    @Test
    fun `a stored set drops unknown tokens and pages that can never be hidden`() {
        val resolved = NavRing.resolveHiddenPages(listOf(music, "retired_page", home, settings, checkIn))

        assertEquals(setOf(music, checkIn), resolved)
    }

    @Test
    fun `a missing stored set hides nothing`() {
        assertEquals(emptySet<String>(), NavRing.resolveHiddenPages(null))
    }

    @Test
    fun `toggling a hideable page hides it and toggling again shows it`() {
        val hidden = NavRing.toggleHidden(emptySet(), music)

        assertEquals(setOf(music), hidden)
        assertEquals(emptySet<String>(), NavRing.toggleHidden(hidden, music))
    }

    @Test
    fun `toggling a page that can never be hidden changes nothing`() {
        val hidden = setOf(music)

        assertEquals(hidden, NavRing.toggleHidden(hidden, settings))
        assertEquals(hidden, NavRing.toggleHidden(hidden, home))
    }
}
