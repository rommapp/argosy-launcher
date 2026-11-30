package com.nendo.argosy.data.sync.platform

import android.content.Context
import com.nendo.argosy.data.emulator.BuiltinSaveBase
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.romm.RomMConnectionManager
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.sync.SaveUnitResolver
import com.nendo.argosy.data.sync.fixtures.realFsFal
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class SigilCollectRootTest {

    private lateinit var tempDir: File
    private lateinit var files: File
    private lateinit var root: File

    private val gameDao = mockk<GameDao>(relaxed = true)
    private val emulatorResolver = mockk<EmulatorResolver>(relaxed = true)
    private val saveUnitResolver = mockk<SaveUnitResolver>(relaxed = true)
    private val builtinSaveBase = mockk<BuiltinSaveBase>(relaxed = true)
    private val connectionManager = mockk<RomMConnectionManager>(relaxed = true)
    private val fal: FileAccessLayer = realFsFal()

    private lateinit var handler: SigilSaveHandler

    @Before
    fun setUp() {
        tempDir = createTempDirectory("sigil_collect_root").toFile()
        files = File(tempDir, "files").apply { mkdirs() }
        root = File(files, "libretro/saves")

        every { connectionManager.snapshotsEnabled() } returns true
        coEvery { gameDao.getById(GAME_ID) } returns GAME
        coEvery { emulatorResolver.getEmulatorPackageForGame(any(), any(), any()) } returns null
        coEvery { saveUnitResolver.layoutFor(GAME, BUILTIN, null) } returns "ppsspp"
        coEvery { saveUnitResolver.optionsFor(any(), any()) } returns emptyMap()
        coEvery { builtinSaveBase.forGame(GAME, any()) } returns root.absolutePath

        handler = SigilSaveHandler(
            context = mockk<Context>(relaxed = true),
            gameDao = gameDao,
            emulatorResolver = emulatorResolver,
            emulatorSaveConfigRepository = mockk(relaxed = true),
            switchProfileParser = mockk(relaxed = true),
            titleDbRepository = mockk(relaxed = true),
            emulatorConfigDao = mockk(relaxed = true),
            fal = fal,
            connectionManager = { connectionManager },
            saveUnitResolver = saveUnitResolver,
            builtinSaveBase = builtinSaveBase,
            retroArchPathResolver = mockk(relaxed = true),
            sigilSyncStateDao = mockk(relaxed = true),
            syncPreferencesRepository = mockk(relaxed = true),
            cartFeatureScanner = mockk(relaxed = true),
            saveLocator = mockk(relaxed = true)
        )
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `a save root not created yet beside a listable parent collects as absent`() = runTest {
        root.parentFile!!.mkdirs()

        assertEquals(SigilCollect.Absent, handler.collect(GAME_ID, BUILTIN))
        verify(exactly = 0) { fal.prepareSaveAccess(*anyVararg()) }
    }

    @Test
    fun `a save root whose parent is missing too collects as absent under a listable ancestor`() = runTest {
        assertFalse(root.parentFile!!.exists())

        assertEquals(SigilCollect.Absent, handler.collect(GAME_ID, BUILTIN))
    }

    @Test
    fun `a save root on a volume no folder above can be listed collects as unreadable`() = runTest {
        every { fal.isListable(any()) } returns false

        val collected = handler.collect(GAME_ID, BUILTIN)

        assertTrue("expected Unreadable but got $collected", collected is SigilCollect.Unreadable)
    }

    @Test
    fun `a save root its parent lists but the device will not reach collects as unreadable`() = runTest {
        root.mkdirs()
        every { fal.isDirectory(root.absolutePath) } returns false
        every { fal.exists(root.absolutePath) } returns false

        val collected = handler.collect(GAME_ID, BUILTIN)

        assertTrue("expected Unreadable but got $collected", collected is SigilCollect.Unreadable)
    }

    @Test
    fun `an existing empty save root is handed to Sigil rather than decided before it`() {
        root.mkdirs()

        assertNull(SigilSaveHandler.missingRoot(fal, root.absolutePath))
    }

    @Test
    fun `a probe follows the same rule as collect for a missing root`() = runTest {
        val route = handler.route(GAME_ID, BUILTIN)!!
        assertEquals(SigilProbe.Absent, handler.probe(route, GAME_ID))

        every { fal.isListable(any()) } returns false
        val probed = handler.probe(route, GAME_ID)
        assertTrue("expected Unreadable but got $probed", probed is SigilProbe.Unreadable)
    }

    private companion object {
        const val GAME_ID = 31L
        const val BUILTIN = EmulatorRegistry.BUILTIN_ID
        val GAME = GameEntity(
            id = GAME_ID,
            title = "Game",
            sortTitle = "game",
            platformId = 1L,
            platformSlug = "psp",
            rommId = 7L,
            igdbId = null,
            localPath = "/roms/game.iso",
            source = GameSource.ROMM_SYNCED
        )
    }
}
