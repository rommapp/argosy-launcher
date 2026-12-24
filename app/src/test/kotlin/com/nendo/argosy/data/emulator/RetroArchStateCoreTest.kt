package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.entity.EmulatorConfigEntity
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RetroArchStateCoreTest {

    private val dao: EmulatorConfigDao = mockk {
        coEvery { getByGameId(any()) } returns null
        coEvery { getDefaultForPlatform(any()) } returns null
    }
    private val builtinCores: BuiltinCoreResolver = mockk {
        coEvery { resolveCoreId(5231L, 6L, "gba") } returns "vba_next"
    }
    private val extractor = CoreVersionExtractor(RetroArchCoreResolver(dao), builtinCores)

    private val game = GameEntity(
        id = 5231L,
        platformId = 6L,
        platformSlug = "gba",
        title = "Final Fantasy Tactics Advance",
        sortTitle = "final fantasy tactics advance",
        localPath = "/storage/Games/gba/FFTA.gba",
        rommId = 12494L,
        igdbId = null,
        source = GameSource.ROMM_SYNCED
    )

    private fun config(core: String, gameId: Long?) = EmulatorConfigEntity(
        platformId = 6L,
        gameId = gameId,
        packageName = "com.retroarch.aarch64",
        displayName = "RetroArch (64-bit)",
        coreName = core,
        isDefault = gameId == null
    )

    @Test
    fun `a game run with GBA DS files its RetroArch states under GBA DS, not the platform's first core`() = runTest {
        coEvery { dao.getByGameId(5231L) } returns config("gba_ds", 5231L)

        assertEquals("gba_ds", extractor.getCoreIdForEmulator("retroarch_64", game))
    }

    @Test
    fun `the built-in player files a state under the core it runs, not its own id`() = runTest {
        assertEquals("vba_next", extractor.getCoreIdForEmulator(EmulatorRegistry.BUILTIN_ID, game))
    }

    @Test
    fun `the platform default core applies when the game has no override`() = runTest {
        coEvery { dao.getDefaultForPlatform(6L) } returns config("vbam", null)

        assertEquals("vbam", extractor.getCoreIdForEmulator("retroarch_64", game))
    }

    @Test
    fun `with nothing configured the registry default is used, and other emulators keep their own id`() = runTest {
        assertEquals(EmulatorRegistry.getDefaultCore("gba")?.id, extractor.getCoreIdForEmulator("retroarch", game))
        assertEquals("mgba", extractor.getCoreIdForEmulator("retroarch", game))
        assertEquals("pizza_boy_gba", extractor.getCoreIdForEmulator("pizza_boy_gba", game))
    }
}
