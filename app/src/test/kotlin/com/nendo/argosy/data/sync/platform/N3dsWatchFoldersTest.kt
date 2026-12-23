package com.nendo.argosy.data.sync.platform

import android.content.Context
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.definitions.BundledDefinitionsRule
import com.nendo.argosy.data.storage.AndroidDataAccessor
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.data.sync.fixtures.realFsFal
import io.mockk.every
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class N3dsWatchFoldersTest {

    private lateinit var tempDir: File
    private lateinit var handler: FolderSaveHandler
    private lateinit var userDir: File
    private lateinit var id1: File

    private val androidDataAccessor = mockk<AndroidDataAccessor>(relaxed = true)
    private val context = mockk<Context>(relaxed = true)

    @get:Rule
    val definitions = BundledDefinitionsRule()

    private val saveId = "00040000/00054000"
    private val config by lazy {
        SavePathRegistry.getConfigForPlatform("azahar", "3ds")!!
    }

    @Before
    fun setUp() {
        tempDir = createTempDirectory("n3ds_watch").toFile()
        every { context.cacheDir } returns File(tempDir, "cache").apply { mkdirs() }
        val fal = realFsFal()
        val registry = PlatformSaveHandlerRegistry(
            context = context,
            fal = fal,
            saveArchiver = SaveArchiver(androidDataAccessor, fal),
            switchSaveHandler = mockk(relaxed = true),
            gciSaveHandler = mockk(relaxed = true),
            retroArchSaveHandler = mockk(relaxed = true),
            defaultSaveHandler = mockk(relaxed = true),
            unitSaveHandler = mockk(relaxed = true),
            sigilSaveHandler = mockk(relaxed = true),
            dreamcastSaveHandler = mockk(relaxed = true),
            emulatorSaveConfigRepository = mockk(relaxed = true),
        )
        handler = registry.getFolderHandler("3ds") ?: error("3DS handler not registered")
        userDir = File(tempDir, "azaharrf").apply { mkdirs() }
        File(userDir, "sysdata").mkdirs()
        File(userDir, "shaders").mkdirs()
        id1 = File(userDir, "sdmc/Nintendo 3DS/${"0".repeat(32)}/${"1".repeat(32)}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun titleData() = File(id1, "title/00040000/00054000/data").absolutePath
    private fun extdata() = File(id1, "extdata/00000000/00000540").absolutePath

    @Test
    fun `the emulator user folder narrows to the title's data and extdata folders`() {
        File(titleData()).mkdirs()
        assertEquals(listOf(titleData(), extdata()), handler.watchFolders(userDir.absolutePath, saveId, config))
    }

    @Test
    fun `a game with no save yet watches where its first save lands`() {
        assertEquals(listOf(titleData(), extdata()), handler.watchFolders(userDir.absolutePath, saveId, config))
    }

    @Test
    fun `a resolved data folder keeps its own unit`() {
        File(titleData()).mkdirs()
        assertEquals(listOf(titleData(), extdata()), handler.watchFolders(titleData(), saveId, config))
    }

    @Test
    fun `a folder with no sd tree names nothing to watch`() {
        val unrelated = File(tempDir, "elsewhere").apply { mkdirs() }
        assertEquals(emptyList<String>(), handler.watchFolders(unrelated.absolutePath, saveId, config))
    }
}
