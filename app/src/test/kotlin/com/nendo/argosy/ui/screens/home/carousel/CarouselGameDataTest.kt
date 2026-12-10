package com.nendo.argosy.ui.screens.home.carousel

import com.nendo.argosy.domain.model.CarouselDataLevel
import com.nendo.argosy.domain.model.CompletionStatus
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeMediaUi
import com.nendo.argosy.ui.screens.home.HomeRowItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarouselGameDataTest {

    private val bare = HomeGameUi(
        id = 7L,
        title = "Chrono Trigger",
        platformId = 1L,
        platformSlug = "snes",
        platformDisplayName = "Super Nintendo",
        platformShortName = "SNES",
        coverPath = null,
        backgroundPath = null,
        developer = null,
        releaseYear = null,
        genre = null,
        isFavorite = false,
        isDownloaded = false
    )

    private val rich = bare.copy(
        releaseYear = 1995,
        rating = 92.6f,
        userRating = 9,
        achievementCount = 40,
        earnedAchievementCount = 10,
        playTimeMinutes = 750,
        playCount = 12,
        lastPlayedAt = 1_700_000_000_000L,
        status = CompletionStatus.FINISHED.apiValue,
        description = "  A band of travellers crosses time.  "
    )

    @Test
    fun `a game with nothing but a title and a platform still maps to a whole column`() {
        val info = carouselInfoFor(bare, CarouselDataLevel.RATINGS_AND_PLAY)

        assertEquals("Chrono Trigger", info.title)
        assertEquals(listOf("Super Nintendo"), info.facts)
        assertTrue(info.ratings.isEmpty)
        assertNull(info.play)
        assertNull(info.summary)
    }

    @Test
    fun `the fact line is the platform then the year`() {
        assertEquals(listOf("Super Nintendo", "1995"), carouselInfoFor(rich, CarouselDataLevel.RATINGS).facts)
    }

    @Test
    fun `the ratings row carries the community score, the own score and achievements`() {
        val ratings = carouselInfoFor(rich, CarouselDataLevel.RATINGS).ratings

        assertEquals(92, ratings.communityPercent)
        assertEquals(9, ratings.ownOutOfTen)
        assertEquals(10, ratings.achievementsEarned)
        assertEquals(40, ratings.achievementsTotal)
        assertEquals(0.25f, ratings.achievementFraction, 0.001f)
        assertFalse(ratings.isEmpty)
    }

    @Test
    fun `an unrated game with achievements shows the row for the achievements alone`() {
        val ratings = carouselInfoFor(bare.copy(achievementCount = 12), CarouselDataLevel.RATINGS).ratings

        assertNull(ratings.communityPercent)
        assertNull(ratings.ownOutOfTen)
        assertFalse(ratings.isEmpty)
        assertEquals(0f, ratings.achievementFraction, 0f)
    }

    @Test
    fun `the play row shows only at ratings and play`() {
        assertNull(carouselInfoFor(rich, CarouselDataLevel.RATINGS).play)

        val play = carouselInfoFor(rich, CarouselDataLevel.RATINGS_AND_PLAY).play

        assertNotNull(play)
        assertEquals(750, play?.minutes)
        assertEquals(12, play?.playCount)
        assertEquals(1_700_000_000_000L, play?.lastPlayedAt)
        assertEquals(CompletionStatus.FINISHED, play?.completion)
    }

    @Test
    fun `a game counts as played on any one of time, count or date`() {
        assertNotNull(carouselPlayFor(bare.copy(playTimeMinutes = 1)))
        assertNotNull(carouselPlayFor(bare.copy(playCount = 1)))
        assertNotNull(carouselPlayFor(bare.copy(lastPlayedAt = 5L)))
        assertNull(carouselPlayFor(bare.copy(status = CompletionStatus.FINISHED.apiValue)))
    }

    @Test
    fun `the summary is trimmed and a blank one is absent`() {
        assertEquals(
            "A band of travellers crosses time.",
            carouselInfoFor(rich, CarouselDataLevel.RATINGS).summary
        )
        assertNull(carouselInfoFor(bare.copy(description = "   "), CarouselDataLevel.RATINGS).summary)
    }

    @Test
    fun `a title on a media row maps its episode line and overview and no ratings`() {
        val media = HomeMediaUi(itemId = "m1", title = "Show", subtitle = "S1 E2", posterUrl = "", overview = "Plot")
        val info = carouselInfoFor(HomeRowItem.Media(media), CarouselDataLevel.RATINGS_AND_PLAY)

        assertEquals("Show", info?.title)
        assertEquals(listOf("S1 E2"), info?.facts)
        assertEquals("Plot", info?.summary)
        assertTrue(info?.ratings?.isEmpty == true)
        assertNull(info?.play)
    }

    @Test
    fun `the view all card and an empty slot have no column`() {
        assertNull(carouselInfoFor(HomeRowItem.ViewAll(), CarouselDataLevel.RATINGS))
        assertNull(carouselInfoFor(null as HomeRowItem?, CarouselDataLevel.RATINGS))
    }

    @Test
    fun `a game and a title with the same id never share a column key`() {
        val game = carouselInfoFor(bare, CarouselDataLevel.RATINGS)
        val media = carouselInfoFor(HomeMediaUi(itemId = "7", title = "Show", subtitle = null, posterUrl = ""))

        assertFalse(game.key == media.key)
    }

    private fun state(
        items: List<HomeRowItem>,
        focusedIndex: Int = 0,
        focusRow: CarouselFocusRow = CarouselFocusRow.COVERS,
        dockFocused: Boolean = false,
        showsData: Boolean = true
    ) = carouselSurfaceState(
        labels = listOf("Continue", "SNES"),
        sectionIndex = 0,
        rowKey = "Continue",
        items = items,
        focusedIndex = focusedIndex,
        focusRow = focusRow,
        dockFocused = dockFocused,
        level = CarouselDataLevel.RATINGS,
        showsData = showsData
    )

    @Test
    fun `the accent belongs to the cover row only while it holds focus`() {
        val items = listOf(HomeRowItem.Game(bare))

        assertTrue(state(items).coversActive)
        assertFalse(state(items).sectionsFocused)
        assertFalse(state(items, focusRow = CarouselFocusRow.SECTIONS).coversActive)
        assertTrue(state(items, focusRow = CarouselFocusRow.SECTIONS).sectionsFocused)
        assertFalse(state(items, dockFocused = true).coversActive)
        assertFalse(state(items, focusRow = CarouselFocusRow.SECTIONS, dockFocused = true).sectionsFocused)
    }

    @Test
    fun `the control screen keeps the name and drops the data`() {
        val control = state(listOf(HomeRowItem.Game(rich)), showsData = false)

        assertNull(control.info)
        assertEquals("Chrono Trigger", control.focusedTitle)
        assertNotNull(state(listOf(HomeRowItem.Game(rich))).info)
    }

    @Test
    fun `the info follows the focused index and an empty row has none`() {
        val items = listOf(HomeRowItem.Game(bare), HomeRowItem.Game(bare.copy(id = 8L, title = "Earthbound")))

        assertEquals("Earthbound", state(items, focusedIndex = 1).info?.title)
        assertNull(state(emptyList()).info)
        assertNull(state(emptyList()).focusedTitle)
    }
}
