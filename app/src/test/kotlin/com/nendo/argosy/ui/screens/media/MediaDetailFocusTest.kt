package com.nendo.argosy.ui.screens.media

import com.nendo.argosy.ui.detail.DetailZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaDetailFocusTest {

    private val movie = MediaDetailLayout(
        sections = listOf(MediaDetailSection.OVERVIEW, MediaDetailSection.CAST, MediaDetailSection.SIMILAR),
        overviewStops = listOf(
            MediaOverviewStop.OPTIONS,
            MediaOverviewStop.FAVORITE,
            MediaOverviewStop.DOWNLOAD,
            MediaOverviewStop.PLAY,
            MediaOverviewStop.DESCRIPTION
        ),
        castCount = 5,
        castColumns = 3,
        similarCount = 2,
        similarColumns = 3
    )

    private val show = MediaDetailLayout(
        sections = listOf(MediaDetailSection.OVERVIEW, MediaDetailSection.EPISODES),
        seasonCount = 3,
        seasonIndex = 1,
        episodeCount = 4
    )

    private fun overview(index: Int) = MediaDetailFocus(MediaDetailSection.OVERVIEW, DetailZone.SECTION, index)

    private fun episodes(index: Int) = MediaDetailFocus(MediaDetailSection.EPISODES, DetailZone.SECTION, index)

    private fun MediaFocusMove.focus(): MediaDetailFocus = (this as MediaFocusMove.Focus).focus

    @Test
    fun `overview is entered on Play`() {
        assertEquals(3, movie.entryIndex(MediaDetailSection.OVERVIEW))
        assertEquals(2, show.entryIndex(MediaDetailSection.OVERVIEW))
        assertEquals(MediaOverviewStop.PLAY, movie.overviewStop(overview(3)))
    }

    @Test
    fun `the button row moves sideways and leaves from Options`() {
        assertEquals(2, overview(3).moved(-1, 0, movie).focus().index)
        assertEquals(MediaFocusMove.None, overview(3).moved(1, 0, movie))
        assertEquals(DetailZone.RAIL, overview(0).moved(-1, 0, movie).focus().zone)
    }

    @Test
    fun `the description sits under the buttons and returns to Play`() {
        assertEquals(4, overview(1).moved(0, 1, movie).focus().index)
        assertEquals(3, overview(4).moved(0, -1, movie).focus().index)
        assertEquals(DetailZone.RAIL, overview(4).moved(-1, 0, movie).focus().zone)
        assertEquals(MediaFocusMove.None, overview(4).moved(1, 0, movie))
        assertEquals(MediaFocusMove.None, overview(1).moved(0, 1, show))
    }

    @Test
    fun `the rail walks its sections and enters one on Right`() {
        val rail = show.railFocus(MediaDetailSection.OVERVIEW)
        val onEpisodes = rail.moved(0, 1, show).focus()

        assertEquals(MediaDetailSection.EPISODES, onEpisodes.section)
        assertEquals(DetailZone.RAIL, onEpisodes.zone)
        assertEquals(MediaFocusMove.None, rail.moved(0, -1, show))
        assertEquals(episodes(1), onEpisodes.moved(1, 0, show).focus())
    }

    @Test
    fun `episodes are entered on the first row ahead of the season strip`() {
        assertEquals(1, show.entryIndex(MediaDetailSection.EPISODES))
        assertEquals(0, show.episodeRow(episodes(1)))
        assertNull(show.episodeRow(episodes(0)))
        assertTrue(show.onSeasonStrip(episodes(0)))
        assertFalse(show.onSeasonStrip(episodes(1)))
    }

    @Test
    fun `the season strip changes season sideways and leaves from the first season`() {
        assertEquals(MediaFocusMove.Season(-1), episodes(0).moved(-1, 0, show))
        assertEquals(MediaFocusMove.Season(1), episodes(0).moved(1, 0, show))
        assertEquals(DetailZone.RAIL, episodes(0).moved(-1, 0, show.copy(seasonIndex = 0)).focus().zone)
        assertEquals(MediaFocusMove.None, episodes(0).moved(1, 0, show.copy(seasonIndex = 2)))
        assertEquals(MediaFocusMove.None, episodes(0).moved(0, -1, show))
        assertEquals(1, episodes(0).moved(0, 1, show).focus().index)
    }

    @Test
    fun `episode rows walk the list, reach the strip from the top and leave by the left`() {
        assertEquals(0, episodes(1).moved(0, -1, show).focus().index)
        assertEquals(3, episodes(2).moved(0, 1, show).focus().index)
        assertEquals(MediaFocusMove.None, episodes(4).moved(0, 1, show))
        assertEquals(DetailZone.RAIL, episodes(3).moved(-1, 0, show).focus().zone)
        assertEquals(MediaFocusMove.None, episodes(3).moved(1, 0, show))
    }

    @Test
    fun `a show with no season strip starts its rows at zero`() {
        val flat = show.copy(seasonCount = 0, episodeCount = 2)

        assertEquals(0, flat.entryIndex(MediaDetailSection.EPISODES))
        assertEquals(1, flat.episodeRow(episodes(1)))
        assertEquals(MediaFocusMove.None, episodes(0).moved(0, -1, flat))
    }

    @Test
    fun `a missing section falls back to overview and an empty one keeps the rail`() {
        val cast = MediaDetailFocus(MediaDetailSection.CAST, DetailZone.SECTION, 4)
        val empty = show.copy(seasonCount = 0, episodeCount = 0)

        assertEquals(overview(2), cast.within(show))
        assertEquals(DetailZone.RAIL, episodes(3).within(empty).zone)
        assertEquals(4, MediaDetailFocus(MediaDetailSection.CAST, DetailZone.SECTION, 9).within(movie).index)
    }

    @Test
    fun `the cast grid returns to the rail from its leading column`() {
        val cast = MediaDetailFocus(MediaDetailSection.CAST, DetailZone.SECTION, 3)

        assertEquals(DetailZone.RAIL, cast.moved(-1, 0, movie).focus().zone)
        assertEquals(4, cast.moved(1, 0, movie).focus().index)
        assertEquals(0, cast.moved(0, -1, movie).focus().index)
    }

    @Test
    fun `the shoulders wrap the rail and Back steps out of a section first`() {
        val stepped = overview(2).steppedAlongRail(-1, show)

        assertEquals(MediaDetailSection.EPISODES, stepped?.section)
        assertEquals(DetailZone.SECTION, stepped?.zone)
        assertEquals(DetailZone.RAIL, episodes(2).steppedOut(show)?.zone)
        assertNull(show.railFocus(MediaDetailSection.EPISODES).steppedOut(show))
        assertNull(overview(0).steppedOut(MediaDetailLayout()))
        assertNull(overview(0).steppedAlongRail(1, MediaDetailLayout()))
    }
}
