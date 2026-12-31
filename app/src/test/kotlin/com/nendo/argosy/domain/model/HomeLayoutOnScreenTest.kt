package com.nendo.argosy.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeLayoutOnScreenTest {

    private val customGrid = CustomGridConfig(pageCount = 4, showEmptySlots = false)

    private fun chosen(kind: HomeLayoutKind) = HomeLayoutSettings(selected = kind, customGrid = customGrid)

    @Test
    fun `a small screen offers the two grids and a roomy one offers every layout`() {
        assertEquals(
            listOf(HomeLayoutKind.AUTO_GRID, HomeLayoutKind.CUSTOM_GRID),
            chosen(HomeLayoutKind.COLUMNS).onScreen(fitsEveryLayout = false).offeredKinds
        )
        assertEquals(HomeLayoutKind.entries, chosen(HomeLayoutKind.COLUMNS).onScreen(fitsEveryLayout = true).offeredKinds)
    }

    @Test
    fun `the carousel and columns give way to the auto grid on a small screen`() {
        listOf(HomeLayoutKind.CAROUSEL, HomeLayoutKind.COLUMNS).forEach { kind ->
            assertEquals(HomeLayoutKind.AUTO_GRID, chosen(kind).onScreen(fitsEveryLayout = false).selected)
        }
    }

    @Test
    fun `the 16-bit layout is only offered on a screen wider than it is tall`() {
        val upright = chosen(HomeLayoutKind.RETRO).onScreen(fitsEveryLayout = true, isLandscape = false)

        assertEquals(HomeLayoutKind.entries - HomeLayoutKind.RETRO, upright.offeredKinds)
        assertEquals(HomeLayoutKind.AUTO_GRID, upright.selected)
        assertEquals(HomeLayoutKind.RETRO, HomeLayoutSettings.fromJson(upright.toJson()).selected)
        assertEquals(chosen(HomeLayoutKind.RETRO), upright.onScreen(fitsEveryLayout = true, isLandscape = true))
    }

    @Test
    fun `turning the screen leaves every other layout in use`() {
        (HomeLayoutKind.entries - HomeLayoutKind.RETRO).forEach { kind ->
            assertEquals(kind, chosen(kind).onScreen(fitsEveryLayout = true, isLandscape = false).selected)
        }
    }

    @Test
    fun `a grid stays in use on a small screen`() {
        listOf(HomeLayoutKind.AUTO_GRID, HomeLayoutKind.CUSTOM_GRID).forEach { kind ->
            val shown = chosen(kind).onScreen(fitsEveryLayout = false)
            assertEquals(kind, shown.selected)
            assertNull(shown.keptChoice)
        }
    }

    @Test
    fun `the choice that gave way is what gets stored, with the saved grid untouched`() {
        HomeLayoutKind.entries.forEach { kind ->
            val stored = HomeLayoutSettings.fromJson(chosen(kind).onScreen(fitsEveryLayout = false).toJson())
            assertEquals(kind, stored.selected)
            assertEquals(customGrid, stored.customGrid)
        }
    }

    @Test
    fun `the choice comes back on a screen with room`() {
        HomeLayoutKind.entries.forEach { kind ->
            val back = chosen(kind).onScreen(fitsEveryLayout = false).onScreen(fitsEveryLayout = true)
            assertEquals(chosen(kind), back)
        }
    }

    @Test
    fun `changing another setting on a small screen keeps the choice`() {
        val edited = chosen(HomeLayoutKind.COLUMNS).onScreen(fitsEveryLayout = false).copy(boxArt3d = true)

        assertEquals(HomeLayoutKind.COLUMNS, HomeLayoutSettings.fromJson(edited.toJson()).selected)
    }

    @Test
    fun `picking another layout replaces the choice and picking the one in use keeps it`() {
        val small = chosen(HomeLayoutKind.COLUMNS).onScreen(fitsEveryLayout = false)

        val custom = HomeLayoutSettings.fromJson(small.choosing(HomeLayoutKind.CUSTOM_GRID).toJson())
        val same = HomeLayoutSettings.fromJson(small.choosing(HomeLayoutKind.AUTO_GRID).toJson())

        assertEquals(HomeLayoutKind.CUSTOM_GRID, custom.selected)
        assertEquals(HomeLayoutKind.COLUMNS, same.selected)
    }
}
