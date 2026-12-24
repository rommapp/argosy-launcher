package com.nendo.argosy.data.repository

import android.content.Context
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.StateCacheDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.StateCacheEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.sync.SaveVersionKeys
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

class StateCacheManagerLocalHistoryTest {

    private val gameDao: GameDao = mockk(relaxed = true)
    private val stateCacheDao: StateCacheDao = mockk(relaxed = true)
    private val preferencesRepository: SyncPreferencesRepository = mockk(relaxed = true) {
        coEvery { getRommUserId() } returns 3L
    }

    private val manager = StateCacheManager(
        context = mockk<Context>(relaxed = true) {
            every { filesDir } returns kotlin.io.path.createTempDirectory("state-cache").toFile()
        },
        gameDao = gameDao,
        versionFiles = com.nendo.argosy.data.sync.fixtures.mainVersionFiles(gameDao),
        stateCacheDao = stateCacheDao,
        stateTombstoneDao = mockk(relaxed = true),
        saveCacheDao = mockk(relaxed = true),
        saveSyncDao = mockk(relaxed = true),
        pendingSyncQueueDao = mockk(relaxed = true),
        emulatorSaveConfigDao = mockk(relaxed = true),
        syncPreferencesRepository = preferencesRepository,
        coreVersionExtractor = mockk(relaxed = true),
        retroArchConfigParser = mockk(relaxed = true),
        retroArchPathResolver = mockk(relaxed = true),
        libretroStatePathResolver = mockk(relaxed = true),
        saveSyncApiClient = mockk(relaxed = true),
        payloadCodec = mockk(relaxed = true),
        attributionRepository = mockk(relaxed = true),
        stateOwnershipTracker = mockk(relaxed = true)
    )

    private val state = StateCacheEntity(
        id = STATE_ID,
        gameId = GAME_ID,
        platformSlug = "gb",
        emulatorId = "retroarch",
        slotNumber = 1,
        cachedAt = Instant.EPOCH,
        stateSize = 8L,
        cachePath = "gb/$GAME_ID/default/x/blue.state1"
    )

    private fun libraryGame(rommId: Long?) {
        coEvery { gameDao.getById(GAME_ID) } returns GameEntity(
            id = GAME_ID, title = "Blue", sortTitle = "blue", platformId = 1L, platformSlug = "gb",
            rommId = rommId, igdbId = null, localPath = "/storage/roms/blue.gb",
            source = if (rommId == null) GameSource.LOCAL_ONLY else GameSource.ROMM_SYNCED
        )
    }

    @Before
    fun setup() {
        coEvery { stateCacheDao.getById(STATE_ID) } returns state
    }

    @Test
    fun `a local game's state is never queued for upload`() = runTest {
        libraryGame(rommId = null)

        manager.markForUpload(STATE_ID)

        coVerify(exactly = 0) { stateCacheDao.updateSyncStatus(any(), any()) }
    }

    @Test
    fun `a server-backed game's state is queued for upload as before`() = runTest {
        libraryGame(rommId = 40L)

        manager.markForUpload(STATE_ID)

        coVerify(exactly = 1) { stateCacheDao.updateSyncStatus(STATE_ID, StateCacheEntity.STATUS_PENDING_UPLOAD) }
    }

    @Test
    fun `a local game's states are never trimmed to the cache limit`() = runTest {
        libraryGame(rommId = null)
        every { preferencesRepository.preferences } returns flowOf(SyncPreferences(saveCacheLimit = 1))
        coEvery { stateCacheDao.countByGameAndOwner(GAME_ID, 0L, null) } returns 20

        manager.pruneOldCaches(SaveVersionKeys.mainOf(GAME_ID), null)

        coVerify(exactly = 0) { stateCacheDao.getOldestUnlockedForOwner(any(), any(), any(), any()) }
        coVerify(exactly = 0) { stateCacheDao.deleteByIds(any()) }
    }

    @Test
    fun `a server-backed game's states are trimmed to the cache limit as before`() = runTest {
        libraryGame(rommId = 40L)
        every { preferencesRepository.preferences } returns flowOf(SyncPreferences(saveCacheLimit = 1))
        coEvery { stateCacheDao.countByGameAndOwner(GAME_ID, 0L, 3L) } returns 7
        coEvery { stateCacheDao.countLockedByGameAndOwner(GAME_ID, 0L, 3L) } returns 0
        coEvery { stateCacheDao.getOldestUnlockedForOwner(GAME_ID, 0L, 3L, 4) } returns listOf(state)

        manager.pruneOldCaches(SaveVersionKeys.mainOf(GAME_ID), 3L)

        coVerify(exactly = 1) { stateCacheDao.deleteByIds(listOf(STATE_ID)) }
    }

    @Test
    fun `a version is trimmed by its own count, not the main file's`() = runTest {
        libraryGame(rommId = 40L)
        every { preferencesRepository.preferences } returns flowOf(SyncPreferences(saveCacheLimit = 1))
        coEvery { stateCacheDao.countByGameAndOwner(GAME_ID, 0L, 3L) } returns 7
        coEvery { stateCacheDao.countByGameAndOwner(GAME_ID, 62L, 3L) } returns 1

        manager.pruneOldCaches(SaveVersionKeys.ofRecord(GAME_ID, 62L), 3L)

        coVerify(exactly = 0) { stateCacheDao.deleteByIds(any()) }
    }

    @Test
    fun `another version's cached states go below the main file's folder, which stays where it is`() = runTest {
        libraryGame(rommId = 40L)
        every { preferencesRepository.preferences } returns flowOf(SyncPreferences())
        coEvery { stateCacheDao.getBySlotAndCore(any(), any(), any(), any(), any(), any(), any()) } returns null
        val inserted = mutableListOf<StateCacheEntity>()
        coEvery { stateCacheDao.upsert(capture(inserted)) } returns STATE_ID
        val live = kotlin.io.path.createTempDirectory("live").toFile().resolve("blue.state1").apply { writeBytes(byteArrayOf(1)) }

        manager.cacheState(SaveVersionKeys.mainOf(GAME_ID), "gb", "retroarch", 1, live.absolutePath, "gambatte")
        manager.cacheState(SaveVersionKeys.ofRecord(GAME_ID, 62L), "gb", "retroarch", 1, live.absolutePath, "gambatte")

        val folders = inserted.map { it.cachePath.substringAfter("gb/") }
        assertEquals("$GAME_ID/default/gambatte/blue.state1", folders[0])
        assertEquals("$GAME_ID/variants/62/default/gambatte/blue.state1", folders[1])
        inserted.forEach { assertTrue(manager.getCacheFile(it)!!.isFile) }
        assertTrue("the first path part is never a bare number", inserted.none { it.cachePath.substringBefore('/').toLongOrNull() != null })
    }

    private companion object {
        const val GAME_ID = 5L
        const val STATE_ID = 9L
    }
}
