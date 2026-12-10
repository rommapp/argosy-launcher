package com.nendo.argosy.domain.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutGamesConfigTest {

    private fun stored(autoGrid: String) =
        HomeLayoutSettings.fromJson("""{"selected":"AUTO_GRID","autoGrid":$autoGrid}""")

    @Test
    fun `a new install opens on a large grid of twenty with no pane`() {
        val config = HomeLayoutSettings().autoGrid

        assertEquals(GamesLayoutMode.GRID, config.mode)
        assertEquals(GamesLayoutDensity.LARGE, config.density)
        assertEquals(HomeScrollAxis.VERTICAL, config.scrollAxis)
        assertEquals(GamesLayoutCount.TWENTY, config.count)
        assertFalse(config.showPane)
    }

    @Test
    fun `the automatic grid's stored values map onto the games layout`() {
        val config = stored(
            """{"scrollAxis":"HORIZONTAL","laneCount":3,"showTitles":false,"showAllGames":true}"""
        ).autoGrid

        assertEquals(HomeScrollAxis.HORIZONTAL, config.scrollAxis)
        assertEquals(GamesLayoutDensity.MEDIUM, config.density)
        assertEquals(GamesLayoutCount.ALL, config.count)
        assertFalse(config.showTitles)
        assertEquals(GamesLayoutMode.GRID, config.mode)
        assertFalse(config.showPane)
    }

    @Test
    fun `a focused automatic grid keeps the count it always had`() {
        val config = stored("""{"scrollAxis":"VERTICAL","laneCount":3,"showTitles":true,"showAllGames":false}""")
            .autoGrid

        assertEquals(GamesLayoutCount.TWENTY, config.count)
        assertEquals(GamesLayoutDensity.LARGE, config.density)
        assertTrue(config.showTitles)
    }

    @Test
    fun `lane counts map to a density on either axis`() {
        assertEquals(GamesLayoutDensity.LARGE, gamesDensityForLanes(2, HomeScrollAxis.VERTICAL))
        assertEquals(GamesLayoutDensity.LARGE, gamesDensityForLanes(4, HomeScrollAxis.VERTICAL))
        assertEquals(GamesLayoutDensity.MEDIUM, gamesDensityForLanes(5, HomeScrollAxis.VERTICAL))
        assertEquals(GamesLayoutDensity.MEDIUM, gamesDensityForLanes(6, HomeScrollAxis.VERTICAL))
        assertEquals(GamesLayoutDensity.SMALL, gamesDensityForLanes(8, HomeScrollAxis.VERTICAL))
        assertEquals(GamesLayoutDensity.LARGE, gamesDensityForLanes(2, HomeScrollAxis.HORIZONTAL))
        assertEquals(GamesLayoutDensity.MEDIUM, gamesDensityForLanes(3, HomeScrollAxis.HORIZONTAL))
        assertEquals(GamesLayoutDensity.SMALL, gamesDensityForLanes(4, HomeScrollAxis.HORIZONTAL))
    }

    @Test
    fun `values written by the games layout win over the old keys beside them`() {
        val config = stored(
            """{"laneCount":8,"showAllGames":true,"density":"LARGE","count":"FIVE","layout":"LIST","showPane":true}"""
        ).autoGrid

        assertEquals(GamesLayoutDensity.LARGE, config.density)
        assertEquals(GamesLayoutCount.FIVE, config.count)
        assertEquals(GamesLayoutMode.LIST, config.mode)
        assertTrue(config.showPane)
    }

    @Test
    fun `an empty or malformed block reads as the defaults`() {
        assertEquals(GamesLayoutConfig(), stored("{}").autoGrid)
        assertEquals(
            GamesLayoutConfig(),
            stored("""{"laneCount":"wide","density":"HUGE","count":"12","scrollAxis":"UP"}""").autoGrid
        )
        assertEquals(GamesLayoutConfig(), HomeLayoutSettings.fromJson("""{"selected":"AUTO_GRID"}""").autoGrid)
    }

    @Test
    fun `the layout round trips and no longer writes the old keys`() {
        val settings = HomeLayoutSettings(
            selected = HomeLayoutKind.AUTO_GRID,
            autoGrid = GamesLayoutConfig(
                mode = GamesLayoutMode.LIST,
                density = GamesLayoutDensity.SMALL,
                scrollAxis = HomeScrollAxis.HORIZONTAL,
                count = GamesLayoutCount.FORTY,
                showTitles = false,
                showPane = true
            )
        )

        val json = settings.toJson()
        val written = JSONObject(json).getJSONObject("autoGrid")

        assertEquals(settings.autoGrid, HomeLayoutSettings.fromJson(json).autoGrid)
        assertFalse(written.has("laneCount"))
        assertFalse(written.has("showAllGames"))
    }

    @Test
    fun `only the games layout with All shows every game, and only it carries a count limit`() {
        val games = HomeLayoutSettings(selected = HomeLayoutKind.AUTO_GRID)

        assertFalse(games.showsEveryGame)
        assertEquals(20, games.gamesCountLimit)
        assertTrue(games.copy(autoGrid = GamesLayoutConfig(count = GamesLayoutCount.ALL)).showsEveryGame)
        assertNull(games.copy(autoGrid = GamesLayoutConfig(count = GamesLayoutCount.ALL)).gamesCountLimit)
        assertFalse(
            HomeLayoutSettings(
                selected = HomeLayoutKind.COLUMNS,
                autoGrid = GamesLayoutConfig(count = GamesLayoutCount.ALL)
            ).showsEveryGame
        )
        assertNull(HomeLayoutSettings(selected = HomeLayoutKind.CAROUSEL).gamesCountLimit)
    }
}
