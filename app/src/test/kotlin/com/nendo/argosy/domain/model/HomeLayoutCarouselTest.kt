package com.nendo.argosy.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutCarouselTest {

    private val legacyCarousel = """
        {"selected":"CAROUSEL","carousel":{"rowAlignment":"TOP","focusPosition":"CENTER","inverted":true,
        "restingScale":0.7,"neighbourPush":false,"showPlatformBadge":false}}
    """.trimIndent()

    @Test
    fun `a new carousel shows ratings only`() {
        assertEquals(CarouselDataLevel.RATINGS, CarouselConfig().dataLevel)
        assertEquals(CarouselDataLevel.RATINGS, HomeLayoutSettings.fromJson(null).carousel.dataLevel)
    }

    @Test
    fun `stored json with the removed fields still reads`() {
        val settings = HomeLayoutSettings.fromJson(legacyCarousel)

        assertEquals(HomeLayoutKind.CAROUSEL, settings.selected)
        assertEquals(CarouselDataLevel.RATINGS, settings.carousel.dataLevel)
        assertFalse(settings.carousel.showPlatformBadge)
    }

    @Test
    fun `the removed fields are not written back`() {
        val written = HomeLayoutSettings.fromJson(legacyCarousel).toJson()

        listOf("rowAlignment", "focusPosition", "inverted", "restingScale", "neighbourPush").forEach {
            assertFalse(it, written.contains("\"$it\""))
        }
    }

    @Test
    fun `each data level survives a round trip`() {
        CarouselDataLevel.entries.forEach { level ->
            val settings = HomeLayoutSettings(carousel = CarouselConfig(dataLevel = level))

            assertEquals(level, HomeLayoutSettings.fromJson(settings.toJson()).carousel.dataLevel)
        }
    }

    @Test
    fun `an unknown data level falls back to ratings`() {
        val stored = """{"selected":"CAROUSEL","carousel":{"dataLevel":"EVERYTHING"}}"""

        assertEquals(CarouselDataLevel.RATINGS, HomeLayoutSettings.fromJson(stored).carousel.dataLevel)
    }

    @Test
    fun `the platform badge choice survives a round trip beside the data level`() {
        val settings = HomeLayoutSettings(
            carousel = CarouselConfig(dataLevel = CarouselDataLevel.RATINGS_AND_PLAY, showPlatformBadge = false)
        )

        val read = HomeLayoutSettings.fromJson(settings.toJson()).carousel

        assertEquals(CarouselDataLevel.RATINGS_AND_PLAY, read.dataLevel)
        assertFalse(read.showPlatformBadge)
        assertTrue(HomeLayoutSettings.fromJson(HomeLayoutSettings().toJson()).carousel.showPlatformBadge)
    }

    @Test
    fun `each carousel count survives a round trip`() {
        GamesLayoutCount.entries.forEach { count ->
            val settings = HomeLayoutSettings(carousel = CarouselConfig(count = count))

            assertEquals(count, HomeLayoutSettings.fromJson(settings.toJson()).carousel.count)
        }
    }

    @Test
    fun `a carousel stored before it had a count keeps its row of twenty`() {
        assertEquals(GamesLayoutCount.TWENTY, HomeLayoutSettings.fromJson(legacyCarousel).carousel.count)
        assertEquals(
            GamesLayoutCount.TWENTY,
            HomeLayoutSettings.fromJson("""{"carousel":{"count":"TWELVE"}}""").carousel.count
        )
    }

    @Test
    fun `the auto grid's count does not reach the carousel`() {
        val stored = """{"selected":"CAROUSEL","autoGrid":{"count":"ALL"},"carousel":{}}"""

        val restored = HomeLayoutSettings.fromJson(stored)

        assertEquals(GamesLayoutCount.ALL, restored.autoGrid.count)
        assertEquals(GamesLayoutCount.TWENTY, restored.carousel.count)
    }

    @Test
    fun `the recommendations row defaults on and its switch survives a round trip`() {
        assertTrue(HomeLayoutSettings.fromJson(null).rails.showRecommendations)
        assertTrue(HomeLayoutSettings.fromJson("""{"rails":{"showNextUp":false}}""").rails.showRecommendations)

        val off = HomeLayoutSettings(rails = HomeRailSettings(showRecommendations = false))
        val read = HomeLayoutSettings.fromJson(off.toJson()).rails

        assertFalse(read.showRecommendations)
        assertTrue(read.showNextUp)
    }
}
