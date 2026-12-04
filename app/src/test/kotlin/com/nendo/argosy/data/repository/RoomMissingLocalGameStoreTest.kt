package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.DownloadQueueDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.HomeTileDao
import com.nendo.argosy.data.local.dao.PendingSyncQueueDao
import com.nendo.argosy.data.local.dao.SaveChannelDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.dao.SnapshotChannelDao
import com.nendo.argosy.data.remote.romm.inlineTransactionDatabase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomMissingLocalGameStoreTest {

    private val gameDao: GameDao = mockk(relaxed = true)
    private val homeTileDao: HomeTileDao = mockk(relaxed = true)
    private val pendingSyncQueueDao: PendingSyncQueueDao = mockk(relaxed = true)
    private val downloadQueueDao: DownloadQueueDao = mockk(relaxed = true)
    private val saveSyncDao: SaveSyncDao = mockk(relaxed = true)
    private val saveChannelDao: SaveChannelDao = mockk(relaxed = true)
    private val snapshotChannelDao: SnapshotChannelDao = mockk(relaxed = true)

    private val database = inlineTransactionDatabase().also { db ->
        every { db.gameDao() } returns gameDao
        every { db.homeTileDao() } returns homeTileDao
        every { db.pendingSyncQueueDao() } returns pendingSyncQueueDao
        every { db.downloadQueueDao() } returns downloadQueueDao
        every { db.saveSyncDao() } returns saveSyncDao
        every { db.saveChannelDao() } returns saveChannelDao
        every { db.snapshotChannelDao() } returns snapshotChannelDao
    }

    private val store = RoomMissingLocalGameStore(database)

    @Test
    fun `deleting a missing game removes its tiles, queue rows, sync rows and channels`() = runBlocking {
        coEvery { gameDao.deleteMissingLocalGame(7) } returns 1

        assertTrue(store.delete(7))

        coVerify(exactly = 1) { homeTileDao.deleteTilesForMissingGames() }
        coVerify(exactly = 1) { pendingSyncQueueDao.deleteByGameId(7) }
        coVerify(exactly = 1) { downloadQueueDao.deleteByGameId(7) }
        coVerify(exactly = 1) { saveSyncDao.deleteByGame(7) }
        coVerify(exactly = 1) { saveChannelDao.deleteAllForGame(7) }
        coVerify(exactly = 1) { snapshotChannelDao.deleteAllForGame(7) }
    }

    @Test
    fun `deleting a missing game keeps play sessions and cached saves and states`() = runBlocking {
        coEvery { gameDao.deleteMissingLocalGame(7) } returns 1

        store.delete(7)

        verify(exactly = 0) { database.playSessionDao() }
        verify(exactly = 0) { database.saveCacheDao() }
        verify(exactly = 0) { database.stateCacheDao() }
    }

    @Test
    fun `a game that is no longer missing keeps every row`() = runBlocking {
        coEvery { gameDao.deleteMissingLocalGame(7) } returns 0

        assertFalse(store.delete(7))

        coVerify(exactly = 0) { homeTileDao.deleteTilesForMissingGames() }
        coVerify(exactly = 0) { pendingSyncQueueDao.deleteByGameId(any()) }
        coVerify(exactly = 0) { downloadQueueDao.deleteByGameId(any()) }
        coVerify(exactly = 0) { saveSyncDao.deleteByGame(any()) }
        coVerify(exactly = 0) { saveChannelDao.deleteAllForGame(any()) }
        coVerify(exactly = 0) { snapshotChannelDao.deleteAllForGame(any()) }
    }
}
