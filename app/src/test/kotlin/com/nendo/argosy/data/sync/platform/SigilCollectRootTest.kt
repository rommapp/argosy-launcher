package com.nendo.argosy.data.sync.platform

import android.content.Context
import com.nendo.argosy.data.emulator.BuiltinSaveBase
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.TitleIdReader
import com.nendo.argosy.data.emulator.definitions.BundledDefinitionsRule
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.romm.RomMConnectionManager
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.SAVE_ACCESS_NOT_PREPARED
import com.nendo.argosy.data.sync.SaveUnitResolver
import com.nendo.argosy.data.sync.fixtures.collect
import com.nendo.argosy.data.sync.fixtures.mainVersionFiles
import com.nendo.argosy.data.sync.fixtures.probe
import com.nendo.argosy.data.sync.fixtures.realFsFal
import com.nendo.argosy.data.sync.fixtures.restoreInto
import com.nendo.argosy.data.sync.fixtures.route
import io.mockk.coEvery
import io.mockk.coVerify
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
import org.junit.Rule
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class SigilCollectRootTest {

    @get:Rule
    val definitions = BundledDefinitionsRule()

    private lateinit var tempDir: File
    private lateinit var files: File
    private lateinit var root: File

    private val gameDao = mockk<GameDao>(relaxed = true)
    private val emulatorResolver = mockk<EmulatorResolver>(relaxed = true)
    private val saveUnitResolver = mockk<SaveUnitResolver>(relaxed = true)
    private val builtinSaveBase = mockk<BuiltinSaveBase>(relaxed = true)
    private val connectionManager = mockk<RomMConnectionManager>(relaxed = true)
    private val fal: FileAccessLayer = realFsFal()
    private val saveLocator = mockk<SigilSaveLocator>(relaxed = true)
    private val titleIdReader = mockk<TitleIdReader>()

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
            versionFiles = mainVersionFiles(gameDao),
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
            saveLocator = saveLocator,
            titleIdReader = titleIdReader
        )
        every { saveLocator.accessPaths(any()) } answers { listOf(firstArg<SigilRoute>().root) }
        coEvery { titleIdReader.withSaveId(any()) } answers { firstArg() }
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

    @Test
    fun `a save root only root can open is opened before it is called unreadable`() = runTest {
        root.mkdirs()
        var opened = false
        every { fal.isDirectory(root.absolutePath) } answers { opened }
        every { fal.exists(root.absolutePath) } answers { opened }
        every { fal.prepareSaveAccess(root.absolutePath) } answers { opened = true; true }

        val collected = handler.collect(GAME_ID, BUILTIN)

        verify(exactly = 1) { fal.prepareSaveAccess(root.absolutePath) }
        assertTrue("the root was still blamed: $collected", (collected as SigilCollect.Unreadable).missingSaveId)
    }

    @Test
    fun `a save root whose access cannot be prepared is never read`() = runTest {
        root.mkdirs()
        every { fal.prepareSaveAccess(*anyVararg()) } returns false

        val collected = handler.collect(GAME_ID, BUILTIN)

        assertEquals(SigilCollect.Unreadable(SAVE_ACCESS_NOT_PREPARED), collected)
        coVerify(exactly = 0) { titleIdReader.withSaveId(any()) }
    }

    @Test
    fun `a restore into a save root whose access cannot be prepared writes nothing`() = runTest {
        root.mkdirs()
        val unit = File(tempDir, "unit.bin").apply { writeBytes(ByteArray(64) { 7 }) }
        every { fal.prepareSaveAccess(*anyVararg()) } returns false
        val route = handler.route(GAME_ID, BUILTIN)!!

        val restored = handler.restoreInto(route, GAME_ID, com.nendo.argosy.data.sync.SaveBytes.Stored(unit), null)

        assertEquals(SigilRestore.Refused(SAVE_ACCESS_NOT_PREPARED), restored)
        assertTrue("the root was written to: ${root.list()?.toList()}", root.list().isNullOrEmpty())
        verify(exactly = 0) { fal.writeBytes(any(), any()) }
        verify(exactly = 0) { fal.writeFrom(any(), any()) }
        verify(exactly = 0) { fal.getOutputStream(any()) }
        verify(exactly = 0) { fal.copyFile(any(), any()) }
    }

    @Test
    fun `a readable root and a game whose file gives no save id reports the missing id`() = runTest {
        root.mkdirs()

        val collected = handler.collect(GAME_ID, BUILTIN)
        val probed = handler.probe(handler.route(GAME_ID, BUILTIN)!!, GAME_ID)

        assertTrue("expected a missing save id but got $collected", (collected as SigilCollect.Unreadable).missingSaveId)
        assertTrue("expected Unreadable but got $probed", probed is SigilProbe.Unreadable)
        coVerify(exactly = 2) { titleIdReader.withSaveId(GAME) }
    }

    @Test
    fun `a save id without its category is looked up again and a full one is not`() = runTest {
        root.mkdirs()
        val full = GAME.copy(platformSlug = "wii", saveId = "00010000/53423445")
        val short = full.copy(saveId = "53423445")
        val route = SigilRoute(layout = "dolphin", root = root.absolutePath, emulatorPackage = null, profile = null)

        coEvery { gameDao.getById(GAME_ID) } returns full
        runCatching { handler.probe(route, GAME_ID) }
        coVerify(exactly = 0) { titleIdReader.withSaveId(any()) }

        coEvery { gameDao.getById(GAME_ID) } returns short
        runCatching { handler.probe(route, GAME_ID) }
        coVerify(exactly = 1) { titleIdReader.withSaveId(short) }
    }

    @Test
    fun `only the save root itself with no unclaimed saves counts as holding none of the game's own`() {
        val route = SigilRoute(layout = "saturn", root = root.absolutePath, emulatorPackage = null, profile = null)

        assertTrue(SigilSaveHandler.holdsNoUnclaimedSaves(route, root.absolutePath, ""))
        assertTrue(SigilSaveHandler.holdsNoUnclaimedSaves(route, root.absolutePath, null))
        assertFalse(SigilSaveHandler.holdsNoUnclaimedSaves(route, File(root, "game.srm").path, ""))
        assertFalse(SigilSaveHandler.holdsNoUnclaimedSaves(route, root.absolutePath, "SOMESAVE"))
    }

    @Test
    fun `only layouts that name folders by save id need one`() {
        assertTrue(SigilSaveHandler.keyedBySaveId("dolphin_standalone", "wii"))
        assertTrue(SigilSaveHandler.keyedBySaveId("azahar", "3ds"))
        assertFalse(SigilSaveHandler.keyedBySaveId("dolphin_standalone", "ngc"))
        assertFalse(SigilSaveHandler.keyedBySaveId("pcsx2_standalone", "ps2"))
        assertFalse(SigilSaveHandler.keyedBySaveId(SigilSaveHandler.GENERIC_LIBRETRO_LAYOUT, "3ds"))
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
