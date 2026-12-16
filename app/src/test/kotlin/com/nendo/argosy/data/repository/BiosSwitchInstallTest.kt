package com.nendo.argosy.data.repository

import android.content.Context
import android.content.pm.PackageInfo
import com.nendo.argosy.data.emulator.SwitchKeyManager
import com.nendo.argosy.data.local.dao.FirmwareDao
import com.nendo.argosy.data.local.entity.FirmwareEntity
import com.nendo.argosy.data.storage.FileAccessLayer
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory

class BiosSwitchInstallTest {

    private lateinit var tempDir: File
    private lateinit var fal: FileAccessLayer
    private lateinit var repository: BiosRepository
    private lateinit var firmwareDao: FirmwareDao
    private lateinit var firmwareZip: File
    private val written = mutableMapOf<String, ByteArrayOutputStream>()
    private val peanutsBios = mockk<com.nendo.argosy.data.emulator.PeanutsBiosInstaller>()
    private val keys = mockk<SwitchKeyManager>(relaxed = true)

    @Before
    fun setUp() {
        tempDir = createTempDirectory("bios_switch").toFile()
        val context = mockk<Context>(relaxed = true)
        every { context.filesDir } returns File(tempDir, "files").apply { mkdirs() }
        every { context.packageManager.getPackageInfo(any<String>(), any<Int>()) } returns PackageInfo()

        val prodKeys = File(tempDir, "prod.keys").apply { writeText("header_key = 00") }
        firmwareZip = File(tempDir, "Firmware.zip").apply {
            ZipOutputStream(outputStream()).use { zip ->
                listOf("a.nca", "b.cnmt.nca").forEach { name ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(name.toByteArray())
                    zip.closeEntry()
                }
            }
        }
        firmwareDao = mockk(relaxed = true)
        coEvery { firmwareDao.getByPlatformSlug("switch") } returns listOf(
            firmware(1, "prod.keys", prodKeys),
            firmware(2, "Firmware.zip", firmwareZip)
        )
        every { peanutsBios.install(any()) } returns com.nendo.argosy.data.emulator.PeanutsBiosResult.NOT_INSTALLED
        every { keys.validateKeysForFirmware(any(), any()) } returns true
        every { keys.validateKeysForNcaFiles(any(), any()) } returns true

        fal = mockk(relaxed = true)
        every { fal.mkdirs(any()) } returns true
        every { fal.writeBytes(any(), any()) } returns true
        every { fal.getOutputStream(any()) } answers {
            ByteArrayOutputStream().also { written[firstArg()] = it }
        }
        every { fal.readBytes(any()) } returns null
        every { fal.fileSizes(any()) } returns null
        every { fal.commitSaveAccess(*anyVararg()) } returns true

        repository = BiosRepository(
            context = context,
            firmwareDao = firmwareDao,
            platformDao = mockk(relaxed = true),
            storagePreferencesRepository = mockk(relaxed = true) {
                every { preferences } returns flowOf(mockk(relaxed = true))
            },
            builtinEmulatorPreferencesRepository = mockk(relaxed = true) {
                every { isBuiltinLibretroEnabled() } returns flowOf(false)
            },
            switchKeyManager = keys,
            attributionRepository = mockk(relaxed = true),
            fal = fal,
            peanutsBios = peanutsBios,
            emulatorResolver = mockk(relaxed = true),
            biosFolders = biosFoldersOf()
        )
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun firmware(id: Long, name: String, file: File) = FirmwareEntity(
        id = id,
        platformId = 20,
        platformSlug = "switch",
        rommId = id,
        fileName = name,
        filePath = "bios/switch/$name",
        fileSizeBytes = file.length(),
        md5Hash = null,
        sha1Hash = null,
        localPath = file.absolutePath,
        downloadedAt = Instant.now(),
        lastVerifiedAt = null
    )

    private fun peanutsLine(result: com.nendo.argosy.data.emulator.PeanutsBiosResult) = runBlocking {
        every { peanutsBios.install(any()) } returns result
        coEvery { firmwareDao.getPlatformSlugsWithDownloadedFirmware() } returns listOf("switch")
        repository.distributeAllBiosToEmulatorsDetailed().find { it.emulatorId == "peanuts" }
    }

    @Test
    fun `distribute hands Peanuts the downloaded prod keys`() {
        peanutsLine(com.nendo.argosy.data.emulator.PeanutsBiosResult.PICK_FIRMWARE)

        verify { peanutsBios.install(match { it.endsWith("prod.keys") }) }
    }

    @Test
    fun `Peanuts with keys and fonts in place counts as distributed`() {
        val line = peanutsLine(com.nendo.argosy.data.emulator.PeanutsBiosResult.READY)

        assertEquals(1, line?.platformResults?.get("switch"))
    }

    @Test
    fun `Peanuts still missing its firmware says to pick it in the emulator`() {
        val line = peanutsLine(com.nendo.argosy.data.emulator.PeanutsBiosResult.PICK_FIRMWARE)

        assertEquals(
            BiosRepository.DistributeFailure.PICK_FIRMWARE_IN_EMULATOR,
            line?.failedPlatforms?.get("switch")
        )
    }

    @Test
    fun `Peanuts without a root route says to pick both files in the emulator`() {
        val line = peanutsLine(com.nendo.argosy.data.emulator.PeanutsBiosResult.PICK_KEYS_AND_FIRMWARE)

        assertEquals(
            BiosRepository.DistributeFailure.PICK_KEYS_AND_FIRMWARE_IN_EMULATOR,
            line?.failedPlatforms?.get("switch")
        )
    }

    @Test
    fun `Peanuts not installed adds no line`() {
        assertEquals(null, peanutsLine(com.nendo.argosy.data.emulator.PeanutsBiosResult.NOT_INSTALLED))
    }

    @Test
    fun `keys and every firmware file reach Eden through the file access layer`() = runBlocking {
        val result = repository.installSwitchFirmware()

        assertEquals(BiosRepository.SwitchInstallResult.Success, result)
        verify { fal.writeBytes(match { it.endsWith("/keys/prod.keys") }, any()) }
        assertEquals(
            setOf("a.nca", "b.cnmt.nca"),
            written.keys.filter { "/nand/system/Contents/registered/" in it }.map { it.substringAfterLast('/') }.toSet()
        )
    }

    private fun looseNcaRows(downloadedLast: Boolean = true): List<FirmwareEntity> {
        val prodKeys = File(tempDir, "prod.keys")
        val ncas = listOf("a.nca", "b.cnmt.nca").map { name ->
            File(tempDir, name).apply { writeText("loose $name") }
        }
        return listOf(firmware(1, "prod.keys", prodKeys)) + ncas.mapIndexed { i, file ->
            val row = firmware(10L + i, file.name, file)
            if (i == ncas.lastIndex && !downloadedLast) row.copy(localPath = null) else row
        }
    }

    @Test
    fun `loose firmware NCAs with no zip reach Eden byte for byte`() = runBlocking {
        coEvery { firmwareDao.getByPlatformSlug("switch") } returns looseNcaRows()

        val result = repository.installSwitchFirmware()

        assertEquals(BiosRepository.SwitchInstallResult.Success, result)
        val registered = written.filterKeys { "/nand/system/Contents/registered/" in it }
            .mapKeys { it.key.substringAfterLast('/') }
            .mapValues { it.value.toString(Charsets.UTF_8) }
        assertEquals(mapOf("a.nca" to "loose a.nca", "b.cnmt.nca" to "loose b.cnmt.nca"), registered)
    }

    @Test
    fun `loose firmware with an NCA still downloading installs nothing`() = runBlocking {
        coEvery { firmwareDao.getByPlatformSlug("switch") } returns looseNcaRows(downloadedLast = false)

        val result = repository.installSwitchFirmware()

        assertEquals(BiosRepository.SwitchInstallResult.MissingFiles, result)
        assertTrue(written.keys.none { "/nand/system/Contents/registered/" in it })
    }

    @Test
    fun `loose firmware the keys cannot decrypt is a key mismatch`() = runBlocking {
        coEvery { firmwareDao.getByPlatformSlug("switch") } returns looseNcaRows()
        every { keys.validateKeysForNcaFiles(any(), any()) } returns false

        val result = repository.installSwitchFirmware()

        assertTrue(result is BiosRepository.SwitchInstallResult.ValidationFailed)
        assertTrue(written.keys.none { "/nand/system/Contents/registered/" in it })
    }

    @Test
    fun `a refused key write is an error, not a success`() = runBlocking {
        every { fal.writeBytes(match { it.endsWith("/keys/prod.keys") }, any()) } returns false

        val result = repository.installSwitchFirmware()

        assertTrue(result is BiosRepository.SwitchInstallResult.Error)
    }

    @Test
    fun `a refused firmware write is an error, not a success`() = runBlocking {
        every { fal.getOutputStream(any()) } returns null

        val result = repository.installSwitchFirmware()

        assertTrue(result is BiosRepository.SwitchInstallResult.Error)
    }

    @Test
    fun `keys downloaded into the internal fallback folder survive the install`() = runBlocking {
        val stored = File(tempDir, "files/bios/switch/prod.keys").apply {
            parentFile?.mkdirs()
            writeText("header_key = 00")
        }
        coEvery { firmwareDao.getByPlatformSlug("switch") } returns listOf(
            firmware(1, "prod.keys", stored),
            firmware(2, "Firmware.zip", firmwareZip)
        )

        val result = repository.installSwitchFirmware()

        assertEquals(BiosRepository.SwitchInstallResult.Success, result)
        assertEquals("header_key = 00", stored.readText())
    }

    @Test
    fun `a Switch install that fails is reported as a failed platform`() = runBlocking {
        every { fal.writeBytes(match { it.endsWith("/keys/prod.keys") }, any()) } returns false

        val results = repository.distributeAllBiosToEmulatorsDetailed()

        assertEquals(
            listOf(
                BiosRepository.DetailedDistributeResult(
                    emulatorId = "eden",
                    platformResults = emptyMap(),
                    failedPlatforms = mapOf("switch" to BiosRepository.DistributeFailure.INSTALL_FAILED)
                )
            ),
            results
        )
    }

    @Test
    fun `a Switch install that succeeds is reported as copied files`() = runBlocking {
        val results = repository.distributeAllBiosToEmulatorsDetailed()

        assertEquals(
            listOf(BiosRepository.DetailedDistributeResult("eden", mapOf("switch" to 2))),
            results
        )
    }

    @Test
    fun `firmware Eden already holds is not written again`() = runBlocking {
        every { fal.fileSizes(match { it.endsWith("/registered") }) } returns
            mapOf("a.nca" to 5L, "b.cnmt.nca" to 10L)

        val result = repository.installSwitchFirmware()

        assertEquals(BiosRepository.SwitchInstallResult.Success, result)
        assertEquals(emptyList<String>(), written.keys.filter { "/registered/" in it })
        verify(exactly = 0) { fal.mkdirs(match { it.endsWith("/registered") }) }
        verify(exactly = 0) { fal.deleteRecursively(any()) }
    }

    @Test
    fun `another firmware beside this one is cleared before the install so Eden holds only one`() = runBlocking {
        every { fal.fileSizes(match { it.endsWith("/registered") }) } returns
            mapOf("a.nca" to 5L, "b.cnmt.nca" to 10L, "older.nca" to 3L)
        every { fal.exists(match { it.endsWith("/registered") }) } returns true
        every { fal.deleteRecursively(match { it.endsWith("/registered") }) } returns true

        val result = repository.installSwitchFirmware()

        assertEquals(BiosRepository.SwitchInstallResult.Success, result)
        verify { fal.deleteRecursively(match { it.endsWith("/nand/system/Contents/registered") }) }
        assertEquals(2, written.keys.count { "/registered/" in it })
    }

    @Test
    fun `an old firmware that cannot be cleared stops the install`() = runBlocking {
        every { fal.exists(match { it.endsWith("/registered") }) } returns true
        every { fal.deleteRecursively(any()) } returns false

        val result = repository.installSwitchFirmware()

        assertTrue(result is BiosRepository.SwitchInstallResult.Error)
        assertEquals(0, written.keys.count { "/registered/" in it })
    }

    @Test
    fun `with two firmware zips downloaded Eden gets the newer one`() = runBlocking {
        val older = File(tempDir, "Firmware 20.1.1.zip").apply {
            ZipOutputStream(outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("old.nca"))
                zip.write(1)
                zip.closeEntry()
            }
        }
        val newer = firmwareZip.copyTo(File(tempDir, "Firmware 23.5.0.zip"))
        coEvery { firmwareDao.getByPlatformSlug("switch") } returns listOf(
            firmware(61, "Firmware 20.1.1.zip", older),
            firmware(1, "prod.keys", File(tempDir, "prod.keys")),
            firmware(85, "Firmware 23.5.0.zip", newer)
        )

        val result = repository.installSwitchFirmware()

        assertEquals(BiosRepository.SwitchInstallResult.Success, result)
        assertEquals(
            setOf("a.nca", "b.cnmt.nca"),
            written.keys.filter { "/registered/" in it }.map { it.substringAfterLast('/') }.toSet()
        )
    }

    @Test
    fun `a firmware file of another size is written again`() = runBlocking {
        every { fal.fileSizes(match { it.endsWith("/registered") }) } returns
            mapOf("a.nca" to 5L, "b.cnmt.nca" to 11L)

        val result = repository.installSwitchFirmware()

        assertEquals(BiosRepository.SwitchInstallResult.Success, result)
        assertEquals(2, written.keys.count { "/registered/" in it })
        verify { fal.commitSaveAccess(*varargAny { it?.endsWith("/registered") == true }) }
    }

    @Test
    fun `keys Eden already holds are not written again`() = runBlocking {
        every { fal.readBytes(match { it.endsWith("/keys/prod.keys") }) } returns "header_key = 00".toByteArray()

        val result = repository.installSwitchFirmware()

        assertEquals(BiosRepository.SwitchInstallResult.Success, result)
        verify(exactly = 0) { fal.writeBytes(match { it.endsWith("/keys/prod.keys") }, any()) }
    }

    @Test
    fun `firmware that cannot reach Eden's real folder is an error`() = runBlocking {
        every { fal.commitSaveAccess(*varargAny { it?.endsWith("/registered") == true }) } returns false

        val result = repository.installSwitchFirmware()

        assertTrue(result is BiosRepository.SwitchInstallResult.Error)
    }

    @Test
    fun `a folder that cannot be created is an error`() = runBlocking {
        every { fal.mkdirs(any()) } returns false
        every { fal.isDirectory(any()) } returns false

        val result = repository.installSwitchFirmware()

        assertTrue(result is BiosRepository.SwitchInstallResult.Error)
    }
}
