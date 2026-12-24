package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveChannelDao
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.fixtures.activateChannel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveSaveRepositoryTest {

    private val saveCacheDao = mockk<SaveCacheDao>(relaxed = true)
    private val saveChannelDao = mockk<SaveChannelDao>(relaxed = true)
    private val syncPreferences = mockk<SyncPreferencesRepository> {
        coEvery { getRommUserId() } returns 1L
    }
    private val repository = ActiveSaveRepository(saveCacheDao, saveChannelDao, syncPreferences)

    private fun newestIs(cacheId: Long?) {
        coEvery { saveCacheDao.getNewestIdInChannelForOwner(7L, 0L, 1L, any()) } returns cacheId
    }

    @Test
    fun `choosing a channel that holds nothing yet records it as the game's channel`() = runTest {
        newestIs(null)

        assertFalse(repository.activateChannel(7L, "ztest"))

        coVerify { saveChannelDao.registerAndActivate(7L, 0L, "ztest", 1L) }
        coVerify { saveCacheDao.clearActive(7L, 0L, 1L, null) }
    }

    @Test
    fun `an empty default channel is never registered as a named one`() = runTest {
        newestIs(null)

        repository.activateChannel(7L, null)
        repository.activateChannel(7L, "autosave")

        coVerify(exactly = 0) { saveChannelDao.registerAndActivate(any(), any(), any(), any()) }
    }

    @Test
    fun `a channel with a save points at its newest one`() = runTest {
        newestIs(41L)

        assertTrue(repository.activateChannel(7L, "ztest"))

        coVerify { saveCacheDao.setActiveRow(7L, 0L, 1L, 41L) }
        coVerify(exactly = 0) { saveChannelDao.registerAndActivate(any(), any(), any(), any()) }
    }

    @Test
    fun `switching the channel of one version leaves the game's other version alone`() = runTest {
        coEvery { saveCacheDao.getNewestIdInChannelForOwner(7L, 62L, 1L, "ztest") } returns 55L

        assertTrue(repository.activateChannel(SaveVersion(7L, 62L), "ztest"))
        repository.setActiveSaveApplied(SaveVersion(7L, 62L), true)
        repository.clearActive(SaveVersion(7L, 62L))

        coVerify { saveChannelDao.setActive(7L, 62L, "ztest", 1L) }
        coVerify { saveCacheDao.setActiveRow(7L, 62L, 1L, 55L) }
        coVerify { saveCacheDao.setActiveSaveApplied(7L, 62L, 1L, true) }
        coVerify(exactly = 0) { saveChannelDao.setActive(7L, 0L, any(), any()) }
        coVerify(exactly = 0) { saveCacheDao.setActiveRow(7L, 0L, any(), any()) }
        coVerify(exactly = 0) { saveCacheDao.setActiveSaveApplied(7L, 0L, any(), any()) }
        coVerify(exactly = 0) { saveCacheDao.clearActive(7L, 0L, any(), any()) }
    }
}
