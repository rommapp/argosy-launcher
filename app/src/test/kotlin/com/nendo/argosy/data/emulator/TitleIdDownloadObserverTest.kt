package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.download.DownloadCompletionEvent
import com.nendo.argosy.data.download.DownloadManager
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TitleIdDownloadObserverTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val events = MutableSharedFlow<DownloadCompletionEvent>()
    private val downloads = mockk<DownloadManager>()
    private val gameDao = mockk<GameDao>()
    private val reader = mockk<TitleIdReader>(relaxed = true)
    private val game = GameEntity(
        id = 5L, platformId = 1L, platformSlug = "psx", title = "Game", sortTitle = "game", localPath = null,
        rommId = 9L, igdbId = null, source = GameSource.ROMM_SYNCED, isMultiDisc = true
    )

    @Before
    fun setUp() {
        every { downloads.completionEvents } returns events
        coEvery { gameDao.isTitleIdLocked(5L) } returns false
        TitleIdDownloadObserver(downloads, gameDao, reader, mockk(relaxed = true)).start()
    }

    @Test
    fun `a set whose second disc lands first waits for the first disc's id`() = runBlocking {
        val first = temp.newFile("Game (Disc 1).chd")
        val second = temp.newFile("Game (Disc 2).chd")
        coEvery { gameDao.getById(5L) } returns game
        coEvery { reader.gameFile(game) } returnsMany listOf(null, first)

        finish(second.absolutePath)
        coVerify(timeout = 5_000) { reader.gameFile(game) }
        finish(second.absolutePath)

        coVerify(timeout = 5_000, exactly = 1) { reader.readInto(game, first) }
        coVerify(exactly = 0) { reader.readInto(any(), second) }
    }

    @Test
    fun `a single file game reads the file that landed`() = runBlocking {
        val single = game.copy(isMultiDisc = false)
        val rom = temp.newFile("Game.chd")
        coEvery { gameDao.getById(5L) } returns single

        finish(rom.absolutePath)

        coVerify(timeout = 5_000) { reader.readInto(single, rom) }
    }

    private suspend fun finish(path: String) {
        withTimeout(5_000) { events.subscriptionCount.first { it > 0 } }
        events.emit(DownloadCompletionEvent(gameId = 5L, rommId = 9L, localPath = path, isDiscDownload = false))
    }
}
