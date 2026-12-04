package com.nendo.argosy.data.sync.platform

import android.content.Context
import com.nendo.argosy.data.emulator.SwitchProfileParser
import com.nendo.argosy.data.storage.AndroidDataAccessor
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.data.sync.fixtures.realFsFal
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
    fun `a device-save title reads its _device folder`() {
        File(peanutsRoot(), deviceTitleId).apply { mkdirs() }
        val expected = File(peanutsRoot(), "${deviceTitleId}_device").apply { mkdirs() }

        assertEquals(expected.absolutePath, handler.findSaveFolderBySaveId(peanutsRoot().absolutePath, deviceTitleId))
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
            handler.constructSavePath(bananaRoot().absolutePath, deviceTitleId)
        )
    }

    @Test
    fun `an override naming the Peanuts root is used as it is`() {
        val root = peanutsRoot()
        File(root, "user/save").apply { mkdirs() }

        assertEquals(root.absolutePath, handler.resolveBasePath(mockk(relaxed = true), root.absolutePath, null))
    }

    @Test
    fun `a cached Peanuts save path is valid and a foreign root is not flat`() {
        assertTrue(handler.isValidCachedSavePath("${peanutsRoot().absolutePath}/$titleId"))
        assertTrue(handler.isValidCachedSavePath("${peanutsRoot().absolutePath}/${deviceTitleId}_device"))
        assertFalse(handler.isValidCachedSavePath("${peanutsRoot().absolutePath}/${titleId}_device"))
        assertFalse(SwitchSaveHandler.isFlatSaveRoot("${tempDir.absolutePath}/Android/data/dev.eden.eden_emulator/files/saves"))
    }
}
