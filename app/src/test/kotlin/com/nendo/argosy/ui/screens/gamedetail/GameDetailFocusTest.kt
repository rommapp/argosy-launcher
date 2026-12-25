package com.nendo.argosy.ui.screens.gamedetail

import com.nendo.argosy.ui.detail.DetailZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GameDetailFocusTest {

    private val rich = DetailLayout(
        sections = DetailSection.entries,
        overviewStops = listOf(
            OverviewStop.PLAY,
            OverviewStop.FAVORITE,
            OverviewStop.OPTIONS,
            OverviewStop.MATCH,
            OverviewStop.DESCRIPTION,
            OverviewStop.PLAY_FIGURE
        ),
        playTime = PlayTimeStops(dayCount = 3, busiestHour = 30),
        screenshotCount = 5,
        screenshotColumns = 3,
        achievementRowCount = 4,
        documentCount = 2,
        reviewRowCount = 3,
        relatedCount = 8,
        relatedColumns = 6
    )

    private val bare = DetailLayout()

    private fun inSection(section: DetailSection, index: Int) = DetailFocus(section, DetailZone.SECTION, index)

    private fun onRail(section: DetailSection) = rich.railFocus(section)

    @Test
    fun `focus starts on Play`() {
        assertEquals(OverviewStop.PLAY, bare.overviewStop(DetailFocus().within(bare)))
        assertEquals(OverviewStop.PLAY, rich.overviewStop(DetailFocus().within(rich)))
    }

    @Test
    fun `stacked buttons put Favorite and Options on a line under Play`() {
        val stacked = rich.copy(overviewStacking = OverviewStacking(buttons = true))
        val play = DetailFocus().within(stacked)
        val favorite = play.moved(0, 1, stacked)
        val options = favorite?.moved(1, 0, stacked)

        assertNull(play.moved(1, 0, stacked))
        assertEquals(OverviewStop.FAVORITE, favorite?.let(stacked::overviewStop))
        assertEquals(OverviewStop.OPTIONS, options?.let(stacked::overviewStop))
        assertEquals(OverviewStop.PLAY, options?.moved(0, -1, stacked)?.let(stacked::overviewStop))
        assertEquals(OverviewStop.DESCRIPTION, options?.moved(0, 1, stacked)?.let(stacked::overviewStop))
    }

    @Test
    fun `right walks the button row and stops at Options`() {
        val favorite = DetailFocus().moved(1, 0, rich)
        val options = favorite?.moved(1, 0, rich)

        assertEquals(OverviewStop.FAVORITE, favorite?.let(rich::overviewStop))
        assertEquals(OverviewStop.OPTIONS, options?.let(rich::overviewStop))
        assertNull(options?.moved(1, 0, rich))
    }

    @Test
    fun `left from Play returns to the rail on the same section`() {
        val rail = DetailFocus().moved(-1, 0, rich)

        assertEquals(DetailZone.RAIL, rail?.zone)
        assertEquals(DetailSection.OVERVIEW, rail?.section)
    }

    @Test
    fun `left from Favorite stays in the row`() {
        val favorite = inSection(DetailSection.OVERVIEW, 1)

        assertEquals(OverviewStop.PLAY, favorite.moved(-1, 0, rich)?.let(rich::overviewStop))
    }

    @Test
    fun `up and down move between the match line, the buttons and the description`() {
        val options = inSection(DetailSection.OVERVIEW, 2)

        assertEquals(OverviewStop.MATCH, options.moved(0, -1, rich)?.let(rich::overviewStop))
        assertEquals(OverviewStop.DESCRIPTION, options.moved(0, 1, rich)?.let(rich::overviewStop))
    }

    @Test
    fun `the play figure is right of the description, or below it when they are stacked`() {
        val description = inSection(DetailSection.OVERVIEW, rich.overviewStops.indexOf(OverviewStop.DESCRIPTION))
        val stacked = rich.copy(overviewStacking = OverviewStacking(body = true))

        assertEquals(OverviewStop.PLAY_FIGURE, description.moved(1, 0, rich)?.let(rich::overviewStop))
        assertNull(description.moved(0, 1, rich))
        assertEquals(OverviewStop.PLAY_FIGURE, description.moved(0, 1, stacked)?.let(stacked::overviewStop))
        assertNull(description.moved(1, 0, stacked))
    }

    @Test
    fun `play time is entered on the latest day and walks back to the rail`() {
        val latest = onRail(DetailSection.PLAY_TIME).moved(1, 0, rich)

        assertEquals(inSection(DetailSection.PLAY_TIME, PLAY_TIME_TAB_STOPS + 2), latest)
        assertNull(latest?.moved(1, 0, rich))
        assertEquals(inSection(DetailSection.PLAY_TIME, PLAY_TIME_TAB_STOPS + 1), latest?.moved(-1, 0, rich))
        assertEquals(
            DetailZone.RAIL,
            inSection(DetailSection.PLAY_TIME, PLAY_TIME_TAB_STOPS).moved(-1, 0, rich)?.zone
        )
    }

    @Test
    fun `up from a play chart lands on its own tab and down returns to the chart`() {
        val hours = rich.copy(playTime = PlayTimeStops(PlayTimeTab.HOURS, dayCount = 3, busiestHour = 30))
        val busiest = inSection(DetailSection.PLAY_TIME, PLAY_TIME_TAB_STOPS + 30)

        assertEquals(inSection(DetailSection.PLAY_TIME, PLAY_TIME_TAB_STOPS + 6), busiest.moved(0, -1, hours))
        assertEquals(
            inSection(DetailSection.PLAY_TIME, PlayTimeTab.HOURS.ordinal),
            busiest.moved(0, -1, hours)?.moved(0, -1, hours)
        )
        assertEquals(busiest, inSection(DetailSection.PLAY_TIME, 0).moved(0, 1, hours))
    }

    @Test
    fun `the buttons are entered on Play from the lines around them`() {
        val description = inSection(DetailSection.OVERVIEW, rich.overviewStops.indexOf(OverviewStop.DESCRIPTION))
        val match = inSection(DetailSection.OVERVIEW, rich.overviewStops.indexOf(OverviewStop.MATCH))

        assertEquals(OverviewStop.PLAY, description.moved(0, -1, rich)?.let(rich::overviewStop))
        assertEquals(OverviewStop.PLAY, match.moved(0, 1, rich)?.let(rich::overviewStop))
    }

    @Test
    fun `a game with no description and no match line has nothing above or below the buttons`() {
        assertNull(DetailFocus().moved(0, -1, bare))
        assertNull(DetailFocus().moved(0, 1, bare))
    }

    @Test
    fun `up and down on the rail swap the section and stop at either end`() {
        val overview = onRail(DetailSection.OVERVIEW)
        val related = onRail(DetailSection.RELATED)

        assertEquals(DetailSection.PLAY_TIME, overview.moved(0, 1, rich)?.section)
        assertNull(overview.moved(0, -1, rich))
        assertEquals(DetailSection.REVIEWS, related.moved(0, -1, rich)?.section)
        assertNull(related.moved(0, 1, rich))
    }

    @Test
    fun `right on the rail enters the section and left does nothing`() {
        val rail = onRail(DetailSection.DOCUMENTS)

        assertEquals(inSection(DetailSection.DOCUMENTS, 0), rail.moved(1, 0, rich))
        assertNull(rail.moved(-1, 0, rich))
    }

    @Test
    fun `a section with nothing to focus keeps focus on the rail`() {
        val empty = rich.copy(reviewRowCount = 0)
        val rail = empty.railFocus(DetailSection.REVIEWS)

        assertNull(rail.moved(1, 0, empty))
        assertEquals(DetailZone.RAIL, inSection(DetailSection.REVIEWS, 0).within(empty).zone)
    }

    @Test
    fun `shoulders step the rail and wrap, keeping the zone`() {
        val inRelated = inSection(DetailSection.RELATED, 3)
        val railOverview = onRail(DetailSection.OVERVIEW)

        assertEquals(inSection(DetailSection.OVERVIEW, 0), inRelated.steppedAlongRail(1, rich))
        assertEquals(DetailSection.RELATED, railOverview.steppedAlongRail(-1, rich)?.section)
        assertEquals(DetailZone.RAIL, railOverview.steppedAlongRail(-1, rich)?.zone)
    }

    @Test
    fun `shoulders do nothing on a one section rail`() {
        assertNull(DetailFocus().steppedAlongRail(1, bare))
    }

    @Test
    fun `a grid moves by column and returns to the rail from its first column`() {
        val second = inSection(DetailSection.SCREENSHOTS, 1)
        val fourth = inSection(DetailSection.SCREENSHOTS, 3)

        assertEquals(inSection(DetailSection.SCREENSHOTS, 4), second.moved(0, 1, rich))
        assertEquals(inSection(DetailSection.SCREENSHOTS, 0), second.moved(-1, 0, rich))
        assertEquals(DetailZone.RAIL, fourth.moved(-1, 0, rich)?.zone)
    }

    @Test
    fun `a grid stops at its last column and its last item`() {
        assertNull(inSection(DetailSection.SCREENSHOTS, 2).moved(1, 0, rich))
        assertNull(inSection(DetailSection.SCREENSHOTS, 4).moved(1, 0, rich))
        assertNull(inSection(DetailSection.SCREENSHOTS, 4).moved(0, 1, rich))
    }

    @Test
    fun `down onto a short last row lands on its last item`() {
        val third = inSection(DetailSection.SCREENSHOTS, 2)

        assertEquals(inSection(DetailSection.SCREENSHOTS, 4), third.moved(0, 1, rich))
    }

    @Test
    fun `a list moves one row at a time and stops at both ends`() {
        val first = inSection(DetailSection.DOCUMENTS, 0)

        assertEquals(inSection(DetailSection.DOCUMENTS, 1), first.moved(0, 1, rich))
        assertNull(first.moved(0, -1, rich))
        assertNull(inSection(DetailSection.DOCUMENTS, 1).moved(0, 1, rich))
        assertNull(first.moved(1, 0, rich))
        assertEquals(DetailZone.RAIL, first.moved(-1, 0, rich)?.zone)
    }

    @Test
    fun `achievements are entered on the first row`() {
        assertEquals(
            inSection(DetailSection.ACHIEVEMENTS, ACHIEVEMENT_FILTER_STOPS),
            onRail(DetailSection.ACHIEVEMENTS).moved(1, 0, rich)
        )
    }

    @Test
    fun `achievements with no rows are entered on the filter in force`() {
        val noLocked = rich.copy(achievementRowCount = 0, achievementFilter = AchievementFilter.LOCKED)

        assertEquals(
            inSection(DetailSection.ACHIEVEMENTS, AchievementFilter.LOCKED.ordinal),
            noLocked.railFocus(DetailSection.ACHIEVEMENTS).moved(1, 0, noLocked)
        )
    }

    @Test
    fun `up from the first achievement row lands on the filter in force`() {
        val unlockedOnly = rich.copy(achievementFilter = AchievementFilter.UNLOCKED)
        val firstRow = inSection(DetailSection.ACHIEVEMENTS, ACHIEVEMENT_FILTER_STOPS)

        assertEquals(
            inSection(DetailSection.ACHIEVEMENTS, AchievementFilter.UNLOCKED.ordinal),
            firstRow.moved(0, -1, unlockedOnly)
        )
    }

    @Test
    fun `the filters move left and right and drop onto the first row`() {
        val all = inSection(DetailSection.ACHIEVEMENTS, 0)
        val locked = inSection(DetailSection.ACHIEVEMENTS, 2)

        assertEquals(inSection(DetailSection.ACHIEVEMENTS, 1), all.moved(1, 0, rich))
        assertEquals(DetailZone.RAIL, all.moved(-1, 0, rich)?.zone)
        assertNull(locked.moved(1, 0, rich))
        assertEquals(inSection(DetailSection.ACHIEVEMENTS, ACHIEVEMENT_FILTER_STOPS), locked.moved(0, 1, rich))
        assertNull(all.moved(0, -1, rich))
    }

    @Test
    fun `achievement rows stop at the last row and return to the rail on left`() {
        val last = inSection(DetailSection.ACHIEVEMENTS, ACHIEVEMENT_FILTER_STOPS + 3)

        assertNull(last.moved(0, 1, rich))
        assertEquals(DetailZone.RAIL, last.moved(-1, 0, rich)?.zone)
        assertEquals(3, last.achievementRow)
        assertNull(inSection(DetailSection.ACHIEVEMENTS, 1).achievementRow)
    }

    @Test
    fun `back steps out to the rail and then leaves the screen`() {
        val inDocuments = inSection(DetailSection.DOCUMENTS, 1)

        assertEquals(DetailZone.RAIL, inDocuments.steppedOut(rich)?.zone)
        assertNull(onRail(DetailSection.DOCUMENTS).steppedOut(rich))
        assertNull(DetailFocus().steppedOut(bare))
    }

    @Test
    fun `a section the game loses falls back to Overview on Play`() {
        val shown = inSection(DetailSection.SCREENSHOTS, 4).within(bare)

        assertEquals(DetailSection.OVERVIEW, shown.section)
        assertEquals(OverviewStop.PLAY, bare.overviewStop(shown))
    }

    @Test
    fun `an index past a shrunken section is pulled back inside it`() {
        val fewer = rich.copy(relatedCount = 2)

        assertEquals(inSection(DetailSection.RELATED, 1), inSection(DetailSection.RELATED, 7).within(fewer))
    }
}
