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
            RommSteamGameEntity(ownerUserId = 5L, rommId = 70L, steamAppId = 400L, name = "Portal", rommPlatformId = 12L)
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
    fun `a launch backs up fifteen seconds later and not before`() = runTest {
        backgroundScope.launch { triggers.backUpAfterLaunch(STEAM_GAME_ID) }
        runCurrent()

        advanceTimeBy(SteamSaveBackupTriggers.LAUNCH_DELAY_MS - 1)
        runCurrent()
        coVerify(exactly = 0) { backupService.backup(any(), any()) }

        advanceTimeBy(2)
        runCurrent()
        coVerify(exactly = 1) { backupService.backup(STEAM_GAME_ID, SteamBackupTrigger.LAUNCH) }
    }

    @Test
    fun `a session end backs up at once and nothing follows`() = runTest {
        watching()
        sessions.value = session(STEAM_GAME_ID, startedAt = 1L)
        runCurrent()
        coVerify(exactly = 0) { backupService.backup(any(), any()) }

        sessions.value = null
        runCurrent()
        coVerify(exactly = 1) { backupService.backup(STEAM_GAME_ID, SteamBackupTrigger.SESSION_END) }

        advanceTimeBy(LONG_AFTER_MS)
        runCurrent()
        coVerify(exactly = 1) { backupService.backup(any(), any()) }
    }

    @Test
    fun `a long session backs up nothing until it ends`() = runTest {
        watching()
        sessions.value = session(STEAM_GAME_ID, startedAt = 1L)
        runCurrent()

        advanceTimeBy(LONG_AFTER_MS)
        runCurrent()

        coVerify(exactly = 0) { backupService.backup(any(), any()) }
    }

    @Test
    fun `a session replaced by another ends the first with a backup`() = runTest {
        watching()
        sessions.value = session(STEAM_GAME_ID, startedAt = 1L)
        runCurrent()
        sessions.value = session(OTHER_GAME_ID, startedAt = 2L)
        runCurrent()

        coVerify(exactly = 1) { backupService.backup(STEAM_GAME_ID, SteamBackupTrigger.SESSION_END) }
    }

    @Test
    fun `an update to the same session backs up nothing`() = runTest {
        watching()
        val started = session(STEAM_GAME_ID, startedAt = 1L)
        sessions.value = started
        runCurrent()
        sessions.value = started.copy(channelName = "slot")
        runCurrent()

        advanceTimeBy(LONG_AFTER_MS)
        runCurrent()

        coVerify(exactly = 0) { backupService.backup(any(), any()) }
    }

    @Test
    fun `a session of a game without a record backs up nothing`() = runTest {
        watching()
        sessions.value = session(OTHER_GAME_ID, startedAt = 1L)
        runCurrent()
        sessions.value = null
        runCurrent()
        advanceTimeBy(LONG_AFTER_MS)
        runCurrent()

        coVerify(exactly = 0) { backupService.backup(any(), any()) }
    }

    private companion object {
        const val STEAM_GAME_ID = 1L
        const val OTHER_GAME_ID = 2L
        const val LONG_AFTER_MS = 60 * 60 * 1000L
    }
}
