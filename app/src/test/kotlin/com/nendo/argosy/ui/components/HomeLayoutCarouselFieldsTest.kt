package com.nendo.argosy.ui.components

import com.nendo.argosy.domain.model.CarouselConfig
import com.nendo.argosy.domain.model.GamesLayoutCount
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutCarouselFieldsTest {

    private val carousel = HomeLayoutSettings(selected = HomeLayoutKind.CAROUSEL)

    @Test
    fun `the carousel offers its games per row after the platform badge`() {
        assertEquals(
            listOf(
                HomeLayoutSettingField.CAROUSEL_DATA_LEVEL,
                HomeLayoutSettingField.PLATFORM_BADGE,
                HomeLayoutSettingField.CAROUSEL_COUNT
            ),
            homeLayoutFieldsFor(HomeLayoutKind.CAROUSEL)
        )
        assertTrue(isHomeLayoutFieldShown(carousel, HomeLayoutSettingField.CAROUSEL_COUNT))
        val games = carousel.copy(selected = HomeLayoutKind.AUTO_GRID)
        assertFalse(isHomeLayoutFieldShown(games, HomeLayoutSettingField.CAROUSEL_COUNT))
    }

    @Test
    fun `left and right step the carousel count, stop at its ends and touch no other layout`() {
        val field = HomeLayoutSettingField.CAROUSEL_COUNT

        val up = adjustHomeLayoutField(carousel, field, 1)
        val down = adjustHomeLayoutField(carousel, field, -1)
        val all = carousel.copy(carousel = CarouselConfig(count = GamesLayoutCount.ALL))
        val five = carousel.copy(carousel = CarouselConfig(count = GamesLayoutCount.FIVE))

        assertFalse(field.isToggle)
        assertEquals(GamesLayoutCount.THIRTY, up.carousel.count)
        assertEquals(GamesLayoutCount.TEN, down.carousel.count)
        assertEquals(carousel.autoGrid, up.autoGrid)
        assertEquals(carousel.columns, up.columns)
        assertTrue(isHomeLayoutFieldAtBound(all, field, 1))
        assertTrue(isHomeLayoutFieldAtBound(five, field, -1))
        assertFalse(isHomeLayoutFieldAtBound(carousel, field, 1))
        assertEquals(all, adjustHomeLayoutField(all, field, 1))
        assertEquals(carousel, toggleHomeLayoutField(carousel, field))
    }

    @Test
    fun `the picks switch leads the row switches and flips on confirm`() {
        val field = HomeLayoutSettingField.RAIL_RECOMMENDATIONS

        val off = toggleHomeLayoutField(carousel, field)

        assertEquals(field, homeRailFields().first())
        assertTrue(field.isToggle)
        assertFalse(off.rails.showRecommendations)
        assertTrue(toggleHomeLayoutField(off, field).rails.showRecommendations)
        assertEquals(carousel.columns, off.columns)
        assertEquals(carousel, adjustHomeLayoutField(carousel, field, 1))
    }
}
