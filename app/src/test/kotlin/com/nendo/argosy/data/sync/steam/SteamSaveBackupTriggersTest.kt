package com.nendo.argosy.data.sync.steam

import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.RommSteamGameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.platform.LocalPlatformIds
import com.nendo.argosy.data.remote.romm.RomMSteamBinding
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant

class SteamSaveBackupTriggersTest {

    private val steamGame = game(id = STEAM_GAME_ID, source = GameSource.STEAM)
    private val otherGame = game(id = OTHER_GAME_ID, source = GameSource.ROMM_SYNCED)
    private val gameDao = mockk<GameDao>().also { dao ->
        coEvery { dao.getById(STEAM_GAME_ID) } returns steamGame
        coEvery { dao.getById(OTHER_GAME_ID) } returns otherGame
    }
    private val binding = mockk<RomMSteamBinding>().also { binding ->
        coEvery { binding.recordFor(steamGame) } returns
            RommSteamGameEntity(rommId = 70L, steamAppId = 400L, name = "Portal", rommPlatformId = 12L)
        coEvery { binding.recordFor(otherGame) } returns null
    }
    private val backupService = mockk<SteamSaveBackupService>().also { service ->
        coEvery { service.backup(any(), any()) } returns SteamBackupOutcome.BACKED_UP
    }
    private val triggers = SteamSaveBackupTriggers(gameDao, binding, backupService, mockk(relaxed = true))
    private val sessions = MutableStateFlow<ActiveSession?>(null)

    private fun game(id: Long, source: GameSource) = GameEntity(
        id = id,
        platformId = LocalPlatformIds.STEAM,
        platformSlug = "steam",
        title = "Game $id",
        sortTitle = "game $id",
        localPath = null,
        rommId = null,
        igdbId = null,
        steamAppId = 400L,
        source = source
    )

    private fun session(gameId: Long, startedAt: Long) =
        ActiveSession(gameId = gameId, startTime = Instant.ofEpochMilli(startedAt), emulatorPackage = "app.gamenative")

    private fun TestScope.watching() {
        backgroundScope.launch { triggers.watch(sessions) }
        runCurrent()
    }

    @Test
    fun `a session that outlives two minutes gets one mid-session backup`() = runTest {
        watching()
        sessions.value = session(STEAM_GAME_ID, startedAt = 1L)
        runCurrent()

        advanceTimeBy(SteamSaveBackupTriggers.MID_SESSION_DELAY_MS - 1)
        runCurrent()
        coVerify(exactly = 0) { backupService.backup(STEAM_GAME_ID, SteamBackupTrigger.MID_SESSION) }

        advanceTimeBy(2)
        runCurrent()
        coVerify(exactly = 1) { backupService.backup(STEAM_GAME_ID, SteamBackupTrigger.MID_SESSION) }
    }

    @Test
    fun `a session that ends early cancels the mid-session backup and backs up at end and five minutes later`() = runTest {
        watching()
        sessions.value = session(STEAM_GAME_ID, startedAt = 1L)
        runCurrent()
        advanceTimeBy(SteamSaveBackupTriggers.MID_SESSION_DELAY_MS / 2)

        sessions.value = null
        runCurrent()
        coVerify(exactly = 1) { backupService.backup(STEAM_GAME_ID, SteamBackupTrigger.SESSION_END) }
        coVerify(exactly = 0) { backupService.backup(STEAM_GAME_ID, SteamBackupTrigger.AFTER_SESSION) }

        advanceTimeBy(SteamSaveBackupTriggers.AFTER_SESSION_DELAY_MS + 1)
        runCurrent()
        coVerify(exactly = 1) { backupService.backup(STEAM_GAME_ID, SteamBackupTrigger.AFTER_SESSION) }
        coVerify(exactly = 0) { backupService.backup(STEAM_GAME_ID, SteamBackupTrigger.MID_SESSION) }
    }

    @Test
    fun `an update to the same session schedules nothing new`() = runTest {
        watching()
        val started = session(STEAM_GAME_ID, startedAt = 1L)
        sessions.value = started
        runCurrent()
        sessions.value = started.copy(channelName = "slot")
        runCurrent()

        advanceTimeBy(SteamSaveBackupTriggers.MID_SESSION_DELAY_MS + 1)
        runCurrent()

        coVerify(exactly = 1) { backupService.backup(STEAM_GAME_ID, SteamBackupTrigger.MID_SESSION) }
        coVerify(exactly = 0) { backupService.backup(any(), SteamBackupTrigger.SESSION_END) }
    }

    @Test
    fun `a session of a game without a record schedules nothing`() = runTest {
        watching()
        sessions.value = session(OTHER_GAME_ID, startedAt = 1L)
        runCurrent()
        advanceTimeBy(SteamSaveBackupTriggers.MID_SESSION_DELAY_MS + 1)
        sessions.value = null
        runCurrent()
        advanceTimeBy(SteamSaveBackupTriggers.AFTER_SESSION_DELAY_MS + 1)
        runCurrent()

        coVerify(exactly = 0) { backupService.backup(any(), any()) }
    }

    private companion object {
        const val STEAM_GAME_ID = 1L
        const val OTHER_GAME_ID = 2L
    }
}
