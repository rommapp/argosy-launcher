package com.nendo.argosy.data.sync.platform

import android.content.Context
import com.nendo.argosy.data.emulator.BuiltinSaveBase
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.definitions.BundledDefinitionsRule
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.romm.RomMConnectionManager
import com.nendo.argosy.data.sync.SaveUnitResolver
import com.nendo.argosy.data.sync.fixtures.localRoute
import com.nendo.argosy.data.sync.fixtures.mainVersionFiles
import com.nendo.argosy.data.sync.fixtures.repairForm
import com.nendo.argosy.data.sync.fixtures.restoreTarget
import com.nendo.argosy.data.sync.fixtures.route
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class SigilOwnFormRestoreTest {

    @get:Rule
    val definitions = BundledDefinitionsRule()

    private val gameDao = mockk<GameDao>(relaxed = true)
    private val emulatorResolver = mockk<EmulatorResolver>(relaxed = true)
    private val saveUnitResolver = mockk<SaveUnitResolver>(relaxed = true)
    private val builtinSaveBase = mockk<BuiltinSaveBase>(relaxed = true)
    private val connectionManager = mockk<RomMConnectionManager>(relaxed = true)

    private val handler = SigilSaveHandler(
        context = mockk<Context>(relaxed = true),
        versionFiles = mainVersionFiles(gameDao),
        emulatorResolver = emulatorResolver,
        emulatorSaveConfigRepository = mockk(relaxed = true),
        switchProfileParser = mockk(relaxed = true),
        titleDbRepository = mockk(relaxed = true),
        emulatorConfigDao = mockk(relaxed = true),
        fal = mockk(relaxed = true),
        connectionManager = { connectionManager },
        saveUnitResolver = saveUnitResolver,
        builtinSaveBase = builtinSaveBase,
        retroArchPathResolver = mockk(relaxed = true),
        sigilSyncStateDao = mockk(relaxed = true),
        syncPreferencesRepository = mockk(relaxed = true),
        cartFeatureScanner = mockk(relaxed = true),
        saveLocator = mockk(relaxed = true),
        titleIdReader = mockk(relaxed = true)
    )

    private fun builtinGame(platformSlug: String, core: String) {
        val game = GameEntity(
            id = GAME_ID,
            title = "Pokemon Emerald",
            sortTitle = "pokemon emerald",
            platformId = 1L,
            platformSlug = platformSlug,
            rommId = 7L,
            igdbId = null,
            localPath = "/roms/$ROM_STEM.gba",
            source = GameSource.ROMM_SYNCED
        )
        coEvery { gameDao.getById(GAME_ID) } returns game
        coEvery { emulatorResolver.getEmulatorPackageForGame(any(), any(), any()) } returns null
        coEvery { saveUnitResolver.layoutFor(game, EmulatorRegistry.BUILTIN_ID, null) } returns core
        coEvery { saveUnitResolver.optionsFor(any(), any()) } returns emptyMap()
        coEvery { builtinSaveBase.forGame(game, any()) } returns SAVES
    }

    @Test
    fun `a GBA save repairs when a standalone mGBA clock footer or VBA Next's file wraps the chip`() {
        assertTrue(SigilSaveHandler.needsFormRepair("gba", 131_088))
        assertTrue(SigilSaveHandler.needsFormRepair("gba", 0x22000))
    }

    @Test
    fun `a GBA save the core's 128 KiB save memory holds never repairs, footer or not`() {
        assertFalse(SigilSaveHandler.needsFormRepair("gba", 131_072))
        assertFalse(SigilSaveHandler.needsFormRepair("gba", 65_552))
        assertFalse(SigilSaveHandler.needsFormRepair("gba", 528))
        assertFalse(SigilSaveHandler.needsFormRepair("gba", 8_192))
        assertFalse(SigilSaveHandler.needsFormRepair("gba", 512))
        assertFalse(SigilSaveHandler.needsFormRepair("gba", 16))
        assertFalse(SigilSaveHandler.needsFormRepair("gba", 0))
    }

    @Test
    fun `a save on another platform never repairs, whatever its length`() {
        assertFalse(SigilSaveHandler.needsFormRepair("gb", 131_088))
        assertFalse(SigilSaveHandler.needsFormRepair("snes", 528))
    }

    @Test
    fun `only GBA restores in its own form without Sigil units, and nothing does with them`() {
        assertTrue(SigilSaveHandler.restoresInOwnForm("gba", unitsEnabled = false))
        assertFalse(SigilSaveHandler.restoresInOwnForm("psx", unitsEnabled = false))
        assertFalse(SigilSaveHandler.restoresInOwnForm("gba", unitsEnabled = true))
    }

    @Test
    fun `a GBA game restores through its own layout, unanchored, on a server without Sigil units`() = runTest {
        builtinGame("gba", "mgba")
        every { connectionManager.snapshotsEnabled() } returns false

        assertNull(handler.route(GAME_ID, EmulatorRegistry.BUILTIN_ID))
        assertEquals(
            SigilRestoreTarget(handler.localRoute(GAME_ID, EmulatorRegistry.BUILTIN_ID)!!, anchored = false),
            handler.restoreTarget(GAME_ID, EmulatorRegistry.BUILTIN_ID)
        )
        assertEquals("mgba", handler.restoreTarget(GAME_ID, EmulatorRegistry.BUILTIN_ID)?.route?.layout)
    }

    @Test
    fun `a game on another platform keeps the legacy restore on a server without Sigil units`() = runTest {
        builtinGame("psx", "pcsx_rearmed")
        every { connectionManager.snapshotsEnabled() } returns false

        assertNull(handler.restoreTarget(GAME_ID, EmulatorRegistry.BUILTIN_ID))
    }

    @Test
    fun `a GBA game restores through its routed layout, anchored, on a server with Sigil units`() = runTest {
        builtinGame("gba", "mgba")
        every { connectionManager.snapshotsEnabled() } returns true

        val target = handler.restoreTarget(GAME_ID, EmulatorRegistry.BUILTIN_ID)

        assertEquals(handler.route(GAME_ID, EmulatorRegistry.BUILTIN_ID), target?.route)
        assertEquals(true, target?.anchored)
    }

    @Test
    fun `a form repair writes nothing for a file its layout does not place`() = runTest {
        builtinGame("gba", "mgba")

        assertEquals(
            SigilRestore.NotRouted,
            handler.repairForm(GAME_ID, EmulatorRegistry.BUILTIN_ID, File("/elsewhere/$ROM_STEM.srm"))
        )
        assertEquals(
            SigilRestore.NotRouted,
            handler.repairForm(GAME_ID, EmulatorRegistry.BUILTIN_ID, File(SAVES, "Another Game.srm"))
        )
    }

    @Test
    fun `a form repair writes nothing on another platform`() = runTest {
        builtinGame("psx", "pcsx_rearmed")

        assertEquals(
            SigilRestore.NotRouted,
            handler.repairForm(GAME_ID, EmulatorRegistry.BUILTIN_ID, File(SAVES, "$ROM_STEM.srm"))
        )
    }

    private companion object {
        const val GAME_ID = 21L
        const val ROM_STEM = "Pokemon Emerald (USA)"
        const val SAVES = "/data/user/0/com.nendo.argosy/files/libretro/saves"
    }
}
