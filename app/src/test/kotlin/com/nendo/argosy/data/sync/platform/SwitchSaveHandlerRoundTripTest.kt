package com.nendo.argosy.data.sync.platform

import android.content.Context
import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.emulator.SwitchProfileParser
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.data.sync.fixtures.SaveFixtures
import com.nendo.argosy.data.sync.fixtures.realFsFal
import com.nendo.argosy.data.storage.AndroidDataAccessor
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class SwitchSaveHandlerRoundTripTest {

    private lateinit var tempDir: File
    private lateinit var cacheDir: File
    private lateinit var handler: SwitchSaveHandler

    private val androidDataAccessor = mockk<AndroidDataAccessor>(relaxed = true)
    private val profileParser = mockk<SwitchProfileParser>(relaxed = true)
    private val context = mockk<Context>(relaxed = true)

    private val titleId = "01007EF00011E000"

    @Before
    fun setUp() {
        tempDir = createTempDirectory("switch_roundtrip").toFile()
        cacheDir = File(tempDir, "cache").apply { mkdirs() }
        every { context.cacheDir } returns cacheDir
        every { context.filesDir } returns tempDir
        val fal = realFsFal()
        val archiver = SaveArchiver(androidDataAccessor, fal)
        handler = SwitchSaveHandler(context, fal, archiver, profileParser)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `argosy-native folder round-trips with identical file tree`() = runTest {
        val source = SaveFixtures.switchTitleFolder(File(tempDir, "source"), titleId)
        val ctx = saveContext(localSavePath = File(tempDir, "extracted/$titleId").absolutePath)

        val prepared = handler.prepareForUpload(source.absolutePath, ctx)
            ?: error("prepareForUpload returned null")
        assertTrue(prepared.file.exists())
        assertTrue(prepared.isTemporary)

        val result = handler.extractDownload(prepared.file, ctx)
        assertTrue("Extract reported failure: ${result.error}", result.success)

        val extracted = File(result.targetPath!!)
        val sourceTree = SaveFixtures.fileTree(source)
        val extractedTree = SaveFixtures.fileTree(extracted)
        assertEquals(sourceTree.map { it.first }, extractedTree.map { it.first })
        sourceTree.zip(extractedTree).forEach { (src, ext) ->
            assertEquals("Bytes differ for ${src.first}", src.second.toList(), ext.second.toList())
        }
    }

    @Test
    fun `JKSV-format folder round-trips with sentinel preserved`() = runTest {
        val source = SaveFixtures.switchJksvFolder(File(tempDir, "source"), titleId)
        val ctx = saveContext(localSavePath = File(tempDir, "extracted/$titleId").absolutePath)

        val prepared = handler.prepareForUpload(source.absolutePath, ctx)
            ?: error("prepareForUpload returned null")
        val result = handler.extractDownload(prepared.file, ctx)
        assertTrue("Extract reported failure: ${result.error}", result.success)

        val extracted = File(result.targetPath!!)
        val sourceTree = SaveFixtures.fileTree(source).map { it.first }.toSet()
        val extractedTree = SaveFixtures.fileTree(extracted).map { it.first }.toSet()
        assertEquals(sourceTree, extractedTree)
    }

    @Test
    fun `a game's account and device saves travel together and land back in their own folders`() = runTest {
        val ringFit = "01002FF008C24000"
        val source = File(tempDir, "source/nand/user/save/0000000000000000")
        val account = File(source, "$PROFILE/$ringFit").apply { mkdirs() }
        val device = File(source, "$ZERO_PROFILE/$ringFit").apply { mkdirs() }
        File(account, "save.dat").writeText("account")
        File(device, "settings.dat").writeText("device")
        File(device, "replay").mkdirs()

        val prepared = handler.prepareForUpload(account.absolutePath, saveContext(account.absolutePath, ringFit))
            ?: error("prepareForUpload returned null")
        val entries = java.util.zip.ZipFile(prepared.file).use { zip -> zip.entries().toList().map { it.name }.toSet() }
        assertTrue("account save at its title: $entries", "$ringFit/save.dat" in entries)
        assertTrue("device save under device/: $entries", "device/$ringFit/settings.dat" in entries)

        val target = File(tempDir, "target/nand/user/save/0000000000000000")
        val targetAccount = File(target, "$PROFILE/$ringFit")
        File(target, PROFILE).mkdirs()
        val result = handler.extractDownload(prepared.file, saveContext(targetAccount.absolutePath, ringFit))

        assertTrue("Extract reported failure: ${result.error}", result.success)
        assertEquals("account", File(targetAccount, "save.dat").readText())
        assertEquals("device", File(target, "$ZERO_PROFILE/$ringFit/settings.dat").readText())
        assertTrue(File(target, "$ZERO_PROFILE/$ringFit/replay").isDirectory)
        assertFalse("nothing of the device save lands in the account folder", File(targetAccount, "device").exists())
    }

    @Test
    fun `a device save alone travels under device and restores to the zero profile`() = runTest {
        val crossing = "01006F8002326000"
        val save = File(tempDir, "source/nand/user/save/0000000000000000")
        File(save, PROFILE).mkdirs()
        val device = File(save, "$ZERO_PROFILE/$crossing").apply { mkdirs() }
        File(device, "main.dat").writeText("island")

        val prepared = handler.prepareForUpload(device.absolutePath, saveContext(device.absolutePath, crossing))
            ?: error("prepareForUpload returned null")
        val entries = java.util.zip.ZipFile(prepared.file).use { zip -> zip.entries().toList().map { it.name }.toSet() }
        assertEquals(setOf("device/$crossing/", "device/$crossing/main.dat"), entries)

        File(device, "main.dat").delete()
        val result = handler.extractDownload(prepared.file, saveContext(device.absolutePath, crossing))

        assertTrue("Extract reported failure: ${result.error}", result.success)
        assertEquals("island", File(device, "main.dat").readText())
    }

    @Test
    fun `a one-folder archive from before bundles restores as the device save of a listed title`() = runTest {
        val crossing = "01006F8002326000"
        val legacy = File(tempDir, "legacy/$crossing").apply { mkdirs() }
        File(legacy, "main.dat").writeText("island")
        val zip = File(cacheDir, "legacy.zip")
        SaveArchiver(androidDataAccessor, realFsFal()).zipFolder(legacy, zip)
        val save = File(tempDir, "target/nand/user/save/0000000000000000")
        val account = File(save, "$PROFILE/$crossing").apply { mkdirs() }

        val result = handler.extractDownload(zip, saveContext(account.absolutePath, crossing))

        assertTrue("Extract reported failure: ${result.error}", result.success)
        assertEquals("island", File(save, "$ZERO_PROFILE/$crossing/main.dat").readText())
        assertFalse(File(account, "main.dat").exists())
    }

    @Test
    fun `an account save alone of a listed title travels dated as Sigil dates units and restores as the account save`() = runTest {
        val ringFit = "01002FF008C24000"
        val save = File(tempDir, "source/nand/user/save/0000000000000000")
        val account = File(save, "$PROFILE/$ringFit").apply { mkdirs() }
        File(account, "save.dat").writeText("account")

        val prepared = handler.prepareForUpload(account.absolutePath, saveContext(account.absolutePath, ringFit))
            ?: error("prepareForUpload returned null")
        assertEquals("every entry carries the DOS date 1980-01-01", setOf(0x0021), centralDirectoryDosDates(prepared.file))

        File(account, "save.dat").delete()
        val result = handler.extractDownload(prepared.file, saveContext(account.absolutePath, ringFit))

        assertTrue("Extract reported failure: ${result.error}", result.success)
        assertEquals("account", File(account, "save.dat").readText())
        assertFalse(File(save, "$ZERO_PROFILE/$ringFit").exists())
    }

    private fun centralDirectoryDosDates(zip: File): Set<Int> {
        val bytes = zip.readBytes()
        val end = (bytes.size - 22 downTo 0).first { bytes.leInt(it) == 0x06054b50 }
        val count = bytes.leShort(end + 10)
        var offset = bytes.leInt(end + 16)
        val dates = mutableSetOf<Int>()
        repeat(count) {
            check(bytes.leInt(offset) == 0x02014b50)
            dates += bytes.leShort(offset + 14)
            offset += 46 + bytes.leShort(offset + 28) + bytes.leShort(offset + 30) + bytes.leShort(offset + 32)
        }
        return dates
    }

    private fun ByteArray.leShort(at: Int) = (this[at].toInt() and 0xFF) or ((this[at + 1].toInt() and 0xFF) shl 8)

    private fun ByteArray.leInt(at: Int) = leShort(at) or (leShort(at + 2) shl 16)

    @Test
    fun `an archive holding another title's save is refused`() = runTest {
        val other = File(tempDir, "other/0100000000010000").apply { mkdirs() }
        File(other, "save.dat").writeText("other")
        val stray = File(tempDir, "other/device/0100000000010000").apply { mkdirs() }
        File(stray, "x.dat").writeText("x")
        val zip = File(cacheDir, "mixed.zip")
        SaveArchiver(androidDataAccessor, realFsFal()).zipNamedFolders(
            listOf(
                com.nendo.argosy.data.sync.ArchiveRoot(titleId, other),
                com.nendo.argosy.data.sync.ArchiveRoot("device/0100000000010000", stray)
            ),
            zip
        )
        val save = File(tempDir, "target/nand/user/save/0000000000000000")
        val account = File(save, "$PROFILE/$titleId").apply { mkdirs() }

        val result = handler.extractDownload(zip, saveContext(account.absolutePath, titleId))

        assertFalse(result.success)
        assertFalse(File(save, "$ZERO_PROFILE/0100000000010000").exists())
    }

    private fun saveContext(localSavePath: String?, saveId: String) = saveContext(localSavePath).copy(saveId = saveId)

    private fun saveContext(localSavePath: String?) = SaveContext(
        config = SavePathConfig(
            emulatorId = "eden",
            defaultPaths = listOf("{extStorage}/Android/data/{package}/files/nand/user/save"),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesPackageTemplate = true,
        ),
        romPath = null,
        saveId = titleId,
        emulatorPackage = "dev.eden.eden_emulator",
        version = com.nendo.argosy.data.sync.SaveVersionKeys.mainOf(1L),
        gameTitle = "BOTW",
        platformSlug = "switch",
        emulatorId = "eden",
        localSavePath = localSavePath,
        coreName = null,
    )

    private companion object {
        const val PROFILE = "FEDCBA9876543210FEDCBA9876543210"
        const val ZERO_PROFILE = "00000000000000000000000000000000"
    }
}
