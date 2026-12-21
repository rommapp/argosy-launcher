package com.nendo.argosy.data.sync.platform

import android.content.Context
import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.data.sync.fixtures.realFsFal
import com.nendo.argosy.data.storage.AndroidDataAccessor
import io.mockk.every
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

/**
 * A path the user picks in settings is stored as the root its platform scans from, so that
 * every level of a layout resolves to one value. The mapping from emulator to layout runs
 * through the registry, which is where a fork or a newly added emulator can silently miss.
 */
class UserChosenSavePathTest {

    private lateinit var tempDir: File
    private lateinit var registry: PlatformSaveHandlerRegistry

    private val androidDataAccessor = mockk<AndroidDataAccessor>(relaxed = true)
    private val context = mockk<Context>(relaxed = true)

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
        tempDir = createTempDirectory("chosen_path").toFile()
        every { context.cacheDir } returns File(tempDir, "cache").apply { mkdirs() }
        val fal = realFsFal()
        registry = PlatformSaveHandlerRegistry(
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
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
        CustomEmulatorOverlays.clear()
    }

    @Test
    fun `every folder-based emulator resolves to its platform's handler`() {
        val expected = mapOf(
            "azahar" to "3ds",
            "citra" to "3ds",
            "ppsspp" to "psp",
            "nethersx2" to "ps2",
            "aethersx2" to "ps2",
            "armsx2" to "ps2",
            "vita3k" to "vita",
            "cemu" to "wiiu"
        )
        expected.forEach { (emulatorId, platformSlug) ->
            val handler = registry.getFolderHandlerForEmulator(emulatorId)
            assertNotNull("$emulatorId resolved to no folder handler", handler)
            assertEquals(emulatorId, platformSlug, handler?.platformSlug)
        }
    }

    @Test
    fun `an emulator spanning many folder platforms resolves to none`() {
        assertNull(registry.getFolderHandlerForEmulator("retroarch"))
        assertNull(registry.getFolderHandlerForEmulator("argosy"))
    }

    @Test
    fun `an unknown emulator id resolves to none`() {
        assertNull(registry.getFolderHandlerForEmulator("not-an-emulator"))
    }

    @Test
    fun `a 3ds path above the sd root is stored as the sd root`() {
        val sdRoot = File(tempDir, "Azahar/sdmc/Nintendo 3DS").apply { mkdirs() }

        assertEquals(
            sdRoot.absolutePath,
            registry.normalizeUserChosenSavePath("azahar", "3ds", File(tempDir, "Azahar").absolutePath)
        )
        assertEquals(
            sdRoot.absolutePath,
            registry.normalizeUserChosenSavePath("azahar", "3ds", File(tempDir, "Azahar/sdmc").absolutePath)
        )
    }

    @Test
    fun `a 3ds path below the sd root is stored as the sd root`() {
        val sdRoot = File(tempDir, "Azahar/sdmc/Nintendo 3DS")
        val deep = File(sdRoot, "id0/id1/title/00040000/00033500/data").apply { mkdirs() }

        assertEquals(sdRoot.absolutePath, registry.normalizeUserChosenSavePath("azahar", "3ds", deep.absolutePath))
    }

    @Test
    fun `a 3ds user folder with any name resolves into its sd tree`() {
        val user = File(tempDir, "Documents/azaharrf")
        File(user, "sdmc").mkdirs()
        File(user, "config").mkdirs()
        val expected = File(user, "sdmc/Nintendo 3DS").absolutePath

        assertEquals(expected, registry.normalizeUserChosenSavePath("azahar", "3ds", user.absolutePath))
        assertEquals(expected, registry.normalizeUserChosenSavePath("azahar", "3ds", File(user, "config").absolutePath))
        assertEquals(expected, registry.normalizeUserChosenSavePath("azahar", "3ds", File(user, "sdmc").absolutePath))
    }

    @Test
    fun `a switch pick anywhere in the nand tree lands on the save folder`() {
        val files = File(tempDir, "Android/data/dev.eden.eden_emulator/files")
        File(files, "nand/user/save").mkdirs()
        val expected = File(files, "nand/user/save").absolutePath

        assertEquals(expected, registry.normalizeUserChosenSavePath("eden", "switch", files.absolutePath))
        assertEquals(expected, registry.normalizeUserChosenSavePath("eden", "switch", File(files, "nand").absolutePath))
        assertEquals(expected, registry.normalizeUserChosenSavePath("eden", "switch", File(files, "nand/user").absolutePath))
    }

    @Test
    fun `dolphin picks land on the gamecube or wii tree for the platform asked`() {
        val files = File(tempDir, "Android/data/org.dolphinemu.dolphinemu/files")
        File(files, "GC/USA").mkdirs()
        File(files, "Wii/title/00010000").mkdirs()

        assertEquals(File(files, "GC").absolutePath, registry.normalizeUserChosenSavePath("dolphin", "gc", files.absolutePath))
        assertEquals(File(files, "GC").absolutePath, registry.normalizeUserChosenSavePath("dolphin", "gc", File(files, "GC/USA").absolutePath))
        assertEquals(
            File(files, "Wii/title/00010000").absolutePath,
            registry.normalizeUserChosenSavePath("dolphin", "wii", File(files, "Wii").absolutePath)
        )
    }

    @Test
    fun `a wii u pick above mlc01 lands on the title save folder`() {
        val files = File(tempDir, "Android/data/info.cemu.cemu/files")
        File(files, "mlc01/usr/save/00050000").mkdirs()

        assertEquals(
            File(files, "mlc01/usr/save/00050000").absolutePath,
            registry.normalizeUserChosenSavePath("cemu", "wiiu", files.absolutePath)
        )
    }

    @Test
    fun `a pick outside every known tree is kept`() {
        val chosen = File(tempDir, "Somewhere/else").apply { mkdirs() }.absolutePath

        assertEquals(chosen, registry.normalizeUserChosenSavePath("eden", "switch", chosen))
    }

    @Test
    fun `a platform with no layout keeps the path as picked`() {
        val chosen = File(tempDir, "RetroArch/saves").apply { mkdirs() }.absolutePath

        assertEquals(chosen, registry.normalizeUserChosenSavePath("retroarch", "snes", chosen))
    }

    @Test
    fun `presence reports a missing folder`() {
        val present = File(tempDir, "here").apply { mkdirs() }
        assertTrue(registry.pathIsPresent(present.absolutePath))
        assertEquals(false, registry.pathIsPresent(File(tempDir, "gone").absolutePath))
    }
}
