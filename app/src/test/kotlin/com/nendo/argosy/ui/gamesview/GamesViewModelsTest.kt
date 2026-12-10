package com.nendo.argosy.ui.gamesview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GamesViewModelsTest {

    @Test
    fun `columns are the covers that fit with their gaps`() {
        assertEquals(5, gamesViewColumns(contentWidthDp = 710f, coverWidthDp = 130, gapDp = 14, minColumns = 2))
        assertEquals(4, gamesViewColumns(contentWidthDp = 700f, coverWidthDp = 130, gapDp = 14, minColumns = 2))
        assertEquals(4, gamesViewColumns(contentWidthDp = 710f, coverWidthDp = 165, gapDp = 14, minColumns = 2))
    }

    @Test
    fun `a narrow view never drops under the minimum columns`() {
        assertEquals(2, gamesViewColumns(contentWidthDp = 100f, coverWidthDp = 169, gapDp = 14, minColumns = 2))
    }

    @Test
    fun `the item index counts headers and misses an unknown game`() {
        val game = GamesViewGame(id = 7, title = "g", platformId = 1, platformSlug = "snes", platformName = "SNES", coverPath = null)
        val items = listOf(
            GamesViewItem.Header("A"),
            GamesViewItem.Game(game, gameIndex = 0),
            GamesViewItem.Header("B"),
            GamesViewItem.Game(game.copy(id = 8), gameIndex = 1)
        )

        assertEquals(3, gamesViewItemIndex(items, 1))
        assertEquals(-1, gamesViewItemIndex(items, 5))
    }

    @Test
    fun `list layout leaves out the rows that only apply to a grid`() {
        assertEquals(GamesViewSettingRow.entries, gamesViewSettingRows(GamesViewSettings()))
        assertEquals(
            listOf(GamesViewSettingRow.LAYOUT, GamesViewSettingRow.PANE),
            gamesViewSettingRows(GamesViewSettings(layout = GamesViewLayout.LIST))
        )
    }

    @Test
    fun `left and right step a pill row and stop at its ends`() {
        val settings = GamesViewSettings(density = GamesViewDensity.MEDIUM)

        assertEquals(GamesViewDensity.SMALL, settings.stepped(GamesViewSettingRow.DENSITY, 1)?.density)
        assertEquals(GamesViewDensity.LARGE, settings.stepped(GamesViewSettingRow.DENSITY, -1)?.density)
        assertNull(settings.copy(density = GamesViewDensity.SMALL).stepped(GamesViewSettingRow.DENSITY, 1))
        assertEquals(GamesViewLayout.LIST, settings.stepped(GamesViewSettingRow.LAYOUT, 1)?.layout)
        assertNull(settings.stepped(GamesViewSettingRow.LAYOUT, -1))
    }

    @Test
    fun `confirm flips a toggle row and never adjusts a pill row`() {
        val settings = GamesViewSettings(showTitles = false, showPane = true)

        assertTrue(settings.confirmed(GamesViewSettingRow.TITLES)!!.showTitles)
        assertFalse(settings.confirmed(GamesViewSettingRow.PANE)!!.showPane)
        assertNull(settings.confirmed(GamesViewSettingRow.LAYOUT))
        assertNull(settings.confirmed(GamesViewSettingRow.DENSITY))
        assertNull(settings.stepped(GamesViewSettingRow.TITLES, 1))
    }

    @Test
    fun `the settings controller clamps focus and reports a move that went nowhere`() {
        val controller = GamesViewSettingsController()
        assertFalse(controller.move(1, rowCount = 4))

        controller.open()
        assertTrue(controller.move(1, rowCount = 2))
        assertFalse(controller.move(1, rowCount = 2))
        assertEquals(1, controller.focusIndex.value)

        controller.close()
        assertNull(controller.focusIndex.value)
    }

    @Test
    fun `the pane shows only when the setting and the host both allow it`() {
        val state = GamesViewState(header = null)

        assertTrue(state.showsPane)
        assertFalse(state.copy(paneAllowed = false).showsPane)
        assertFalse(state.copy(settings = GamesViewSettings(showPane = false)).showsPane)
    }
}
