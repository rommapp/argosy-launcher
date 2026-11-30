package com.nendo.argosy.ui.screens.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaDetailSeasonsStateTest {

    private val season = MediaSeasonUi(itemId = "s1", name = "Season 1", seasonNumber = 1, episodeCount = 10)

    @Test
    fun `a failed refresh with no seasons marks them unavailable without an episodes error`() {
        val state = MediaDetailUiState(mode = MediaDetailMode.SERIES).afterSeasonsRefreshFailed()

        assertTrue(state.seasonsUnavailable)
        assertNull(state.episodesErrorMessage)
    }

    @Test
    fun `seasons arriving after a failed refresh clear the unavailable state`() {
        val failed = MediaDetailUiState(mode = MediaDetailMode.SERIES).afterSeasonsRefreshFailed()

        val state = failed.withSeasons(listOf(season), seasonIndex = 0)

        assertFalse(state.seasonsUnavailable)
        assertEquals(listOf(season), state.seasons)
    }

    @Test
    fun `an empty seasons emission after a failed refresh keeps the unavailable state`() {
        val failed = MediaDetailUiState(mode = MediaDetailMode.SERIES).afterSeasonsRefreshFailed()

        assertTrue(failed.withSeasons(emptyList(), seasonIndex = 0).seasonsUnavailable)
    }

    @Test
    fun `a failed refresh with seasons cached leaves them available`() {
        val cached = MediaDetailUiState(mode = MediaDetailMode.SERIES).withSeasons(listOf(season), seasonIndex = 0)

        val state = cached.afterSeasonsRefreshFailed()

        assertFalse(state.seasonsUnavailable)
        assertEquals(listOf(season), state.seasons)
    }
}
