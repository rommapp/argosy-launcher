package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PendingConflictDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PendingConflictEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.AccountSwitchMarkerStore
import com.nendo.argosy.data.preferences.PersistedSession
import com.nendo.argosy.data.preferences.SessionPreferencesRepository
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncOrchestrator
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.sync.fixtures.calculateLocalSaveHash
import com.nendo.argosy.data.sync.fixtures.getActiveChannel
import com.nendo.argosy.data.sync.fixtures.getActiveRow
import com.nendo.argosy.data.sync.fixtures.handles
import com.nendo.argosy.data.sync.fixtures.otherGameAt
import com.nendo.argosy.data.sync.fixtures.uploadSave
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter
import dagger.Lazy
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant

class StuckUploadRepairTest {

    private val saveSyncDao = mockk<SaveSyncDao>(relaxed = true)
    private val saveCacheDao = mockk<SaveCacheDao>(relaxed = true)
    private val pendingConflictDao = mockk<PendingConflictDao>(relaxed = true)
    private val gameDao = mockk<GameDao>()
    private val activeSaveRepository = mockk<ActiveSaveRepository>()
    private val orchestrator = mockk<SaveSyncOrchestrator>()
    private val saveSyncRepository = mockk<SaveSyncRepository>()
    private val snapshotRouter = mockk<SnapshotSyncRouter>()
    private val ownership = mockk<SaveOwnershipTracker>()
    private val syncPreferences = mockk<SyncPreferencesRepository>()
    private val sessionPreferences = mockk<SessionPreferencesRepository>()
    private val switchMarker = mockk<AccountSwitchMarkerStore>()
    private val saveCacheManager = mockk<SaveCacheManager>()

    private val repair = StuckUploadRepair(
        saveSyncDao, saveCacheDao, pendingConflictDao, gameDao, activeSaveRepository, orchestrator,
        Lazy { saveSyncRepository }, Lazy { snapshotRouter }, ownership, syncPreferences,
        versionWork = com.nendo.argosy.data.sync.fixtures.mainVersionWork(gameDao, sessionPreferences),
        versionFiles = com.nendo.argosy.data.sync.fixtures.mainVersionFiles(gameDao),
        accountSwitchMarkerStore = switchMarker, saveCacheManager = Lazy { saveCacheManager }
    )

    private val game = GameEntity(
        id = GAME, platformId = 10L, platformSlug = "3ds", title = "Game", sortTitle = "game",
        localPath = "/roms/g.3ds", rommId = 70L, igdbId = null, source = GameSource.ROMM_SYNCED
    )

    @Before
    fun setUp() {
        givenPreferences()
        givenStuck(record())
        coEvery { switchMarker.isSwitching() } returns false
        every { sessionPreferences.activeSessionFlow } returns flowOf(null)
        coEvery { gameDao.getById(GAME) } returns game
        coEvery { snapshotRouter.handles(GAME) } returns true
        coEvery { orchestrator.isUnusedArchivedSlot(any()) } returns false
        coEvery { orchestrator.lookupSystemSave(any(), any(), any()) } returns SaveLookup.Found(PATH)
        coEvery { activeSaveRepository.getActiveChannel(GAME) } returns "autosave"
        coEvery { activeSaveRepository.getActiveRow(GAME) } returns null
        coEvery { saveSyncRepository.resolveEmulatorForGame(any()) } returns EMULATOR
        coEvery { ownership.claim(any(), any()) } returns SaveClaim.Mine
        coEvery { ownership.otherGameAt(any(), any(), any()) } returns null
        coEvery { pendingConflictDao.getByGame(any(), any(), any()) } returns emptyList()
        coEvery { pendingConflictDao.findByGameSaveAndOwner(any(), any(), any(), any(), any()) } returns null
        givenUpload(SaveSyncResult.Success(noOp = true))
    }

    private fun givenPreferences(secureSaves: Boolean = false, saveSync: Boolean = true) {
        every { syncPreferences.preferences } returns
            flowOf(SyncPreferences(saveSyncEnabled = saveSync, secureSaves = secureSaves, rommUserId = OWNER))
    }

    private fun givenStuck(vararg records: SaveSyncEntity) {
        coEvery { saveSyncDao.getStuckUploads(OWNER) } returns records.toList()
    }

    private fun givenUpload(result: SaveSyncResult) {
        coEvery { saveSyncRepository.uploadSave(any(), any(), any(), any(), any(), any()) } returns result
    }

    private fun givenNewestCached(channel: String?, rommSaveId: Long? = null, lastSyncedAt: Instant? = null) {
        coEvery { saveCacheDao.getNewestIdInChannelForOwner(GAME, 0L, OWNER, channel) } returns 5L
        coEvery { saveCacheDao.getById(5L) } returns SaveCacheEntity(
            id = 5L, gameId = GAME, emulatorId = EMULATOR, cachedAt = SAVED_AT, saveSize = 1L,
            cachePath = "p", channelName = channel, rommSaveId = rommSaveId, lastSyncedAt = lastSyncedAt
        )
    }

    private fun record(channel: String = "autosave", emulatorId: String = EMULATOR) = SaveSyncEntity(
        id = 1L, gameId = GAME, rommId = 70L, emulatorId = emulatorId, channelName = channel,
        localUpdatedAt = SAVED_AT, syncStatus = SaveSyncEntity.STATUS_PENDING_UPLOAD, ownerUserId = OWNER
    )

    private fun conflict(dismissed: Boolean, discoveredAt: Instant, slot: String? = "autosave") = PendingConflictEntity(
        gameId = GAME, rommSaveId = null, fileName = "autosave", slot = slot, localUpdatedAt = SAVED_AT,
        serverUpdatedAt = null, discoveredAt = discoveredAt, dismissed = dismissed, ownerUserId = OWNER
    )

    private fun verifyUploads(count: Int) =
        coVerify(exactly = count) { saveSyncRepository.uploadSave(any(), any(), any(), any(), any(), any()) }

    @Test
    fun `the active slot's save on disk goes through sync without overwriting`() = runTest {
        assertEquals(1, repair.run())
        coVerify(exactly = 1) {
            saveSyncRepository.uploadSave(GAME, EMULATOR, "autosave", forceOverwrite = false, isHardcore = false, uploadedCacheId = null)
        }
    }

    private fun activeHardcoreRow(contentHash: String?) = SaveCacheEntity(
        id = 6L, gameId = GAME, emulatorId = EMULATOR, cachedAt = SAVED_AT, saveSize = 1L,
        cachePath = "p", channelName = "autosave", isHardcore = true, contentHash = contentHash
    )

    @Test
    fun `a save on disk that differs from the active hardcore save is never sent as hardcore`() = runTest {
        coEvery { activeSaveRepository.getActiveRow(GAME) } returns activeHardcoreRow("hardcore-bytes")
        coEvery { saveCacheManager.calculateLocalSaveHash(PATH, GAME, EMULATOR) } returns "edited-bytes"

        assertEquals(0, repair.run())
        coVerify(exactly = 0) {
            saveSyncRepository.uploadSave(any(), any(), any(), any(), isHardcore = true, any())
        }
        verifyUploads(0)
    }

    @Test
    fun `an unreadable save on disk is not sent as hardcore`() = runTest {
        coEvery { activeSaveRepository.getActiveRow(GAME) } returns activeHardcoreRow("hardcore-bytes")
        coEvery { saveCacheManager.calculateLocalSaveHash(PATH, GAME, EMULATOR) } returns null

        assertEquals(0, repair.run())
        verifyUploads(0)
    }

    @Test
    fun `a hardcore row with no recorded hash does not vouch for the save on disk`() = runTest {
        coEvery { activeSaveRepository.getActiveRow(GAME) } returns activeHardcoreRow(null)
        coEvery { saveCacheManager.calculateLocalSaveHash(PATH, GAME, EMULATOR) } returns "edited-bytes"

        assertEquals(0, repair.run())
        verifyUploads(0)
    }

    @Test
    fun `a save on disk identical to the active hardcore save is sent as hardcore`() = runTest {
        coEvery { activeSaveRepository.getActiveRow(GAME) } returns activeHardcoreRow("hardcore-bytes")
        coEvery { saveCacheManager.calculateLocalSaveHash(PATH, GAME, EMULATOR) } returns "hardcore-bytes"

        assertEquals(1, repair.run())
        coVerify(exactly = 1) {
            saveSyncRepository.uploadSave(GAME, EMULATOR, "autosave", forceOverwrite = false, isHardcore = true, uploadedCacheId = null)
        }
    }

    @Test
    fun `a game with no active slot syncs its autosave record`() = runTest {
        coEvery { activeSaveRepository.getActiveChannel(GAME) } returns null
        assertEquals(1, repair.run())
        verifyUploads(1)
    }

    @Test
    fun `a conflict is recorded for the user and the record stays`() = runTest {
        givenUpload(SaveSyncResult.Conflict(GAME, SAVED_AT, SAVED_AT))
        val stored = slot<PendingConflictEntity>()
        coEvery { pendingConflictDao.upsert(capture(stored)) } returns 1L

        assertEquals(0, repair.run())
        assertEquals("autosave", stored.captured.slot)
        assertEquals(OWNER, stored.captured.ownerUserId)
    }

    @Test
    fun `an open conflict is not asked again`() = runTest {
        coEvery { pendingConflictDao.getByGame(GAME, 0L, any()) } returns
            listOf(conflict(dismissed = false, discoveredAt = SAVED_AT.minusSeconds(60), slot = null))
        assertEquals(0, repair.run())
        verifyUploads(0)
    }

    @Test
    fun `a conflict answered after the save was written is not asked again`() = runTest {
        coEvery { pendingConflictDao.getByGame(GAME, 0L, any()) } returns
            listOf(conflict(dismissed = true, discoveredAt = SAVED_AT))
        assertEquals(0, repair.run())
        verifyUploads(0)
    }

    @Test
    fun `an answered conflict older than the save, or on another slot, does not hold it`() = runTest {
        coEvery { pendingConflictDao.getByGame(GAME, 0L, any()) } returns listOf(
            conflict(dismissed = true, discoveredAt = SAVED_AT.minusSeconds(1)),
            conflict(dismissed = false, discoveredAt = SAVED_AT.plusSeconds(1), slot = "Speedrun")
        )
        assertEquals(1, repair.run())
        verifyUploads(1)
    }

    @Test
    fun `another slot settles when its newest cached save reached the server`() = runTest {
        givenStuck(record("Speedrun"))
        givenNewestCached("Speedrun", rommSaveId = 9L)

        assertEquals(1, repair.run())
        coVerify { saveSyncDao.markInStep(GAME, 0L, EMULATOR, "Speedrun", OWNER, null) }
        verifyUploads(0)
    }

    @Test
    fun `another slot whose cached save never reached the server keeps waiting`() = runTest {
        givenStuck(record("Speedrun"))
        givenNewestCached("Speedrun")

        assertEquals(0, repair.run())
        coVerify(exactly = 0) { saveSyncDao.markInStep(any(), any(), any(), any(), any(), any()) }
        verifyUploads(0)
    }

    @Test
    fun `an archived save's record with nothing cached is dropped`() = runTest {
        coEvery { orchestrator.isUnusedArchivedSlot(any()) } returns true
        assertEquals(1, repair.run())
        coVerify { saveSyncDao.deleteById(1L) }
        verifyUploads(0)
    }

    @Test
    fun `with Secure Saves on the save on disk is never sent`() = runTest {
        givenPreferences(secureSaves = true)
        givenNewestCached(null, lastSyncedAt = SAVED_AT)

        assertEquals(1, repair.run())
        verifyUploads(0)
    }

    @Test
    fun `a save written by another game or account is left alone`() = runTest {
        coEvery { ownership.otherGameAt(PATH, EMULATOR, GAME) } returns 8L
        assertEquals(0, repair.run())

        coEvery { ownership.otherGameAt(PATH, EMULATOR, GAME) } returns null
        coEvery { ownership.claim(PATH, EMULATOR) } returns SaveClaim.Foreign(4L)
        assertEquals(0, repair.run())
        verifyUploads(0)
    }

    @Test
    fun `a missing or unreadable save is left waiting`() = runTest {
        coEvery { orchestrator.lookupSystemSave(any(), any(), any()) } returns SaveLookup.Absent
        assertEquals(0, repair.run())

        coEvery { orchestrator.lookupSystemSave(any(), any(), any()) } returns SaveLookup.Unreadable("/saves")
        assertEquals(0, repair.run())
        verifyUploads(0)
    }

    @Test
    fun `a record of an emulator the game no longer uses is left alone`() = runTest {
        givenStuck(record(emulatorId = "citra"))
        assertEquals(0, repair.run())
        verifyUploads(0)
    }

    @Test
    fun `the game being played and games on older servers are skipped`() = runTest {
        every { sessionPreferences.activeSessionFlow } returns
            flowOf(PersistedSession(GAME, "pkg", SAVED_AT, null, false))
        assertEquals(0, repair.run())

        every { sessionPreferences.activeSessionFlow } returns flowOf(null)
        coEvery { snapshotRouter.handles(GAME) } returns false
        assertEquals(0, repair.run())
        verifyUploads(0)
    }

    @Test
    fun `one failing record does not stop the next`() = runTest {
        givenStuck(record("autosave").copy(id = 1L, gameId = 99L), record())
        coEvery { gameDao.getById(99L) } throws IllegalStateException("boom")

        assertEquals(1, repair.run())
        verifyUploads(1)
    }

    private companion object {
        const val GAME = 7L
        const val OWNER = 3L
        const val EMULATOR = "azahar"
        const val PATH = "/saves/game"
        val SAVED_AT: Instant = Instant.ofEpochMilli(1_000_000L)
    }
}
