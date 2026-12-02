package com.nendo.argosy.data.sync.platform

import android.content.Context
import android.os.Environment
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.local.dao.EmulatorSaveConfigDao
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
        tempDir = createTempDirectory("emulator_save_roots").toFile()
        internal = File(tempDir, "emulated/0").apply { mkdirs() }
        mockkStatic(Environment::class)
        every { Environment.getExternalStorageDirectory() } returns internal
        every { context.filesDir } returns File(tempDir, "argosy").apply { mkdirs() }
        coEvery { emulatorSaveConfigDao.getByEmulator(any()) } returns null
        coEvery { emulatorSaveConfigDao.getAll() } returns emptyList()
        fal = realFsFal()
        every { fal.externalStorageRoots() } returns listOf(internal.absolutePath)
        saveRoots = EmulatorSaveRoots(context, fal, EmulatorSaveConfigRepository(emulatorSaveConfigDao))
    }

    @After
    fun tearDown() {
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
        assertEquals(saves.absolutePath, root)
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
        assertEquals(n3ds.absolutePath, root)
    }
}
