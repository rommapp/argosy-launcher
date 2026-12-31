package com.nendo.argosy.domain.usecase.savechannel

import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.fixtures.getActiveChannel
import com.nendo.argosy.data.sync.fixtures.invoke
import com.nendo.argosy.data.sync.fixtures.setActiveSaveApplied
import com.nendo.argosy.data.sync.snapshot.SnapshotActionResult
import com.nendo.argosy.data.sync.snapshot.SnapshotFailure
import com.nendo.argosy.domain.usecase.save.RestoreCachedSaveFailureReason
import com.nendo.argosy.domain.usecase.save.RestoreCachedSaveUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.Instant

class UseLocalSaveCopyUseCaseTest {

    private val cache = mockk<SaveCacheManager>(relaxed = true)
    private val active = mockk<ActiveSaveRepository>(relaxed = true)
    private val restore = mockk<RestoreCachedSaveUseCase>()
    private val gameDao = mockk<com.nendo.argosy.data.local.dao.GameDao>(relaxed = true)
    private val versionFiles = com.nendo.argosy.data.sync.fixtures.mainVersionFiles(gameDao)
    private val version = SaveVersionKeys.mainOf(GAME)
    private val activateChannel = mockk<ActivateSaveChannelUseCase>(relaxed = true)
    private val useCopy = UseLocalSaveCopyUseCase(cache, active, restore, versionFiles, activateChannel)

    @Test
    fun `a save of another version of the game is not restored`() = runBlocking {
        coEvery { gameDao.getById(GAME) } returns null
        stored(row(ROW, channel = "autosave").copy(romFileId = 62L))

        assertEquals(SnapshotActionResult.Failed(SnapshotFailure.NOT_FOUND), useCopy(GAME, EMULATOR, ROW))

        coVerify(exactly = 0) { restore(any(), any(), any(), any()) }
    }

    @Before
    fun setUp() {
        every { cache.getCacheFile(any()) } returns File("save.srm")
        coEvery { restore(any(), GAME, EMULATOR, false) } returns RestoreCachedSaveUseCase.Result.Restored
        coEvery { cache.getCacheById(COPY) } returns row(COPY, channel = "autosave")
    }

    private fun row(id: Long, channel: String?, isRollback: Boolean = false, isHardcore: Boolean = false) = SaveCacheEntity(
        id = id, gameId = GAME, emulatorId = EMULATOR, cachedAt = Instant.ofEpochSecond(id), saveSize = 1L, cachePath = "save.srm",
        channelName = channel, isRollback = isRollback, isHardcore = isHardcore
    )

    private fun stored(row: SaveCacheEntity) = coEvery { cache.getCacheById(ROW) } returns row

    @Test
    fun `a replaced save is restored as a save of the channel in play`() = runBlocking {
        stored(row(ROW, channel = null, isRollback = true))
        coEvery { active.getActiveChannel(GAME) } returns "Speedrun"
        coEvery { cache.copyToChannel(ROW, "Speedrun") } returns COPY

        assertEquals(SnapshotActionResult.Done, useCopy(GAME, EMULATOR, ROW))

        coVerify { restore(match { it.localCacheId == COPY && it.channelName == "Speedrun" }, GAME, EMULATOR, false) }
        coVerify { active.setActiveSaveApplied(GAME, true) }
    }

    @Test
    fun `the default channel takes the copy too`() = runBlocking {
        stored(row(ROW, channel = null, isRollback = true))
        coEvery { active.getActiveChannel(GAME) } returns null
        coEvery { cache.copyToChannel(ROW, "autosave") } returns COPY

        assertEquals(SnapshotActionResult.Done, useCopy(GAME, EMULATOR, ROW))
    }

    @Test
    fun `a save already in that channel, or a hardcore one, is restored as it is`() = runBlocking {
        coEvery { active.getActiveChannel(GAME) } returns null
        listOf(row(ROW, channel = "autosave"), row(ROW, channel = "Speedrun", isHardcore = true)).forEach {
            stored(it)
            assertEquals(SnapshotActionResult.Done, useCopy(GAME, EMULATOR, ROW))
        }

        coVerify(exactly = 2) { restore(match { it.localCacheId == ROW }, GAME, EMULATOR, false) }
        coVerify(exactly = 0) { cache.copyToChannel(any(), any()) }
    }

    @Test
    fun `a save of another channel can bring its channel with it`() = runBlocking {
        stored(row(ROW, channel = "Speedrun"))
        coEvery { active.getActiveChannel(GAME) } returns null

        assertEquals(SnapshotActionResult.Done, useCopy(version, EMULATOR, ROW, keepsItsChannel = true))

        coVerify { restore(match { it.localCacheId == ROW && it.channelName == "Speedrun" }, GAME, EMULATOR, false) }
        coVerifyOrder {
            activateChannel(version, "Speedrun", any())
            active.activateCache(version, ROW)
            active.setActiveSaveApplied(version, true)
        }
    }

    @Test
    fun `a save of the channel in play leaves the channel alone`() = runBlocking {
        stored(row(ROW, channel = "autosave"))
        coEvery { active.getActiveChannel(GAME) } returns null

        assertEquals(SnapshotActionResult.Done, useCopy(version, EMULATOR, ROW, keepsItsChannel = true))

        coVerify(exactly = 0) { activateChannel(any(), any(), any()) }
    }

    @Test
    fun `a refused restore takes its copy back so it is never sent, and keeps the original`() = runBlocking {
        stored(row(ROW, channel = null, isRollback = true))
        coEvery { active.getActiveChannel(GAME) } returns null
        coEvery { cache.copyToChannel(ROW, "autosave") } returns COPY
        coEvery { restore(any(), GAME, EMULATOR, false) } returns
            RestoreCachedSaveUseCase.Result.Error(RestoreCachedSaveFailureReason.ClearExistingSaveFailed)

        assertEquals(SnapshotActionResult.Failed(SnapshotFailure.UNKNOWN), useCopy(GAME, EMULATOR, ROW))

        coVerify(exactly = 1) { cache.deleteCachedSave(COPY) }
        coVerify(exactly = 0) { cache.deleteCachedSave(ROW) }
        coVerify(exactly = 0) { active.setActiveSaveApplied(any(), any()) }
    }

    private companion object {
        const val GAME = 3L
        const val ROW = 5L
        const val COPY = 6L
        const val EMULATOR = "builtin"
    }
}
