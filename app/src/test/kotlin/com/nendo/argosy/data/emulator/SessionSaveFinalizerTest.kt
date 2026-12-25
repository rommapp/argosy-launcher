package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.PendingConflictDao
import com.nendo.argosy.data.local.dao.PendingSyncQueueDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.local.entity.PendingConflictEntity
import com.nendo.argosy.data.local.entity.SyncType
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.sync.SaveLookup
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.data.sync.VersionSaveHandover
import com.nendo.argosy.data.sync.fixtures.activateCache
import com.nendo.argosy.data.sync.fixtures.cacheCurrentSave
import com.nendo.argosy.data.sync.fixtures.probeLocalSave
import com.nendo.argosy.data.sync.fixtures.syncStatesOnly
import com.nendo.argosy.domain.usecase.save.SyncSaveOnSessionEndUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

class SessionSaveFinalizerTest {
    private val gameId = 7L
    private val cacheId = 40L
    private val owner = 3L
    private val savePath = "/saves/test.srm"

    private val gameDao: GameDao = mockk(relaxed = true)
    private val saveCacheDao: SaveCacheDao = mockk(relaxed = true)
    private val saveSyncDao: SaveSyncDao = mockk(relaxed = true)
    private val pendingSyncQueueDao: PendingSyncQueueDao = mockk(relaxed = true)
    private val pendingConflictDao: PendingConflictDao = mockk(relaxed = true)
    private val activeSaveRepository: ActiveSaveRepository = mockk(relaxed = true)
    private val emulatorResolver: EmulatorResolver = mockk(relaxed = true)
    private val saveCacheManager: SaveCacheManager = mockk(relaxed = true)
    private val saveSyncRepository: SaveSyncRepository = mockk(relaxed = true)
    private val useCase: SyncSaveOnSessionEndUseCase = mockk(relaxed = true)
    private val french = SaveVersion(gameId, 62L)
    private val frenchRow = GameFileEntity(
        id = 40L, gameId = gameId, rommFileId = french.romFileId, fileName = "test (France).sfc", filePath = "roms",
        category = "game", fileSize = 1L, localPath = "/roms/test (France).sfc", isLaunchTarget = true
    )
    private val gameFileDao: GameFileDao = mockk {
        coEvery { getById(any()) } returns null
        coEvery { getById(frenchRow.id) } returns frenchRow
        coEvery { getByRommFileId(french.romFileId) } returns frenchRow
    }

    private val versionSaveHandover = mockk<VersionSaveHandover> {
        coEvery { isStillAnothers(any(), any(), any()) } returns false
    }
    private val finalizer = SessionSaveFinalizer(
        sessionVersions = SessionVersions(
            SaveVersionKeys(mockk(relaxed = true), gameFileDao),
            VersionFileResolver(gameDao, gameFileDao, mockk { coEvery { of(any(), any()) } returns VersionFileIds.NONE }),
            activeSaveRepository,
            com.nendo.argosy.data.sync.fixtures.legacySnapshotRouter()
        ),
        saveCacheDao = saveCacheDao,
        saveSyncDao = saveSyncDao,
        pendingSyncQueueDao = pendingSyncQueueDao,
        pendingConflictDao = pendingConflictDao,
        activeSaveRepository = activeSaveRepository,
        emulatorResolver = emulatorResolver,
        saveAccessNotices = mockk(relaxed = true),
        versionSaveHandover = { versionSaveHandover },
        saveCacheManager = { saveCacheManager },
        saveSyncRepository = { saveSyncRepository },
        syncSaveOnSessionEnd = { useCase },
        snapshotRouter = com.nendo.argosy.data.sync.fixtures.legacySnapshotRouter()
    )

    private val input = SessionSaveInput(
        gameId = gameId,
        emulatorPackage = "com.retroarch",
        coreName = "snes9x",
        isHardcore = false,
        channelName = "autosave",
        startTime = Instant.EPOCH,
        variantFileId = null,
        isNetplayGuest = false
    )

    @Before
    fun setup() {
        coEvery { gameDao.getById(gameId) } returns GameEntity(
            id = gameId,
            platformId = 1L,
            title = "Test Game",
            sortTitle = "test game",
            localPath = "/roms/test.sfc",
            rommId = 100L,
            igdbId = null,
            source = GameSource.ROMM_SYNCED,
            platformSlug = "snes"
        )
        coEvery { emulatorResolver.resolveSessionEmulator(any(), any(), any(), any()) } returns
            SessionEmulator("com.retroarch", "retroarch")
        coEvery {
            saveSyncRepository.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Found(savePath)
        coEvery {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SaveCacheManager.CacheResult.Created(timestamp = 1L, cacheId = cacheId)
        coEvery { activeSaveRepository.activeOwnerId() } returns owner
    }

    private fun syncReturns(result: SyncSaveOnSessionEndUseCase.Result) {
        coEvery { useCase(any(), any(), any(), any(), any(), any()) } returns result
    }

    @Test
    fun `a failed cache keeps the session unsettled and leaves dirty flags alone`() = runTest {
        coEvery {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SaveCacheManager.CacheResult.Failed

        val outcome = finalizer.finalize(input)

        assertEquals(SessionSaveOutcome.CacheFailed, outcome)
        assertFalse(outcome.isSettled)
        coVerify(exactly = 0) { saveCacheDao.clearAllDirtyFlags(any(), any(), any()) }
        coVerify(exactly = 0) { saveCacheDao.clearDirtyFlagForChannel(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { useCase(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a save that failed to cache still sends the session's states`() = runTest {
        coEvery {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SaveCacheManager.CacheResult.Failed
        coEvery { useCase.syncStatesOnly(any(), any(), any(), any()) } returns SyncSaveOnSessionEndUseCase.Result.Uploaded()

        assertEquals(SessionSaveOutcome.CacheFailed, finalizer.finalize(input))
        coVerify(exactly = 1) { useCase.syncStatesOnly(gameId, "com.retroarch", false, "autosave") }
    }

    @Test
    fun `an unreadable save still sends the session's states`() = runTest {
        coEvery {
            saveSyncRepository.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Unreadable("/storage/emulated/0/Android/data/emu/saves")
        coEvery { saveCacheDao.countByVersion(gameId, 0L, owner) } returns 2
        coEvery { useCase.syncStatesOnly(any(), any(), any(), any()) } returns SyncSaveOnSessionEndUseCase.Result.Uploaded()

        val outcome = finalizer.finalize(input)

        assertTrue(outcome is SessionSaveOutcome.Unreadable)
        assertFalse(outcome.isSettled)
        coVerify(exactly = 1) { useCase.syncStatesOnly(gameId, "com.retroarch", false, "autosave") }
    }

    @Test
    fun `states that fail to send beside an uncached save leave the session for recovery`() = runTest {
        coEvery {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SaveCacheManager.CacheResult.Failed
        coEvery { useCase.syncStatesOnly(any(), any(), any(), any()) } throws IllegalStateException("socket closed")

        val outcome = finalizer.finalize(input)

        assertEquals(SessionSaveOutcome.CacheFailed, outcome)
        assertFalse(outcome.isSettled)
    }

    @Test
    fun `a game with no save on a shared card settles with nothing to save`() = runTest {
        coEvery {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SaveCacheManager.CacheResult.Absent
        coEvery { useCase.syncStatesOnly(any(), any(), any(), any()) } returns SyncSaveOnSessionEndUseCase.Result.Uploaded()

        val outcome = finalizer.finalize(input)

        assertEquals(SessionSaveOutcome.NothingToSave, outcome)
        assertTrue(outcome.isSettled)
        coVerify(exactly = 0) { activeSaveRepository.activateCache(any(), any()) }
        coVerify(exactly = 0) { saveCacheDao.clearAllDirtyFlags(any(), any(), any()) }
        coVerify(exactly = 0) { useCase(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a session with no save on disk still sends its states`() = runTest {
        coEvery {
            saveSyncRepository.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Absent
        coEvery { useCase.syncStatesOnly(any(), any(), any(), any()) } returns SyncSaveOnSessionEndUseCase.Result.Uploaded()

        assertEquals(SessionSaveOutcome.NothingToSave, finalizer.finalize(input))
        coVerify(exactly = 1) { useCase.syncStatesOnly(gameId, "com.retroarch", false, "autosave") }
    }

    @Test
    fun `a short session sends its states and leaves the save alone`() = runTest {
        coEvery { useCase.syncStatesOnly(any(), any(), any(), any()) } returns SyncSaveOnSessionEndUseCase.Result.Uploaded()

        assertEquals(SessionSaveOutcome.NothingToSave, finalizer.finalizeStates(input))
        coVerify(exactly = 1) { useCase.syncStatesOnly(gameId, "com.retroarch", false, "autosave") }
        coVerify(exactly = 0) {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
        coVerify(exactly = 0) { useCase(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a short session on another version sends that version's states`() = runTest {
        coEvery { useCase.syncStatesOnly(any(), any(), any(), any()) } returns SyncSaveOnSessionEndUseCase.Result.Uploaded()

        assertEquals(SessionSaveOutcome.NothingToSave, finalizer.finalizeStates(frenchInput))
        coVerify(exactly = 1) { useCase.syncStatesOnly(french, "com.retroarch", false, "autosave") }
    }

    private val frenchInput = input.copy(variantFileId = 40L)

    @Test
    fun `another version's session caches, activates and links its own save and never the main one's`() = runTest {
        syncReturns(SyncSaveOnSessionEndUseCase.Result.Uploaded(rommSaveId = 9L, serverTimestamp = Instant.EPOCH))

        assertTrue(finalizer.finalize(frenchInput).isSettled)

        coVerify(exactly = 1) {
            saveSyncRepository.discoverSavePathChecked(match { it.version == french && it.romPath == frenchRow.localPath }, any(), any(), any())
        }
        coVerify(exactly = 1) {
            saveCacheManager.cacheCurrentSave(french, "retroarch", savePath, any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
        coVerify(exactly = 1) { useCase(french, any(), any(), any(), any(), any()) }
        coVerify { activeSaveRepository.activateCache(french, cacheId) }
        coVerify { saveCacheDao.clearDirtyFlagForChannel(gameId, french.romFileId, owner, "autosave", -1) }
        coVerify { pendingSyncQueueDao.deleteActiveByGameAndType(gameId, french.romFileId, SyncType.SAVE_FILE, owner) }
        coVerify(exactly = 0) { activeSaveRepository.activateCache(SaveVersionKeys.mainOf(gameId), any()) }
        coVerify(exactly = 0) { saveCacheDao.clearDirtyFlagForChannel(gameId, 0L, any(), any(), any()) }
    }

    @Test
    fun `a save that is still another version's is neither cached nor uploaded`() = runTest {
        coEvery { versionSaveHandover.isStillAnothers(french, "retroarch", savePath) } returns true
        coEvery { saveSyncRepository.discoverSavePath(any(), any(), any(), any()) } returns savePath

        finalizer.finalize(frenchInput)
        finalizer.cacheForQuit(frenchInput)

        coVerify(exactly = 0) {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
        coVerify(exactly = 0) { useCase(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { activeSaveRepository.activateCache(any(), any()) }
    }

    @Test
    fun `a save written during play is cached only once it is the running version's`() = runTest {
        val live = SessionSave(french, "retroarch", savePath, "autosave", isHardcore = false)
        coEvery { versionSaveHandover.isStillAnothers(french, "retroarch", savePath) } returns true

        assertEquals(null, finalizer.cacheOwn(live))
        coVerify(exactly = 0) {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }

        coEvery { versionSaveHandover.isStillAnothers(french, "retroarch", savePath) } returns false

        assertTrue(finalizer.cacheOwn(live)?.success == true)
        coVerify(exactly = 1) {
            saveCacheManager.cacheCurrentSave(
                french, "retroarch", savePath, "autosave", any(), any(), any(), any(), any(),
                needsRemoteSync = true, precomputedContentHash = any(), coreName = null, claimNewSaves = true
            )
        }
    }

    @Test
    fun `another version's conflict is stored for that version`() = runTest {
        val upload = SaveSyncResult.Conflict(gameId, Instant.EPOCH, Instant.EPOCH)
        syncReturns(SyncSaveOnSessionEndUseCase.Result.Conflict(gameId, "retroarch", "autosave", upload))
        coEvery { pendingConflictDao.findByGameSaveAndOwner(any(), any(), any(), any(), any()) } returns null
        val stored = slot<PendingConflictEntity>()
        coEvery { pendingConflictDao.upsert(capture(stored)) } returns 12L

        finalizer.finalize(frenchInput)

        assertEquals(french.romFileId, stored.captured.romFileId)
        coVerify { saveCacheDao.clearAllDirtyFlags(gameId, french.romFileId, owner) }
    }

    @Test
    fun `a version RomM has no file for keeps its save on the device and settles`() = runTest {
        val localRow = frenchRow.copy(id = 41L, rommFileId = null)
        coEvery { gameFileDao.getById(localRow.id) } returns localRow
        syncReturns(SyncSaveOnSessionEndUseCase.Result.NotConfigured)

        val outcome = finalizer.finalize(input.copy(variantFileId = localRow.id))

        assertTrue(outcome.isSettled)
        coVerify(exactly = 1) {
            saveCacheManager.cacheCurrentSave(
                SaveVersion(gameId, -localRow.id), any(), savePath, any(), any(), any(), any(), any(), any(),
                needsRemoteSync = true, precomputedContentHash = any(), coreName = any(), claimNewSaves = true
            )
        }
        coVerify(exactly = 0) { saveCacheDao.clearAllDirtyFlags(any(), any(), any()) }
    }

    @Test
    fun `quitting another version caches its save, waiting to upload`() = runTest {
        coEvery { saveSyncRepository.discoverSavePath(any(), any(), any(), any()) } returns savePath

        assertTrue(finalizer.cacheForQuit(frenchInput)?.success == true)

        coVerify(exactly = 1) {
            saveCacheManager.cacheCurrentSave(
                french, "retroarch", savePath, any(), any(), any(), any(), any(), any(),
                needsRemoteSync = true, precomputedContentHash = any(), coreName = any(), claimNewSaves = true
            )
        }
    }

    @Test
    fun `states that conflict are stored for the user to settle`() = runTest {
        val upload = com.nendo.argosy.data.repository.SaveSyncResult.Conflict(gameId, Instant.EPOCH, Instant.EPOCH)
        val conflict = SyncSaveOnSessionEndUseCase.Result.Conflict(gameId, "argosy", "autosave", upload)
        coEvery {
            saveSyncRepository.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Absent
        coEvery { useCase.syncStatesOnly(any(), any(), any(), any()) } returns conflict
        coEvery { pendingConflictDao.findByGameSaveAndOwner(any(), any(), any(), any(), any()) } returns null
        coEvery { pendingConflictDao.upsert(any()) } returns 12L

        assertEquals(
            SessionSaveOutcome.Synced(SaveCacheManager.CacheResult.Absent, conflict, 12L),
            finalizer.finalize(input)
        )
    }

    @Test
    fun `an upload links the cache row, clears the channel and drops queued uploads`() = runTest {
        val serverTime = Instant.parse("2026-10-01T00:00:00Z")
        syncReturns(SyncSaveOnSessionEndUseCase.Result.Uploaded(rommSaveId = 9L, serverTimestamp = serverTime))

        val outcome = finalizer.finalize(input)

        assertTrue(outcome.isSettled)
        coVerify { activeSaveRepository.activateCache(gameId, cacheId) }
        coVerify { saveCacheDao.updateRommSaveId(cacheId, 9L) }
        coVerify { saveCacheDao.updateCachedAt(cacheId, serverTime) }
        coVerify { saveCacheDao.clearDirtyFlagForChannel(gameId, 0L, owner, "autosave", -1) }
        coVerify { pendingSyncQueueDao.deleteActiveByGameAndType(gameId, 0L, SyncType.SAVE_FILE, owner) }
    }

    @Test
    fun `a snapshot push at session end marks the session's cache row synced`() = runTest {
        syncReturns(SyncSaveOnSessionEndUseCase.Result.Uploaded(rommSaveId = null, serverTimestamp = null))

        finalizer.finalize(input)

        coVerify { saveCacheDao.markSynced(cacheId, any()) }
        coVerify(exactly = 0) { saveCacheDao.updateRommSaveId(any(), any()) }
        coVerify { saveCacheDao.clearDirtyFlagForChannel(gameId, 0L, owner, "autosave", -1) }
    }

    @Test
    fun `a session that uploaded nothing leaves its cache row unsynced`() = runTest {
        syncReturns(SyncSaveOnSessionEndUseCase.Result.Queued)

        finalizer.finalize(input)

        coVerify(exactly = 0) { saveCacheDao.markSynced(any(), any()) }
    }

    @Test
    fun `a conflict is stored and the stored row owns the decision`() = runTest {
        val upload = SaveSyncResult.Conflict(
            gameId = gameId,
            localTimestamp = Instant.parse("2026-10-01T00:00:00Z"),
            serverTimestamp = Instant.parse("2026-10-02T00:00:00Z"),
            serverDeviceName = "ayn Odin3",
            serverSaveId = 55L,
            localContentHash = "local",
            serverContentHash = "server"
        )
        syncReturns(SyncSaveOnSessionEndUseCase.Result.Conflict(gameId, "retroarch", "autosave", upload))
        coEvery { pendingConflictDao.findByGameSaveAndOwner(any(), any(), any(), any(), any()) } returns null
        val stored = slot<PendingConflictEntity>()
        coEvery { pendingConflictDao.upsert(capture(stored)) } returns 12L

        val outcome = finalizer.finalize(input) as SessionSaveOutcome.Synced

        assertEquals(12L, outcome.conflictId)
        assertEquals(55L, stored.captured.rommSaveId)
        assertEquals("autosave", stored.captured.slot)
        assertEquals("retroarch", stored.captured.emulator)
        assertEquals(owner, stored.captured.ownerUserId)
        assertEquals("server", stored.captured.serverHash)
        coVerify { saveCacheDao.clearAllDirtyFlags(gameId, 0L, owner) }
    }

    private fun probes(vararg hashes: String) {
        coEvery { saveCacheManager.probeLocalSave(savePath, gameId, any()) } returnsMany
            hashes.map { SaveCacheManager.LocalSaveProbe.Present(it) }
    }

    @Test
    fun `a save the emulator is still writing is cached once two reads agree`() = runTest {
        probes("half-written", "whole", "whole")
        syncReturns(SyncSaveOnSessionEndUseCase.Result.NoChange)

        finalizer.finalize(input)

        coVerifyOrder {
            saveCacheManager.probeLocalSave(savePath, gameId, any())
            saveCacheManager.probeLocalSave(savePath, gameId, any())
            saveCacheManager.probeLocalSave(savePath, gameId, any())
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `a save that is already still is read twice and cached`() = runTest {
        probes("whole", "whole")
        syncReturns(SyncSaveOnSessionEndUseCase.Result.NoChange)

        finalizer.finalize(input)

        coVerify(exactly = 2) { saveCacheManager.probeLocalSave(savePath, gameId, any()) }
    }

    @Test
    fun `a save that never stops changing is cached after the wait runs out`() = runTest {
        probes("1", "2", "3", "4", "5", "6", "7")
        syncReturns(SyncSaveOnSessionEndUseCase.Result.NoChange)

        finalizer.finalize(input)

        coVerify(exactly = 6) { saveCacheManager.probeLocalSave(savePath, gameId, any()) }
        coVerify(exactly = 1) {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `an unreadable save with a version on this device keeps the session for recovery`() = runTest {
        coEvery {
            saveSyncRepository.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Unreadable("/storage/emulated/0/Android/data/emu/saves")
        coEvery { saveCacheDao.countByVersion(gameId, 0L, owner) } returns 2

        val outcome = finalizer.finalize(input)

        assertTrue(outcome is SessionSaveOutcome.Unreadable)
        assertFalse(outcome.isSettled)
    }

    @Test
    fun `an unreadable save with no version anywhere settles the session`() = runTest {
        coEvery {
            saveSyncRepository.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Unreadable("/storage/emulated/0/Android/data/emu/saves")
        coEvery { saveCacheDao.countByVersion(gameId, 0L, owner) } returns 0
        coEvery { saveSyncDao.getByGame(gameId, 0L, any()) } returns emptyList()

        val outcome = finalizer.finalize(input)

        assertTrue(outcome is SessionSaveOutcome.Unreadable)
        assertTrue(outcome.isSettled)
    }

    @Test
    fun `another account's cached save does not keep an unreadable session open`() = runTest {
        coEvery {
            saveSyncRepository.discoverSavePathChecked(any(), any(), any(), any())
        } returns SaveLookup.Unreadable("/storage/emulated/0/Android/data/emu/saves")
        coEvery { saveCacheDao.countByVersion(gameId, 0L, any()) } returns 2
        coEvery { saveCacheDao.countByVersion(gameId, 0L, owner) } returns 0
        coEvery { saveSyncDao.getByGame(gameId, 0L, any()) } returns emptyList()

        val outcome = finalizer.finalize(input)

        assertTrue(outcome is SessionSaveOutcome.Unreadable)
        assertTrue(outcome.isSettled)
    }

    @Test
    fun `the session's save is cached as waiting to upload until a sync settles it`() = runTest {
        syncReturns(SyncSaveOnSessionEndUseCase.Result.NoSaveFound)

        finalizer.finalize(input)

        coVerify(exactly = 1) {
            saveCacheManager.cacheCurrentSave(
                gameId, any(), savePath, any(), any(), any(), any(), any(), any(),
                needsRemoteSync = true, precomputedContentHash = any(), coreName = any(), claimNewSaves = true
            )
        }
        coVerify(exactly = 0) { saveCacheDao.clearAllDirtyFlags(any(), any(), any()) }
    }

    @Test
    fun `a sync that never ran leaves dirty flags for the queue drain`() = runTest {
        syncReturns(SyncSaveOnSessionEndUseCase.Result.NotConfigured)

        val outcome = finalizer.finalize(input)

        assertTrue(outcome.isSettled)
        coVerify(exactly = 0) { saveCacheDao.clearAllDirtyFlags(any(), any(), any()) }
        coVerify(exactly = 0) { saveCacheDao.clearDirtyFlagForChannel(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a queued upload clears dirty flags`() = runTest {
        syncReturns(SyncSaveOnSessionEndUseCase.Result.Queued)

        finalizer.finalize(input)

        coVerify { saveCacheDao.clearAllDirtyFlags(gameId, 0L, owner) }
    }

    @Test(expected = CancellationException::class)
    fun `cancellation propagates instead of reading as a failed cache`() = runTest {
        coEvery {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } throws CancellationException("ended")

        finalizer.finalize(input)
    }

    @Test
    fun `netplay guest sessions are exempt, whichever version they run`() = runTest {
        assertEquals(SessionSaveOutcome.Exempt, finalizer.finalize(input.copy(isNetplayGuest = true)))
        assertEquals(SessionSaveOutcome.Exempt, finalizer.finalize(frenchInput.copy(isNetplayGuest = true)))
        coVerify(exactly = 0) {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }
}
