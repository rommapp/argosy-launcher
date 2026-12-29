package com.nendo.argosy.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutColumnsTest {

    @Test
    fun `columns survives a round trip`() {
        val settings = HomeLayoutSettings(selected = HomeLayoutKind.COLUMNS)

        val restored = HomeLayoutSettings.fromJson(settings.toJson())

        assertEquals(HomeLayoutKind.COLUMNS, restored.selected)
        assertEquals(ColumnsConfig(), restored.active)
    }

    @Test
    fun `every columns option survives a round trip`() {
        val columns = ColumnsConfig(
            count = GamesLayoutCount.FORTY,
            showInfoBand = false
        )
        val settings = HomeLayoutSettings(selected = HomeLayoutKind.COLUMNS, columns = columns)

        assertEquals(columns, HomeLayoutSettings.fromJson(settings.toJson()).columns)
    }

    @Test
    fun `an empty columns object loads today's behaviour`() {
        val stored = """{"selected":"COLUMNS","columns":{}}"""

        val restored = HomeLayoutSettings.fromJson(stored)

        assertEquals(HomeLayoutKind.COLUMNS, restored.selected)
        assertEquals(ColumnsConfig(), restored.columns)
        assertEquals(GamesLayoutCount.TWENTY, restored.columns.count)
        assertEquals(HomeSections(), restored.sections)
        assertTrue(restored.columns.showInfoBand)
    }

    @Test
    fun `one missing columns key keeps the others`() {
        val columns = HomeLayoutSettings.fromJson("""{"selected":"COLUMNS","columns":{"showAllGames":true}}""").columns

        assertEquals(GamesLayoutCount.ALL, columns.count)
        assertTrue(columns.showInfoBand)
    }

    @Test
    fun `a stored column count from an earlier build is ignored and the rest is kept`() {
        listOf("AUTO", "COMPACT", "WIDE", "ULTRA_WIDE", "NINE").forEach { count ->
            val stored = """{"selected":"COLUMNS","columns":{"showAllGames":true,"columnCount":"$count",""" +
                """"showInfoBand":false}}"""

            val restored = HomeLayoutSettings.fromJson(stored)

            assertEquals(count, HomeLayoutKind.COLUMNS, restored.selected)
            assertEquals(count, ColumnsConfig(count = GamesLayoutCount.ALL, showInfoBand = false), restored.columns)
        }
    }

    @Test
    fun `columns no longer writes the options its sections replaced`() {
        val json = org.json.JSONObject(HomeLayoutSettings().toJson()).getJSONObject("columns")

        listOf("columnCount", "hiddenThemes", "showPlatformColumns").forEach { assertFalse(it, json.has(it)) }
    }

    @Test
    fun `json written before columns existed keeps its layout`() {
        val legacy = """{"selected":"CUSTOM_GRID","carousel":{},"autoGrid":{},"customGrid":{"columns":4,"rows":3}}"""

        val restored = HomeLayoutSettings.fromJson(legacy)

        assertEquals(HomeLayoutKind.CUSTOM_GRID, restored.selected)
        assertEquals(GridAxis.Fixed(4), restored.customGrid.columns)
        assertEquals(ColumnsConfig(), restored.columns)
    }

    @Test
    fun `the auto grid's show every game does not reach columns`() {
        val stored = """{"selected":"COLUMNS","autoGrid":{"showAllGames":true},"columns":{}}"""

        val restored = HomeLayoutSettings.fromJson(stored)

        assertEquals(GamesLayoutCount.ALL, restored.autoGrid.count)
        assertEquals(GamesLayoutCount.TWENTY, restored.columns.count)
    }

    @Test
    fun `a stored show every game reads as All and its absence as twenty`() {
        val on = HomeLayoutSettings.fromJson("""{"selected":"COLUMNS","columns":{"showAllGames":true}}""")
        val off = HomeLayoutSettings.fromJson("""{"selected":"COLUMNS","columns":{"showAllGames":false}}""")
        val missing = HomeLayoutSettings.fromJson("""{"selected":"COLUMNS","columns":{"showInfoBand":false}}""")

        assertEquals(GamesLayoutCount.ALL, on.columns.count)
        assertEquals(GamesLayoutCount.TWENTY, off.columns.count)
        assertEquals(GamesLayoutCount.TWENTY, missing.columns.count)
    }

    @Test
    fun `a written count wins over the old show every game beside it`() {
        val stored = """{"selected":"COLUMNS","columns":{"showAllGames":true,"count":"FIVE"}}"""

        assertEquals(GamesLayoutCount.FIVE, HomeLayoutSettings.fromJson(stored).columns.count)
    }

    @Test
    fun `columns writes its count and no longer writes show every game`() {
        val settings = HomeLayoutSettings(columns = ColumnsConfig(count = GamesLayoutCount.THIRTY))

        val written = org.json.JSONObject(settings.toJson()).getJSONObject("columns")

        assertEquals("THIRTY", written.getString("count"))
        assertFalse(written.has("showAllGames"))
        assertEquals(GamesLayoutCount.THIRTY, HomeLayoutSettings.fromJson(settings.toJson()).columns.count)
    }

    @Test
    fun `an absent layout key still resolves to the carousel`() {
        assertEquals(HomeLayoutKind.CAROUSEL, HomeLayoutSettings.fromJson(null).selected)
    }
}
