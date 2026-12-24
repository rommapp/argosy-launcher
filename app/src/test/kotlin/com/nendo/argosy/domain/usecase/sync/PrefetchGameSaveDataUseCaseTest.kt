package com.nendo.argosy.domain.usecase.sync

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameDiscDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.sync.fixtures.downloadAndCacheSave
import com.nendo.argosy.data.sync.fixtures.getActiveChannel
import com.nendo.argosy.data.sync.fixtures.invoke
import com.nendo.argosy.domain.model.UnifiedSaveEntry
import com.nendo.argosy.domain.usecase.save.GetUnifiedSavesUseCase
import com.nendo.argosy.domain.usecase.state.GetUnifiedStatesUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant

private const val GAME_ID = 3L
private const val ROMM_ID = 900L

class PrefetchGameSaveDataUseCaseTest {

    private val gameDao: GameDao = mockk(relaxed = true)
    private val gameFileDao: GameFileDao = mockk(relaxed = true)
    private val gameDiscDao: GameDiscDao = mockk(relaxed = true)
    private val activeSaveRepository: ActiveSaveRepository = mockk(relaxed = true)
    private val getUnifiedSaves: GetUnifiedSavesUseCase = mockk(relaxed = true)
    private val getUnifiedStates: GetUnifiedStatesUseCase = mockk(relaxed = true)
    private val saveSyncRepository: SaveSyncRepository = mockk(relaxed = true)
    private val saveCacheDao: SaveCacheDao = mockk(relaxed = true)
    private val syncPreferencesRepository: SyncPreferencesRepository = mockk(relaxed = true)

    private fun useCase() = PrefetchGameSaveDataUseCase(
        gameDao, gameFileDao, gameDiscDao, activeSaveRepository,
        getUnifiedSaves, getUnifiedStates, saveSyncRepository, saveCacheDao, syncPreferencesRepository,
        com.nendo.argosy.data.emulator.VariantResolver(gameFileDao), snapshotRouter
    )

    private val snapshotRouter = mockk<com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter>(relaxed = true)
    private val french = com.nendo.argosy.data.sync.SaveVersion(GAME_ID, 62L)

    private fun lastPlayedFrench() {
        arrange()
        val rom = java.io.File.createTempFile("Test (France)", ".sfc").apply { deleteOnExit() }
        coEvery { gameDao.getById(GAME_ID) } returns game().copy(lastPlayedFileId = 40L)
        coEvery { gameFileDao.getById(40L) } returns com.nendo.argosy.data.local.entity.GameFileEntity(
            id = 40L, gameId = GAME_ID, rommFileId = french.romFileId, fileName = rom.name, filePath = "roms",
            category = "game", fileSize = 1L, localPath = rom.absolutePath, isLaunchTarget = true
        )
        coEvery { activeSaveRepository.getActiveChannel(french) } returns "Speedrun"
    }

    @Test
    fun `the version played last is fetched from its own channel, and the main one is left alone`() = runTest {
        lastPlayedFrench()
        coEvery { snapshotRouter.handles(french) } returns true

        useCase()(GAME_ID)

        coVerify(exactly = 1) { snapshotRouter.cacheCurrent(french, "Speedrun") }
        coVerify(exactly = 0) { saveSyncRepository.downloadAndCacheSave(any(), any(), any(), any()) }
    }

    @Test
    fun `an older server is asked for nothing when another version was played last`() = runTest {
        lastPlayedFrench()
        coEvery { snapshotRouter.handles(french) } returns false

        useCase()(GAME_ID)

        coVerify(exactly = 0) { snapshotRouter.cacheCurrent(any(), any()) }
        coVerify(exactly = 0) { saveSyncRepository.downloadAndCacheSave(any(), any(), any(), any()) }
    }

    @Test
    fun `a server save whose bytes are already cached is not downloaded again`() = runTest {
        arrange()
        val duplicate = serverEntry(77L).also { every { it.serverContentHash } returns "99cb" }
        val fresh = serverEntry(78L).also { every { it.serverContentHash } returns "dcd0" }
        coEvery { getUnifiedSaves(GAME_ID, true, any()) } returns listOf(duplicate, fresh)
        coEvery { saveCacheDao.getByGameAndHash(GAME_ID, 0L, any(), "99cb") } returns mockk(relaxed = true)
        coEvery { saveCacheDao.getByGameAndHash(GAME_ID, 0L, any(), "dcd0") } returns null

        useCase()(GAME_ID)

        coVerify(exactly = 0) { saveSyncRepository.downloadAndCacheSave(77L, any(), any(), any()) }
        coVerify(exactly = 1) { saveSyncRepository.downloadAndCacheSave(78L, GAME_ID, "primary", activate = false) }
    }

    @Test
    fun `a server save in no slot is left for the sync that knows its channel`() = runTest {
        arrange()
        val unslotted = serverEntry(79L).also {
            every { it.isArchival } returns true
            every { it.channelName } returns null
        }
        coEvery { getUnifiedSaves(GAME_ID, true, any()) } returns listOf(unslotted, serverEntry(78L))

        useCase()(GAME_ID)

        coVerify(exactly = 0) { saveSyncRepository.downloadAndCacheSave(79L, any(), any(), any()) }
        coVerify(exactly = 1) { saveSyncRepository.downloadAndCacheSave(78L, GAME_ID, "primary", activate = false) }
    }

    private fun game(rommId: Long? = ROMM_ID, localPath: String? = "/roms/test.sfc") = GameEntity(
        id = GAME_ID,
        title = "Test",
        sortTitle = "test",
        platformId = 1L,
        platformSlug = "snes",
        rommId = rommId,
        igdbId = null,
        localPath = localPath,
        source = GameSource.ROMM_SYNCED
    )

    private fun serverEntry(id: Long) = mockk<UnifiedSaveEntry>(relaxed = true).also {
        every { it.source } returns UnifiedSaveEntry.Source.SERVER
        every { it.serverSaveId } returns id
        every { it.channelName } returns "primary"
        every { it.timestamp } returns Instant.EPOCH
    }

    private fun arrange(
        syncEnabled: Boolean = true,
        rommId: Long? = ROMM_ID,
        localPath: String? = "/roms/test.sfc",
        downloadedFiles: Int = 0,
        downloadedDiscs: Int = 0
    ) {
        every { syncPreferencesRepository.preferences } returns
            MutableStateFlow(SyncPreferences(saveSyncEnabled = syncEnabled))
        coEvery { gameDao.getById(GAME_ID) } returns game(rommId, localPath)
        coEvery { gameFileDao.getDownloadedCount(GAME_ID) } returns downloadedFiles
        coEvery { gameDiscDao.getDownloadedDiscCount(GAME_ID) } returns downloadedDiscs
        coEvery { activeSaveRepository.getActiveChannel(GAME_ID) } returns "primary"
        coEvery { getUnifiedSaves(GAME_ID, true, any()) } returns emptyList()
    }

    @Test
    fun `server-only saves are pulled into the cache`() = runTest {
        arrange()
        coEvery { getUnifiedSaves(GAME_ID, true, any()) } returns listOf(serverEntry(77L))

        useCase()(GAME_ID)

        coVerify { saveSyncRepository.downloadAndCacheSave(77L, GAME_ID, "primary", activate = false) }
        coVerify { getUnifiedStates(GAME_ID, any(), "primary", any()) }
    }

    /**
     * Named channels sort after the autosave, so a prefetch that activated each row as it landed
     * would leave the last named slot active. History fills never move the pointer.
     */
    @Test
    fun `prefetch never activates what it caches`() = runTest {
        arrange()
        coEvery { getUnifiedSaves(GAME_ID, true, any()) } returns listOf(serverEntry(77L), serverEntry(78L))

        useCase()(GAME_ID)

        coVerify(exactly = 0) { saveSyncRepository.downloadAndCacheSave(any(), any(), any(), activate = true) }
        coVerify(exactly = 2) { saveSyncRepository.downloadAndCacheSave(any(), GAME_ID, any(), activate = false) }
    }

    @Test
    fun `a second open inside the window does no work`() = runTest {
        arrange()
        coEvery { getUnifiedSaves(GAME_ID, true, any()) } returns listOf(serverEntry(77L))
        val useCase = useCase()

        useCase(GAME_ID)
        useCase(GAME_ID)

        coVerify(exactly = 1) { saveSyncRepository.downloadAndCacheSave(77L, GAME_ID, "primary", any()) }
    }

    @Test
    fun `states are still prefetched when the save half throws`() = runTest {
        arrange()
        coEvery { getUnifiedSaves(GAME_ID, true, any()) } throws IllegalStateException("server down")

        useCase()(GAME_ID)

        coVerify { getUnifiedStates(GAME_ID, any(), "primary", any()) }
    }

    @Test
    fun `sync disabled prefetches nothing`() = runTest {
        arrange(syncEnabled = false)

        useCase()(GAME_ID)

        coVerify(exactly = 0) { saveSyncRepository.downloadAndCacheSave(any(), any(), any(), any()) }
        coVerify(exactly = 0) { getUnifiedStates(any(), any(), any(), any()) }
    }

    @Test
    fun `a game with no server identity prefetches nothing`() = runTest {
        arrange(rommId = null)

        useCase()(GAME_ID)

        coVerify(exactly = 0) { saveSyncRepository.downloadAndCacheSave(any(), any(), any(), any()) }
        coVerify(exactly = 0) { getUnifiedStates(any(), any(), any(), any()) }
    }

    /**
     * A preserved orphan keeps a synthetic negative id, so a present-but-negative rom id is not a
     * server identity and asking about it can only fail.
     */
    @Test
    fun `a preserved orphan prefetches nothing`() = runTest {
        arrange(rommId = -GAME_ID)
        coEvery { getUnifiedSaves(GAME_ID, true, any()) } returns listOf(serverEntry(77L))

        useCase()(GAME_ID)

        coVerify(exactly = 0) { saveSyncRepository.downloadAndCacheSave(any(), any(), any(), any()) }
        coVerify(exactly = 0) { getUnifiedStates(any(), any(), any(), any()) }
    }

    @Test
    fun `a game that is not downloaded prefetches nothing`() = runTest {
        arrange(localPath = null)
        coEvery { getUnifiedSaves(GAME_ID, true, any()) } returns listOf(serverEntry(77L))

        useCase()(GAME_ID)

        coVerify(exactly = 0) { saveSyncRepository.downloadAndCacheSave(any(), any(), any(), any()) }
        coVerify(exactly = 0) { getUnifiedStates(any(), any(), any(), any()) }
    }

    /**
     * A multi-file or multi-disc game carries its content in `game_files` and `game_discs` rather
     * than in the row's own path, so an empty [GameEntity.localPath] is not evidence of absence.
     */
    @Test
    fun `a multi-disc game with downloaded discs still prefetches`() = runTest {
        arrange(localPath = null, downloadedDiscs = 2)

        useCase()(GAME_ID)

        coVerify { getUnifiedStates(GAME_ID, any(), "primary", any()) }
    }

    @Test
    fun `a multi-file game with downloaded files still prefetches`() = runTest {
        arrange(localPath = null, downloadedFiles = 3)

        useCase()(GAME_ID)

        coVerify { getUnifiedStates(GAME_ID, any(), "primary", any()) }
    }
}
