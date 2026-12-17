package com.nendo.argosy.data.repository

import android.content.Context
import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorDef
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.data.local.dao.FirmwareDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.entity.FirmwareEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import com.nendo.argosy.data.preferences.StoragePreferences
import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import com.nendo.argosy.data.storage.FileAccessLayer
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import kotlin.io.path.createTempDirectory

class BiosDistributeTargetsTest {

    private lateinit var tempDir: File
    private lateinit var firmwareDao: FirmwareDao
    private lateinit var platformDao: PlatformDao
    private lateinit var resolver: EmulatorResolver
    private lateinit var fal: FileAccessLayer
    private lateinit var builtinEnabled: MutableStateFlow<Boolean>
    private lateinit var repository: BiosRepository
    private val written = mutableMapOf<String, ByteArrayOutputStream>()
    private val bios = byteArrayOf(5, 5, 0, 1)

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
        tempDir = createTempDirectory("bios_distribute").toFile()
        val context = mockk<Context>(relaxed = true)
        every { context.filesDir } returns File(tempDir, "files").apply { mkdirs() }

        val values = mockk<StoragePreferences>(relaxed = true)
        every { values.customBiosPath } returns null
        val prefs = mockk<StoragePreferencesRepository>(relaxed = true)
        every { prefs.preferences } returns flowOf(values)
        builtinEnabled = MutableStateFlow(true)
        val builtinPrefs = mockk<BuiltinEmulatorPreferencesRepository>(relaxed = true)
        every { builtinPrefs.isBuiltinLibretroEnabled() } returns builtinEnabled

        firmwareDao = mockk(relaxed = true)
        coEvery { firmwareDao.getPlatformSlugsWithDownloadedFirmware() } returns listOf("psx")
        coEvery { firmwareDao.getByPlatformSlug("psx") } returns listOf(downloaded())
        coEvery { firmwareDao.getByPlatformSlug("switch") } returns emptyList()

        val psx = mockk<PlatformEntity>(relaxed = true)
        every { psx.id } returns 7L
        platformDao = mockk(relaxed = true)
        coEvery { platformDao.getBySlug("psx") } returns psx

        resolver = mockk(relaxed = true)
        every { resolver.canonicalEmulatorId(any()) } answers { firstArg<EmulatorDef>().id }
        every { resolver.biosEmulatorId(any()) } answers { firstArg<EmulatorDef>().id }

        fal = mockk(relaxed = true)
        every { fal.isRestrictedPath(any()) } answers { firstArg<String>().contains("/RetroArch/") }
        every { fal.isDirectory(any()) } returns true
        every { fal.exists(any()) } returns false
        every { fal.getOutputStream(any()) } answers {
            ByteArrayOutputStream().also { written[firstArg()] = it }
        }
        every { fal.commitSaveAccess(*anyVararg()) } returns true

        repository = BiosRepository(
            context = context,
            firmwareDao = firmwareDao,
            platformDao = platformDao,
            storagePreferencesRepository = prefs,
            builtinEmulatorPreferencesRepository = builtinPrefs,
            switchKeyManager = mockk(relaxed = true),
            attributionRepository = mockk(relaxed = true),
            fal = fal,
            peanutsBios = mockk(relaxed = true),
            emulatorResolver = resolver,
            biosFolders = biosFoldersOf()
        )
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
        CustomEmulatorOverlays.clear()
    }

    private fun downloaded(): FirmwareEntity {
        val source = File(tempDir, "files/bios/psx/scph5501.bin").apply {
            parentFile?.mkdirs()
            writeBytes(bios)
        }
        return FirmwareEntity(
            id = 1L,
            platformId = 7L,
            platformSlug = "psx",
            rommId = 1L,
            fileName = "scph5501.bin",
            filePath = "bios/psx/scph5501.bin",
            fileSizeBytes = bios.size.toLong(),
            md5Hash = null,
            sha1Hash = null,
            localPath = source.absolutePath,
            downloadedAt = Instant.now()
        )
    }

    private fun launchesWith(emulatorId: String?) {
        coEvery { resolver.resolveEmulatorForPlatform(7L, "psx") } returns
            emulatorId?.let { EmulatorRegistry.getById(it) }
    }

    private fun result(emulatorId: String) =
        runBlocking { repository.distributeAllBiosToEmulatorsDetailed() }.find { it.emulatorId == emulatorId }

    @Test
    fun `RetroArch receives the BIOS of a platform that launches with it`() {
        launchesWith("retroarch_64")

        assertEquals(mapOf("psx" to 1), result("retroarch_64")?.platformResults)
        val copy = written.entries.single { it.key.endsWith("/RetroArch/system/scph5501.bin") }
        assertArrayEquals(bios, copy.value.toByteArray())
    }

    @Test
    fun `RetroArch receives nothing for a platform that launches elsewhere`() {
        launchesWith("duckstation")

        assertNull(result("retroarch_64"))
        assertEquals(emptyList<String>(), written.keys.filter { it.contains("/RetroArch/") })
    }

    @Test
    fun `a platform with no launch emulator writes nothing to RetroArch`() {
        launchesWith(null)

        assertNull(result("retroarch_64"))
    }

    @Test
    fun `the built-in emulator receives BIOS only while it is turned on`() {
        launchesWith(null)
        assertEquals(mapOf("psx" to 1), result(EmulatorRegistry.BUILTIN_PACKAGE)?.platformResults)

        builtinEnabled.value = false
        assertNull(result(EmulatorRegistry.BUILTIN_PACKAGE))
    }
}
