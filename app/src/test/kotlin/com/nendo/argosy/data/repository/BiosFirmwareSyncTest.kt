package com.nendo.argosy.data.repository

import android.content.Context
import com.nendo.argosy.data.local.dao.FirmwareDao
import com.nendo.argosy.data.local.entity.FirmwareEntity
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import com.nendo.argosy.data.preferences.StoragePreferences
import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMFirmware
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.io.File
import java.time.Instant

class BiosFirmwareSyncTest {

    private val rows = mutableListOf<FirmwareEntity>()
    private val skipped = mutableSetOf<Long>()
    private val filesDir = File("build/tmp/bios-sync")
    private var afterSyncRead: suspend () -> Unit = {}
    private var duringTransfer: () -> Unit = {}
    private lateinit var repository: BiosRepository
    private lateinit var dao: FirmwareDao

    @Before
    fun setUp() {
        rows.clear()
        filesDir.deleteRecursively()
        dao = mockk(relaxed = true)
        coEvery { dao.getByRommId(any()) } coAnswers {
            val read = rows.firstOrNull { it.rommId == firstArg() }
            val hook = afterSyncRead
            afterSyncRead = {}
            hook()
            read
        }
        coEvery { dao.updateLocalPath(any(), any(), any()) } answers {
            val id = firstArg<Long>()
            val index = rows.indexOfFirst { it.id == id }
            if (index >= 0) rows[index] = rows[index].copy(localPath = secondArg(), downloadedAt = thirdArg())
        }
        coEvery { dao.upsertAll(any()) } answers {
            val incoming = firstArg<List<FirmwareEntity>>()
            rows.removeAll { row -> incoming.any { it.rommId == row.rommId || (it.id != 0L && it.id == row.id) } }
            rows.addAll(incoming)
        }
        coEvery { dao.deleteRemovedServerFirmware(any(), any()) } answers {
            val platformId = firstArg<Long>()
            val keep = secondArg<List<Long>>()
            rows.removeAll { it.platformId == platformId && !it.isLocal && it.rommId !in keep }
        }
        coEvery { dao.getLocalByPlatform(any()) } answers {
            rows.filter { it.platformId == firstArg<Long>() && it.isLocal }
        }
        coEvery { dao.getAll() } answers { rows.toList() }
        coEvery { dao.deleteByIds(any()) } answers {
            val ids = firstArg<List<Long>>()
            rows.removeAll { it.id in ids }
        }
        coEvery { dao.deleteServerFirmwareByPlatform(any()) } answers {
            val platformId = firstArg<Long>()
            rows.removeAll { it.platformId == platformId && !it.isLocal }
        }

        val context = mockk<Context>(relaxed = true)
        every { context.filesDir } returns filesDir
        val prefs = mockk<StoragePreferencesRepository>(relaxed = true)
        val values = mockk<StoragePreferences>(relaxed = true)
        every { values.customBiosPath } returns null
        every { prefs.preferences } returns flowOf(values)
        val builtinPrefs = mockk<BuiltinEmulatorPreferencesRepository>(relaxed = true)
        every { builtinPrefs.isBuiltinLibretroEnabled() } returns flowOf(false)
        val api = mockk<RomMApi>()
        coEvery { api.downloadFirmware(any(), any(), any()) } answers {
            duringTransfer()
            Response.success(ByteArray(1024).toResponseBody())
        }
        skipped.clear()
        coEvery { prefs.getSkippedFirmwareIds() } answers { skipped.toSet() }
        coEvery { prefs.setFirmwareSkipped(any(), any()) } answers {
            if (secondArg()) skipped += firstArg<Long>() else skipped -= firstArg<Long>()
        }
        coEvery { dao.getSyncEnabledMissing() } answers { rows.filter { it.localPath == null } }
        coEvery { dao.getAllDownloaded() } answers { rows.filter { it.localPath != null } }
        repository = BiosRepository(
            context = context,
            firmwareDao = dao,
            platformDao = mockk(relaxed = true),
            storagePreferencesRepository = prefs,
            builtinEmulatorPreferencesRepository = builtinPrefs,
            switchKeyManager = mockk(relaxed = true),
            attributionRepository = mockk(relaxed = true),
            fal = mockk(relaxed = true),
            peanutsBios = mockk(relaxed = true),
            emulatorResolver = mockk(relaxed = true),
            biosFolders = biosFoldersOf()
        )
        repository.setApi(api)
    }

    private fun biosFile(name: String) = File(filesDir, "bios/3ds/$name")

    private fun remote(id: Long, name: String, missing: Boolean = false) = RomMFirmware(
        id = id,
        fileName = name,
        filePath = "bios/3ds/$name",
        fullPath = "/romm/library/bios/3ds/$name",
        fileSizeBytes = 1024,
        md5Hash = null,
        sha1Hash = null,
        missingFromFs = missing
    )

    private fun row(rommId: Long, platformId: Long, name: String, localPath: String? = null) = FirmwareEntity(
        id = rommId,
        platformId = platformId,
        platformSlug = if (platformId == 3L) "3ds" else "ps1",
        rommId = rommId,
        fileName = name,
        filePath = "bios/$name",
        fileSizeBytes = 1024,
        md5Hash = null,
        sha1Hash = null,
        localPath = localPath,
        downloadedAt = localPath?.let { Instant.EPOCH },
        lastVerifiedAt = null
    )

    private fun storedAsListed(rommId: Long, name: String, localPath: String? = null) =
        row(rommId, 3, name, localPath).copy(filePath = "bios/3ds/$name")

    private fun deviceRow(id: Long, name: String, md5: String, localPath: String? = "/bios/psx/$name") = FirmwareEntity(
        id = id,
        platformId = 1,
        platformSlug = "psx",
        rommId = -id,
        fileName = name,
        filePath = "/roms/bios/$name",
        fileSizeBytes = 524288,
        md5Hash = md5,
        sha1Hash = null,
        localPath = localPath,
        downloadedAt = localPath?.let { Instant.EPOCH },
        isLocal = true
    )

    private fun psxRemote(id: Long, name: String, md5: String?) = RomMFirmware(
        id = id,
        fileName = name,
        filePath = "bios/psx/$name",
        fullPath = "/romm/library/bios/psx/$name",
        fileSizeBytes = 524288,
        md5Hash = md5,
        sha1Hash = null,
        missingFromFs = false
    )

    @Test
    fun `an empty server list keeps the rows found on the device`() = runBlocking {
        rows += deviceRow(5, "scph5501.bin", SCPH5501_MD5)
        rows += row(20, 1, "scph1001.bin")

        repository.syncPlatformFirmware(1, "psx", emptyList())

        assertEquals(listOf(5L), rows.map { it.id })
        assertTrue(rows.single().isLocal)
    }

    @Test
    fun `a server list that does not name a device file leaves that file's row alone`() = runBlocking {
        rows += deviceRow(5, "scph5501.bin", SCPH5501_MD5)

        repository.syncPlatformFirmware(1, "psx", listOf(psxRemote(21, "scph5502.bin", null)))

        assertEquals(listOf(-5L, 21L), rows.map { it.rommId }.sorted())
        assertEquals("/bios/psx/scph5501.bin", rows.single { it.isLocal }.localPath)
    }

    @Test
    fun `a server copy whose hash is not the upstream one never replaces a device file`() = runBlocking {
        rows += deviceRow(5, "scph5501.bin", SCPH5501_MD5)

        repository.syncPlatformFirmware(1, "psx", listOf(psxRemote(21, "scph5501.bin", "0123456789abcdef0123456789abcdef")))

        val row = rows.single()
        assertTrue(row.isLocal)
        assertEquals(SCPH5501_MD5, row.md5Hash)
        assertEquals("/bios/psx/scph5501.bin", row.localPath)
    }

    @Test
    fun `a server copy with no hash never replaces a device file`() = runBlocking {
        rows += deviceRow(5, "scph5501.bin", SCPH5501_MD5)

        repository.syncPlatformFirmware(1, "psx", listOf(psxRemote(21, "scph5501.bin", null)))

        assertTrue(rows.single().isLocal)
    }

    @Test
    fun `a server copy with the upstream hash takes the row over and keeps an identical device copy`() = runBlocking {
        rows += deviceRow(5, "scph5501.bin", SCPH5501_MD5)

        repository.syncPlatformFirmware(1, "psx", listOf(psxRemote(21, "scph5501.bin", SCPH5501_MD5.uppercase())))

        val row = rows.single()
        assertFalse(row.isLocal)
        assertEquals(5L, row.id)
        assertEquals(21L, row.rommId)
        assertEquals("/bios/psx/scph5501.bin", row.localPath)
    }

    @Test
    fun `a server copy with the upstream hash replaces a different device copy and asks for a download`() = runBlocking {
        rows += deviceRow(5, "bios_CD_U.bin", BIOS_CD_U_MD5_A)

        repository.syncPlatformFirmware(1, "psx", listOf(psxRemote(21, "bios_CD_U.bin", BIOS_CD_U_MD5_B)))

        val row = rows.single()
        assertFalse(row.isLocal)
        assertNull(row.localPath)
    }

    @Test
    fun `a server copy fills a device row whose file was removed`() = runBlocking {
        rows += deviceRow(5, "scph5501.bin", SCPH5501_MD5, localPath = null)

        repository.syncPlatformFirmware(1, "psx", listOf(psxRemote(21, "scph5501.bin", null)))

        val row = rows.single()
        assertFalse(row.isLocal)
        assertEquals(21L, row.rommId)
    }

    @Test
    fun `downloading a device row copies it again from where it was found without the server`() = runBlocking {
        repository.setApi(null)
        val source = File(filesDir, "roms/bios/scph5501.bin").apply { parentFile.mkdirs(); writeBytes(ByteArray(64) { 7 }) }
        val md5 = repository.calculateMd5(source)
        rows += deviceRow(5, "scph5501.bin", md5, localPath = null).copy(filePath = source.absolutePath)
        skipped += -5L

        val result = repository.downloadFirmware(-5)

        assertTrue(result is BiosDownloadResult.Success)
        val copy = File(filesDir, "bios/psx/scph5501.bin")
        assertTrue(copy.isFile)
        assertTrue(source.isFile)
        assertEquals(copy.absolutePath, rows.single().localPath)
        assertEquals(emptySet<Long>(), skipped)
    }

    @Test
    fun `a device row whose source changed is not copied again`() = runBlocking {
        val source = File(filesDir, "roms/bios/scph5501.bin").apply { parentFile.mkdirs(); writeBytes(ByteArray(64) { 7 }) }
        rows += deviceRow(5, "scph5501.bin", SCPH5501_MD5, localPath = null).copy(filePath = source.absolutePath)

        val result = repository.downloadFirmware(-5)

        assertTrue(result is BiosDownloadResult.Error)
        assertNull(rows.single().localPath)
    }

    @Test
    fun `a sync of firmware identical to the stored rows writes nothing`() = runBlocking {
        rows += storedAsListed(10, "firmware.bin", localPath = "/bios/3ds/firmware.bin")
        rows += storedAsListed(11, "aes_keys.txt")

        repository.syncPlatformFirmware(3, "3ds", listOf(remote(10, "firmware.bin"), remote(11, "aes_keys.txt")))

        coVerify(exactly = 0) { dao.upsertAll(any()) }
        assertEquals(listOf(10L, 11L), rows.map { it.rommId }.sorted())
    }

    @Test
    fun `a sync upserts only the row the server changed`() = runBlocking {
        rows += storedAsListed(10, "firmware.bin", localPath = "/bios/3ds/firmware.bin")
        rows += storedAsListed(11, "aes_keys.txt").copy(fileSizeBytes = 512)

        repository.syncPlatformFirmware(3, "3ds", listOf(remote(10, "firmware.bin"), remote(11, "aes_keys.txt")))

        coVerify(exactly = 1) { dao.upsertAll(match { written -> written.map { it.rommId } == listOf(11L) }) }
        coVerify(exactly = 1) { dao.upsertAll(any()) }
        assertEquals(1024L, rows.single { it.rommId == 11L }.fileSizeBytes)
        assertEquals("/bios/3ds/firmware.bin", rows.single { it.rommId == 10L }.localPath)
    }

    @Test
    fun `an empty server list clears only that platform's rows`() = runBlocking {
        rows += row(10, 3, "firmware.bin")
        rows += row(20, 1, "scph5501.bin")

        repository.syncPlatformFirmware(3, "3ds", emptyList())

        assertEquals(listOf(20L), rows.map { it.rommId })
    }

    @Test
    fun `firmware missing from the server filesystem is dropped and never offered`() = runBlocking {
        rows += row(10, 3, "firmware.bin")

        repository.syncPlatformFirmware(
            3,
            "3ds",
            listOf(remote(10, "firmware.bin", missing = true), remote(11, "aes_keys.txt"))
        )

        assertEquals(listOf("aes_keys.txt"), rows.map { it.fileName })
    }

    @Test
    fun `a platform whose only firmware is missing ends up with no rows`() = runBlocking {
        rows += row(10, 3, "firmware.bin")

        repository.syncPlatformFirmware(3, "3ds", listOf(remote(10, "firmware.bin", missing = true)))

        assertEquals(emptyList<FirmwareEntity>(), rows)
    }

    @Test
    fun `a normal list keeps download state and prunes removed entries`() = runBlocking {
        rows += row(10, 3, "firmware.bin")
        rows += row(11, 3, "aes_keys.txt", localPath = "/bios/3ds/aes_keys.txt")

        repository.syncPlatformFirmware(3, "3ds", listOf(remote(11, "aes_keys.txt"), remote(12, "seeddb.bin")))

        assertEquals(listOf(11L, 12L), rows.map { it.rommId }.sorted())
        assertEquals("/bios/3ds/aes_keys.txt", rows.first { it.rommId == 11L }.localPath)
        assertNull(rows.first { it.rommId == 12L }.localPath)
    }

    @Test
    fun `a downloaded row flagged missing from the server filesystem is kept with its local path`() = runBlocking {
        rows += row(10, 3, "firmware.bin", localPath = "/bios/3ds/firmware.bin")

        repository.syncPlatformFirmware(
            3,
            "3ds",
            listOf(remote(10, "firmware.bin", missing = true), remote(11, "aes_keys.txt"))
        )

        assertEquals(listOf(10L, 11L), rows.map { it.rommId }.sorted())
        assertEquals("/bios/3ds/firmware.bin", rows.first { it.rommId == 10L }.localPath)
    }

    @Test
    fun `a platform whose only firmware is missing keeps the downloaded rows`() = runBlocking {
        rows += row(10, 3, "firmware.bin", localPath = "/bios/3ds/firmware.bin")
        rows += row(11, 3, "aes_keys.txt")

        repository.syncPlatformFirmware(
            3,
            "3ds",
            listOf(remote(10, "firmware.bin", missing = true), remote(11, "aes_keys.txt", missing = true))
        )

        assertEquals(listOf(10L), rows.map { it.rommId })
        assertEquals("/bios/3ds/firmware.bin", rows.single().localPath)
    }

    @Test
    fun `a downloaded row the server no longer lists is pruned`() = runBlocking {
        rows += row(10, 3, "firmware.bin", localPath = "/bios/3ds/firmware.bin")

        repository.syncPlatformFirmware(3, "3ds", listOf(remote(11, "aes_keys.txt")))

        assertEquals(listOf(11L), rows.map { it.rommId })
    }

    @Test
    fun `pruning removed entries leaves another platform's rows untouched`() = runBlocking {
        rows += row(10, 3, "firmware.bin")
        rows += row(20, 1, "scph5501.bin", localPath = "/bios/psx/scph5501.bin")
        rows += row(21, 1, "scph1001.bin")

        repository.syncPlatformFirmware(3, "3ds", listOf(remote(10, "firmware.bin", missing = true)))

        assertEquals(listOf(20L, 21L), rows.map { it.rommId }.sorted())
    }

    @Test
    fun `retired firmware the server still lists gets no row`() = runBlocking {
        repository.syncPlatformFirmware(3, "3ds", listOf(remote(30, "xbox_hdd.qcow2"), remote(11, "aes_keys.txt")))

        assertEquals(listOf(11L), rows.map { it.rommId })
    }

    @Test
    fun `the startup purge deletes retired firmware rows and files without asking the server`() = runBlocking {
        val disk = biosFile("xbox_hdd.qcow2").apply { parentFile.mkdirs(); writeBytes(ByteArray(16)) }
        val part = biosFile("xbox_hdd.qcow2.part").apply { writeBytes(ByteArray(8)) }
        val kept = biosFile("aes_keys.txt").apply { writeBytes(ByteArray(4)) }
        rows += row(30, 3, "xbox_hdd.qcow2", localPath = disk.absolutePath)
        rows += row(11, 3, "aes_keys.txt", localPath = kept.absolutePath)

        repository.purgeRetiredFirmware()

        assertEquals(listOf(11L), rows.map { it.rommId })
        assertFalse(disk.exists())
        assertFalse(part.exists())
        assertTrue(kept.exists())
    }

    @Test
    fun `a download whose row is pruned while it transfers leaves no file behind`() = runBlocking {
        rows += row(10, 3, "firmware.bin")
        duringTransfer = { rows.removeAll { it.rommId == 10L } }

        val result = repository.downloadFirmware(10)

        assertTrue(result is BiosDownloadResult.Error)
        assertFalse(biosFile("firmware.bin").exists())
        assertFalse(biosFile("firmware.bin.part").exists())
    }

    @Test
    fun `a download whose row is re-created under a new id while it transfers records on the new row`() = runBlocking {
        rows += row(10, 3, "firmware.bin")
        duringTransfer = {
            rows.removeAll { it.rommId == 10L }
            rows += row(10, 3, "firmware.bin").copy(id = 99)
        }

        val result = repository.downloadFirmware(10)

        assertTrue(result is BiosDownloadResult.Success)
        assertTrue(biosFile("firmware.bin").exists())
        assertEquals(biosFile("firmware.bin").absolutePath, rows.single().localPath)
    }

    @Test
    fun `a downloaded file the server replaced under the same id counts as missing again`() = runBlocking {
        rows += storedAsListed(70, "prod.keys", localPath = "/bios/3ds/prod.keys").copy(md5Hash = "aaa")

        repository.syncPlatformFirmware(3, "3ds", listOf(remote(70, "prod.keys").copy(md5Hash = "bbb")))

        val row = rows.single()
        assertNull(row.localPath)
        assertNull(row.downloadedAt)
        assertEquals("bbb", row.md5Hash)
    }

    @Test
    fun `a downloaded file whose hash only changed case keeps its local copy`() = runBlocking {
        rows += storedAsListed(70, "prod.keys", localPath = "/bios/3ds/prod.keys").copy(md5Hash = "abc")

        repository.syncPlatformFirmware(3, "3ds", listOf(remote(70, "prod.keys").copy(md5Hash = "ABC")))

        assertEquals("/bios/3ds/prod.keys", rows.single().localPath)
    }

    @Test
    fun `without hashes a size change marks the local copy stale`() = runBlocking {
        rows += storedAsListed(69, "title.keys", localPath = "/bios/3ds/title.keys").copy(fileSizeBytes = 408)

        repository.syncPlatformFirmware(3, "3ds", listOf(remote(69, "title.keys")))

        assertNull(rows.single().localPath)
    }

    @Test
    fun `pruning deletes the downloaded file and bulk downloads skip it`() = runBlocking {
        val disk = biosFile("firmware.bin").apply { parentFile.mkdirs(); writeBytes(ByteArray(1024)) }
        rows += row(10, 3, "firmware.bin", localPath = disk.absolutePath)
        rows += row(11, 3, "aes_keys.txt")

        assertTrue(repository.pruneFirmware(10))
        val summary = repository.downloadAllMissing()

        assertFalse(disk.exists())
        assertNull(rows.single { it.rommId == 10L }.localPath)
        assertEquals(setOf(10L), skipped)
        assertEquals(1, summary.downloaded)
    }

    @Test
    fun `downloading a pruned file by itself brings it back into bulk downloads`() = runBlocking {
        rows += row(10, 3, "firmware.bin")
        skipped += 10L

        val result = repository.downloadFirmware(10)

        assertTrue(result is BiosDownloadResult.Success)
        assertEquals(emptySet<Long>(), skipped)
    }

    @Test
    fun `a sync running while a download finishes never leaves a file without its row`() = runBlocking {
        rows += row(10, 3, "firmware.bin")
        val syncReading = CompletableDeferred<Unit>()
        val releaseSync = CompletableDeferred<Unit>()
        afterSyncRead = {
            syncReading.complete(Unit)
            releaseSync.await()
        }

        val sync = async {
            repository.syncPlatformFirmware(3, "3ds", listOf(remote(10, "firmware.bin", missing = true)))
        }
        syncReading.await()
        val download = async(Dispatchers.IO) { repository.downloadFirmware(10) }
        withTimeoutOrNull(500) { download.await() }
        releaseSync.complete(Unit)
        sync.await()
        download.await()

        val row = rows.firstOrNull { it.rommId == 10L }
        assertEquals(biosFile("firmware.bin").exists(), row?.localPath != null)
    }

    private companion object {
        const val SCPH5501_MD5 = "490f666e1afb15b7362b406ed1cea246"
        const val BIOS_CD_U_MD5_A = "2efd74e3232ff260e371b99f84024f7f"
        const val BIOS_CD_U_MD5_B = "854b9150240a198070150e4566ae1290"
    }
}
