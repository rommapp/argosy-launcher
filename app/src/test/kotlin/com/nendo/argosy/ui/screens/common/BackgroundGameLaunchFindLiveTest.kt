package com.nendo.argosy.ui.screens.common

import com.nendo.argosy.data.emulator.background.BackgroundGames
import com.nendo.argosy.data.emulator.background.RunningApp
import com.nendo.argosy.data.launcher.GameNativeLauncher
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackgroundGameLaunchFindLiveTest {

    private val gameId = 12967L
    private val backgroundGames = mockk<BackgroundGames>(relaxed = true)
    private val launch = BackgroundGameLaunch(
        backgroundGames = backgroundGames,
        emulatorResolver = mockk(relaxed = true),
        playSessionTracker = mockk(relaxed = true),
        launchProgressTracker = mockk(relaxed = true),
        gameRepository = mockk(relaxed = true),
        taskSnapshots = mockk(relaxed = true),
        saveCacheManager = mockk(relaxed = true),
        saveVersionKeys = mockk(relaxed = true)
    )

    private val liveGameNative = RunningApp(
        taskId = 7674,
        packageName = GameNativeLauncher.packageName,
        displayId = 0,
        rssKb = null,
        game = null,
        runStartedAtMillis = null,
        hardcore = false,
        slotIndex = null
    )

    @Test
    fun `a store launcher game with no emulator package is found in the launcher holding it`() = runTest {
        coEvery { backgroundGames.keepsAlive(any()) } returns true
        coEvery { backgroundGames.liveGame(gameId, null, any()) } returns null
        coEvery { backgroundGames.liveGame(gameId, null, GameNativeLauncher.packageName) } returns liveGameNative

        assertEquals(liveGameNative, launch.findLive(gameId, null, null))
    }

    @Test
    fun `a launcher Argosy does not keep alive is never searched`() = runTest {
        coEvery { backgroundGames.keepsAlive(any()) } returns false

        assertNull(launch.findLive(gameId, null, null))
        coVerify(exactly = 0) { backgroundGames.liveGame(any(), any(), any()) }
    }

    @Test
    fun `a known emulator package searches only that emulator`() = runTest {
        coEvery { backgroundGames.keepsAlive(any()) } returns true
        coEvery { backgroundGames.liveGame(gameId, null, "org.ppsspp.ppsspp") } returns null

        assertNull(launch.findLive(gameId, null, "org.ppsspp.ppsspp"))
        coVerify(exactly = 0) { backgroundGames.liveGame(gameId, null, GameNativeLauncher.packageName) }
    }
}
