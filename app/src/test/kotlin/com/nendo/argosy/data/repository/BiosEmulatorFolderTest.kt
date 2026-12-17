package com.nendo.argosy.data.repository

import android.content.Context
import com.nendo.argosy.data.emulator.BiosFolderReach
import com.nendo.argosy.data.emulator.BiosFolderSource
import com.nendo.argosy.data.emulator.BiosPathRegistry
import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorBiosFolders
import com.nendo.argosy.data.emulator.EmulatorDef
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.data.local.dao.FirmwareDao
import com.nendo.argosy.data.local.entity.FirmwareEntity
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import com.nendo.argosy.data.preferences.StoragePreferences
import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import com.nendo.argosy.data.storage.AndroidDataMirror
import com.nendo.argosy.data.storage.FileAccessLayer
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import kotlin.io.path.createTempDirectory

class BiosEmulatorFolderTest {

    private lateinit var tempDir: File
    private lateinit var firmwareDao: FirmwareDao
    private lateinit var resolver: EmulatorResolver
    private lateinit var fal: FileAccessLayer
    private val bios = byteArrayOf(4, 8, 15, 16, 23, 42)
    private val duckstationFiles = "/storage/emulated/0/Android/data/com.github.stenzek.duckstation/files"
    private val duckstationBios = "$duckstationFiles/bios"

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
        tempDir = createTempDirectory("bios_folder").toFile()
        firmwareDao = mockk(relaxed = true)
        resolver = mockk(relaxed = true)
        fal = mockk(relaxed = true)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
        CustomEmulatorOverlays.clear()
    }

    private fun repository(biosFolders: EmulatorBiosFolders): BiosRepository {
        val context = mockk<Context>(relaxed = true)
        every { context.filesDir } returns File(tempDir, "files").apply { mkdirs() }
        val values = mockk<StoragePreferences>(relaxed = true)
        every { values.customBiosPath } returns null
        val prefs = mockk<StoragePreferencesRepository>(relaxed = true)
        every { prefs.preferences } returns flowOf(values)
        val builtinPrefs = mockk<BuiltinEmulatorPreferencesRepository>(relaxed = true)
        every { builtinPrefs.isBuiltinLibretroEnabled() } returns flowOf(false)
        return BiosRepository(
            context = context,
            firmwareDao = firmwareDao,
            platformDao = mockk(relaxed = true),
            storagePreferencesRepository = prefs,
            builtinEmulatorPreferencesRepository = builtinPrefs,
            switchKeyManager = mockk(relaxed = true),
            attributionRepository = mockk(relaxed = true),
            fal = fal,
            peanutsBios = mockk(relaxed = true),
            emulatorResolver = resolver,
            biosFolders = biosFolders
        )
    }

    private fun downloadedPsxBios(): FirmwareEntity {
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
            md5Hash = md5(bios),
            sha1Hash = null,
            localPath = source.absolutePath,
            downloadedAt = Instant.now()
        )
    }

    private fun md5(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun mirror(route: AndroidDataMirror.Route, filesFolder: Boolean?, target: Boolean?): AndroidDataMirror =
        mockk {
            every { this@mockk.route } returns route
            every { realFolderExists(duckstationFiles) } returns filesFolder
            every { realFolderExists(duckstationBios) } returns target
            every { adoptAppOwnership(any()) } returns true
        }

    @Test
    fun `a custom folder wins over the RetroArch setting and the RetroArch setting over the default`() {
        val retroArchDir = "/storage/emulated/0/RA/system"
        val customDir = "/storage/emulated/0/MyBios"

        val withBoth = biosFoldersOf(
            custom = mapOf("retroarch" to customDir),
            retroArchSystemDirs = mapOf("com.retroarch" to retroArchDir)
        )
        val configuredOnly = biosFoldersOf(retroArchSystemDirs = mapOf("com.retroarch" to retroArchDir))
        val neither = biosFoldersOf()

        val custom = withBoth.resolve("retroarch", mapOf("retroarch" to customDir))
        val configured = configuredOnly.resolve("retroarch", emptyMap())
        val default = neither.resolve("retroarch", emptyMap())

        assertEquals(BiosFolderSource.CUSTOM, custom?.source)
        assertEquals(listOf(customDir), custom?.paths)
        assertEquals(BiosFolderSource.RETROARCH_CONFIG, configured?.source)
        assertEquals(listOf(retroArchDir), configured?.paths)
        assertEquals(BiosFolderSource.DEFAULT, default?.source)
        assertEquals(BiosPathRegistry.getEmulatorBiosPaths("retroarch")?.defaultPaths, default?.paths)
    }

    @Test
    fun `the folder is chosen per emulator id`() {
        val folders = biosFoldersOf(retroArchSystemDirs = mapOf("com.retroarch" to "/storage/emulated/0/RA/system"))
        val custom = mapOf("duckstation" to "/storage/emulated/0/DuckBios")

        assertEquals(BiosFolderSource.CUSTOM, folders.resolve("duckstation", custom)?.source)
        assertEquals(BiosFolderSource.RETROARCH_CONFIG, folders.resolve("retroarch", custom)?.source)
        assertEquals(BiosFolderSource.DEFAULT, folders.resolve("retroarch_64", custom)?.source)
        assertEquals(BiosFolderSource.DEFAULT, folders.resolve("melonds", custom)?.source)
        assertNull(folders.resolve("not_an_emulator", custom))
    }

    @Test
    fun `an absent files folder asks for the emulator to be opened once`() {
        val folders = biosFoldersOf(mirror = mirror(AndroidDataMirror.Route.ROOT, filesFolder = false, target = false))

        assertEquals(BiosFolderReach.OPEN_APP_ONCE, folders.reach(duckstationBios))
    }

    @Test
    fun `a missing folder is created through root and needs root on the app-data shell`() {
        val rooted = biosFoldersOf(mirror = mirror(AndroidDataMirror.Route.ROOT, filesFolder = true, target = false))
        val shell = biosFoldersOf(mirror = mirror(AndroidDataMirror.Route.APP_DATA_SHELL, filesFolder = true, target = false))

        assertEquals(BiosFolderReach.CREATABLE, rooted.reach(duckstationBios))
        assertEquals(BiosFolderReach.ROOT_NEEDED, shell.reach(duckstationBios))
    }

    @Test
    fun `an unreadable listing and a device with no route are never reported`() {
        val unreadable = biosFoldersOf(mirror = mirror(AndroidDataMirror.Route.ROOT, filesFolder = null, target = null))
        val noRoute = biosFoldersOf()

        assertEquals(BiosFolderReach.UNCHECKED, unreadable.reach(duckstationBios))
        assertEquals(BiosFolderReach.UNCHECKED, noRoute.reach(duckstationBios))
    }

    @Test
    fun `install reports the open-once and root-needed outcomes and creates nothing`() = runBlocking {
        coEvery { firmwareDao.getByPlatformSlug("psx") } returns listOf(downloadedPsxBios())
        every { fal.isRestrictedPath(any()) } answers { firstArg<String>().contains("/Android/data/") }
        val custom = mapOf("duckstation" to duckstationBios)

        val openOnce = repository(
            biosFoldersOf(custom, mirror = mirror(AndroidDataMirror.Route.ROOT, filesFolder = false, target = false))
        ).installBiosForPlatform("psx", "duckstation")
        val rootNeeded = repository(
            biosFoldersOf(custom, mirror = mirror(AndroidDataMirror.Route.APP_DATA_SHELL, filesFolder = true, target = false))
        ).installBiosForPlatform("psx", "duckstation")

        assertEquals(BiosRepository.DistributeFailure.OPEN_EMULATOR_ONCE, openOnce.failure)
        assertEquals(BiosRepository.DistributeFailure.FOLDER_NEEDS_ROOT, rootNeeded.failure)
        assertEquals(0, openOnce.copied + rootNeeded.copied)
        verify(exactly = 0) { fal.mkdirs(any()) }
    }

    @Test
    fun `install without a route into Android data carries no folder message`() = runBlocking {
        coEvery { firmwareDao.getByPlatformSlug("psx") } returns listOf(downloadedPsxBios())
        every { fal.isRestrictedPath(any()) } answers { firstArg<String>().contains("/Android/data/") }
        every { fal.isDirectory(any()) } returns false
        every { fal.mkdirs(any()) } returns false

        val result = repository(biosFoldersOf(mapOf("duckstation" to duckstationBios)))
            .installBiosForPlatform("psx", "duckstation")

        assertEquals(BiosRepository.DistributeFailure.INSTALL_FAILED, result.failure)
    }

    @Test
    fun `install creates a missing folder below the files folder on root`() = runBlocking {
        coEvery { firmwareDao.getByPlatformSlug("psx") } returns listOf(downloadedPsxBios())
        every { fal.isRestrictedPath(any()) } answers { firstArg<String>().contains("/Android/data/") }
        every { fal.isDirectory(any()) } returns false
        every { fal.mkdirs(any()) } returns true
        every { fal.exists(any()) } returns false
        every { fal.getOutputStream(any()) } answers { ByteArrayOutputStream() }
        every { fal.commitSaveAccess(*anyVararg()) } returns true

        val rooted = mirror(AndroidDataMirror.Route.ROOT, filesFolder = true, target = false)
        val result = repository(
            biosFoldersOf(mapOf("duckstation" to duckstationBios), mirror = rooted)
        ).installBiosForPlatform("psx", "duckstation")

        assertEquals(1, result.copied)
        assertNull(result.failure)
        verify { fal.mkdirs(duckstationBios) }
        verify { fal.prepareFolderAccess(duckstationBios) }
        verify { fal.commitSaveAccess(duckstationBios) }
        verify { rooted.adoptAppOwnership(duckstationBios) }
    }

    @Test
    fun `changing the folder removes the copies Argosy placed in the previous one`() = runBlocking {
        val previous = File(tempDir, "OldBios").apply { mkdirs() }
        val next = File(tempDir, "NewBios").apply { mkdirs() }
        val placed = File(previous, "scph5501.bin").apply { writeBytes(bios) }
        val usersOwn = File(previous, "scph1001.bin").apply { writeBytes(byteArrayOf(1)) }
        val firmware = downloadedPsxBios()
        val userRow = firmware.copy(id = 2L, rommId = 2L, fileName = "scph1001.bin", fileSizeBytes = 9L, md5Hash = null)
        coEvery { firmwareDao.getAllDownloaded() } returns listOf(firmware, userRow)
        val folders = biosFoldersOf(mapOf("duckstation" to previous.absolutePath))

        val now = repository(folders).setEmulatorBiosFolder("duckstation", next.absolutePath)

        assertEquals(listOf(next.absolutePath), now?.paths)
        assertEquals(mapOf("duckstation" to next.absolutePath), folders.customFolders())
        assertFalse(placed.exists())
        assertTrue(usersOwn.exists())
    }

    @Test
    fun `resetting the folder removes the copies Argosy placed in the custom one`() = runBlocking {
        val previous = File(tempDir, "OldBios").apply { mkdirs() }
        val placed = File(previous, "scph5501.bin").apply { writeBytes(bios) }
        coEvery { firmwareDao.getAllDownloaded() } returns listOf(downloadedPsxBios())
        val folders = biosFoldersOf(mapOf("duckstation" to previous.absolutePath))

        val now = repository(folders).setEmulatorBiosFolder("duckstation", null)

        assertEquals(BiosFolderSource.DEFAULT, now?.source)
        assertEquals(emptyMap<String, String>(), folders.customFolders())
        assertFalse(placed.exists())
    }

    @Test
    fun `moving off the default folder leaves the copies there for the apps that read it`() = runBlocking {
        val folders = biosFoldersOf(emptyMap())

        repository(folders).setEmulatorBiosFolder("duckstation", File(tempDir, "Elsewhere").absolutePath)

        coVerify(exactly = 0) { firmwareDao.getAllDownloaded() }
    }

    @Test
    fun `a folder another emulator still reads keeps its copies`() = runBlocking {
        val shared = File(tempDir, "Shared").apply { mkdirs() }
        val placed = File(shared, "scph5501.bin").apply { writeBytes(bios) }
        coEvery { firmwareDao.getAllDownloaded() } returns listOf(downloadedPsxBios())
        val folders = biosFoldersOf(mapOf("duckstation" to shared.absolutePath, "armsx1" to shared.absolutePath))

        repository(folders).setEmulatorBiosFolder("duckstation", File(tempDir, "Elsewhere").absolutePath)

        assertTrue(placed.exists())
    }

    @Test
    fun `Copy to writes through the file access layer and counts only files it wrote`() = runBlocking {
        val sourceDir = File(tempDir, "files/bios/psx").apply { mkdirs() }
        val current = File(sourceDir, "scph5501.bin").apply { writeBytes(bios) }
        val fresh = File(sourceDir, "scph1001.bin").apply { writeBytes(byteArrayOf(7, 7)) }
        val target = "/storage/emulated/0/Picked"
        val written = mutableMapOf<String, ByteArrayOutputStream>()
        every { fal.isDirectory(any()) } returns true
        every { fal.exists("$target/${current.name}") } returns true
        every { fal.length("$target/${current.name}") } returns bios.size.toLong()
        every { fal.readBytes("$target/${current.name}") } returns bios
        every { fal.exists("$target/${fresh.name}") } returns false
        every { fal.getOutputStream(any()) } answers { ByteArrayOutputStream().also { written[firstArg()] = it } }
        every { fal.commitSaveAccess(*anyVararg()) } returns true

        val copied = repository(biosFoldersOf()).copyBiosForPlatformTo("psx", target)

        assertEquals(1, copied)
        assertEquals(setOf("$target/${fresh.name}"), written.keys)
        assertArrayEquals(byteArrayOf(7, 7), written.getValue("$target/${fresh.name}").toByteArray())
        verify { fal.prepareFolderAccess(target) }
        verify { fal.commitSaveAccess(target) }
    }

    @Test
    fun `the BIOS emulator is the one the platform launches with`() = runBlocking {
        val duckstation = EmulatorRegistry.getById("duckstation")!!
        coEvery { resolver.resolveEmulatorForPlatform(7L, "psx") } returns duckstation
        every { resolver.biosEmulatorId(any()) } answers { firstArg<EmulatorDef>().id }

        val chosen = repository(biosFoldersOf()).launchEmulatorForBios(7L, "psx")

        assertEquals("duckstation", chosen?.emulatorId)
        assertEquals(duckstation.displayName, chosen?.displayName)
    }

    @Test
    fun `an app Argosy does not know is no BIOS emulator`() = runBlocking {
        val adHoc = EmulatorRegistry.synthesizeAdHocEmulatorDef(
            packageName = "com.example.someapp",
            displayName = "Some App",
            platformSlug = "psx"
        )
        coEvery { resolver.resolveEmulatorForPlatform(7L, "psx") } returns adHoc

        assertNull(repository(biosFoldersOf()).launchEmulatorForBios(7L, "psx"))
    }
}
