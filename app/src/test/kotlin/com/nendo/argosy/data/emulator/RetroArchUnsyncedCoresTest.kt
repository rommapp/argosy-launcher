package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.emulator.definitions.BundledDefinitionsRule
import com.nendo.argosy.data.local.dao.EmulatorSaveConfigDao
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RetroArchUnsyncedCoresTest {

    @get:Rule
    val definitions = BundledDefinitionsRule()

    private val parser = mockk<RetroArchConfigParser>()
    private val saveConfigDao = mockk<EmulatorSaveConfigDao>()
    private val resolver = RetroArchPathResolver(parser, saveConfigDao)

    private fun stubParser() {
        coEvery { saveConfigDao.getByEmulator(any()) } returns null
        every { parser.resolveSavePaths(any(), any(), any(), any(), any()) } answers {
            listOf("/saves/${thirdArg<String?>() ?: "root"}")
        }
    }

    @Test
    fun `cores without a verified save location do not sync`() {
        listOf("pcsx2", "rpcs3", "vita3k", "xenia_edge", "cemu", "mesen2", "geolith").forEach {
            assertFalse("$it should not sync saves", EmulatorRegistry.retroArchCoreSyncsSaves(it))
        }
        listOf("geargrafx", "gearlynx", "snes9x", "mgba", "pcsx_rearmed").forEach {
            assertTrue("$it should sync saves", EmulatorRegistry.retroArchCoreSyncsSaves(it))
        }
    }

    @Test
    fun `an unsynced core resolves no save directory`() = runTest {
        stubParser()

        val dirs = resolver.resolveSaveDirectories(RetroArchPathResolver.Request("retroarch_64", "rpcs3", "/roms/ps3/game.iso"))

        assertEquals(emptyList<String>(), dirs)
        verify(exactly = 0) { parser.resolveSavePaths(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a platform whose cores all skip sync resolves nothing without a core`() = runTest {
        stubParser()

        val dirs = resolver.resolveSaveDirectoriesForPlatform(
            RetroArchPathResolver.Request("retroarch_64", null, "/roms/ps2/game.iso"),
            "ps2"
        )

        assertEquals(emptyList<String>(), dirs)
    }

    @Test
    fun `a mixed platform fans out over its synced cores only`() = runTest {
        stubParser()

        val dirs = resolver.resolveSaveDirectoriesForPlatform(
            RetroArchPathResolver.Request("retroarch_64", null, "/roms/nds/game.nds"),
            "nds"
        )

        assertFalse(dirs.any { it.contains("NooDS") || it.contains("noods") || it.contains("SkyEmu") || it.contains("skyemu") })
        assertTrue(dirs.contains("/saves/melondsds"))
    }
}
