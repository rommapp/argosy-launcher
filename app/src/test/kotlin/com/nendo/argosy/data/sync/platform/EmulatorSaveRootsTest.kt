package com.nendo.argosy.data.sync.platform

import android.content.Context
import android.os.Environment
import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.PeanutsNative
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.data.emulator.savepath.EmulatorConfigSaveFolders
import com.nendo.argosy.data.local.dao.EmulatorSaveConfigDao
import com.nendo.argosy.data.local.entity.EmulatorSaveConfigEntity
import com.nendo.argosy.data.repository.EmulatorSaveConfigRepository
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.sync.fixtures.realFsFal
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class EmulatorSaveRootsTest {

    private lateinit var tempDir: File
    private lateinit var internal: File
    private lateinit var fal: FileAccessLayer
    private lateinit var saveRoots: EmulatorSaveRoots

    private val context = mockk<Context>(relaxed = true)
    private val emulatorSaveConfigDao = mockk<EmulatorSaveConfigDao>(relaxed = true)

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
        tempDir = createTempDirectory("emulator_save_roots").toFile()
        internal = File(tempDir, "emulated/0").apply { mkdirs() }
        mockkStatic(Environment::class)
        every { Environment.getExternalStorageDirectory() } returns internal
        every { context.filesDir } returns File(tempDir, "argosy").apply { mkdirs() }
        coEvery { emulatorSaveConfigDao.getByEmulator(any()) } returns null
        coEvery { emulatorSaveConfigDao.getAll() } returns emptyList()
        fal = realFsFal()
        every { fal.externalStorageRoots() } returns listOf(internal.absolutePath)
        coEvery { configFolders.saveRootFor(any(), any()) } returns null
        saveRoots = EmulatorSaveRoots(context, fal, EmulatorSaveConfigRepository(emulatorSaveConfigDao, configFolders))
    }

    private val configFolders = mockk<EmulatorConfigSaveFolders>()

    private suspend fun azaharRfRoot(): EmulatorSaveRoot? {
        val config = SavePathRegistry.getConfigForPlatform("azahar", "3ds") ?: error("Azahar not registered")
        val layout = SigilSaveHandler.layoutFor("azahar", "3ds") ?: error("Azahar has no Sigil layout")
        return saveRoots.rootFor(config, "3ds", layout, AZAHAR_RF)
    }

    @Test
    fun `the user folder Azahar reports wins over another install's folder`() = runTest {
        File(internal, "Azahar/sdmc/Nintendo 3DS").mkdirs()
        val reported = File(internal, "Documents/azaharrf").apply { File(this, "sdmc/Nintendo 3DS").mkdirs() }
        coEvery { configFolders.saveRootFor("azahar", AZAHAR_RF) } returns "${reported.absolutePath}/sdmc/Nintendo 3DS"

        assertEquals(EmulatorSaveRoot(reported.absolutePath), azaharRfRoot())
    }

    @Test
    fun `a folder the user picked wins over the one the emulator reports`() = runTest {
        val picked = File(internal, "Picked").apply { File(this, "sdmc/Nintendo 3DS").mkdirs() }
        coEvery { configFolders.saveRootFor("azahar", AZAHAR_RF) } returns "${internal.absolutePath}/Documents/azaharrf/sdmc/Nintendo 3DS"
        coEvery { emulatorSaveConfigDao.getByEmulator("azahar") } returns EmulatorSaveConfigEntity(
            emulatorId = "azahar",
            savePathPattern = "${picked.absolutePath}/sdmc/Nintendo 3DS",
            isAutoDetected = false,
            isUserOverride = true
        )

        assertEquals(EmulatorSaveRoot(picked.absolutePath), azaharRfRoot())
    }

    @Test
    fun `with nothing reported the evaluated folder still decides`() = runTest {
        val wrongInstall = File(internal, "Azahar").apply { File(this, "sdmc/Nintendo 3DS").mkdirs() }

        assertEquals(EmulatorSaveRoot(wrongInstall.absolutePath), azaharRfRoot())
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
        unmockkStatic(Environment::class)
        tempDir.deleteRecursively()
    }

    @Test
    fun `PokeDaisy on GBA roots at its configured saves folder`() = runTest {
        val config = SavePathRegistry.getConfigForPlatformByPackage("com.pokedaisy.app", "gba")
            ?: error("PokeDaisy GBA not registered")
        val saves = File(internal, "Android/data/com.pokedaisy.app/files/saves").apply { mkdirs() }
        val layout = SigilSaveHandler.layoutFor("pokedaisy", "gba") ?: error("PokeDaisy GBA has no Sigil layout")

        val root = saveRoots.rootFor(config, "gba", layout, "com.pokedaisy.app")

        assertEquals(SigilSaveHandler.MGBA_STANDALONE_LAYOUT, layout)
        assertEquals(EmulatorSaveRoot(saves.absolutePath), root)
    }

    @Test
    fun `a fresh install with no save folder yet roots under its own package, not the first one listed`() = runTest {
        val config = SavePathRegistry.getConfigForPlatform("dolphin", "ngc") ?: error("Dolphin not registered")
        val layout = SigilSaveHandler.layoutFor("dolphin", "ngc") ?: error("Dolphin has no Sigil layout")

        val root = saveRoots.rootFor(config, "ngc", layout, "org.dolphinemu.handheld")

        assertEquals(true, root?.path?.contains("/Android/data/org.dolphinemu.handheld/"))
    }

    @Test
    fun `paths inside another package's data folder go last, everything else keeps its order`() {
        val paths = listOf(
            "/s/Android/data/a.official/files/GC",
            "/s/Android/data/b.fork/files/GC",
            "/s/shared/GC",
            "/s/Android/data/c.other/files/GC"
        )

        assertEquals(
            listOf("/s/Android/data/b.fork/files/GC", "/s/shared/GC", "/s/Android/data/a.official/files/GC", "/s/Android/data/c.other/files/GC"),
            SavePathRegistry.preferInstalledPackage(paths, "b.fork")
        )
        assertEquals(paths, SavePathRegistry.preferInstalledPackage(paths, null))
    }

    private suspend fun peanutsRoot(chosen: String?): EmulatorSaveRoot? {
        if (chosen != null) {
            coEvery { emulatorSaveConfigDao.getByEmulator("peanuts") } returns EmulatorSaveConfigEntity(
                emulatorId = "peanuts",
                savePathPattern = chosen,
                isAutoDetected = false,
                isUserOverride = true
            )
        }
        val config = SavePathRegistry.getConfigForPlatform("peanuts", "switch") ?: error("Peanuts not registered")
        return saveRoots.rootFor(config, "switch", "peanuts", PeanutsNative.PACKAGE)
    }

    private fun peanutsFiles(): File =
        File(internal, "Android/data/${PeanutsNative.PACKAGE}/files").apply { File(this, "saves").mkdirs() }

    @Test
    fun `a saves folder picked for Peanuts wins over its Android data folder`() = runTest {
        peanutsFiles()
        val picked = File(internal, "Switch saves/0100A3501946E000").apply { mkdirs() }.parentFile!!

        assertEquals(EmulatorSaveRoot(picked.absolutePath, open = true), peanutsRoot(picked.absolutePath))
    }

    @Test
    fun `a picked Peanuts folder that is gone is not replaced by the Android data folder`() = runTest {
        peanutsFiles()
        val gone = File(internal, "Switch saves").absolutePath

        assertEquals(EmulatorSaveRoot(gone, open = true), peanutsRoot(gone))
    }

    @Test
    fun `Peanuts with no picked folder keeps its Android data folder`() = runTest {
        assertEquals(EmulatorSaveRoot(peanutsFiles().absolutePath), peanutsRoot(null))
    }

    @Test
    fun `PokeDaisy on 3DS roots at the folder holding its sdmc tree under the citra layout`() = runTest {
        val config = SavePathRegistry.getConfigForPlatformByPackage("com.pokedaisy.app", "3ds")
            ?: error("PokeDaisy 3DS not registered")
        val n3ds = File(internal, "Android/data/com.pokedaisy.app/files/n3ds")
        File(n3ds, "sdmc/Nintendo 3DS").mkdirs()
        val layout = SigilSaveHandler.layoutFor("pokedaisy", "3ds") ?: error("PokeDaisy 3DS has no Sigil layout")

        val root = saveRoots.rootFor(config, "3ds", layout, "com.pokedaisy.app")

        assertEquals("citra", layout)
        assertEquals(EmulatorSaveRoot(n3ds.absolutePath), root)
    }

    private companion object {
        const val AZAHAR_RF = "io.github.rfandango.azahar"
    }
}
