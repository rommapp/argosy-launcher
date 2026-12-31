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
        assertEquals(
            HomeLayoutKind.entries - HomeLayoutKind.RETRO,
            chosen(HomeLayoutKind.COLUMNS).onScreen(fitsEveryLayout = true).offeredKinds
        )
    }

    @Test
    fun `the carousel and columns give way to the auto grid on a small screen`() {
        listOf(HomeLayoutKind.CAROUSEL, HomeLayoutKind.COLUMNS).forEach { kind ->
            assertEquals(HomeLayoutKind.AUTO_GRID, chosen(kind).onScreen(fitsEveryLayout = false).selected)
        }
    }

    @Test
    fun `Classic is only offered on a roomy screen wider than it is tall`() {
        val columns = chosen(HomeLayoutKind.COLUMNS)

        assertEquals(AppStyle.entries, columns.offeredStyles)
        assertEquals(listOf(AppStyle.MODERN), columns.onScreen(fitsEveryLayout = true, isLandscape = false).offeredStyles)
        assertEquals(listOf(AppStyle.MODERN), columns.onScreen(fitsEveryLayout = false).offeredStyles)
    }

    @Test
    fun `an upright screen shows Classic's Modern layout and Classic comes back`() {
        val classic = chosen(HomeLayoutKind.COLUMNS).styled(AppStyle.CLASSIC)
        val upright = classic.onScreen(fitsEveryLayout = true, isLandscape = false)

        assertEquals(HomeLayoutKind.COLUMNS, upright.selected)
        assertEquals(AppStyle.CLASSIC, upright.style)
        assertEquals(AppStyle.entries, upright.offeredStyles)
        assertEquals(classic, HomeLayoutSettings.fromJson(upright.toJson()).copy(customGrid = customGrid))
        assertEquals(classic, upright.onScreen(fitsEveryLayout = true, isLandscape = true))
    }

    @Test
    fun `Modern comes back with the layout it had`() {
        HomeLayoutKind.entries.filter { it != HomeLayoutKind.RETRO }.forEach { kind ->
            val classic = HomeLayoutSettings.fromJson(chosen(kind).styled(AppStyle.CLASSIC).toJson())

            assertEquals(HomeLayoutKind.RETRO, classic.selected)
            assertEquals(kind, classic.styled(AppStyle.MODERN).selected)
        }
    }

    @Test
    fun `a layout picked while Classic waits for a wider screen is the one Modern has`() {
        val upright = chosen(HomeLayoutKind.COLUMNS).styled(AppStyle.CLASSIC)
            .onScreen(fitsEveryLayout = true, isLandscape = false)
            .choosing(HomeLayoutKind.CUSTOM_GRID)

        assertEquals(AppStyle.CLASSIC, upright.style)
        assertEquals(HomeLayoutKind.CUSTOM_GRID, upright.styled(AppStyle.MODERN).selected)
        assertEquals(HomeLayoutKind.RETRO, upright.onScreen(fitsEveryLayout = true, isLandscape = true).selected)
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
