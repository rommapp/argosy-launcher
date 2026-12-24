package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.BuiltinCoreResolver
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.StateCacheDao
import com.nendo.argosy.data.local.dao.StateOwnershipDao
import com.nendo.argosy.data.local.entity.GameEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class BuiltinStateCoreNamingTest {

    private val player = EmulatorRegistry.BUILTIN_ID
    private val gameDao = mockk<GameDao>()
    private val cache = mockk<StateCacheDao>(relaxed = true)
    private val records = mockk<StateOwnershipDao>(relaxed = true)
    private val cores = mockk<BuiltinCoreResolver>()
    private val naming = BuiltinStateCoreNaming(gameDao, cache, records, cores)

    @Test
    fun `older states take the core their game runs with, and a game without one is left`() = runTest {
        coEvery { cache.getGameIdsWithoutCore(player) } returns listOf(1L, 2L, 3L)
        coEvery { records.getGameIdsWithoutCore(player) } returns listOf(1L)
        listOf(1L to "snes", 2L to "ps3").forEach { (id, slug) ->
            val game = mockk<GameEntity> {
                every { platformId } returns id
                every { platformSlug } returns slug
            }
            coEvery { gameDao.getById(id) } returns game
        }
        coEvery { gameDao.getById(3L) } returns null
        coEvery { cores.resolveCoreId(1L, 1L, "snes") } returns "snes9x"
        coEvery { cores.resolveCoreId(2L, 2L, "ps3") } returns null

        naming.run()

        coVerify(exactly = 1) { cache.nameCore(1L, player, "snes9x") }
        coVerify(exactly = 1) { records.nameCore(1L, player, "snes9x") }
        coVerify(exactly = 1) { cache.nameCore(any(), any(), any()) }
        coVerify(exactly = 1) { records.nameCore(any(), any(), any()) }
    }
}
