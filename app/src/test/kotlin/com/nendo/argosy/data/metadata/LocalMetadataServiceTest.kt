package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.LocalMetadataState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LocalMetadataServiceTest {

    private class Scans {
        val calls = mutableListOf<Pair<String, Boolean>>()
    }

    private fun TestScope.service(
        store: FakeLocalMetadataStore,
        igdb: IgdbClient = FakeIgdbClient(),
        scans: Scans = Scans(),
        romFolder: String? = "/roms",
        onScan: (FakeLocalMetadataStore) -> Unit = {},
        audit: MissingCheckResult = MissingCheckResult(MissingCheckOutcome.CHECKED),
        providerSettings: MetadataProviderSettings = IGDB_SETTINGS,
        scanGate: CompletableDeferred<Unit>? = null
    ) = LocalMetadataService(
        scope = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob()),
        scan = { path, adopt ->
            scans.calls += path to adopt
            onScan(store)
            scanGate?.await()
        },
        romFolder = { romFolder },
        audit = { audit },
        store = store,
        chain = LocalMetadataChain(
            store,
            FakeHasheousClient(),
            igdb,
            FakeRetroAchievementsLookup(),
            FakeThumbnailProbe(),
            UnboundTitleIdResolver,
            StandardTestDispatcher(testScheduler)
        ),
        settings = { providerSettings }
    )

    private val chronoTrigger = FakeIgdbClient(
        search = ProviderResult.Found(listOf(IgdbGame(id = 7, name = "Chrono Trigger", summary = "Time travel")))
    )

    @Test
    fun `refresh re-queues pending, name matched and unmatched games only`() = runTest {
        val store = FakeLocalMetadataStore()
        val service = service(store)
        advanceUntilIdle()

        service.refresh()
        advanceUntilIdle()

        assertEquals(
            listOf(listOf(LocalMetadataState.PENDING, LocalMetadataState.MATCHED_NAME, LocalMetadataState.NO_MATCH)),
            store.requeued
        )
    }

    @Test
    fun `pending games left behind are picked up when the service starts`() = runTest {
        val store = FakeLocalMetadataStore(listOf(localGame(1), localGame(2, state = LocalMetadataState.MATCHED_HASH)))
        val service = service(store)
        advanceUntilIdle()

        assertEquals(listOf(1L to LocalMetadataState.NO_MATCH), store.stateWrites)
        assertFalse(service.progress.value.running)
    }

    @Test
    fun `a scan runs before the chain evaluates what it found`() = runTest {
        val store = FakeLocalMetadataStore()
        val scans = Scans()
        val service = service(store, scans = scans)
        advanceUntilIdle()

        store.games[9] = localGame(9)
        service.scanAndEnrich("/roms")
        advanceUntilIdle()

        assertEquals(listOf("/roms" to true), scans.calls)
        assertEquals(listOf(9L to LocalMetadataState.NO_MATCH), store.stateWrites)
    }

    @Test
    fun `a setup scan waits for a running rescan to finish before it starts`() = runTest {
        val store = FakeLocalMetadataStore()
        val scans = Scans()
        val gate = CompletableDeferred<Unit>()
        val service = service(store, scans = scans, scanGate = gate)
        advanceUntilIdle()

        assertTrue(service.rescan(LocalRescanMode.NEW_GAMES))
        advanceUntilIdle()
        service.scanAndEnrich("/roms")
        advanceUntilIdle()

        assertEquals(listOf("/roms" to false), scans.calls)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("/roms" to false, "/roms" to true), scans.calls)
    }

    @Test
    fun `a game whose providers are unreachable stays pending after the pass`() = runTest {
        val store = FakeLocalMetadataStore(listOf(localGame(3)))
        val service = service(store, igdb = FakeIgdbClient(search = ProviderResult.NetworkError))
        advanceUntilIdle()

        assertEquals(LocalMetadataState.PENDING, store.games.getValue(3).metadataState)
        assertEquals(1, store.pendingIds().size)
        assertFalse(service.progress.value.running)
    }

    @Test
    fun `a rescan for new games scans without adopting RomM games and enriches only the new files`() = runTest {
        val store = FakeLocalMetadataStore(
            listOf(
                localGame(1, state = LocalMetadataState.MATCHED_NAME),
                localGame(2, state = LocalMetadataState.NO_MATCH)
            )
        )
        val scans = Scans()
        val service = service(store, scans = scans, onScan = { it.games[10] = localGame(10) })
        advanceUntilIdle()

        assertTrue(service.rescan(LocalRescanMode.NEW_GAMES))
        advanceUntilIdle()

        assertEquals(listOf("/roms" to false), scans.calls)
        assertTrue(store.requeued.isEmpty())
        assertEquals(setOf(10L), store.writtenGameIds)
        assertEquals(LocalMetadataState.MATCHED_NAME, store.games.getValue(1).metadataState)
        assertFalse(service.progress.value.running)
    }

    @Test
    fun `an update rescan rewrites every matched local game except manual and RomM ones`() = runTest {
        val store = FakeLocalMetadataStore(
            listOf(
                localGame(1, state = LocalMetadataState.MATCHED_HASH),
                localGame(2, state = LocalMetadataState.MATCHED_NAME),
                localGame(3, state = LocalMetadataState.NO_MATCH),
                localGame(4, state = LocalMetadataState.MANUAL),
                localGame(5, source = GameSource.ROMM_SYNCED, state = null)
            )
        )
        val service = service(store, igdb = chronoTrigger)
        advanceUntilIdle()

        service.rescan(LocalRescanMode.NEW_AND_MATCHED)
        advanceUntilIdle()

        assertTrue(store.requeued.isEmpty())
        assertEquals(listOf(1L, 2L, 3L), store.metadataWrites.map { it.first })
        assertTrue(store.metadataWrites.all { it.second.description == "Time travel" })
        assertTrue(store.replacingWrites.isEmpty())
        assertFalse(4L in store.writtenGameIds)
        assertFalse(5L in store.writtenGameIds)
        assertEquals(LocalMetadataState.MANUAL, store.games.getValue(4).metadataState)
    }

    @Test
    fun `an update rescan that finds no match leaves a matched game's data and state alone`() = runTest {
        val store = FakeLocalMetadataStore(
            listOf(
                localGame(1, state = LocalMetadataState.MATCHED_HASH),
                localGame(2, state = LocalMetadataState.MATCHED_NAME)
            )
        )
        val service = service(store, igdb = FakeIgdbClient(search = ProviderResult.NotFound))
        advanceUntilIdle()

        service.rescan(LocalRescanMode.NEW_AND_MATCHED)
        advanceUntilIdle()

        assertTrue(store.writtenGameIds.isEmpty())
        assertEquals(LocalMetadataState.MATCHED_HASH, store.games.getValue(1).metadataState)
        assertEquals(LocalMetadataState.MATCHED_NAME, store.games.getValue(2).metadataState)
    }

    @Test
    fun `an update rescan without IGDB credentials or providers leaves matched games alone`() = runTest {
        val store = FakeLocalMetadataStore(listOf(localGame(1, state = LocalMetadataState.MATCHED_NAME)))
        val offline = MetadataProviderSettings(
            hasheousEnabled = false,
            libretroThumbnailsEnabled = false,
            igdb = null,
            raWebApiKey = null
        )
        val service = service(store, igdb = chronoTrigger, providerSettings = offline)
        advanceUntilIdle()

        service.rescan(LocalRescanMode.NEW_AND_MATCHED)
        advanceUntilIdle()

        assertTrue(store.writtenGameIds.isEmpty())
        assertEquals(LocalMetadataState.MATCHED_NAME, store.games.getValue(1).metadataState)
    }

    @Test
    fun `a game left unmatched by an update rescan takes the cleaned file name as its title`() = runTest {
        val store = FakeLocalMetadataStore(
            listOf(
                localGame(
                    1,
                    title = "Legend of Zelda, The - Ocarina of Time 3D (USA)",
                    state = LocalMetadataState.NO_MATCH,
                    platformSlug = "3ds",
                    localPath = "/nonexistent/roms/3ds/Legend of Zelda, The - Ocarina of Time 3D (USA).3ds"
                )
            )
        )
        val service = service(store)
        advanceUntilIdle()

        service.rescan(LocalRescanMode.NEW_AND_MATCHED)
        advanceUntilIdle()

        assertEquals("The Legend of Zelda - Ocarina of Time 3D", store.metadataWrites.single().second.title)
        assertTrue(store.replacingWrites.isEmpty())
        assertEquals(LocalMetadataState.NO_MATCH, store.games.getValue(1).metadataState)
    }

    @Test
    fun `a game missing its file is skipped by an update rescan`() = runTest {
        val store = FakeLocalMetadataStore(
            listOf(localGame(1, state = LocalMetadataState.NO_MATCH, hasFileOnDisk = false))
        )
        val service = service(store, igdb = chronoTrigger)
        advanceUntilIdle()

        service.rescan(LocalRescanMode.NEW_AND_MATCHED)
        advanceUntilIdle()

        assertTrue(store.writtenGameIds.isEmpty())
        assertEquals(LocalMetadataState.NO_MATCH, store.games.getValue(1).metadataState)
    }

    @Test
    fun `a rescan without a rom folder scans nothing and reports it`() = runTest {
        val store = FakeLocalMetadataStore()
        val scans = Scans()
        val service = service(store, scans = scans, romFolder = null)
        advanceUntilIdle()

        service.rescan(LocalRescanMode.NEW_GAMES)
        advanceUntilIdle()

        assertTrue(scans.calls.isEmpty())
        assertEquals(LocalRescanResult.NoRomFolder, service.lastRescan.value)
    }

    @Test
    fun `a second rescan while one runs does not start`() = runTest {
        val store = FakeLocalMetadataStore()
        val scans = Scans()
        val service = service(store, scans = scans)
        advanceUntilIdle()

        assertTrue(service.rescan(LocalRescanMode.NEW_GAMES))
        assertFalse(service.rescan(LocalRescanMode.NEW_AND_MATCHED))
        advanceUntilIdle()

        assertEquals(1, scans.calls.size)
    }

    @Test
    fun `the missing-file result of a rescan is reported`() = runTest {
        val store = FakeLocalMetadataStore()
        val outcome = MissingCheckResult(MissingCheckOutcome.FOLDER_UNREACHABLE)
        val service = service(store, audit = outcome)
        advanceUntilIdle()

        service.rescan(LocalRescanMode.NEW_GAMES)
        advanceUntilIdle()

        assertEquals(LocalRescanResult.Completed(LocalRescanMode.NEW_GAMES, outcome), service.lastRescan.value)
    }
}
