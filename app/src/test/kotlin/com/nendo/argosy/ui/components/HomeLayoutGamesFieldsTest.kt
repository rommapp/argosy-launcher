package com.nendo.argosy.ui.components

import com.nendo.argosy.domain.model.GamesLayoutConfig
import com.nendo.argosy.domain.model.GamesLayoutCount
import com.nendo.argosy.domain.model.GamesLayoutDensity
import com.nendo.argosy.domain.model.GamesLayoutMode
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.domain.model.HomeScrollAxis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutGamesFieldsTest {

    private val games = HomeLayoutSettings(selected = HomeLayoutKind.AUTO_GRID)

    private fun shown(settings: HomeLayoutSettings) =
        homeLayoutFieldsFor(settings.selected).filter { isHomeLayoutFieldShown(settings, it) }

    @Test
    fun `the games layout offers its six choices on a grid`() {
        assertEquals(
            listOf(
                HomeLayoutSettingField.GAMES_MODE,
                HomeLayoutSettingField.GAMES_DENSITY,
                HomeLayoutSettingField.SCROLL_AXIS,
                HomeLayoutSettingField.GAMES_COUNT,
                HomeLayoutSettingField.SHOW_TITLES,
                HomeLayoutSettingField.GAMES_PANE
            ),
            shown(games)
        )
    }

    @Test
    fun `a list leaves out the choices that only apply to a grid`() {
        val list = games.copy(autoGrid = GamesLayoutConfig(mode = GamesLayoutMode.LIST))

        assertEquals(
            listOf(
                HomeLayoutSettingField.GAMES_MODE,
                HomeLayoutSettingField.GAMES_COUNT,
                HomeLayoutSettingField.GAMES_PANE
            ),
            shown(list)
        )
    }

    @Test
    fun `left and right step the pills and stop at their ends`() {
        val stepped = listOf(
            HomeLayoutSettingField.GAMES_MODE,
            HomeLayoutSettingField.GAMES_DENSITY,
            HomeLayoutSettingField.SCROLL_AXIS,
            HomeLayoutSettingField.GAMES_COUNT
        ).fold(games) { settings, field -> adjustHomeLayoutField(settings, field, 1) }.autoGrid

        assertEquals(GamesLayoutMode.LIST, stepped.mode)
        assertEquals(GamesLayoutDensity.MEDIUM, stepped.density)
        assertEquals(HomeScrollAxis.HORIZONTAL, stepped.scrollAxis)
        assertEquals(GamesLayoutCount.THIRTY, stepped.count)
        assertTrue(isHomeLayoutFieldAtBound(games, HomeLayoutSettingField.GAMES_MODE, -1))
        assertTrue(isHomeLayoutFieldAtBound(games, HomeLayoutSettingField.GAMES_DENSITY, -1))
        assertFalse(isHomeLayoutFieldAtBound(games, HomeLayoutSettingField.GAMES_COUNT, 1))
        val all = games.copy(autoGrid = GamesLayoutConfig(count = GamesLayoutCount.ALL))
        assertTrue(isHomeLayoutFieldAtBound(all, HomeLayoutSettingField.GAMES_COUNT, 1))
        assertEquals(all, adjustHomeLayoutField(all, HomeLayoutSettingField.GAMES_COUNT, 1))
    }

    @Test
    fun `confirm flips titles and the pane and never adjusts a pill`() {
        val flipped = listOf(HomeLayoutSettingField.SHOW_TITLES, HomeLayoutSettingField.GAMES_PANE)
            .fold(games) { settings, field -> toggleHomeLayoutField(settings, field) }

        assertFalse(flipped.autoGrid.showTitles)
        assertTrue(flipped.autoGrid.showPane)
        assertEquals(games, toggleHomeLayoutField(games, HomeLayoutSettingField.GAMES_COUNT))
        assertFalse(HomeLayoutSettingField.GAMES_COUNT.isToggle)
        assertTrue(HomeLayoutSettingField.GAMES_PANE.isToggle)
    }
}
