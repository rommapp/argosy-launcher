package com.nendo.argosy.ui.screens.home

import com.nendo.argosy.domain.model.CarouselConfig
import com.nendo.argosy.domain.model.ColumnsConfig
import com.nendo.argosy.domain.model.GamesLayoutConfig
import com.nendo.argosy.domain.model.GamesLayoutCount
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class PlatformRowLimitTest {

    private val counts = HomeLayoutSettings(
        carousel = CarouselConfig(count = GamesLayoutCount.FORTY),
        autoGrid = GamesLayoutConfig(count = GamesLayoutCount.FIVE),
        columns = ColumnsConfig(count = GamesLayoutCount.ALL)
    )

    @Test
    fun `a platform row holds the selected layout's count`() {
        assertEquals(40, counts.copy(selected = HomeLayoutKind.CAROUSEL).platformRowLimit)
        assertEquals(5, counts.copy(selected = HomeLayoutKind.AUTO_GRID).platformRowLimit)
    }

    @Test
    fun `a platform row under All holds every game`() {
        assertEquals(Int.MAX_VALUE, counts.copy(selected = HomeLayoutKind.COLUMNS).platformRowLimit)
    }

    @Test
    fun `the 16-bit layout holds every game in title order, so switching to it from All reloads the row`() {
        val retro = counts.copy(selected = HomeLayoutKind.RETRO).platformRowRule
        val columns = counts.copy(selected = HomeLayoutKind.COLUMNS).platformRowRule

        assertEquals(PlatformRowRule(limit = null, byTitle = true), retro)
        assertEquals(PlatformRowRule(limit = null, byTitle = false), columns)
    }

    @Test
    fun `the custom grid keeps the fixed row of twenty`() {
        assertEquals(PLATFORM_ROW_LIMIT, counts.copy(selected = HomeLayoutKind.CUSTOM_GRID).platformRowLimit)
        assertEquals(20, HomeLayoutSettings().platformRowLimit)
    }
}
