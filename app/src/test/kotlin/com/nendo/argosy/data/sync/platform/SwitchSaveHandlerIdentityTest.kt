package com.nendo.argosy.data.sync.platform

import android.content.Context
import com.nendo.argosy.data.emulator.SwitchProfileParser
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.data.sync.fixtures.realFsFal
import com.nendo.argosy.data.storage.AndroidDataAccessor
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

class SwitchSaveHandlerIdentityTest {

    private lateinit var tempDir: File
    private lateinit var handler: SwitchSaveHandler

    private val androidDataAccessor = mockk<AndroidDataAccessor>(relaxed = true)
    private val context = mockk<Context>(relaxed = true)
    private val profileParser = mockk<SwitchProfileParser>(relaxed = true)

    @Before
    fun setUp() {
        tempDir = createTempDirectory("switch_identity").toFile()
        every { context.cacheDir } returns File(tempDir, "cache").apply { mkdirs() }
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
    fun `isValidHexId accepts 16 hex chars in any case`() {
        assertTrue(handler.isValidHexId("01007EF00011E000"))
        assertTrue(handler.isValidHexId("01007ef00011e000"))
        assertTrue(handler.isValidHexId("0000000000000000"))
    }

    @Test
    fun `isValidHexId rejects wrong length`() {
        assertFalse(handler.isValidHexId(""))
        assertFalse(handler.isValidHexId("01007EF00011E00"))
        assertFalse(handler.isValidHexId("01007EF00011E0000"))
    }

    @Test
    fun `isValidHexId rejects non-hex chars`() {
        assertFalse(handler.isValidHexId("01007EF00011G000"))
        assertFalse(handler.isValidHexId("01007EF00011 000"))
    }

    @Test
    fun `isValidTitleId requires hex AND starts with 01`() {
        assertTrue(handler.isValidTitleId("01007EF00011E000"))
        assertFalse("Title IDs must start with 01", handler.isValidTitleId("FF007EF00011E000"))
        assertFalse(handler.isValidTitleId("0100"))
    }

    @Test
    fun `isValidUserFolderId accepts 16 hex chars regardless of leading digits`() {
        assertTrue(handler.isValidUserFolderId("0000000000000000"))
        assertTrue(handler.isValidUserFolderId("FD91DCDABCDEF012"))
    }

    @Test
    fun `isValidProfileFolderId accepts 16 or 32 hex chars`() {
        assertTrue(handler.isValidProfileFolderId("0000000000000000"))
        assertTrue(handler.isValidProfileFolderId("00000000000000000000000000000000"))
        assertFalse("24 chars is not a valid profile folder", handler.isValidProfileFolderId("000000000000000000000000"))
    }

    @Test
    fun `the saves a game declares come from its Sigil features only when they were read`() {
        assertEquals(
            SwitchSaveHandler.SwitchSaveKinds(account = true, device = true),
            SwitchSaveHandler.declaredSaves(BOTH_SAVES)
        )
        assertEquals(
            SwitchSaveHandler.SwitchSaveKinds(account = false, device = true),
            SwitchSaveHandler.declaredSaves(DEVICE_SAVE_ONLY)
        )
        assertNull(SwitchSaveHandler.declaredSaves(null))
        assertNull(
            "Save bits without the declared bit say nothing",
            SwitchSaveHandler.declaredSaves(SigilResult.FEATURE_ACCOUNT_SAVE or SigilResult.FEATURE_DEVICE_SAVE)
        )
    }

    @Test
    fun `with nothing declared, the folders on disk say which saves a game keeps`() {
        assertEquals(
            SwitchSaveHandler.SwitchSaveKinds(account = false, device = true),
            SwitchSaveHandler.savesFor(null, accountOnDisk = false, deviceOnDisk = true)
        )
        assertEquals(
            SwitchSaveHandler.SwitchSaveKinds(account = true, device = true),
            SwitchSaveHandler.savesFor(null, accountOnDisk = true, deviceOnDisk = true)
        )
        assertEquals(
            "No folder and nothing declared is an account save",
            SwitchSaveHandler.SwitchSaveKinds(account = true, device = false),
            SwitchSaveHandler.savesFor(null, accountOnDisk = false, deviceOnDisk = false)
        )
        assertEquals(
            "Declared saves win over the disk",
            SwitchSaveHandler.SwitchSaveKinds(account = false, device = true),
            SwitchSaveHandler.savesFor(DEVICE_SAVE_ONLY, accountOnDisk = true, deviceOnDisk = false)
        )
    }

    @Test
    fun `isValidCachedSavePath requires nested user profile titleId structure`() {
        assertTrue(
            "Canonical 4-level nested path",
            handler.isValidCachedSavePath("/save/0000000000000000/FEDCBA9876543210FEDCBA9876543210/01007EF00011E000")
        )
        assertFalse(
            "Missing profile folder",
            handler.isValidCachedSavePath("/save/0000000000000000/01007EF00011E000")
        )
        assertFalse(
            "Invalid titleId (not 16 hex starting with 01)",
            handler.isValidCachedSavePath("/save/0000000000000000/FEDCBA9876543210FEDCBA9876543210/XX007EF00011E000")
        )
    }

    @Test
    fun `isValidCachedSavePath rejects a folder named for a patch or add-on content id`() {
        assertFalse(
            "Patch id folder",
            handler.isValidCachedSavePath("/save/0000000000000000/FEDCBA9876543210FEDCBA9876543210/01007EF00011E800")
        )
        assertFalse(
            "Add-on content id folder",
            handler.isValidCachedSavePath("/save/0000000000000000/FEDCBA9876543210FEDCBA9876543210/01007EF00011F001")
        )
    }

    @Test
    fun `constructSavePath places a patch id under its application id`() {
        val base = File(tempDir, "save").apply { mkdirs() }
        val userDir = File(base, "0000000000000000").apply { mkdirs() }
        val profileDir = File(userDir, "FEDCBA9876543210FEDCBA9876543210").apply { mkdirs() }
        File(profileDir, "marker.bin").writeBytes(byteArrayOf(1))

        val path = handler.constructSavePath(base.absolutePath, "01007EF00011E800", emulatorPackage = null)

        assertEquals("${profileDir.absolutePath}/01007EF00011E000", path)
    }

    @Test
    fun `constructSavePath routes an add-on content id of a device-save title to the zero profile`() {
        val base = File(tempDir, "save").apply { mkdirs() }

        val path = handler.constructSavePath(base.absolutePath, "01006F8002327002", emulatorPackage = null, features = DEVICE_SAVE_ONLY)

        assertEquals(
            "${base.absolutePath}/0000000000000000/00000000000000000000000000000000/01006F8002326000",
            path,
        )
    }

    @Test
    fun `findOrCreateZeroProfileFolder creates the canonical zero path under basePath`() {
        val base = File(tempDir, "save").apply { mkdirs() }
        val created = handler.findOrCreateZeroProfileFolder(base.absolutePath)

        val expected = "${base.absolutePath}/0000000000000000/00000000000000000000000000000000"
        assertEquals(expected, created)
        assertTrue("Zero-profile folder must exist on disk", File(created).isDirectory)
    }

    @Test
    fun `constructSavePath places a game that declares only a device save under the zero profile folder`() {
        val base = File(tempDir, "save").apply { mkdirs() }
        val deviceTitleId = "01006F8002326000"
        val path = handler.constructSavePath(base.absolutePath, deviceTitleId, emulatorPackage = null, features = DEVICE_SAVE_ONLY)

        assertEquals(
            "${base.absolutePath}/0000000000000000/00000000000000000000000000000000/$deviceTitleId",
            path,
        )
    }

    @Test
    fun `constructSavePath places a game that declares both saves in its account folder`() {
        val base = File(tempDir, "save").apply { mkdirs() }
        val profileDir = File(base, "0000000000000000/FEDCBA9876543210FEDCBA9876543210").apply { mkdirs() }
        File(profileDir, "marker.bin").writeBytes(byteArrayOf(1))
        val ringFit = "01002FF008C24000"

        val path = handler.constructSavePath(base.absolutePath, ringFit, emulatorPackage = null, features = BOTH_SAVES)

        assertEquals("${profileDir.absolutePath}/$ringFit", path)
    }

    @Test
    fun `constructSavePath follows a device save already on disk when nothing is declared`() {
        val base = File(tempDir, "save").apply { mkdirs() }
        val profileDir = File(base, "0000000000000000/FEDCBA9876543210FEDCBA9876543210").apply { mkdirs() }
        File(profileDir, "marker.bin").writeBytes(byteArrayOf(1))
        val device = File(base, "0000000000000000/00000000000000000000000000000000/01006F8002326000").apply { mkdirs() }

        val path = handler.constructSavePath(base.absolutePath, "01006F8002326000", emulatorPackage = null)

        assertEquals(device.absolutePath, path)
    }

    @Test
    fun `a listed device-save title with nothing declared and nothing on disk takes the account folder`() {
        val base = File(tempDir, "save").apply { mkdirs() }
        val profileDir = File(base, "0000000000000000/FEDCBA9876543210FEDCBA9876543210").apply { mkdirs() }
        File(profileDir, "marker.bin").writeBytes(byteArrayOf(1))

        val path = handler.constructSavePath(base.absolutePath, "01006F8002326000", emulatorPackage = null)

        assertEquals("${profileDir.absolutePath}/01006F8002326000", path)
    }

    @Test
    fun `constructSavePath places nothing when the emulator has no profile yet`() {
        val base = File(tempDir, "save").apply { mkdirs() }

        val path = handler.constructSavePath(base.absolutePath, "01007EF00011E000", emulatorPackage = null)

        org.junit.Assert.assertNull(path)
    }

    @Test
    fun `constructSavePath uses the emulator's configured profile before its folder exists`() {
        val base = File(tempDir, "Android/data/dev.eden.eden_emulator/files/nand/user/save").apply { mkdirs() }
        val uuid = "7E50D36FCC874F4292138B8020B37F29"
        every { profileParser.parseActiveProfile("dev.eden.eden_emulator", any()) } returns uuid

        val path = handler.constructSavePath(base.absolutePath, "01007EF00011E000", emulatorPackage = "dev.eden.eden_emulator")

        assertEquals("${base.absolutePath}/0000000000000000/$uuid/01007EF00011E000", path)
    }

    @Test
    fun `constructSavePath uses active profile for non-device titles`() {
        val base = File(tempDir, "save").apply { mkdirs() }
        val userDir = File(base, "0000000000000000").apply { mkdirs() }
        val profileDir = File(userDir, "FEDCBA9876543210FEDCBA9876543210").apply { mkdirs() }
        File(profileDir, "marker.bin").writeBytes(byteArrayOf(1))

        val path = handler.constructSavePath(base.absolutePath, "01007EF00011E000", emulatorPackage = null)

        assertEquals("${profileDir.absolutePath}/01007EF00011E000", path)
    }

    @Test
    fun `constructSavePath uppercases the titleId regardless of caller casing`() {
        val base = File(tempDir, "save").apply { mkdirs() }
        val deviceTitleId = "01006f8002326000"

        val path = handler.constructSavePath(base.absolutePath, deviceTitleId, emulatorPackage = null, features = DEVICE_SAVE_ONLY)

        assertTrue(
            "Title id in output must be uppercase",
            path.orEmpty().endsWith("/01006F8002326000"),
        )
    }

    private companion object {
        const val DEVICE_SAVE_ONLY = SigilResult.FEATURE_SAVES_DECLARED or SigilResult.FEATURE_DEVICE_SAVE
        const val BOTH_SAVES = SigilResult.FEATURE_SAVES_DECLARED or SigilResult.FEATURE_ACCOUNT_SAVE or SigilResult.FEATURE_DEVICE_SAVE
    }
}
