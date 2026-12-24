package com.nendo.argosy.domain.usecase.state

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.fixtures.adoptOffSessionStates
import com.nendo.argosy.data.sync.fixtures.getActiveChannel
import com.nendo.argosy.data.sync.fixtures.placesStates
import com.nendo.argosy.data.sync.fixtures.prepare
import com.nendo.argosy.data.sync.fixtures.swapStatesToRunningCore
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter
import com.nendo.argosy.domain.usecase.savechannel.SaveChannelContext
import com.nendo.argosy.domain.usecase.savechannel.SaveChannelContextResolver
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class LaunchStatesUseCaseTest {

    private val contextResolver = mockk<SaveChannelContextResolver>()
    private val activeSaves = mockk<ActiveSaveRepository>()
    private val syncStates = mockk<SyncStatesOnSessionEndUseCase>()
    private val restore = mockk<RestoreCachedStatesUseCase>(relaxed = true)
    private val router = mockk<SnapshotSyncRouter>()
    private val useCase = LaunchStatesUseCase(contextResolver, activeSaves, syncStates, mockk(), restore) { router }

    @Before
    fun setUp() {
        coEvery { contextResolver.resolve(GAME) } returns context(supportsStates = true)
        coEvery { activeSaves.getActiveChannel(GAME) } returns "speedrun"
        coEvery { syncStates.adoptOffSessionStates(GAME, PACKAGE, queueUploads = false) } returns StateSyncResult.Cached(1)
        coEvery { router.placesStates(GAME, any()) } returns false
    }

    @Test
    fun `the launch gets the active channel's states for the core it runs with`() = runTest {
        val states = useCase.prepare(GAME, null)!!

        useCase.place(states)

        assertEquals(
            LaunchStates(SaveVersionKeys.mainOf(GAME), EmulatorRegistry.BUILTIN_ID, PACKAGE, "bsnes", "speedrun", fromSnapshot = false),
            states
        )
        coVerify { restore(SaveVersionKeys.mainOf(GAME), "speedrun", PACKAGE, "bsnes", false, true) }
    }

    @Test
    fun `nothing is cleared when the live states could not be cached first`() = runTest {
        listOf(StateSyncResult.NotConfigured, StateSyncResult.Error(StateSyncFailureReason.NoLocalPath)).forEach { failed ->
            coEvery { syncStates.adoptOffSessionStates(GAME, PACKAGE, queueUploads = false) } returns failed
            assertNull("$failed", useCase.prepare(GAME, null))
        }
        coEvery { syncStates.adoptOffSessionStates(GAME, PACKAGE, queueUploads = false) } throws java.io.IOException("unreadable")
        assertNull(useCase.prepare(GAME, null))
    }

    @Test
    fun `a game whose states come from its snapshot downloads none and only swaps cores`() = runTest {
        coEvery { router.placesStates(GAME, any()) } returns true
        coEvery { router.swapStatesToRunningCore(any(), any(), any()) } returns Unit

        val states = useCase.prepare(GAME, null)!!
        useCase.download(states)
        useCase.place(states)

        coVerify(exactly = 1) { syncStates.adoptOffSessionStates(GAME, PACKAGE, queueUploads = false) }
        coVerify(exactly = 1) { router.swapStatesToRunningCore(GAME, EmulatorRegistry.BUILTIN_ID, "speedrun") }
        coVerify(exactly = 0) { restore(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a game without save states is left alone`() = runTest {
        coEvery { contextResolver.resolve(GAME) } returns context(supportsStates = false)

        assertNull(useCase.prepare(GAME, null))

        coVerify(exactly = 0) { syncStates.adoptOffSessionStates(any(), any(), any()) }
    }

    private fun context(supportsStates: Boolean) = SaveChannelContext(
        gameId = GAME,
        emulatorId = EmulatorRegistry.BUILTIN_ID,
        emulatorPackage = PACKAGE,
        coreId = "bsnes",
        romPath = "/roms/snes/Zelda.sfc",
        platformSlug = "snes",
        supportsStates = supportsStates
    )

    private companion object {
        const val GAME = 1L
        const val PACKAGE = "com.retroarch"
    }
}
