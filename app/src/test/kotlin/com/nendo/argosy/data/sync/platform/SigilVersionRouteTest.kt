package com.nendo.argosy.data.sync.platform

import android.content.Context
import android.os.Environment
import com.nendo.argosy.data.emulator.BuiltinSaveBase
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.definitions.BundledDefinitionsRule
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.romm.RomMConnectionManager
import com.nendo.argosy.data.repository.EmulatorSaveConfigRepository
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.sync.SaveUnitResolver
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.sigil.SigilResult
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

class SigilVersionRouteTest {

    @get:Rule
    val definitions = BundledDefinitionsRule()

    private val emulatorResolver = mockk<EmulatorResolver>(relaxed = true)
    private val saveUnitResolver = mockk<SaveUnitResolver>(relaxed = true)
    private val builtinSaveBase = mockk<BuiltinSaveBase>()
    private val saveConfigRepo = mockk<EmulatorSaveConfigRepository>(relaxed = true)
    private val saveLocator = mockk<SigilSaveLocator>()
    private val versionFiles = mockk<VersionFileResolver>()
    private val connectionManager = mockk<RomMConnectionManager> { every { snapshotsEnabled() } returns true }
    private val fal = mockk<FileAccessLayer>(relaxed = true) {
        every { prepareSaveAccess(*anyVararg()) } returns true
        every { isDirectory(any()) } returns true
        every { externalStorageRoots() } returns listOf(STORAGE)
    }

    private val handler = SigilSaveHandler(
        context = mockk<Context>(relaxed = true) { every { filesDir } returns File("/files") },
        versionFiles = versionFiles,
        emulatorResolver = emulatorResolver,
        emulatorSaveConfigRepository = saveConfigRepo,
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
        titleIdReader = mockk(relaxed = true)
    )

    @Before
    fun setUp() {
        mockkStatic(Environment::class)
        every { Environment.getExternalStorageDirectory() } returns File(STORAGE)
    }

    @After
    fun tearDown() {
        unmockkStatic(Environment::class)
    }

    private fun game(platformSlug: String, fileName: String, id: String?) = GameEntity(
        id = GAME_ID, platformId = 1L, platformSlug = platformSlug, title = "Emerald", sortTitle = "emerald",
        localPath = "/roms/$fileName", rommId = 7L, igdbId = null, source = GameSource.ROMM_SYNCED,
        titleId = id, saveId = id
    )

    private fun versions(us: GameEntity, fr: GameEntity) {
        coEvery { versionFiles.resolve(US) } returns VersionFile.ofMain(us)
        coEvery { versionFiles.resolve(FR) } returns VersionFile(FR, fr, FR_ROW)
    }

    @Test
    fun `the built-in player's versions route to folders of their own`() = runTest {
        versions(game("psp", "Lunar (USA).iso", "ULUS00001"), game("psp", "Lunar (France).iso", "ULES00002"))
        coEvery { emulatorResolver.getEmulatorPackageForGame(any(), any(), any()) } returns null
        coEvery { saveUnitResolver.layoutFor(any(), any(), any()) } returns "ppsspp"
        coEvery { saveUnitResolver.optionsFor(any(), any()) } returns emptyMap()
        coEvery { builtinSaveBase.forGame(any(), any()) } returns SAVES

        assertEquals(SAVES, handler.route(US, EmulatorRegistry.BUILTIN_ID)?.root)
        assertEquals(File(SAVES, "variants/$FR_ROW").absolutePath, handler.route(FR, EmulatorRegistry.BUILTIN_ID)?.root)
    }

    @Test
    fun `PokeDaisy versions are looked up by their own rom name and ids`() = runTest {
        versions(game("gba", "Emerald (USA).gba", "BPEE"), game("gba", "Emerald (France).gba", "BPEF"))
        coEvery { emulatorResolver.getEmulatorPackageForGame(any(), any(), any()) } returns POKEDAISY_PACKAGE
        every { emulatorResolver.resolveEmulatorId(POKEDAISY_PACKAGE) } returns PokeDaisySaveNames.EMULATOR_ID
        coEvery { saveConfigRepo.resolveUserSavePath(any(), any(), any()) } returns POKEDAISY_SAVES
        val asked = mutableListOf<Pair<String, String>>()
        every { saveLocator.accessPaths(any()) } returns listOf(POKEDAISY_SAVES)
        every { saveLocator.locate(any(), any(), any()) } answers {
            val name = thirdArg<String>()
            asked += secondArg<SigilResult>().saveId to name
            SigilSaveLocation(shared = emptyList(), own = listOf("${name.substringBeforeLast('.')}.sav"))
        }

        val us = handler.saveWithin(US, PokeDaisySaveNames.EMULATOR_ID, POKEDAISY_SAVES)
        val fr = handler.saveWithin(FR, PokeDaisySaveNames.EMULATOR_ID, POKEDAISY_SAVES)

        assertEquals(listOf("BPEE" to "Emerald (USA).gba", "BPEF" to "Emerald (France).gba"), asked)
        assertEquals(listOf(File(POKEDAISY_SAVES, "Emerald (USA).sav")), us?.files)
        assertEquals(listOf(File(POKEDAISY_SAVES, "Emerald (France).sav")), fr?.files)
    }

    @Test
    fun `a version that isn't downloaded has no route`() = runTest {
        val us = game("psp", "Lunar (USA).iso", "ULUS00001")
        versions(us, us.copy(localPath = null, titleId = null, saveId = null))

        assertNull(handler.route(FR, EmulatorRegistry.BUILTIN_ID))
    }

    private companion object {
        const val GAME_ID = 9L
        const val FR_ROW = 40L
        const val STORAGE = "/storage/emulated/0"
        const val SAVES = "/files/libretro/saves"
        const val POKEDAISY_PACKAGE = "com.pokedaisy.app"
        const val POKEDAISY_SAVES = "/storage/emulated/0/PokeDaisy/saves"
        val US = SaveVersionKeys.mainOf(GAME_ID)
        val FR = SaveVersion(GAME_ID, 62L)
    }
}
