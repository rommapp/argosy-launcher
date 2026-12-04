package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.LocalMetadataState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalMetadataChainTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val chronoTrigger = IgdbGame(
        id = 1234,
        name = "Chrono Trigger",
        summary = "Time travel.",
        releaseYear = 1995,
        genres = listOf("Role-playing (RPG)"),
        coverUrl = "https://images.igdb.com/igdb/image/upload/t_cover_big/co1.jpg"
    )

    private fun chain(
        store: LocalMetadataStore,
        igdb: IgdbClient = FakeIgdbClient(),
        hasheous: HasheousClient = FakeHasheousClient(),
        probe: ThumbnailProbe = FakeThumbnailProbe()
    ) = LocalMetadataChain(store, hasheous, igdb, FakeRetroAchievementsLookup(), probe, UnboundTitleIdResolver)

    @Test
    fun `a game RomM owns is never written`() = runTest {
        val romm = localGame(1, source = GameSource.ROMM_SYNCED, state = null)
        val store = FakeLocalMetadataStore(listOf(romm))
        val igdb = FakeIgdbClient(search = ProviderResult.Found(listOf(chronoTrigger)))

        val result = chain(store, igdb).enrich(romm.id, IGDB_SETTINGS)

        assertNull(result)
        assertTrue(store.writtenGameIds.isEmpty())
        assertTrue(igdb.queries.isEmpty())
    }

    @Test
    fun `a manually matched local game is never written`() = runTest {
        val manual = localGame(2, state = LocalMetadataState.MANUAL)
        val store = FakeLocalMetadataStore(listOf(manual))
        val igdb = FakeIgdbClient(search = ProviderResult.Found(listOf(chronoTrigger)))

        val result = chain(store, igdb).enrich(manual.id, IGDB_SETTINGS)

        assertNull(result)
        assertTrue(store.writtenGameIds.isEmpty())
    }

    @Test
    fun `a network failure leaves the game pending with no metadata written`() = runTest {
        val game = localGame(3)
        val store = FakeLocalMetadataStore(listOf(game))
        val igdb = FakeIgdbClient(search = ProviderResult.NetworkError)

        val result = chain(store, igdb).enrich(game.id, IGDB_SETTINGS)

        assertEquals(LocalMetadataState.PENDING, result)
        assertTrue(store.metadataWrites.isEmpty())
        assertTrue(store.artWrites.isEmpty())
        assertTrue(store.stateWrites.isEmpty())
        assertEquals(LocalMetadataState.PENDING, store.games.getValue(game.id).metadataState)
    }

    @Test
    fun `a hasheous network failure leaves a hashed cartridge pending`() = runTest {
        val rom = temp.newFile("Chrono Trigger (USA).sfc").apply { writeBytes(ByteArray(1024) { it.toByte() }) }
        val game = localGame(4, localPath = rom.absolutePath)
        val store = FakeLocalMetadataStore(listOf(game))
        val igdb = FakeIgdbClient(search = ProviderResult.Found(listOf(chronoTrigger)))

        val result = chain(store, igdb, FakeHasheousClient(ProviderResult.NetworkError)).enrich(game.id, IGDB_SETTINGS)

        assertEquals(LocalMetadataState.PENDING, result)
        assertEquals(listOf(game.id), store.hashWrites)
        assertTrue(store.metadataWrites.isEmpty())
        assertTrue(store.stateWrites.isEmpty())
        assertTrue(igdb.queries.isEmpty())
    }

    @Test
    fun `a cleaned file name matching an igdb title stores a name match`() = runTest {
        val game = localGame(5)
        val store = FakeLocalMetadataStore(listOf(game))
        val igdb = FakeIgdbClient(search = ProviderResult.Found(listOf(chronoTrigger)))

        val result = chain(store, igdb).enrich(game.id, IGDB_SETTINGS)

        assertEquals(LocalMetadataState.MATCHED_NAME, result)
        assertEquals(listOf("Chrono Trigger"), igdb.queries)
        val update = store.metadataWrites.single().second
        assertEquals(1234L, update.igdbId)
        assertEquals("Time travel.", update.description)
        assertEquals(listOf(chronoTrigger.coverUrl), store.artWrites.single().second.coverUrls)
        assertEquals(listOf(game.id to LocalMetadataState.MATCHED_NAME), store.stateWrites)
    }

    @Test
    fun `a name igdb spells without spaces is found by searching it without spaces`() = runTest {
        val game = localGame(8, localPath = "/nonexistent/roms/gc/Micro Machines (Europe) (En,Fr,De,Es,It).rvz")
        val store = FakeLocalMetadataStore(listOf(game))
        val microMachines = chronoTrigger.copy(id = 94846, name = "MicroMachines")
        val igdb = FakeIgdbClient(searchByQuery = mapOf("MicroMachines" to ProviderResult.Found(listOf(microMachines))))

        val result = chain(store, igdb).enrich(game.id, IGDB_SETTINGS)

        assertEquals(LocalMetadataState.MATCHED_NAME, result)
        assertEquals(listOf("Micro Machines", "MicroMachines"), igdb.queries)
        assertEquals(94846L, store.metadataWrites.single().second.igdbId)
    }

    @Test
    fun `a matching first search makes no second request`() = runTest {
        val game = localGame(9)
        val store = FakeLocalMetadataStore(listOf(game))
        val igdb = FakeIgdbClient(search = ProviderResult.Found(listOf(chronoTrigger)))

        chain(store, igdb).enrich(game.id, IGDB_SETTINGS)

        assertEquals(listOf("Chrono Trigger"), igdb.queries)
    }

    @Test
    fun `search results that do not name the game are a miss`() = runTest {
        val game = localGame(6)
        val store = FakeLocalMetadataStore(listOf(game))
        val igdb = FakeIgdbClient(search = ProviderResult.Found(listOf(chronoTrigger.copy(name = "Chrono Cross"))))

        val result = chain(store, igdb).enrich(game.id, IGDB_SETTINGS)

        assertEquals(LocalMetadataState.NO_MATCH, result)
        assertNull(store.metadataWrites.single().second.igdbId)
    }

    @Test
    fun `without igdb credentials the search is skipped and the game is a miss`() = runTest {
        val game = localGame(7)
        val store = FakeLocalMetadataStore(listOf(game))
        val igdb = FakeIgdbClient(search = ProviderResult.Found(listOf(chronoTrigger)))

        val result = chain(store, igdb).enrich(game.id, IGDB_SETTINGS.copy(igdb = null))

        assertEquals(LocalMetadataState.NO_MATCH, result)
        assertTrue(igdb.queries.isEmpty())
    }

    @Test
    fun `a hasheous hash match stores a hash match and its ids`() = runTest {
        val rom = temp.newFile("Chrono Trigger (USA).sfc").apply { writeBytes(ByteArray(2048) { 7 }) }
        val game = localGame(8, localPath = rom.absolutePath)
        val store = FakeLocalMetadataStore(listOf(game))
        val hasheous = FakeHasheousClient(
            ProviderResult.Found(HasheousMatch(55, "Chrono Trigger", "Chrono Trigger (USA)", 1234, 319))
        )
        val igdb = FakeIgdbClient(details = ProviderResult.Found(chronoTrigger))

        val result = chain(store, igdb, hasheous).enrich(game.id, IGDB_SETTINGS)

        assertEquals(LocalMetadataState.MATCHED_HASH, result)
        val update = store.metadataWrites.single().second
        assertEquals(1234L, update.igdbId)
        assertEquals(319L, update.raId)
        assertEquals(55L, update.hasheousId)
        assertTrue(igdb.queries.isEmpty())
    }
}
