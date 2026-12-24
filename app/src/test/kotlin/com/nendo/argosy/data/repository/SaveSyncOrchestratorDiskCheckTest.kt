package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.sync.SaveClaim
import com.nendo.argosy.data.sync.SaveLookup
import com.nendo.argosy.data.sync.SaveOwnershipTracker
import com.nendo.argosy.data.sync.SavePathResolver
import com.nendo.argosy.data.sync.SyncQueueManager
import com.nendo.argosy.data.sync.fixtures.activateCache
import com.nendo.argosy.data.sync.fixtures.cacheAsRollback
import com.nendo.argosy.data.sync.fixtures.cacheCurrentSave
import com.nendo.argosy.data.sync.fixtures.calculateLocalSaveHash
import com.nendo.argosy.data.sync.fixtures.checkDiskAgainstActive
import com.nendo.argosy.data.sync.fixtures.clearSavesBeforeRestore
import com.nendo.argosy.data.sync.fixtures.getActiveRow
import com.nendo.argosy.data.sync.fixtures.isRootWithoutUnclaimedSaves
import com.nendo.argosy.data.sync.fixtures.lacksEmulatorUser
import com.nendo.argosy.data.sync.fixtures.mainVersionFiles
import com.nendo.argosy.data.sync.fixtures.probeLocalSave
import com.nendo.argosy.data.sync.fixtures.reconcileDisk
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant

class SaveSyncOrchestratorDiskCheckTest {
    private val gameId = 1L
    private val emulatorId = "retroarch"
    private val savePath = "/saves/game.srm"
    private val owner = 3L

    private val saveSyncDao: SaveSyncDao = mockk(relaxed = true)
    private val saveCacheDao: SaveCacheDao = mockk(relaxed = true)
    private val saveCacheManager: SaveCacheManager = mockk(relaxed = true)
    private val activeSaveRepository: ActiveSaveRepository = mockk(relaxed = true)
    private val gameDao: GameDao = mockk(relaxed = true)
    private val savePathResolver: SavePathResolver = mockk(relaxed = true)
    private val apiClient: SaveSyncApiClient = mockk(relaxed = true)
    private val ownership: SaveOwnershipTracker = mockk(relaxed = true)
    private val sigil: com.nendo.argosy.data.sync.platform.SigilSaveHandler = mockk(relaxed = true)
    private val saveHandlerRegistry: com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry =
        mockk(relaxed = true) { io.mockk.every { sigil } returns this@SaveSyncOrchestratorDiskCheckTest.sigil }

    private val missedSaves = mockk<com.nendo.argosy.data.sync.MissedSessionSaves> {
        coEvery { isMissed(any(), any(), any(), any(), any()) } returns false
    }
    private val orchestrator = SaveSyncOrchestrator(
        saveSyncDao = saveSyncDao,
        saveCacheDao = saveCacheDao,
        saveCacheManager = { saveCacheManager },
        activeSaveRepository = activeSaveRepository,
        serverSaveGate = ServerSaveGate(activeSaveRepository, saveSyncDao, mockk(relaxed = true)),
        pendingSyncQueueDao = mockk(relaxed = true),
        gameDao = gameDao,
        versionFiles = mainVersionFiles(gameDao),
        emulatorResolver = mockk(relaxed = true),
        savePathResolver = savePathResolver,
        syncPreferencesRepository = mockk(relaxed = true),
        syncQueueManager = SyncQueueManager(),
        apiClient = { apiClient },
        payloadCodec = com.nendo.argosy.data.sync.SyncPayloadCodec(com.squareup.moshi.Moshi.Builder().build()),
        saveHandlerRegistry = saveHandlerRegistry,
        saveAccessNotices = com.nendo.argosy.data.sync.SaveAccessNotices(),
        saveOwnershipTracker = ownership,
        accountSwitchMarkerStore = mockk(relaxed = true),
        fileAccessLayer = mockk(relaxed = true),
        gameArtDao = mockk(relaxed = true),
        diskJudge = ActiveSaveDiskJudge(saveCacheDao, saveSyncDao, ownership, gameDao),
        liveSavePath = com.nendo.argosy.data.sync.fixtures.cachedPathAsStored(),
        sharedSaves = com.nendo.argosy.data.sync.fixtures.noSharedSaves(),
        missedSaves = missedSaves
    )

    private val active = SaveCacheEntity(
        id = 50L,
        gameId = gameId,
        emulatorId = emulatorId,
        cachedAt = Instant.parse("2026-10-01T00:00:00Z"),
        saveSize = 10,
        cachePath = "x/game.srm",
        contentHash = "server-form",
        identityHash = "server-form",
        channelName = "autosave",
        rommSaveId = 9L
    )

    @Before
    fun setup() {
        coEvery { gameDao.getById(gameId) } returns GameEntity(
            id = gameId,
            platformId = 1L,
            title = "Game",
            sortTitle = "game",
            localPath = "/roms/game.sfc",
            rommId = 100L,
            igdbId = null,
            source = GameSource.ROMM_SYNCED,
            platformSlug = "snes"
        )
        coEvery { activeSaveRepository.getActiveRow(gameId) } returns active
        coEvery { saveCacheDao.getMostRecent(gameId, 0L, owner) } returns active
        coEvery {
            savePathResolver.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Found(savePath)
        coEvery { saveCacheManager.calculateLocalSaveHash(savePath, gameId, emulatorId) } returns "disk"
        coEvery { saveCacheManager.probeLocalSave(savePath, gameId, emulatorId) } returns
            SaveCacheManager.LocalSaveProbe.Present("disk")
        coEvery { saveCacheManager.cacheAsRollback(any(), any(), any()) } returns SaveCacheManager.CacheResult.Created(0L, ROLLBACK_ID)
        coEvery { saveCacheManager.restoreSave(any(), any(), any()) } returns true
        coEvery { apiClient.clearSavesBeforeRestore(any(), any(), any(), any(), any(), any()) } returns true
        coEvery { saveCacheDao.getAllByGameChannelAndHash(any(), any(), any(), any(), any()) } returns emptyList()
        coEvery { ownership.claim(any(), any()) } returns SaveClaim.Unowned
        coEvery { ownership.otherGameAt(any(), any(), any()) } returns null
        coEvery { ownership.otherVersionAt(any(), any(), any()) } returns null
    }

    private suspend fun check(secureSaves: Boolean) =
        orchestrator.checkDiskAgainstActive(gameId, emulatorId, null, secureSaves, owner)

    @Test
    fun `Secure Saves on restores the active version over a differing disk, after protecting the disk`() = runTest {
        assertEquals(SaveSyncOrchestrator.DiskCheck.Restored, check(secureSaves = true))
        coVerifyOrder {
            saveCacheManager.cacheAsRollback(gameId, emulatorId, savePath)
            apiClient.clearSavesBeforeRestore(savePath, "snes", any(), any(), gameId, emulatorId)
            saveCacheManager.restoreSave(active.id, savePath, emulatorId)
        }
    }

    @Test
    fun `Secure Saves on keeps a newer save a session here never recorded`() = runTest {
        coEvery { missedSaves.isMissed(savePath, emulatorId, any(), active, owner) } returns true
        coEvery {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SaveCacheManager.CacheResult.Created(0L, 70L)

        assertEquals(SaveSyncOrchestrator.DiskCheck.Adopted, check(secureSaves = true))
        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }
        coVerify(exactly = 0) { saveCacheManager.cacheAsRollback(any(), any(), any()) }
    }

    @Test
    fun `a missed save that could not be kept is left on disk`() = runTest {
        coEvery { missedSaves.isMissed(any(), any(), any(), any(), any()) } returns true
        coEvery {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SaveCacheManager.CacheResult.Failed

        assertEquals(SaveSyncOrchestrator.DiskCheck.Failed, check(secureSaves = true))
        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }
    }

    @Test
    fun `another game's save there is never taken for a missed one`() = runTest {
        coEvery { missedSaves.isMissed(any(), any(), any(), any(), any()) } returns true
        coEvery { ownership.otherGameAt(any(), any(), any()) } returns 2L

        assertEquals(SaveSyncOrchestrator.DiskCheck.Restored, check(secureSaves = true))
    }

    @Test
    fun `a game with no ROM file is checked when Peanuts can run it and left alone when nothing can`() = runTest {
        val game = gameDao.getById(gameId)!!
        coEvery { gameDao.getById(gameId) } returns game.copy(localPath = null)
        check(secureSaves = true)
        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }

        coEvery { gameDao.getById(gameId) } returns game.copy(localPath = null, playableInPeanuts = true)
        assertEquals(SaveSyncOrchestrator.DiskCheck.Restored, check(secureSaves = true))
    }

    @Test
    fun `Secure Saves on never overwrites a disk it could not protect`() = runTest {
        coEvery { saveCacheManager.cacheAsRollback(any(), any(), any()) } returns SaveCacheManager.CacheResult.Failed

        assertEquals(SaveSyncOrchestrator.DiskCheck.Failed, check(secureSaves = true))
        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }
        coVerify(exactly = 0) { apiClient.clearSavesBeforeRestore(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a restore that fails after the clear puts the disk save back from its backup`() = runTest {
        coEvery { saveCacheManager.restoreSave(active.id, savePath, emulatorId) } returns false

        assertEquals(SaveSyncOrchestrator.DiskCheck.Failed, check(secureSaves = true))
        coVerify { saveCacheManager.restoreSave(ROLLBACK_ID, savePath, emulatorId) }
    }

    @Test
    fun `a failed clear puts the disk save back from its backup`() = runTest {
        coEvery { apiClient.clearSavesBeforeRestore(any(), any(), any(), any(), any(), any()) } returns false

        assertEquals(SaveSyncOrchestrator.DiskCheck.Failed, check(secureSaves = true))
        coVerify(exactly = 0) { saveCacheManager.restoreSave(active.id, any(), any()) }
        coVerify { saveCacheManager.restoreSave(ROLLBACK_ID, savePath, emulatorId) }
    }

    @Test
    fun `Secure Saves off adopts a differing disk as a new dirty version`() = runTest {
        assertEquals(SaveSyncOrchestrator.DiskCheck.Adopted, check(secureSaves = false))
        coVerify {
            saveCacheManager.cacheCurrentSave(gameId, emulatorId, savePath, null, any(), any(), any(), any(), any(), true, any(), any())
        }
        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }
    }

    @Test
    fun `a disk holding the local form of the last transferred version matches`() = runTest {
        coEvery { saveSyncDao.getByGameEmulatorAndChannel(gameId, 0L, emulatorId, "autosave", owner) } returns SaveSyncEntity(
            id = 4L, gameId = gameId, rommId = 100L, emulatorId = emulatorId, channelName = "autosave",
            rommSaveId = 9L, localContentHash = "disk", syncStatus = SaveSyncEntity.STATUS_SYNCED
        )

        assertEquals(SaveSyncOrchestrator.DiskCheck.Matches, check(secureSaves = true))
        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }
        coVerify(exactly = 0) { saveCacheManager.cacheAsRollback(any(), any(), any()) }
    }

    @Test
    fun `a disk matching a newer unsynced version is progress and becomes active`() = runTest {
        val unsynced = active.copy(id = 61L, cachedAt = Instant.parse("2026-10-02T00:00:00Z"), contentHash = "disk", needsRemoteSync = true)
        coEvery { saveCacheDao.getAllByGameChannelAndHash(gameId, 0L, owner, "autosave", "disk") } returns listOf(unsynced)

        assertEquals(SaveSyncOrchestrator.DiskCheck.Adopted, check(secureSaves = true))
        coVerify { activeSaveRepository.activateCache(gameId, 61L) }
        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }
    }

    @Test
    fun `no save on disk for this emulator places the active version at the constructed save file`() = runTest {
        coEvery {
            savePathResolver.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Absent
        val constructed = "/storage/emulated/0/RetroArch/saves/mGBA/game.srm"
        coEvery { savePathResolver.constructSavePath(any(), any(), any(), any(), any()) } returns constructed

        assertEquals(SaveSyncOrchestrator.DiskCheck.Restored, check(secureSaves = false))
        coVerify(exactly = 1) { saveCacheManager.restoreSave(active.id, constructed, emulatorId) }
        coVerify(exactly = 0) { saveCacheManager.restoreSave(active.id, match { "{" in it }, any()) }
    }

    @Test
    fun `no save on disk and no emulator user places nothing and says why`() = runTest {
        coEvery {
            savePathResolver.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Absent
        coEvery { savePathResolver.constructSavePath(any(), any(), any(), any(), any()) } returns
            "/storage/emulated/0/Android/data/dev.eden.eden_emulator/files"
        coEvery { sigil.lacksEmulatorUser(gameId, emulatorId) } returns true

        assertEquals(SaveSyncOrchestrator.DiskCheck.NoEmulatorUser, check(secureSaves = true))
        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }
    }

    @Test
    fun `an active version from another emulator is left to the cross-emulator migrator`() = runTest {
        coEvery { activeSaveRepository.getActiveRow(gameId) } returns active.copy(emulatorId = "duckstation")
        coEvery {
            savePathResolver.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Absent
        coEvery { savePathResolver.constructSavePath(any(), any(), any(), any(), any()) } returns
            "/storage/emulated/0/RetroArch/saves/game.srm"

        assertEquals(SaveSyncOrchestrator.DiskCheck.Untouched, check(secureSaves = false))
        assertEquals(SaveSyncOrchestrator.DiskCheck.Untouched, check(secureSaves = true))
        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }
        coVerify(exactly = 0) { saveCacheManager.cacheAsRollback(any(), any(), any()) }
    }

    @Test
    fun `an active version from another emulator never overwrites or adopts a differing disk`() = runTest {
        coEvery { activeSaveRepository.getActiveRow(gameId) } returns active.copy(emulatorId = "duckstation")

        assertEquals(SaveSyncOrchestrator.DiskCheck.Untouched, check(secureSaves = true))
        assertEquals(SaveSyncOrchestrator.DiskCheck.Untouched, check(secureSaves = false))
        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }
        coVerify(exactly = 0) {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `a hardcore active version is left to the hardcore gate`() = runTest {
        coEvery { activeSaveRepository.getActiveRow(gameId) } returns active.copy(isHardcore = true)

        assertEquals(SaveSyncOrchestrator.DiskCheck.Untouched, check(secureSaves = true))
        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }
    }

    private suspend fun placeFromOtherEmulator(secureSaves: Boolean, expectedExtension: String? = null) =
        orchestrator.reconcileDisk(
            gameDao.getById(gameId)!!, emulatorId, "autosave", active.copy(emulatorId = "snes9x_standalone"),
            secureSaves, owner, expectedExtension
        )

    @Test
    fun `a save from an unrouted emulator is placed into an empty target`() = runTest {
        coEvery {
            savePathResolver.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Absent
        val constructed = "/storage/emulated/0/RetroArch/saves/Snes9x/game.srm"
        coEvery { savePathResolver.constructSavePath(any(), any(), any(), any(), any()) } returns constructed

        assertEquals(SaveSyncOrchestrator.DiskCheck.Restored, placeFromOtherEmulator(secureSaves = true))
        assertEquals(SaveSyncOrchestrator.DiskCheck.Restored, placeFromOtherEmulator(secureSaves = false))
        coVerify(exactly = 2) { saveCacheManager.restoreSave(active.id, constructed, emulatorId) }
    }

    @Test
    fun `Secure Saves on backs up a differing target and overwrites it with a save from an unrouted emulator`() = runTest {
        assertEquals(SaveSyncOrchestrator.DiskCheck.Restored, placeFromOtherEmulator(secureSaves = true))
        coVerifyOrder {
            saveCacheManager.cacheAsRollback(gameId, emulatorId, savePath)
            saveCacheManager.restoreSave(active.id, savePath, emulatorId)
        }
    }

    @Test
    fun `Secure Saves off adopts a differing target instead of overwriting it with a save from an unrouted emulator`() = runTest {
        assertEquals(SaveSyncOrchestrator.DiskCheck.Adopted, placeFromOtherEmulator(secureSaves = false))
        coVerify {
            saveCacheManager.cacheCurrentSave(gameId, emulatorId, savePath, "autosave", any(), any(), any(), any(), any(), true, any(), any())
        }
        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }
    }

    @Test
    fun `a save path of another shape than the cached file is never written`() = runTest {
        assertEquals(SaveSyncOrchestrator.DiskCheck.Failed, placeFromOtherEmulator(secureSaves = true, expectedExtension = "sav"))
        coEvery {
            savePathResolver.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Absent
        coEvery { savePathResolver.constructSavePath(any(), any(), any(), any(), any()) } returns "/saves/game.srm"
        assertEquals(SaveSyncOrchestrator.DiskCheck.Failed, placeFromOtherEmulator(secureSaves = false, expectedExtension = "sav"))

        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }
        coVerify(exactly = 0) { saveCacheManager.cacheAsRollback(any(), any(), any()) }
    }

    @Test
    fun `a save path of the cached file's shape is written`() = runTest {
        assertEquals(SaveSyncOrchestrator.DiskCheck.Restored, placeFromOtherEmulator(secureSaves = true, expectedExtension = "srm"))
        coVerify(exactly = 1) { saveCacheManager.restoreSave(active.id, savePath, emulatorId) }
    }

    private fun foundSaveRoot(probe: SaveCacheManager.LocalSaveProbe, clean: Boolean = true) {
        coEvery {
            savePathResolver.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Found(SAVE_ROOT)
        coEvery { saveCacheManager.probeLocalSave(SAVE_ROOT, gameId, emulatorId) } returns probe
        coEvery { sigil.isRootWithoutUnclaimedSaves(gameId, emulatorId, SAVE_ROOT) } returns clean
    }

    @Test
    fun `a save root without this game's save gets the active version`() = runTest {
        foundSaveRoot(SaveCacheManager.LocalSaveProbe.Absent)

        assertEquals(SaveSyncOrchestrator.DiskCheck.Restored, check(secureSaves = true))
        assertEquals(SaveSyncOrchestrator.DiskCheck.Restored, check(secureSaves = false))
        coVerify(exactly = 2) { saveCacheManager.restoreSave(active.id, SAVE_ROOT, emulatorId) }
        coVerify(exactly = 0) { saveCacheManager.cacheAsRollback(any(), any(), any()) }
    }

    @Test
    fun `a save root without this game's save and no active version is left alone`() = runTest {
        foundSaveRoot(SaveCacheManager.LocalSaveProbe.Absent)
        coEvery { activeSaveRepository.getActiveRow(gameId) } returns null

        assertEquals(SaveSyncOrchestrator.DiskCheck.Untouched, check(secureSaves = true))
        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }
    }

    @Test
    fun `a save root whose save cannot be read is never written to`() = runTest {
        foundSaveRoot(SaveCacheManager.LocalSaveProbe.Unreadable)

        assertEquals(SaveSyncOrchestrator.DiskCheck.Untouched, check(secureSaves = true))
        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }
    }

    @Test
    fun `a save root with saves that may be this game's is never written to`() = runTest {
        foundSaveRoot(SaveCacheManager.LocalSaveProbe.Absent, clean = false)

        assertEquals(SaveSyncOrchestrator.DiskCheck.Untouched, check(secureSaves = true))
        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }
    }

    @Test
    fun `a save root without this game's save and no emulator user places nothing`() = runTest {
        foundSaveRoot(SaveCacheManager.LocalSaveProbe.Absent)
        coEvery { sigil.lacksEmulatorUser(gameId, emulatorId) } returns true

        assertEquals(SaveSyncOrchestrator.DiskCheck.NoEmulatorUser, check(secureSaves = true))
        coVerify(exactly = 0) { saveCacheManager.restoreSave(any(), any(), any()) }
    }

    private companion object {
        const val SAVE_ROOT = "/data/user/0/com.nendo.argosy/files/libretro/saves"
        const val ROLLBACK_ID = 99L
    }
}
