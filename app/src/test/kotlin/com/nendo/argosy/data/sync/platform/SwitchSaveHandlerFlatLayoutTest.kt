package com.nendo.argosy.data.sync.platform

import android.content.Context
import com.nendo.argosy.data.emulator.PeanutsNative
import com.nendo.argosy.data.emulator.SwitchProfileParser
import com.nendo.argosy.data.storage.AndroidDataAccessor
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.data.sync.fixtures.realFsFal
import com.nendo.sigil.SigilResult
import io.mockk.every
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class SwitchSaveHandlerFlatLayoutTest {

    private lateinit var tempDir: File
    private lateinit var handler: SwitchSaveHandler

    private val context = mockk<Context>(relaxed = true)
    private val titleId = "0100A3501946E000"
    private val deviceTitleId = "01006F8002326000"

    @Before
    fun setUp() {
        tempDir = createTempDirectory("switch_flat").toFile()
        every { context.cacheDir } returns File(tempDir, "cache").apply { mkdirs() }
        every { context.filesDir } returns tempDir
        val fal = realFsFal()
        handler = SwitchSaveHandler(
            context,
            fal,
            SaveArchiver(mockk<AndroidDataAccessor>(relaxed = true), fal),
            mockk<SwitchProfileParser>(relaxed = true)
        )
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun peanutsRoot(): File =
        File(tempDir, "Android/data/dev.nxnative.android.peanuts/files/saves").apply { mkdirs() }

    private fun bananaRoot(): File =
        File(tempDir, "Android/data/dev.bananative.android/files/saves").apply { mkdirs() }

    @Test
    fun `a Peanuts save sits directly under its root by title id`() {
        val expected = File(peanutsRoot(), titleId).apply { mkdirs() }

        assertEquals(expected.absolutePath, handler.findSaveFolderBySaveId(peanutsRoot().absolutePath, titleId))
    }

    @Test
    fun `a patch id finds the Peanuts save under its application id`() {
        val expected = File(peanutsRoot(), titleId).apply { mkdirs() }

        assertEquals(expected.absolutePath, handler.findSaveFolderBySaveId(peanutsRoot().absolutePath, "0100A3501946E800"))
    }

    @Test
    fun `a game that declares only a device save reads its _device folder`() {
        File(peanutsRoot(), deviceTitleId).apply { mkdirs() }
        val expected = File(peanutsRoot(), "${deviceTitleId}_device").apply { mkdirs() }

        assertEquals(
            expected.absolutePath,
            handler.findSaveFolderBySaveId(peanutsRoot().absolutePath, deviceTitleId, null, DEVICE_SAVE_ONLY)
        )
    }

    @Test
    fun `with nothing declared the account folder comes first and the _device folder stands in for it`() {
        val device = File(peanutsRoot(), "${deviceTitleId}_device").apply { mkdirs() }
        assertEquals(device.absolutePath, handler.findSaveFolderBySaveId(peanutsRoot().absolutePath, deviceTitleId))

        val account = File(peanutsRoot(), deviceTitleId).apply { mkdirs() }
        assertEquals(account.absolutePath, handler.findSaveFolderBySaveId(peanutsRoot().absolutePath, deviceTitleId))
    }

    @Test
    fun `a Peanuts bundle restores each save to its own folder`() {
        val root = peanutsRoot()
        val account = File(root, titleId).apply { mkdirs() }
        val device = File(root, "${titleId}_device").apply { mkdirs() }
        File(account, "user.dat").writeText("account")
        File(device, "shared.dat").writeText("device")
        val roots = handler.archiveRoots(account.absolutePath, PeanutsNative.PACKAGE)
        assertEquals(listOf(titleId, "device/$titleId"), roots.map { it.name })
        val zip = File(tempDir, "bundle.zip")
        SaveArchiver(mockk<AndroidDataAccessor>(relaxed = true), realFsFal()).zipNamedFolders(roots, zip)
        account.deleteRecursively()
        device.deleteRecursively()

        assertTrue(handler.placeArchive(zip, "${root.absolutePath}/$titleId", PeanutsNative.PACKAGE))

        assertEquals("account", File(account, "user.dat").readText())
        assertEquals("device", File(device, "shared.dat").readText())
    }

    @Test
    fun `another game's folder is not a match`() {
        File(peanutsRoot(), "0100000000010000").apply { mkdirs() }

        assertNull(handler.findSaveFolderBySaveId(peanutsRoot().absolutePath, titleId))
    }

    @Test
    fun `a restore target lands where Peanuts reads it`() {
        assertEquals("${peanutsRoot().absolutePath}/$titleId", handler.constructSavePath(peanutsRoot().absolutePath, titleId))
        assertEquals(
            "${bananaRoot().absolutePath}/${deviceTitleId}_device",
            handler.constructSavePath(bananaRoot().absolutePath, deviceTitleId, null, DEVICE_SAVE_ONLY)
        )
    }

    @Test
    fun `an override naming the Peanuts root is used as it is`() {
        val root = peanutsRoot()
        File(root, "user/save").apply { mkdirs() }

        assertEquals(root.absolutePath, handler.resolveBasePath(mockk(relaxed = true), root.absolutePath, null))
    }

    private fun pickedFolder(): File = File(tempDir, "Peanuts").apply { mkdirs() }

    private fun baseFor(override: File): String? =
        handler.resolveBasePath(mockk(relaxed = true), override.absolutePath, PeanutsNative.PACKAGE)

    @Test
    fun `a save in the folder picked in Peanuts is found by title id`() {
        val account = File(pickedFolder(), titleId).apply { mkdirs() }
        val device = File(pickedFolder(), "${deviceTitleId}_device").apply { mkdirs() }
        val base = baseFor(pickedFolder())!!

        assertEquals(account.absolutePath, handler.findSaveFolderBySaveId(base, titleId, PeanutsNative.PACKAGE))
        assertEquals(device.absolutePath, handler.findSaveFolderBySaveId(base, deviceTitleId, PeanutsNative.PACKAGE))
    }

    @Test
    fun `a restore target lands in the folder picked in Peanuts`() {
        val base = baseFor(pickedFolder())!!

        assertEquals(
            "${pickedFolder().absolutePath}/$titleId",
            handler.constructSavePath(base, titleId, PeanutsNative.PACKAGE)
        )
        assertEquals(
            "${pickedFolder().absolutePath}/${deviceTitleId}_device",
            handler.constructSavePath(base, deviceTitleId, PeanutsNative.PACKAGE, DEVICE_SAVE_ONLY)
        )
    }

    @Test
    fun `the Peanuts base is the folder that holds the game folders`() {
        val picked = pickedFolder()
        assertEquals(picked.absolutePath, baseFor(picked))
        assertEquals(picked.absolutePath, baseFor(File(picked, titleId).apply { mkdirs() }))

        val nested = File(tempDir, "Backup/saves").apply { mkdirs() }
        assertEquals(nested.absolutePath, baseFor(nested.parentFile!!))
        assertEquals(nested.absolutePath, baseFor(nested))
    }

    @Test
    fun `the same folder under another emulator is not read as a flat root`() {
        File(pickedFolder(), titleId).apply { mkdirs() }

        assertNull(handler.findSaveFolderBySaveId(pickedFolder().absolutePath, titleId, "dev.eden.eden_emulator"))
    }

    @Test
    fun `a cached Peanuts save path is valid and a foreign root is not flat`() {
        assertTrue(handler.isValidCachedSavePath("${peanutsRoot().absolutePath}/$titleId"))
        assertTrue(handler.isValidCachedSavePath("${peanutsRoot().absolutePath}/${deviceTitleId}_device"))
        assertTrue(handler.isValidCachedSavePath("${peanutsRoot().absolutePath}/${titleId}_device"))
        assertFalse(handler.isValidCachedSavePath("${peanutsRoot().absolutePath}/0100A3501946E800_device"))
        assertFalse(SwitchSaveHandler.isFlatSaveRoot("${tempDir.absolutePath}/Android/data/dev.eden.eden_emulator/files/saves"))
    }

    private companion object {
        const val DEVICE_SAVE_ONLY = SigilResult.FEATURE_SAVES_DECLARED or SigilResult.FEATURE_DEVICE_SAVE
    }
}
