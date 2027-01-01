package com.nendo.argosy.domain.usecase.game

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlaySessionDao
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RenameAndroidGameUseCaseTest {

    private val games = mockk<GameDao>(relaxed = true)
    private val sessions = mockk<PlaySessionDao>(relaxed = true)
    private val rename = RenameAndroidGameUseCase(games, sessions)

    @Test
    fun `a new name is sorted and searched by, and past sessions take it too`() = runTest {
        coEvery { games.renameAndroidApp(any(), any(), any(), any()) } returns 1

        assertTrue(rename(7, "  The Legend of Zelda "))

        coVerify { games.renameAndroidApp(7, "The Legend of Zelda", "legend of zelda", match { "zelda" in it }) }
        coVerify { sessions.renameGame(7, "The Legend of Zelda") }
    }

    @Test
    fun `a blank name or a game from RomM changes nothing`() = runTest {
        coEvery { games.renameAndroidApp(any(), any(), any(), any()) } returns 0

        assertFalse(rename(7, "   "))
        coVerify(exactly = 0) { games.renameAndroidApp(any(), any(), any(), any()) }
        assertFalse(rename(7, "Zelda"))
        coVerify(exactly = 0) { sessions.renameGame(any(), any()) }
    }
}
