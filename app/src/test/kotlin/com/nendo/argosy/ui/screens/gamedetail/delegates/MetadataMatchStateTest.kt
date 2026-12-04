package com.nendo.argosy.ui.screens.gamedetail.delegates

import com.nendo.argosy.data.metadata.MetadataMatchCandidate
import com.nendo.argosy.data.metadata.MetadataSearchResult
import org.junit.Assert.assertEquals
import org.junit.Test

class MetadataMatchStateTest {

    private val loading = MetadataMatchState(visible = true, query = "Chrono")

    @Test
    fun `a failed search shows the error state`() {
        assertEquals(MatchPhase.ERROR, loading.withSearchResult(MetadataSearchResult.Failed).phase)
    }

    @Test
    fun `a search without igdb shows the set-up state`() {
        assertEquals(MatchPhase.NEEDS_IGDB, loading.withSearchResult(MetadataSearchResult.NotConfigured).phase)
    }

    @Test
    fun `no candidates shows the empty state`() {
        assertEquals(MatchPhase.EMPTY, loading.withSearchResult(MetadataSearchResult.Found(emptyList())).phase)
    }

    @Test
    fun `candidates become rows with the first one focused`() {
        val state = loading.withSearchResult(
            MetadataSearchResult.Found(listOf(MetadataMatchCandidate(1234, "Chrono Trigger", 1995, "cover")))
        )

        assertEquals(MatchPhase.RESULTS, state.phase)
        assertEquals(listOf(MatchCandidateUi(1234, "Chrono Trigger", 1995, "cover")), state.results)
        assertEquals(1, state.focusIndex)
    }
}
