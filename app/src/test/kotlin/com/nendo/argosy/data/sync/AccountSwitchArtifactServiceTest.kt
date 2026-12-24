package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveOwnershipDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.SaveOwnershipEntity
import com.nendo.argosy.data.model.FileOrigin
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.Instant

class AccountSwitchArtifactServiceTest {
    private val gameId = 9L
    private val fromUser = 1L
    private val toUser = 2L
    private val savePath = "/memcards/Mcd001.ps2"

    private val gameDao: GameDao = mockk(relaxed = true)
    private val saveCacheDao: SaveCacheDao = mockk(relaxed = true)
    private val saveOwnershipDao: SaveOwnershipDao = mockk(relaxed = true)
    private val saveCacheManager: SaveCacheManager = mockk(relaxed = true)
    private val saveSyncRepository: SaveSyncRepository = mockk(relaxed = true)
    private val fal: FileAccessLayer = mockk(relaxed = true)
    private val persisted = mutableListOf<SaveOwnershipEntity>()

    private val service = AccountSwitchArtifactService(
        gameDao = gameDao,
        saveCacheDao = saveCacheDao,
        saveOwnershipDao = saveOwnershipDao,
        saveCacheManager = saveCacheManager,
        saveSyncRepository = saveSyncRepository,
        emulatorResolver = mockk<EmulatorResolver>(relaxed = true),
        saveHandlerRegistry = mockk<PlatformSaveHandlerRegistry>(relaxed = true),
        fal = fal,
        versionFiles = com.nendo.argosy.data.sync.fixtures.mainVersionFiles(gameDao),
        sharedSaves = com.nendo.argosy.data.sync.fixtures.noSharedSaves()
    )

    private val row = SaveOwnershipEntity(
        id = 5L,
        savePath = savePath,
        emulatorId = "armsx2",
        ownerUserId = fromUser,
        contentHash = "card",
        updatedAt = Instant.EPOCH,
        gameId = gameId
    )

    @Before
    fun setup() {
        coEvery { gameDao.getById(gameId) } returns GameEntity(
            id = gameId, title = "Burnout 3", sortTitle = "burnout 3", platformId = 1L, platformSlug = "ps2",
            rommId = 100L, igdbId = null, localPath = null, source = GameSource.ROMM_SYNCED, saveId = "BASLUS-21050"
        )
        every { fal.exists(savePath) } returns true
        coEvery { saveOwnershipDao.get(any(), any()) } returns null
        coEvery { saveOwnershipDao.upsert(capture(persisted)) } returns Unit
    }

    private fun cacheReturns(result: SaveCacheManager.CacheResult) {
        coEvery {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns result
    }

    @Test
    fun `a game with no save at its location tears down with nothing to archive`() = runTest {
        cacheReturns(SaveCacheManager.CacheResult.Absent)

        val result = service.tearDown(row, fromUser, toUser, leavingRomM = false)

        assertEquals(AccountSwitchArtifactService.TeardownResult.NOTHING_TO_DO, result)
        val last = persisted.last()
        assertEquals(SaveOwnershipEntity.STATE_CLEARED, last.transitionState)
        assertNull(last.ownerUserId)
        assertEquals(toUser, last.pendingOwnerUserId)
        coVerify(exactly = 0) { saveCacheManager.verifyCachedArchive(any()) }
        coVerify(exactly = 0) { saveCacheManager.reassignCacheOwner(any(), any()) }
        coVerify(exactly = 0) { saveSyncRepository.clearSavesForTitle(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { saveSyncRepository.clearSaveAtPath(any(), any(), any()) }
    }

    @Test
    fun `a save that could not be archived aborts and stays with its owner`() = runTest {
        cacheReturns(SaveCacheManager.CacheResult.Failed)

        val result = service.tearDown(row, fromUser, toUser, leavingRomM = false)

        assertEquals(AccountSwitchArtifactService.TeardownResult.ABORTED, result)
        val last = persisted.last()
        assertEquals(SaveOwnershipEntity.STATE_STABLE, last.transitionState)
        assertEquals(fromUser, last.ownerUserId)
        coVerify(exactly = 0) { saveSyncRepository.clearSavesForTitle(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { saveSyncRepository.clearSaveAtPath(any(), any(), any()) }
    }

    private fun localGame() {
        coEvery { gameDao.getById(gameId) } returns GameEntity(
            id = gameId, title = "Burnout 3", sortTitle = "burnout 3", platformId = 1L, platformSlug = "ps2",
            rommId = null, igdbId = null, localPath = "/roms/ps2/burnout3.iso", source = GameSource.LOCAL_ONLY,
            saveId = "BASLUS-21050"
        )
    }

    @Test
    fun `a local game's save is never archived or removed and becomes the device's`() = runTest {
        localGame()

        val result = service.tearDown(row, fromUser, toUser, leavingRomM = false)

        assertEquals(AccountSwitchArtifactService.TeardownResult.NOTHING_TO_DO, result)
        val last = persisted.last()
        assertEquals(SaveOwnershipEntity.STATE_STABLE, last.transitionState)
        assertNull(last.ownerUserId)
        assertNull(last.pendingOwnerUserId)
        coVerify(exactly = 0) {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
        coVerify(exactly = 0) { saveSyncRepository.clearSavesForTitle(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { saveSyncRepository.clearSaveAtPath(any(), any(), any()) }
    }

    @Test
    fun `an interrupted removal of a local game's save is settled on the device instead of finished`() = runTest {
        localGame()

        val result = service.resumeRemoval(
            row.copy(transitionState = SaveOwnershipEntity.STATE_RECLAIMED, archivedCacheId = 44L),
            fromUser,
            leavingRomM = false
        )

        assertEquals(AccountSwitchArtifactService.TeardownResult.NOTHING_TO_DO, result)
        assertEquals(SaveOwnershipEntity.STATE_STABLE, persisted.last().transitionState)
        assertNull(persisted.last().ownerUserId)
        coVerify(exactly = 0) { saveSyncRepository.clearSaveAtPath(any(), any(), any()) }
    }

    private fun serverGameOnDisk(origin: FileOrigin) {
        coEvery { gameDao.getById(gameId) } returns GameEntity(
            id = gameId, title = "Burnout 3", sortTitle = "burnout 3", platformId = 1L, platformSlug = "ps2",
            rommId = 100L, igdbId = null, localPath = "/roms/ps2/burnout3.iso", fileOrigin = origin,
            source = GameSource.ROMM_SYNCED, saveId = "BASLUS-21050"
        )
    }

    @Test
    fun `removing the last account leaves a user-supplied rom's save on the device`() = runTest {
        serverGameOnDisk(FileOrigin.ADOPTED)

        val result = service.tearDown(row, fromUser, fromUser, leavingRomM = true)

        assertEquals(AccountSwitchArtifactService.TeardownResult.NOTHING_TO_DO, result)
        assertEquals(SaveOwnershipEntity.STATE_STABLE, persisted.last().transitionState)
        assertNull(persisted.last().ownerUserId)
        coVerify(exactly = 0) {
            saveCacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
        coVerify(exactly = 0) { saveSyncRepository.clearSaveAtPath(any(), any(), any()) }
    }

    @Test
    fun `an interrupted last-account removal settles a user-supplied rom's save on the device`() = runTest {
        serverGameOnDisk(FileOrigin.ADOPTED)

        val result = service.resumeRemoval(
            row.copy(transitionState = SaveOwnershipEntity.STATE_RECLAIMED, archivedCacheId = 44L),
            fromUser,
            leavingRomM = true
        )

        assertEquals(AccountSwitchArtifactService.TeardownResult.NOTHING_TO_DO, result)
        assertEquals(SaveOwnershipEntity.STATE_STABLE, persisted.last().transitionState)
        coVerify(exactly = 0) { saveSyncRepository.clearSaveAtPath(any(), any(), any()) }
    }

    @Test
    fun `switching accounts still reclaims a user-supplied rom's save from the outgoing account`() = runTest {
        serverGameOnDisk(FileOrigin.ADOPTED)
        cacheReturns(SaveCacheManager.CacheResult.Absent)

        service.tearDown(row, fromUser, toUser, leavingRomM = false)

        assertEquals(SaveOwnershipEntity.STATE_CLEARED, persisted.last().transitionState)
        assertEquals(toUser, persisted.last().pendingOwnerUserId)
    }

    @Test
    fun `removing the last account still reclaims a downloaded rom's save`() = runTest {
        serverGameOnDisk(FileOrigin.ROMM_DOWNLOAD)
        cacheReturns(SaveCacheManager.CacheResult.Absent)

        service.tearDown(row, fromUser, fromUser, leavingRomM = true)

        assertEquals(SaveOwnershipEntity.STATE_CLEARED, persisted.last().transitionState)
    }
}
