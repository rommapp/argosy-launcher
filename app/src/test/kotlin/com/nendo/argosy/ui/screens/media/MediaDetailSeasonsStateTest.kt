package com.nendo.argosy.ui.screens.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaDetailSeasonsStateTest {

    private val season = MediaSeasonUi(itemId = "s1", name = "Season 1", seasonNumber = 1, episodeCount = 10)
    private val series = MediaDetailUiState(mode = MediaDetailMode.SERIES)

    @Test
    fun `a running refresh with no seasons is loading, not empty`() {
        val state = series.seasonsRefreshStarted()

        assertTrue(state.seasonsLoading)
        assertFalse(state.seasonsUnavailable)
    }

    @Test
    fun `a running refresh over stored seasons shows them instead of loading`() {
        val state = series.seasonsRefreshStarted().withSeasons(listOf(season), seasonIndex = 0)

        assertFalse(state.seasonsLoading)
        assertEquals(listOf(season), state.seasons)
    }

    @Test
    fun `a refresh that arrives with no seasons ends loading without an error`() {
        val state = series.seasonsRefreshStarted().seasonsRefreshEnded(arrived = true)

        assertFalse(state.seasonsLoading)
        assertFalse(state.seasonsUnavailable)
    }

    @Test
    fun `a failed refresh with no seasons marks them unavailable without an episodes error`() {
        val state = series.seasonsRefreshStarted().seasonsRefreshEnded(arrived = false)

        assertTrue(state.seasonsUnavailable)
        assertFalse(state.seasonsLoading)
        assertNull(state.episodesErrorMessage)
    }

    @Test
    fun `seasons arriving after a failed refresh clear the unavailable state`() {
        val failed = series.seasonsRefreshStarted().seasonsRefreshEnded(arrived = false)

        val state = failed.withSeasons(listOf(season), seasonIndex = 0)

        assertFalse(state.seasonsUnavailable)
        assertEquals(listOf(season), state.seasons)
    }

    @Test
    fun `an empty seasons emission after a failed refresh keeps the unavailable state`() {
        val failed = series.seasonsRefreshStarted().seasonsRefreshEnded(arrived = false)

        assertTrue(failed.withSeasons(emptyList(), seasonIndex = 0).seasonsUnavailable)
    }

    @Test
    fun `a failed refresh with seasons cached leaves them available`() {
        val cached = series.withSeasons(listOf(season), seasonIndex = 0)

        val state = cached.seasonsRefreshStarted().seasonsRefreshEnded(arrived = false)

        assertFalse(state.seasonsUnavailable)
        assertEquals(listOf(season), state.seasons)
    }
}
