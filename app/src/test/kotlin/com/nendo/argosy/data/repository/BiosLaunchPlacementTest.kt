package com.nendo.argosy.data.repository

import android.content.Context
import com.nendo.argosy.data.local.dao.FirmwareDao
import com.nendo.argosy.data.local.entity.FirmwareEntity
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import com.nendo.argosy.data.preferences.StoragePreferences
import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.Instant
import kotlin.io.path.createTempDirectory

class BiosLaunchPlacementTest {

    private lateinit var tempDir: File
    private lateinit var firmwareDao: FirmwareDao
    private lateinit var repository: BiosRepository
    private lateinit var systemDir: File

    @Before
    fun setUp() {
        tempDir = createTempDirectory("bios_launch").toFile()
        systemDir = File(tempDir, "RetroArch/system").apply { mkdirs() }
        repositoryReadingFrom(systemDir.absolutePath)
    }

    private fun repositoryReadingFrom(retroArchSystemDir: String) {
        firmwareDao = mockk(relaxed = true)
        val context = mockk<Context>(relaxed = true)
        every { context.filesDir } returns File(tempDir, "files").apply { mkdirs() }
        val storagePrefs = mockk<StoragePreferencesRepository>(relaxed = true)
        val values = mockk<StoragePreferences>(relaxed = true)
        every { values.customBiosPath } returns null
        every { storagePrefs.preferences } returns flowOf(values)
        val builtinPrefs = mockk<BuiltinEmulatorPreferencesRepository>(relaxed = true)
        every { builtinPrefs.isBuiltinLibretroEnabled() } returns flowOf(false)
        repository = BiosRepository(
            context = context,
            firmwareDao = firmwareDao,
            platformDao = mockk(relaxed = true),
            storagePreferencesRepository = storagePrefs,
            builtinEmulatorPreferencesRepository = builtinPrefs,
            switchKeyManager = mockk(relaxed = true),
            attributionRepository = mockk(relaxed = true),
            fal = mockk(relaxed = true),
            peanutsBios = mockk(relaxed = true),
            emulatorResolver = mockk(relaxed = true),
            biosFolders = biosFoldersOf(retroArchSystemDirs = mapOf("com.retroarch" to retroArchSystemDir))
        )
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun downloaded(platformSlug: String, fileName: String, content: ByteArray): FirmwareEntity {
        val source = File(tempDir, "files/bios/$platformSlug/$fileName").apply {
            parentFile?.mkdirs()
            writeBytes(content)
        }
        return FirmwareEntity(
            id = 1L,
            platformId = 1L,
            platformSlug = platformSlug,
            rommId = 1L,
            fileName = fileName,
            filePath = "bios/$platformSlug/$fileName",
            fileSizeBytes = content.size.toLong(),
            md5Hash = null,
            sha1Hash = null,
            localPath = source.absolutePath,
            downloadedAt = Instant.now()
        )
    }

    @Test
    fun `a BIOS missing from the emulator's folder is placed before launch`() = runBlocking {
        val bios = byteArrayOf(1, 2, 3, 4)
        coEvery { firmwareDao.getDownloaded() } returns listOf(downloaded("psx", "scph5501.bin", bios))

        val placed = repository.placeMissingBiosForLaunch("psx", "retroarch")

        assertEquals(1, placed)
        assertArrayEquals(bios, File(systemDir, "scph5501.bin").readBytes())
    }

    @Test
    fun `a file already at the target name is kept whatever it holds`() = runBlocking {
        val users = byteArrayOf(9, 9, 9)
        File(systemDir, "scph5501.bin").writeBytes(users)
        coEvery { firmwareDao.getDownloaded() } returns
            listOf(downloaded("psx", "scph5501.bin", byteArrayOf(1, 2, 3, 4)))

        val placed = repository.placeMissingBiosForLaunch("psx", "retroarch")

        assertEquals(0, placed)
        assertArrayEquals(users, File(systemDir, "scph5501.bin").readBytes())
    }

    @Test
    fun `no folder is made where the emulator has no data folder`() = runBlocking {
        val absent = File(tempDir, "Missing/system")
        repositoryReadingFrom(absent.absolutePath)
        coEvery { firmwareDao.getDownloaded() } returns
            listOf(downloaded("psx", "scph5501.bin", byteArrayOf(1, 2, 3, 4)))

        repository.placeMissingBiosForLaunch("psx", "retroarch")

        assertFalse(absent.parentFile!!.exists())
    }

    @Test
    fun `Switch firmware is never placed by a launch`() = runBlocking {
        coEvery { firmwareDao.getDownloaded() } returns
            listOf(downloaded("switch", "prod.keys", byteArrayOf(1)))

        assertEquals(0, repository.placeMissingBiosForLaunch("switch", "eden"))
    }
}
