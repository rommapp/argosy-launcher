package com.nendo.argosy.libretro

import com.nendo.argosy.data.cheats.CheatsRepository
import com.nendo.argosy.data.local.dao.CheatDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.CheatEntity
import com.swordfish.libretrodroid.GLRetroView
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CheatSessionManagerNetplayTest {

    private fun cheatEntity(id: Long, enabled: Boolean, index: Int = id.toInt()): CheatEntity {
        return CheatEntity(
            id = id,
            gameId = 1L,
            cheatIndex = index,
            description = "c$id",
            code = "00:00",
            enabled = enabled,
            isUserCreated = false,
            lastUsedAt = 0L
        )
    }

    private class Built(
        val manager: CheatSessionManager,
        val cheatDao: CheatDao,
        val core: CoreGate
    )

    private fun TestScope.buildManager(
        view: GLRetroView,
        initialCheats: List<CheatEntity>,
        canSerialize: Boolean = true,
        hardcore: Boolean = false
    ): Built {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = CoroutineScope(dispatcher + Job())
        val cheatDao = mockk<CheatDao>(relaxed = true)
        val gameDao = mockk<GameDao>(relaxed = true)
        val repository = mockk<CheatsRepository>(relaxed = true)
        coEvery { repository.getCheatsForGame(any()) } returns initialCheats andThen initialCheats.map { it.copy(enabled = false) }
        coEvery { repository.getVariantsForGame(any()) } returns emptyList()
        coEvery { repository.resolveSelectedVariant(any()) } returns null
        coEvery { repository.isConfigured() } returns false
        coEvery { gameDao.getById(any()) } returns null
        val core = CoreGate()
        val manager = CheatSessionManager(
            gameId = 1L,
            cheatDao = cheatDao,
            gameDao = gameDao,
            cheatsRepository = repository,
            canSerialize = { canSerialize },
            isHardcore = { hardcore },
            scope = scope,
            withLiveCore = { block -> core.withLiveCore { block(view) } != null },
            coreDispatcher = dispatcher
        )
        manager.loadCheats(hardcoreMode = hardcore)
        return Built(manager, cheatDao, core)
    }

    @Test
    fun hardcoreSessionsRefuseToEnableOrCreateCheats() = runTest {
        val view = mockk<GLRetroView>(relaxed = true)
        val built = buildManager(view, listOf(cheatEntity(1L, enabled = false)), hardcore = true)
        advanceUntilIdle()

        built.manager.handleToggleCheat(1L, enabled = true)
        built.manager.handleCreateCheat(address = 0x10, value = 1, description = "x")
        advanceUntilIdle()

        coVerify(exactly = 0) { built.cheatDao.setEnabled(any(), true, any()) }
        coVerify(exactly = 0) { built.cheatDao.insert(any()) }
        verify(exactly = 0) { view.setCheat(any(), true, any()) }
    }

    @Test
    fun disableAllAndCycleDisablesEnabledCheatsAndCyclesState() = runTest {
        val view = mockk<GLRetroView>(relaxed = true)
        every { view.serializeState() } returns byteArrayOf(1, 2, 3)
        every { view.resetCheat() } just Runs
        every { view.unserializeState(any()) } returns true

        val enabled = cheatEntity(1L, enabled = true)
        val disabled = cheatEntity(2L, enabled = false)
        val built = buildManager(view, listOf(enabled, disabled))
        advanceUntilIdle()
        assertTrue(built.manager.hasAnyEnabledCheats)

        built.manager.disableAllAndCycleForNetplay()

        coVerify(exactly = 1) { built.cheatDao.setEnabled(1L, false, any()) }
        coVerify(exactly = 0) { built.cheatDao.setEnabled(2L, any(), any()) }
        verify(exactly = 1) { view.serializeState() }
        verify(exactly = 1) { view.resetCheat() }
        verify(exactly = 1) { view.unserializeState(any()) }
        assertFalse(built.manager.hasAnyEnabledCheats)
    }

    @Test
    fun disableAllAndCycleNeverTouchesADestroyedCore() = runTest {
        val view = mockk<GLRetroView>(relaxed = true)
        val built = buildManager(view, listOf(cheatEntity(1L, enabled = true)))
        advanceUntilIdle()
        built.core.destroy {}

        built.manager.disableAllAndCycleForNetplay()

        verify(exactly = 0) { view.serializeState() }
        verify(exactly = 0) { view.resetCheat() }
        verify(exactly = 0) { view.unserializeState(any()) }
    }

    @Test
    fun disableAllAndCycleSkipsTheStateRoundTripWhenTheCoreCannotSerialize() = runTest {
        val view = mockk<GLRetroView>(relaxed = true)
        every { view.resetCheat() } just Runs

        val built = buildManager(view, listOf(cheatEntity(1L, enabled = true)), canSerialize = false)
        advanceUntilIdle()

        built.manager.disableAllAndCycleForNetplay()

        verify(exactly = 0) { view.serializeState() }
        verify(exactly = 0) { view.unserializeState(any()) }
        verify(exactly = 1) { view.resetCheat() }
        assertFalse(built.manager.hasAnyEnabledCheats)
    }

    @Test
    fun disableAllAndCycleIsNoOpWhenNothingEnabled() = runTest {
        val view = mockk<GLRetroView>(relaxed = true)

        val built = buildManager(view, listOf(cheatEntity(1L, enabled = false)))
        advanceUntilIdle()
        assertFalse(built.manager.hasAnyEnabledCheats)

        built.manager.disableAllAndCycleForNetplay()

        coVerify(exactly = 0) { built.cheatDao.setEnabled(any(), any(), any()) }
        verify(exactly = 0) { view.serializeState() }
        verify(exactly = 0) { view.resetCheat() }
    }
}
