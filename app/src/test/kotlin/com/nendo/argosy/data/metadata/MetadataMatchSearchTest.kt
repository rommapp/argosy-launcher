package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.LocalMetadataState
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataMatchSearchTest {

    private val chrono = IgdbGame(id = 1234, name = "Chrono Trigger", releaseYear = 1995)

    private fun search(
        store: FakeLocalMetadataStore,
        igdb: IgdbClient,
        settings: MetadataProviderSettings = IGDB_SETTINGS
    ) = MetadataMatchSearch(store, igdb, mockk { coEvery { read() } returns settings })

    @Test
    fun `search without credentials is not configured`() = runTest {
        val result = search(FakeLocalMetadataStore(listOf(localGame(1))), FakeIgdbClient(), IGDB_SETTINGS.copy(igdb = null))
            .search(1, "Chrono")

        assertEquals(MetadataSearchResult.NotConfigured, result)
    }

    @Test
    fun `search reports a network failure as failed and no hit as an empty list`() = runTest {
        val store = FakeLocalMetadataStore(listOf(localGame(1)))

        assertEquals(
            MetadataSearchResult.Failed,
            search(store, FakeIgdbClient(search = ProviderResult.NetworkError)).search(1, "Chrono")
        )
        assertEquals(
            MetadataSearchResult.Found(emptyList()),
            search(store, FakeIgdbClient(search = ProviderResult.NotFound)).search(1, "Chrono")
        )
        assertEquals(
            MetadataSearchResult.NotConfigured,
            search(store, FakeIgdbClient(search = ProviderResult.Unauthorized)).search(1, "Chrono")
        )
    }

    @Test
    fun `search hits become candidates`() = runTest {
        val result = search(
            FakeLocalMetadataStore(listOf(localGame(1))),
            FakeIgdbClient(search = ProviderResult.Found(listOf(chrono)))
        ).search(1, "Chrono")

        assertEquals(MetadataSearchResult.Found(listOf(MetadataMatchCandidate(1234, "Chrono Trigger", 1995, null))), result)
    }

    @Test
    fun `apply marks the game manual and writes the match`() = runTest {
        val store = FakeLocalMetadataStore(listOf(localGame(1, state = LocalMetadataState.NO_MATCH)))

        val result = search(store, FakeIgdbClient(details = ProviderResult.Found(chrono))).applyMatch(1, 1234)

        assertEquals(MetadataApplyResult.Applied, result)
        assertEquals(LocalMetadataState.MANUAL, store.games.getValue(1).metadataState)
        assertEquals(1234L, store.metadataWrites.single().second.igdbId)
    }

    @Test
    fun `a failed fetch writes nothing and reports failed`() = runTest {
        val store = FakeLocalMetadataStore(listOf(localGame(1)))

        val result = search(store, FakeIgdbClient(details = ProviderResult.NetworkError)).applyMatch(1, 1234)

        assertEquals(MetadataApplyResult.Failed, result)
        assertTrue(store.writtenGameIds.isEmpty())
    }

    @Test
    fun `a game RomM owns is never rematched`() = runTest {
        val store = FakeLocalMetadataStore(listOf(localGame(1, source = GameSource.ROMM_SYNCED, state = null)))

        val result = search(store, FakeIgdbClient(details = ProviderResult.Found(chrono))).applyMatch(1, 1234)

        assertEquals(MetadataApplyResult.Failed, result)
        assertTrue(store.writtenGameIds.isEmpty())
    }
}
