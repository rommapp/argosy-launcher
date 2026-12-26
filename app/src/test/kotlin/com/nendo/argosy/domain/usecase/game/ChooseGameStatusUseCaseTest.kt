package com.nendo.argosy.domain.usecase.game

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.remote.romm.RomMResult
import com.nendo.argosy.data.social.GameCompletion
import com.nendo.argosy.data.social.PrivateGameMarks
import com.nendo.argosy.data.social.SocialRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Test

class ChooseGameStatusUseCaseTest {

    private val gameDao = mockk<GameDao>()
    private val romM = mockk<RomMRepository> { coEvery { updateUserStatus(any(), any()) } returns RomMResult.Success(Unit) }
    private val marks = MutableStateFlow(PrivateGameMarks())
    private val social = mockk<SocialRepository>(relaxed = true) { every { privateGames.marks } returns marks }
    private val choose = ChooseGameStatusUseCase(gameDao, romM, social)

    private fun pick(from: String?, to: String?) {
        coEvery { gameDao.getById(GAME) } returns GameEntity(
            id = GAME,
            platformId = 1L,
            platformSlug = "snes",
            title = "Game",
            sortTitle = "game",
            localPath = null,
            rommId = null,
            igdbId = IGDB_ID,
            source = GameSource.ROMM_SYNCED,
            status = from
        )
        runBlocking { choose(GAME, to) }
        coVerify { romM.updateUserStatus(GAME, to) }
    }

    private fun told(times: Int, completion: GameCompletion) =
        coVerify(exactly = times) { social.emitCompleted(any(), completion) }

    @Test
    fun `finishing a game tells friends, and so does going on to 100 percent`() {
        pick(from = "incomplete", to = "finished")
        told(1, GameCompletion.FINISHED)
        pick(from = "finished", to = "completed_100")
        told(1, GameCompletion.FULL)
    }

    @Test
    fun `100 percent straight away says only that`() {
        pick(from = null, to = "completed_100")

        told(1, GameCompletion.FULL)
        told(0, GameCompletion.FINISHED)
    }

    @Test
    fun `nothing is told when the status isn't news`() {
        pick(from = "finished", to = "finished")
        pick(from = "completed_100", to = "finished")
        pick(from = "finished", to = "incomplete")
        pick(from = "incomplete", to = "retired")
        pick(from = "finished", to = null)

        coVerify(exactly = 0) { social.emitCompleted(any(), any()) }
    }

    @Test
    fun `a Private game is finished without telling anybody`() {
        marks.value = PrivateGameMarks(igdbIds = setOf(IGDB_ID.toInt()))

        pick(from = "incomplete", to = "finished")

        coVerify(exactly = 0) { social.emitCompleted(any(), any()) }
    }

    @Test
    fun `nothing is told when the status couldn't be saved`() {
        coEvery { romM.updateUserStatus(any(), any()) } returns RomMResult.Error("no")

        pick(from = "incomplete", to = "finished")

        coVerify(exactly = 0) { social.emitCompleted(any(), any()) }
    }

    private companion object {
        const val GAME = 1L
        const val IGDB_ID = 1070L
    }
}
