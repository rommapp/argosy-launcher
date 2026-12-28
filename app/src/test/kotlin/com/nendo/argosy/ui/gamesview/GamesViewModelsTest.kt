package com.nendo.argosy.ui.gamesview

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

    private fun columnsShowingCovers(columns: Int, width: Float, height: Float) =
        gamesViewColumnsShowingCovers(columns, contentWidthDp = width, viewHeightDp = height, coverAspectRatio = 0.75f)

    @Test
    fun `columns stay as they are while a whole cover shows`() {
        assertEquals(3, columnsShowingCovers(columns = 3, width = 600f, height = 580f))
        assertEquals(2, columnsShowingCovers(columns = 2, width = 307f, height = 264f))
    }

    @Test
    fun `a view shorter than its covers takes smaller ones`() {
        assertEquals(3, columnsShowingCovers(columns = 2, width = 364f, height = 210f))
        assertEquals(4, columnsShowingCovers(columns = 3, width = 612f, height = 266f))
    }

    @Test
    fun `the pane needs a readable share of the page`() {
        assertNull(gamesViewPaneWidth(387.dp))
        assertNull(gamesViewPaneWidth(444.dp))
        assertNotNull(gamesViewPaneWidth(571.dp))
        assertNotNull(gamesViewPaneWidth(692.dp))
        assertEquals(189f, gamesViewPaneWidth(620.dp)!!.value, 0.01f)
    }

    @Test
    fun `a page too narrow for the pane names games under their covers`() {
        val named = GamesViewState(header = null).namedOnTiles()

        assertTrue(named.settings.showTitles)
        assertFalse(named.showsPane)
    }

    @Test
    fun `a narrow page adds no names the player turned off or another screen shows`() {
        val paneOff = GamesViewState(header = null, settings = GamesViewSettings(showPane = false))
        val elsewhere = GamesViewState(header = null, paneAllowed = false)
        val list = GamesViewState(header = null, settings = GamesViewSettings(layout = GamesViewLayout.LIST))

        assertFalse(paneOff.namedOnTiles().settings.showTitles)
        assertEquals(elsewhere, elsewhere.namedOnTiles())
        assertEquals(list, list.namedOnTiles())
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
        assertEquals(
            listOf(
                GamesViewSettingRow.LAYOUT,
                GamesViewSettingRow.DENSITY,
                GamesViewSettingRow.TITLES,
                GamesViewSettingRow.PANE,
                GamesViewSettingRow.BUTTONS
            ),
            gamesViewSettingRows(GamesViewSettings(), GamesViewRows.LIBRARY)
        )
        assertEquals(
            listOf(GamesViewSettingRow.LAYOUT, GamesViewSettingRow.PANE, GamesViewSettingRow.BUTTONS),
            gamesViewSettingRows(GamesViewSettings(layout = GamesViewLayout.LIST), GamesViewRows.LIBRARY)
        )
    }

    @Test
    fun `a collection offers the choices it shares and the shelves offer their buttons alone`() {
        assertEquals(
            listOf(GamesViewSettingRow.LAYOUT, GamesViewSettingRow.DENSITY, GamesViewSettingRow.BUTTONS),
            gamesViewSettingRows(GamesViewSettings(), GamesViewRows.GAME_SET)
        )
        assertEquals(
            listOf(GamesViewSettingRow.BUTTONS),
            gamesViewSettingRows(GamesViewSettings(), GamesViewRows.BUTTONS_ONLY)
        )
    }

    @Test
    fun `a host that offers scroll and count gets both on a grid and only count on a list`() {
        assertEquals(
            GamesViewSettingRow.entries,
            gamesViewSettingRows(GamesViewSettings(), GamesViewRows.HOME)
        )
        assertEquals(
            listOf(
                GamesViewSettingRow.LAYOUT,
                GamesViewSettingRow.COUNT,
                GamesViewSettingRow.PANE,
                GamesViewSettingRow.BUTTONS
            ),
            gamesViewSettingRows(GamesViewSettings(layout = GamesViewLayout.LIST), GamesViewRows.HOME)
        )
    }

    @Test
    fun `scroll and count step as pills and take no confirm`() {
        val settings = GamesViewSettings(count = GamesViewCount.FORTY)

        assertEquals(GamesViewCount.ALL, settings.stepped(GamesViewSettingRow.COUNT, 1)?.count)
        assertEquals(GamesViewCount.THIRTY, settings.stepped(GamesViewSettingRow.COUNT, -1)?.count)
        assertNull(settings.copy(count = GamesViewCount.ALL).stepped(GamesViewSettingRow.COUNT, 1))
        assertNull(settings.copy(count = GamesViewCount.FIVE).stepped(GamesViewSettingRow.COUNT, -1))
        assertEquals(GamesViewScroll.HORIZONTAL, settings.stepped(GamesViewSettingRow.SCROLL, 1)?.scroll)
        assertNull(settings.stepped(GamesViewSettingRow.SCROLL, -1))
        assertNull(settings.confirmed(GamesViewSettingRow.COUNT))
        assertNull(settings.confirmed(GamesViewSettingRow.SCROLL))
    }

    @Test
    fun `a list is never horizontal`() {
        val sideways = GamesViewSettings(scroll = GamesViewScroll.HORIZONTAL)

        assertTrue(sideways.isHorizontal)
        assertFalse(sideways.copy(layout = GamesViewLayout.LIST).isHorizontal)
    }

    @Test
    fun `the count cuts a set and All keeps it whole`() {
        val games = (1..50).toList()

        assertEquals((1..5).toList(), gamesViewCounted(games, GamesViewCount.FIVE))
        assertEquals(40, gamesViewCounted(games, GamesViewCount.FORTY).size)
        assertEquals(games, gamesViewCounted(games, GamesViewCount.ALL))
        assertEquals(listOf(1, 2), gamesViewCounted(listOf(1, 2), GamesViewCount.TEN))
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
    fun `the header's title counts its arrow and platform icon`() {
        val plain = gamesViewTitleExtras(GamesViewHeaderUi(title = "All Games", facts = ""))
        val switcher = gamesViewTitleExtras(GamesViewHeaderUi(title = "All Games", facts = "", hasSwitcher = true))
        val platform = gamesViewTitleExtras(
            GamesViewHeaderUi(title = "SNES", facts = "", platformSlug = "snes", hasSwitcher = true)
        )

        assertTrue(plain > 0.dp)
        assertTrue(switcher > plain)
        assertTrue(platform > switcher)
    }

    @Test
    fun `the pane shows only when the setting and the host both allow it`() {
        val state = GamesViewState(header = null)

        assertTrue(state.showsPane)
        assertFalse(state.copy(paneAllowed = false).showsPane)
        assertFalse(state.copy(settings = GamesViewSettings(showPane = false)).showsPane)
    }
}
