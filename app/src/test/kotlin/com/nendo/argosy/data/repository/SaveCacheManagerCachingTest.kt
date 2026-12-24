package com.nendo.argosy.data.repository

import android.content.Context
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.remote.romm.RomMConnectionManager
import com.nendo.argosy.data.storage.AndroidDataAccessor
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.data.sync.fixtures.cacheArchive
import com.nendo.argosy.data.sync.fixtures.cacheAsRollback
import com.nendo.argosy.data.sync.fixtures.cacheCurrentSave
import com.nendo.argosy.data.sync.fixtures.calculateLocalSaveHash
import com.nendo.argosy.data.sync.fixtures.channelsHoldingHash
import com.nendo.argosy.data.sync.fixtures.legacyServer
import com.nendo.argosy.data.sync.fixtures.mainVersionFiles
import com.nendo.argosy.data.sync.fixtures.otherGameAt
import com.nendo.argosy.data.sync.fixtures.probeLocalSave
import com.nendo.argosy.data.sync.fixtures.protectBeforeOverwrite
import com.nendo.argosy.data.sync.fixtures.pruneOldCaches
import com.nendo.argosy.data.sync.fixtures.realFsFal
import com.nendo.argosy.data.sync.fixtures.record
import com.nendo.argosy.data.sync.fixtures.snapshotServer
import com.nendo.argosy.data.sync.platform.GciSaveHandler
import com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry
import com.nendo.argosy.data.sync.platform.SigilCollect
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.Instant
import kotlin.io.path.createTempDirectory

class SaveCacheManagerCachingTest {

    private lateinit var tempDir: File
    private lateinit var manager: SaveCacheManager

    private val context = mockk<Context>(relaxed = true)
    private val saveCacheDao = mockk<SaveCacheDao>(relaxed = true)
    private val saveSyncDao = mockk<com.nendo.argosy.data.local.dao.SaveSyncDao>(relaxed = true)
    private val pendingSyncQueueDao = mockk<com.nendo.argosy.data.local.dao.PendingSyncQueueDao>(relaxed = true)
    private val gameDao = mockk<GameDao>(relaxed = true)
    private val ownershipTracker = mockk<com.nendo.argosy.data.sync.SaveOwnershipTracker>(relaxed = true)
    private val syncPreferencesRepository = mockk<com.nendo.argosy.data.preferences.SyncPreferencesRepository>(relaxed = true)
    private val savePathResolver = mockk<com.nendo.argosy.data.sync.SavePathResolver>(relaxed = true)
    private val saveHandlerRegistry = mockk<PlatformSaveHandlerRegistry>(relaxed = true)
    private val fal = realFsFal()
    private val sigil = com.nendo.argosy.data.sync.fixtures.notRoutedSigil()

    @Before
    fun setUp() {
        tempDir = createTempDirectory("save_cache_caching").toFile()
        every { context.filesDir } returns tempDir
        every { context.cacheDir } returns File(tempDir, "cache").apply { mkdirs() }
        every { syncPreferencesRepository.preferences } returns flowOf(SyncPreferences())
        every { saveHandlerRegistry.getFolderHandler(any()) } returns null
        coEvery { saveCacheDao.getByGameAndHash(any(), any(), any(), any()) } returns null
        coEvery { saveCacheDao.insert(any()) } returns 1L

        coEvery { syncPreferencesRepository.isSecureSaves() } returns true
        coEvery { ownershipTracker.otherGameAt(any(), any(), any()) } returns null
        coEvery { ownershipTracker.otherVersionAt(any(), any(), any()) } returns null

        manager = managerOn(legacyServer())
    }

    private val archiver = SaveArchiver(mockk<AndroidDataAccessor>(relaxed = true), fal)

    private fun managerOn(
        server: dagger.Lazy<RomMConnectionManager>,
        versionFiles: com.nendo.argosy.data.sync.VersionFileResolver = mainVersionFiles(gameDao)
    ) =
        SaveCacheManager(
            context = context,
            saveCacheDao = saveCacheDao,
            saveSyncDao = saveSyncDao,
            pendingSyncQueueDao = pendingSyncQueueDao,
            gameDao = gameDao,
            versionFiles = versionFiles,
            syncPreferencesRepository = syncPreferencesRepository,
            savePathResolver = savePathResolver,
            saveArchiver = archiver,
            fal = fal,
            saveHandlerRegistry = saveHandlerRegistry,
            saveOwnershipTracker = ownershipTracker,
            saveOwnershipDao = mockk(relaxed = true),
            saveUnitResolver = mockk(relaxed = true),
            gciSaveHandler = GciSaveHandler(context, fal, archiver),
            sigilSaveHandler = sigil,
            emulatorResolver = mockk(relaxed = true),
            connectionManager = server,
        )

    private val us = com.nendo.argosy.data.sync.SaveVersionKeys.mainOf(1L)
    private val french = com.nendo.argosy.data.sync.SaveVersion(1L, 62L)

    private fun twoVersionManager(): SaveCacheManager {
        coEvery { gameDao.getById(1L) } returns com.nendo.argosy.data.local.entity.GameEntity(
            id = 1L, title = "Lunar", sortTitle = "lunar", platformId = 1L, platformSlug = "snes",
            rommId = 10L, igdbId = null, localPath = "/roms/Lunar (USA).sfc",
            source = com.nendo.argosy.data.model.GameSource.ROMM_SYNCED
        )
        coEvery { ownershipTracker.otherVersionAt(any(), any(), any()) } returns null
        return managerOn(
            legacyServer(),
            com.nendo.argosy.data.sync.fixtures.versionFilesWith(gameDao, french, "/roms/Lunar (France).sfc")
        )
    }

    private fun saveNamed(name: String, vararg bytes: Byte): File =
        File(tempDir, "saves/$name").apply { parentFile?.mkdirs(); writeBytes(bytes) }

    @Test
    fun `two versions cache, activate and restore their own saves`() = runTest {
        val manager = twoVersionManager()
        val rows = mutableListOf<SaveCacheEntity>()
        coEvery { saveCacheDao.insert(capture(rows)) } returnsMany listOf(11L, 12L)
        val usSave = saveNamed("Lunar (USA).srm", 1, 1)
        val frenchSave = saveNamed("Lunar (France).srm", 2, 2)

        manager.cacheCurrentSave(us, "builtin", usSave.path)
        manager.cacheCurrentSave(french, "builtin", frenchSave.path)

        assertEquals(listOf(0L, 62L), rows.map { it.romFileId })
        assertTrue(rows[0].cachePath, rows[0].cachePath.endsWith("/${usSave.name}") && "variants" !in rows[0].cachePath)
        assertTrue(rows[1].cachePath, "1/variants/62/" in rows[1].cachePath)
        coVerify(exactly = 1) { saveCacheDao.setActiveRow(1L, 0L, any(), 11L) }
        coVerify(exactly = 1) { saveCacheDao.setActiveRow(1L, 62L, any(), 12L) }

        coEvery { saveCacheDao.getById(12L) } returns rows[1].copy(id = 12L)
        frenchSave.delete()
        assertTrue(manager.restoreSave(12L, frenchSave.path, "builtin"))

        assertArrayEquals(byteArrayOf(2, 2), frenchSave.readBytes())
        coVerify(exactly = 2) {
            ownershipTracker.record(frenchSave.path, "builtin", any(), french, any(), deviceScoped = false)
        }
        assertArrayEquals(byteArrayOf(1, 1), usSave.readBytes())
    }

    @Test
    fun `pruning one version leaves the other's copies`() = runTest {
        val manager = twoVersionManager()
        every { syncPreferencesRepository.preferences } returns flowOf(SyncPreferences(saveCacheLimit = 1))
        fun rowsOf(file: Long, ids: LongRange) = ids.map {
            SaveCacheEntity(
                id = it, gameId = 1L, romFileId = file, emulatorId = "builtin", cachedAt = Instant.ofEpochSecond(it),
                saveSize = 1L, cachePath = "1/$it/a.srm"
            )
        }
        coEvery { saveCacheDao.getByGameAndOwner(1L, 0L, 3L) } returns rowsOf(0L, 1L..9L)
        coEvery { saveCacheDao.getByGameAndOwner(1L, 62L, 3L) } returns rowsOf(62L, 21L..29L)
        coEvery { saveCacheDao.getOldestUnlockedForOwnerExcluding(1L, 62L, 3L, any()) } returns rowsOf(62L, 21L..29L)

        manager.pruneOldCaches(french, 3L)

        coVerify(exactly = 1) { saveCacheDao.deleteByIds(listOf(21L, 22L, 23L, 24L)) }
        coVerify(exactly = 1) { saveCacheDao.deleteByIds(any()) }
        coVerify(exactly = 0) { saveCacheDao.getOldestUnlockedForOwnerExcluding(1L, 0L, any(), any()) }
    }

    private fun hardcoreSave(): File =
        File(tempDir, "saves/game.srm").apply { parentFile?.mkdirs(); writeBytes(byteArrayOf(4, 5, 6)) }

    private suspend fun cacheHardcore(manager: SaveCacheManager, save: File): SaveCacheEntity {
        val inserted = slot<SaveCacheEntity>()
        coEvery { saveCacheDao.insert(capture(inserted)) } returns 1L
        manager.cacheCurrentSave(1L, "builtin", save.absolutePath, isHardcore = true)
        return inserted.captured
    }

    @Test
    fun `a hardcore save cached against a snapshot server keeps its bytes and still resumes hardcore`() = runTest {
        val onSnapshots = managerOn(snapshotServer())
        val row = cacheHardcore(onSnapshots, hardcoreSave())

        assertArrayEquals(byteArrayOf(4, 5, 6), onSnapshots.getCacheFile(row).readBytes())
        assertTrue(row.isHardcore)
        assertTrue(onSnapshots.isValidHardcoreSave(row))
    }

    @Test
    fun `a hardcore save cached against a legacy server carries the trailer it is validated by`() = runTest {
        val row = cacheHardcore(manager, hardcoreSave())

        assertTrue(archiver.hasHardcoreTrailer(manager.getCacheFile(row)))
        assertTrue(manager.isValidHardcoreSave(row))
    }

    @Test
    fun `a legacy server still refuses a hardcore row whose file lost its trailer`() = runTest {
        val row = cacheHardcore(managerOn(snapshotServer()), hardcoreSave())

        assertFalse(manager.isValidHardcoreSave(row))
    }

    @Test
    fun `a casual row is never a valid hardcore save, whatever the server`() = runTest {
        val onSnapshots = managerOn(snapshotServer())
        val inserted = slot<SaveCacheEntity>()
        coEvery { saveCacheDao.insert(capture(inserted)) } returns 1L
        onSnapshots.cacheCurrentSave(1L, "builtin", hardcoreSave().absolutePath, isHardcore = false)

        assertFalse(onSnapshots.isValidHardcoreSave(inserted.captured))
    }

    @Test
    fun `a shared card with no save for the game has nothing to cache`() = runTest {
        val card = ps2Card(gameFolders = emptyList())
        coEvery { sigil.collect(any(), any(), any()) } returns SigilCollect.Absent

        assertEquals(
            SaveCacheManager.CacheResult.Absent,
            manager.cacheCurrentSave(9L, "armsx2", card.path, claimNewSaves = true)
        )
        assertFalse(SaveCacheManager.CacheResult.Absent.success)
        coVerify(exactly = 0) { saveCacheDao.insert(any()) }
    }

    @Test
    fun `a shared card Sigil cannot read is a failed cache, not an absent save`() = runTest {
        val card = ps2Card(gameFolders = listOf("BASLUS-21050"))
        coEvery { sigil.collect(any(), any(), any()) } returns SigilCollect.Unreadable("bad superblock")

        assertEquals(
            SaveCacheManager.CacheResult.Failed,
            manager.cacheCurrentSave(9L, "armsx2", card.path, claimNewSaves = true)
        )
        coVerify(exactly = 0) { saveCacheDao.insert(any()) }
    }

    @Test
    fun `a missing unrouted save file is a failed cache, not an absent save`() = runTest {
        val missing = File(tempDir, "saves/gone.srm")

        assertEquals(
            SaveCacheManager.CacheResult.Failed,
            manager.cacheCurrentSave(1L, "builtin", missing.absolutePath)
        )
    }

    @Test
    fun `an empty unrouted save file has nothing to cache`() = runTest {
        val empty = File(tempDir, "roms/nds/game.sav").apply { parentFile?.mkdirs(); writeBytes(ByteArray(0)) }

        assertEquals(
            SaveCacheManager.CacheResult.Absent,
            manager.cacheCurrentSave(1L, "melonds", empty.absolutePath)
        )
        assertEquals(SaveCacheManager.LocalSaveProbe.Absent, manager.probeLocalSave(empty.absolutePath, 1L, "melonds"))
        coVerify(exactly = 0) { saveCacheDao.insert(any()) }
    }

    @Test
    fun `a save whose folder access could not be prepared is neither cached nor read as a save`() = runTest {
        val save = File(tempDir, "roms/nds/stale.sav").apply { parentFile?.mkdirs(); writeBytes(byteArrayOf(1, 2, 3)) }
        every { fal.prepareSaveAccess(*anyVararg()) } returns false

        assertEquals(SaveCacheManager.CacheResult.Failed, manager.cacheCurrentSave(1L, "melonds", save.absolutePath))
        assertEquals(SaveCacheManager.LocalSaveProbe.Unreadable, manager.probeLocalSave(save.absolutePath, 1L, "melonds"))
        coVerify(exactly = 0) { saveCacheDao.insert(any()) }
    }

    @Test
    fun `an empty save file Sigil cannot read has nothing to cache`() = runTest {
        val empty = File(tempDir, "roms/gba/game.sav").apply { parentFile?.mkdirs(); writeBytes(ByteArray(0)) }
        coEvery { sigil.collect(any(), any(), any()) } returns SigilCollect.Unreadable("unsupported format")
        coEvery { sigil.collectHashes(any(), any(), any()) } returns SigilCollect.Unreadable("unsupported format")

        assertEquals(
            SaveCacheManager.CacheResult.Absent,
            manager.cacheCurrentSave(1L, "pizzaboy_gba", empty.absolutePath)
        )
        assertEquals(SaveCacheManager.LocalSaveProbe.Absent, manager.probeLocalSave(empty.absolutePath, 1L, "pizzaboy_gba"))
        coVerify(exactly = 0) { saveCacheDao.insert(any()) }
    }

    @Test
    fun `an archive is cached as a device-local version that is never active or queued`() = runTest {
        val archive = cloudZip()
        coEvery { gameDao.getById(9L) } returns null
        val inserted = slot<SaveCacheEntity>()
        coEvery { saveCacheDao.insert(capture(inserted)) } returns 7L

        val result = manager.cacheArchive(9L, "steam-cloud", archive, "steam-cloud-400.zip")

        assertEquals(7L, (result as SaveCacheManager.CacheResult.Created).cacheId)
        val row = inserted.captured
        assertEquals("steam-cloud", row.emulatorId)
        assertEquals(null, row.ownerUserId)
        assertFalse(row.needsRemoteSync)
        assertFalse(row.isActive)
        assertEquals(SaveCacheEntity.FORMAT_NATIVE, row.saveFormat)
        assertTrue(row.cachePath.endsWith("/steam-cloud-400.zip"))
        assertTrue(manager.getCacheFile(row).isFile)
        coVerify(exactly = 0) { saveCacheDao.setActiveRow(any(), any(), any(), any()) }
    }

    @Test
    fun `an archive whose content the game already holds is not cached again`() = runTest {
        val archive = cloudZip()
        val existing = SaveCacheEntity(
            id = 3L, gameId = 9L, emulatorId = "steam-cloud", cachedAt = Instant.EPOCH, saveSize = 1L, cachePath = "9/x/a.zip"
        )
        coEvery { saveCacheDao.getByGameAndHash(9L, 0L, any(), any()) } returns existing

        val result = manager.cacheArchive(9L, "steam-cloud", archive, "steam-cloud-400.zip")

        assertEquals(3L, (result as SaveCacheManager.CacheResult.Duplicate).cacheId)
        coVerify(exactly = 0) { saveCacheDao.insert(any()) }
    }

    private fun cloudZip(): File {
        val zip = File(tempDir, "cache/cloud.zip")
        java.util.zip.ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(java.util.zip.ZipEntry("%GameInstall%save/slot1.sav"))
            out.write(byteArrayOf(1, 2, 3))
            out.closeEntry()
        }
        return zip
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun ps2Card(gameFolders: List<String>): File {
        val card = File(tempDir, "memcards/maincard").apply { mkdirs() }
        File(card, "_pcsx2_superblock").writeBytes(ByteArray(8))
        File(card, "BASLUS-20675").apply { mkdirs() }.resolve("BASLUS-20675_slot0").writeBytes(byteArrayOf(1, 2))
        gameFolders.forEach { File(card, it).apply { mkdirs() }.resolve("${it}_slot0").writeBytes(byteArrayOf(3, 4)) }
        val handler = mockk<com.nendo.argosy.data.sync.platform.FolderSaveHandler>(relaxed = true)
        every { saveHandlerRegistry.getFolderHandler("ps2") } returns handler
        every { handler.bundlesMatchingFolders } returns true
        every { handler.findAllSaveFoldersBySaveId(card.path, "BASLUS-21050") } returns
            gameFolders.map { File(card, it).path }
        coEvery { gameDao.getById(9L) } returns com.nendo.argosy.data.local.entity.GameEntity(
            id = 9L, title = "Burnout 3", sortTitle = "burnout 3", platformId = 1L, platformSlug = "ps2",
            rommId = null, igdbId = null, localPath = null,
            source = com.nendo.argosy.data.model.GameSource.ROMM_SYNCED, saveId = "BASLUS-21050"
        )
        return card
    }

    @Test
    fun `a memory card with no save for the game needs no backup before a download lands`() = runTest {
        val card = ps2Card(gameFolders = emptyList())

        assertTrue(manager.protectBeforeOverwrite(9L, "armsx2", card.path))
        coVerify(exactly = 0) { saveCacheDao.insert(any()) }
    }

    @Test
    fun `a memory card that cannot be listed is treated as holding the save`() = runTest {
        val card = ps2Card(gameFolders = emptyList())
        card.setReadable(false)
        try {
            assertFalse(manager.protectBeforeOverwrite(9L, "armsx2", card.path))
        } finally {
            card.setReadable(true)
        }
    }

    @Test
    fun `a memory card holding the game's save is backed up before a download lands`() = runTest {
        val card = ps2Card(gameFolders = listOf("BASLUS-21050"))

        assertTrue(manager.protectBeforeOverwrite(9L, "armsx2", card.path))
        coVerify(exactly = 1) { saveCacheDao.insert(any()) }
    }

    @Test
    fun `a save whose storage could not be refreshed is never overwritten`() = runTest {
        val card = ps2Card(gameFolders = listOf("BASLUS-21050"))
        every { fal.prepareSaveAccess(card.path) } returns false

        assertFalse(manager.protectBeforeOverwrite(9L, "armsx2", card.path))
        assertEquals(SaveCacheManager.CacheResult.Failed, manager.cacheAsRollback(9L, "armsx2", card.path))
        coVerify(exactly = 0) { saveCacheDao.insert(any()) }
    }

    @Test
    fun `an empty save folder needs no backup before a download lands`() = runTest {
        val folder = File(tempDir, "savedir").apply { mkdirs() }

        assertTrue(manager.protectBeforeOverwrite(9L, "ppsspp", folder.path))
        coVerify(exactly = 0) { saveCacheDao.insert(any()) }
    }

    @Test
    fun `a missing save under a readable folder needs no backup before a download lands`() = runTest {
        val missing = File(tempDir, "saves/psp/game.srm")
        File(tempDir, "saves").mkdirs()

        assertTrue(manager.protectBeforeOverwrite(9L, "argosy", missing.path))
    }

    @Test
    fun `a missing save under a folder that cannot be listed is not taken as absent`() = runTest {
        val locked = File(tempDir, "locked").apply { mkdirs() }
        val missing = File(locked, "game.srm")
        locked.setReadable(false)
        try {
            assertFalse(manager.protectBeforeOverwrite(9L, "argosy", missing.path))
        } finally {
            locked.setReadable(true)
        }
    }

    @Test
    fun `deleting a download keeps versions the server does not hold and removes the rest`() = runTest {
        fun row(id: Long, rommSaveId: Long?, dirty: Boolean) = SaveCacheEntity(
            id = id, gameId = 7L, emulatorId = "retroarch", cachedAt = Instant.parse("2026-10-01T00:00:00Z"),
            saveSize = 3, cachePath = "7/v$id/save.srm", rommSaveId = rommSaveId, needsRemoteSync = dirty
        )
        val held = row(1L, rommSaveId = 40L, dirty = false)
        val localOnly = row(2L, rommSaveId = null, dirty = false)
        val unsent = row(3L, rommSaveId = 41L, dirty = true)
        val cacheRoot = File(tempDir, "save_cache")
        listOf(held, localOnly, unsent).forEach { File(cacheRoot, it.cachePath).apply { parentFile?.mkdirs(); writeBytes(byteArrayOf(1, 2, 3)) } }
        coEvery { saveCacheDao.getByGameForEveryOwner(7L) } returns listOf(held, localOnly, unsent)

        assertEquals(2, manager.deleteServerHeldCachesForGame(7L))
        coVerify { saveCacheDao.deleteByIds(listOf(1L)) }
        assertFalse(File(cacheRoot, held.cachePath).exists())
        assertTrue(File(cacheRoot, localOnly.cachePath).exists())
        assertTrue(File(cacheRoot, unsent.cachePath).exists())
    }

    @Test
    fun `pruning never evicts the active, unsynced, hardcore or server-held version`() = runTest {
        fun row(id: Long, isActive: Boolean = false, dirty: Boolean = false, hardcore: Boolean = false) = SaveCacheEntity(
            id = id, gameId = 1L, emulatorId = "retroarch", cachedAt = java.time.Instant.ofEpochSecond(id),
            saveSize = 1, cachePath = "x/$id.srm", isActive = isActive, needsRemoteSync = dirty, isHardcore = hardcore
        )
        val oldest = listOf(
            row(1, isActive = true), row(2, dirty = true), row(3, hardcore = true),
            row(6).copy(rommSaveId = 60L), row(4), row(5)
        )
        every { syncPreferencesRepository.preferences } returns flowOf(SyncPreferences(saveCacheLimit = 1))
        coEvery { gameDao.getById(1L) } returns serverBackedGame()
        coEvery { saveCacheDao.getByGameAndOwner(1L, 0L, any()) } returns oldest + row(7) + row(8)
        coEvery { saveCacheDao.getOldestUnlockedForOwnerExcluding(1L, 0L, any(), any()) } returns oldest
        val deleted = io.mockk.slot<List<Long>>()
        coEvery { saveCacheDao.deleteByIds(capture(deleted)) } returns Unit

        manager.pruneOldCaches(1L, 3L)

        assertEquals(listOf(4L, 5L), deleted.captured)
    }

    @Test
    fun `pruning a game with no server copy keeps the newest version of each day past the limit`() = runTest {
        val day = 86_400L
        fun row(id: Long, at: Long) = SaveCacheEntity(
            id = id, gameId = 2L, emulatorId = "retroarch", cachedAt = Instant.ofEpochSecond(at),
            saveSize = 1, cachePath = "y/$id.srm"
        )
        val newest = (11L..15L).map { row(it, 10 * day + it) }
        val dayOne = listOf(row(1, day + 10), row(2, day + 20), row(3, day + 30))
        val dayTwo = listOf(row(4, 2 * day + 10), row(5, 2 * day + 20))
        every { syncPreferencesRepository.preferences } returns flowOf(SyncPreferences(saveCacheLimit = 1))
        coEvery { gameDao.getById(2L) } returns localGame()
        coEvery { saveCacheDao.getByGameAndOwner(2L, 0L, any()) } returns dayOne + dayTwo + newest
        coEvery { saveCacheDao.getOldestUnlockedForOwnerExcluding(2L, 0L, any(), any()) } returns dayOne + dayTwo
        val deleted = io.mockk.slot<List<Long>>()
        coEvery { saveCacheDao.deleteByIds(capture(deleted)) } returns Unit

        manager.pruneOldCaches(2L, null)

        assertEquals(listOf(1L, 2L, 4L), deleted.captured)
    }

    private fun largeRow(id: Long, mib: Long) = SaveCacheEntity(
        id = id, gameId = 9L, emulatorId = "eden", cachedAt = Instant.ofEpochSecond(id),
        saveSize = mib * 1024 * 1024, cachePath = "dqb2/$id.zip"
    )

    private suspend fun pruneLarge(rows: List<SaveCacheEntity>): List<Long> {
        coEvery { saveCacheDao.getByGameAndOwner(9L, 0L, any()) } returns rows
        coEvery { pendingSyncQueueDao.getPinnedCacheIdsForGame(9L, 0L) } returns emptyList()
        val deleted = io.mockk.slot<List<Long>>()
        coEvery { saveCacheDao.deleteByIds(capture(deleted)) } returns Unit
        manager.pruneOldCaches(9L, 3L)
        return if (deleted.isCaptured) deleted.captured.sorted() else emptyList()
    }

    @Test
    fun `a game of gigabyte saves keeps its three newest copies, server-held ones beyond them go`() = runTest {
        val rows = (1L..5L).map { largeRow(it, mib = 1200) }.map { if (it.id == 1L) it.copy(rommSaveId = 10L) else it }

        assertEquals(listOf(1L, 2L), pruneLarge(rows))
    }

    @Test
    fun `a game of large saves keeps every newest copy that fits in three gigabytes`() = runTest {
        val rows = (1L..40L).map { largeRow(it, mib = 100) }

        assertEquals((1L..10L).toList(), pruneLarge(rows))
    }

    @Test
    fun `a copy that fills the three gigabytes exactly is kept`() = runTest {
        val rows = listOf(largeRow(1, mib = 1024), largeRow(2, mib = 1024), largeRow(3, mib = 1024), largeRow(4, mib = 1024))
            .let { it + largeRow(5, mib = 64).copy(cachedAt = Instant.ofEpochSecond(0)) }

        assertEquals(listOf(1L, 5L), pruneLarge(rows))
    }

    @Test
    fun `pruning large saves never drops the active, unsent, locked, hardcore or conflict-held copy`() = runTest {
        val rows = (1L..9L).map { largeRow(it, mib = 1200) }.mapIndexed { i, row ->
            when (i) {
                0 -> row.copy(isActive = true)
                1 -> row.copy(needsRemoteSync = true)
                2 -> row.copy(isLocked = true)
                3 -> row.copy(isHardcore = true)
                else -> row
            }
        }
        coEvery { pendingSyncQueueDao.getPinnedCacheIdsForGame(9L, 0L) } returns listOf(5L)
        coEvery { saveCacheDao.getByGameAndOwner(9L, 0L, any()) } returns rows
        val deleted = io.mockk.slot<List<Long>>()
        coEvery { saveCacheDao.deleteByIds(capture(deleted)) } returns Unit

        manager.pruneOldCaches(9L, 3L)

        assertEquals(listOf(6L), deleted.captured.sorted())
    }

    @Test
    fun `thinning keeps the newest window and one version per day before it`() {
        val zone = java.time.ZoneOffset.UTC
        fun row(id: Long, iso: String) = SaveCacheEntity(
            id = id, gameId = 3L, emulatorId = "retroarch", cachedAt = Instant.parse(iso),
            saveSize = 1, cachePath = "z/$id.srm"
        )
        val caches = listOf(
            row(1, "2026-11-01T08:00:00Z"),
            row(2, "2026-11-01T22:00:00Z"),
            row(3, "2026-11-02T09:00:00Z"),
            row(4, "2026-11-03T09:00:00Z"),
            row(5, "2026-11-03T10:00:00Z")
        )

        assertEquals(setOf(1L), SaveCacheManager.thinnedLocalVersionIds(caches, keepNewest = 2, zone = zone))
        assertEquals(emptySet<Long>(), SaveCacheManager.thinnedLocalVersionIds(caches, keepNewest = 5, zone = zone))
        assertEquals(setOf(1L, 4L), SaveCacheManager.thinnedLocalVersionIds(caches, keepNewest = 0, zone = zone))
    }

    private fun serverBackedGame(): com.nendo.argosy.data.local.entity.GameEntity =
        mockk { every { isServerBacked } returns true }

    private fun localGame(): com.nendo.argosy.data.local.entity.GameEntity =
        mockk { every { isServerBacked } returns false }

    @Test
    fun `dedupe keeps the active version and moves its twin's server link and lock onto it`() = runTest {
        val active = SaveCacheEntity(
            id = 10L, gameId = 1L, emulatorId = "retroarch", cachedAt = java.time.Instant.ofEpochSecond(10),
            saveSize = 1, cachePath = "a/save.srm", contentHash = "same", channelName = "autosave", isActive = true
        )
        val lockedTwin = active.copy(id = 11L, cachePath = "b/save.srm", isActive = false, isLocked = true, rommSaveId = 77L)
        coEvery { saveCacheDao.getByGameForEveryOwner(1L) } returns listOf(active, lockedTwin)

        manager.dedupeIdenticalCaches(1L)

        coVerify { saveCacheDao.deleteById(11L) }
        coVerify(exactly = 0) { saveCacheDao.deleteById(10L) }
        coVerify { saveCacheDao.updateRommSaveId(10L, 77L) }
        coVerify { saveCacheDao.setLocked(10L, true) }
    }

    @Test
    fun `dedupe never merges two accounts' identical versions`() = runTest {
        val mine = SaveCacheEntity(
            id = 10L, gameId = 1L, emulatorId = "retroarch", cachedAt = java.time.Instant.ofEpochSecond(10),
            saveSize = 1, cachePath = "a/save.srm", contentHash = "same", channelName = "autosave",
            isActive = true, ownerUserId = 1L
        )
        val theirs = mine.copy(id = 11L, cachePath = "b/save.srm", ownerUserId = 2L, rommSaveId = 88L)
        coEvery { saveCacheDao.getByGameForEveryOwner(1L) } returns listOf(mine, theirs)

        manager.dedupeIdenticalCaches(1L)

        coVerify(exactly = 0) { saveCacheDao.deleteById(any()) }
        coVerify(exactly = 0) { saveCacheDao.updateRommSaveId(any(), any()) }
    }

    @Test
    fun `dedupe never merges two versions' identical saves`() = runTest {
        val us = SaveCacheEntity(
            id = 10L, gameId = 1L, emulatorId = "retroarch", cachedAt = java.time.Instant.ofEpochSecond(10),
            saveSize = 1, cachePath = "a/save.srm", contentHash = "same", channelName = "autosave", romFileId = 61L
        )
        val french = us.copy(id = 11L, cachePath = "b/save.srm", romFileId = 62L)
        coEvery { saveCacheDao.getByGameForEveryOwner(1L) } returns listOf(us, french)

        assertEquals(0, manager.dedupeIdenticalCaches(1L))

        coVerify(exactly = 0) { saveCacheDao.deleteById(any()) }
    }

    @Test
    fun `copying into a named slot locks the new row`() = runTest {
        val captured = copyToChannelCapturing("speedrun")

        assertTrue("A named slot is a user-created slot", captured.isLocked)
    }

    @Test
    fun `copying into the autosave slot leaves the new row unlocked`() = runTest {
        val captured = copyToChannelCapturing(SaveSyncApiClient.AUTOSAVE_SLOT_NAME)

        assertFalse("Autosave is not a user-created slot", captured.isLocked)
    }

    @Test
    fun `copying into a slot leaves other rows in it queued for upload`() = runTest {
        copyToChannelCapturing("speedrun")

        coVerify(exactly = 0) {
            saveCacheDao.clearDirtyFlagForChannel(any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `an archived row holding the same content does not count as a slot`() = runTest {
        val archival = SaveCacheEntity(
            id = 1L, gameId = 1L, emulatorId = "retroarch",
            cachedAt = Instant.now(), saveSize = 64L,
            cachePath = "1/archive/game.srm", contentHash = "shared-H",
            channelName = null,
        )
        val named = SaveCacheEntity(
            id = 2L, gameId = 1L, emulatorId = "retroarch",
            cachedAt = Instant.now(), saveSize = 64L,
            cachePath = "1/speedrun/game.srm", contentHash = "shared-H",
            channelName = "Speedrun",
        )
        coEvery { saveCacheDao.getAllByGameAndHash(1L, 0L, any(), "shared-H") } returns listOf(archival, named)

        val holders = manager.channelsHoldingHash(1L, "shared-H")

        assertEquals(setOf("speedrun"), holders)
    }

    private suspend fun copyToChannelCapturing(targetChannel: String): SaveCacheEntity {
        val sourceDir = File(com.nendo.argosy.util.AppPaths.saveCacheDir(tempDir), "1/20260101-000000")
        sourceDir.mkdirs()
        File(sourceDir, "game.srm").writeBytes(ByteArray(64))
        val source = SaveCacheEntity(
            id = 5L, gameId = 1L, emulatorId = "retroarch",
            cachedAt = Instant.now(), saveSize = 64L,
            cachePath = "1/20260101-000000/game.srm", contentHash = "feedface",
            channelName = SaveSyncApiClient.AUTOSAVE_SLOT_NAME,
        )
        coEvery { saveCacheDao.getById(5L) } returns source
        val captured = slot<SaveCacheEntity>()
        coEvery { saveCacheDao.insert(capture(captured)) } returns 6L

        manager.copyToChannel(5L, targetChannel)

        return captured.captured
    }

    @Test
    fun `caching a file save records the inserted entity with size and hash`() = runTest {
        val save = File(tempDir, "game.srm").apply { writeBytes(ByteArray(2048) { (it % 251).toByte() }) }
        val captured = slot<SaveCacheEntity>()
        coEvery { saveCacheDao.insert(capture(captured)) } returns 1L

        val result = manager.cacheCurrentSave(
            gameId = 1L, emulatorId = "retroarch", savePath = save.absolutePath,
        )

        assertTrue("Should report Created result", result is SaveCacheManager.CacheResult.Created)
        assertEquals(2048L, captured.captured.saveSize)
        assertTrue("Content hash must be populated", !captured.captured.contentHash.isNullOrBlank())
        assertEquals("retroarch", captured.captured.emulatorId)
        assertEquals(1L, captured.captured.gameId)
    }

    @Test
    fun `caching a file save returns Duplicate when DAO already has the same content hash`() = runTest {
        val save = File(tempDir, "game.srm").apply { writeBytes(ByteArray(1024)) }
        val existing = SaveCacheEntity(
            id = 99L, gameId = 1L, emulatorId = "retroarch",
            cachedAt = Instant.now(), saveSize = 1024L,
            cachePath = "1/old/game.srm", contentHash = "deadbeef",
            channelName = SaveSyncApiClient.AUTOSAVE_SLOT_NAME,
        )
        coEvery {
            saveCacheDao.getAllByGameChannelAndHash(1L, 0L, any(), SaveSyncApiClient.AUTOSAVE_SLOT_NAME, any())
        } returns listOf(existing)

        val result = manager.cacheCurrentSave(
            gameId = 1L, emulatorId = "retroarch", savePath = save.absolutePath,
            skipDuplicateCheck = false,
        )

        assertTrue("Duplicate must be reported when hash matches", result is SaveCacheManager.CacheResult.Duplicate)
        val dup = result as SaveCacheManager.CacheResult.Duplicate
        assertEquals(99L, dup.cacheId)
        coVerify(exactly = 0) { saveCacheDao.insert(any()) }
    }

    @Test
    fun `new content is cached even when an older row has the same size and a later timestamp`() = runTest {
        val save = File(tempDir, "game.srm").apply { writeBytes(ByteArray(1024) { 7 }) }
        coEvery { saveCacheDao.getAllByGameChannelAndHash(any(), any(), any(), any(), any()) } returns emptyList()
        coEvery { saveCacheDao.insert(any()) } returns 8L

        val result = manager.cacheCurrentSave(
            gameId = 1L, emulatorId = "retroarch", savePath = save.absolutePath,
        )

        assertTrue(result is SaveCacheManager.CacheResult.Created)
        coVerify(exactly = 1) { saveCacheDao.insert(any()) }
    }

    @Test
    fun `a duplicate by hash becomes the active row`() = runTest {
        val save = File(tempDir, "game.srm").apply { writeBytes(ByteArray(1024) { 3 }) }
        coEvery { saveCacheDao.getAllByGameChannelAndHash(1L, 0L, any(), "autosave", any()) } returns listOf(
            SaveCacheEntity(
                id = 99L, gameId = 1L, emulatorId = "retroarch",
                cachedAt = Instant.now(), saveSize = 1024L,
                cachePath = "1/old/game.srm", contentHash = "match",
            )
        )

        val result = manager.cacheCurrentSave(
            gameId = 1L, emulatorId = "retroarch", savePath = save.absolutePath,
        )

        assertTrue(result is SaveCacheManager.CacheResult.Duplicate)
        coVerify { saveCacheDao.setActiveRow(1L, 0L, any(), 99L) }
    }

    @Test
    fun `caching under the legacy default channel anchors the autosave sync row`() = runTest {
        coEvery { syncPreferencesRepository.isSecureSaves() } returns false
        val save = File(tempDir, "game.srm").apply { writeBytes(ByteArray(256) { 5 }) }
        val autosaveRow = com.nendo.argosy.data.local.entity.SaveSyncEntity(
            id = 42L, gameId = 1L, rommId = 3L, emulatorId = "retroarch",
            channelName = SaveSyncApiClient.AUTOSAVE_SLOT_NAME,
            syncStatus = com.nendo.argosy.data.local.entity.SaveSyncEntity.STATUS_SYNCED
        )
        coEvery { saveSyncDao.getByGameEmulatorAndChannel(any(), any(), any(), any(), any()) } returns null
        coEvery {
            saveSyncDao.getByGameEmulatorAndChannel(1L, 0L, "retroarch", SaveSyncApiClient.AUTOSAVE_SLOT_NAME, any())
        } returns autosaveRow

        manager.cacheCurrentSave(
            gameId = 1L, emulatorId = "retroarch", savePath = save.absolutePath,
            channelName = SaveSyncApiClient.DEFAULT_SAVE_NAME,
        )

        coVerify(exactly = 1) { saveSyncDao.upsert(match { it.id == 42L && it.localUpdatedAt != null }) }
    }

    @Test
    fun `skipDuplicateCheck bypasses the hash lookup`() = runTest {
        val save = File(tempDir, "game.srm").apply { writeBytes(ByteArray(512)) }

        val result = manager.cacheCurrentSave(
            gameId = 1L, emulatorId = "retroarch", savePath = save.absolutePath,
            skipDuplicateCheck = true,
        )

        assertTrue("Caller asked to skip dedup, must Create", result is SaveCacheManager.CacheResult.Created)
        coVerify(exactly = 1) { saveCacheDao.insert(any()) }
    }

    @Test
    fun `caching a folder save zips contents and stores a zip cache path`() = runTest {
        val folder = File(tempDir, "savedir").apply { mkdirs() }
        File(folder, "a.bin").writeBytes(ByteArray(64))
        File(folder, "b.bin").writeBytes(ByteArray(64))
        val captured = slot<SaveCacheEntity>()
        coEvery { saveCacheDao.insert(capture(captured)) } returns 1L

        val result = manager.cacheCurrentSave(
            gameId = 1L, emulatorId = "eden", savePath = folder.absolutePath,
        )

        assertTrue(result is SaveCacheManager.CacheResult.Created)
        assertTrue("Folder caches must end with .zip", captured.captured.cachePath.endsWith(".zip"))
        val cachedZip = File(tempDir, "save_cache/${captured.captured.cachePath}")
        assertTrue("Cached zip must exist on disk", cachedZip.isFile)
        assertTrue("Cached zip must be non-empty", cachedZip.length() > 0L)
    }

    private fun ps3SaveData(): File = File(tempDir, "savedata").also { parent ->
        listOf("BCUS99086-AUTOSAVE", "BCUS99086GAMEDATA", "BLES00001-OTHER").forEach { name ->
            File(parent, name).mkdirs()
            File(parent, "$name/PARAM.SFO").writeText(name)
        }
    }

    private fun usePs3Handler() {
        val handlers = PlatformSaveHandlerRegistry(
            context = context,
            fal = fal,
            saveArchiver = archiver,
            switchSaveHandler = mockk(relaxed = true),
            gciSaveHandler = mockk(relaxed = true),
            retroArchSaveHandler = mockk(relaxed = true),
            defaultSaveHandler = mockk(relaxed = true),
            unitSaveHandler = mockk(relaxed = true),
            sigilSaveHandler = mockk(relaxed = true),
            dreamcastSaveHandler = mockk(relaxed = true),
            emulatorSaveConfigRepository = mockk(relaxed = true),
        )
        every { saveHandlerRegistry.getFolderHandler("ps3") } returns handlers.getFolderHandler("ps3")
        coEvery { gameDao.getById(1L) } returns mockk(relaxed = true) {
            every { id } returns 1L
            every { platformSlug } returns "ps3"
            every { saveId } returns "BCUS99086"
        }
    }

    @Test
    fun `caching a PS3 save takes every folder of that game and no other game's`() = runTest {
        usePs3Handler()
        val captured = slot<SaveCacheEntity>()
        coEvery { saveCacheDao.insert(capture(captured)) } returns 1L

        manager.cacheCurrentSave(gameId = 1L, emulatorId = "aps3e", savePath = ps3SaveData().absolutePath)

        assertEquals(
            setOf("BCUS99086-AUTOSAVE", "BCUS99086GAMEDATA"),
            archiver.peekRootEntryNames(manager.getCacheFile(captured.captured))
        )
    }

    @Test
    fun `restoring a cached PS3 save puts its folders back beside the other games'`() = runTest {
        usePs3Handler()
        val saveData = ps3SaveData()
        val captured = slot<SaveCacheEntity>()
        coEvery { saveCacheDao.insert(capture(captured)) } returns 1L
        manager.cacheCurrentSave(gameId = 1L, emulatorId = "aps3e", savePath = saveData.absolutePath)
        coEvery { saveCacheDao.getById(1L) } returns captured.captured.copy(id = 1L)
        File(saveData, "BCUS99086-AUTOSAVE/PARAM.SFO").writeText("played on")

        assertTrue(manager.restoreSave(1L, saveData.absolutePath, "aps3e"))

        assertEquals(
            setOf("BCUS99086-AUTOSAVE", "BCUS99086GAMEDATA", "BLES00001-OTHER"),
            saveData.list().orEmpty().toSet()
        )
        assertEquals("BCUS99086-AUTOSAVE", File(saveData, "BCUS99086-AUTOSAVE/PARAM.SFO").readText())
        assertEquals("BLES00001-OTHER", File(saveData, "BLES00001-OTHER/PARAM.SFO").readText())
    }

    @Test
    fun `hardcore flag appends trailer to the cached file growing its size`() = runTest {
        val save = File(tempDir, "game.srm").apply { writeBytes(ByteArray(256)) }
        val captured = slot<SaveCacheEntity>()
        coEvery { saveCacheDao.insert(capture(captured)) } returns 1L

        val result = manager.cacheCurrentSave(
            gameId = 1L, emulatorId = "retroarch", savePath = save.absolutePath,
            isHardcore = true,
        )

        assertTrue(result is SaveCacheManager.CacheResult.Created)
        assertTrue("Hardcore cache must be flagged on the entity", captured.captured.isHardcore)
        assertTrue("Hardcore cache must be larger than the source (trailer appended)", captured.captured.saveSize > 256L)
    }

    @Test
    fun `precomputedContentHash bypasses the archiver hash call`() = runTest {
        val save = File(tempDir, "game.srm").apply { writeBytes(ByteArray(1024)) }
        val captured = slot<SaveCacheEntity>()
        coEvery { saveCacheDao.insert(capture(captured)) } returns 1L

        manager.cacheCurrentSave(
            gameId = 1L, emulatorId = "retroarch", savePath = save.absolutePath,
            precomputedContentHash = "precomputed-hash-value",
        )

        assertEquals("precomputed-hash-value", captured.captured.contentHash)
    }

    @Test
    fun `failing save path returns Failed without DAO writes`() = runTest {
        val result = manager.cacheCurrentSave(
            gameId = 1L, emulatorId = "retroarch", savePath = "/nonexistent/path.srm",
        )

        assertTrue(result is SaveCacheManager.CacheResult.Failed)
        coVerify(exactly = 0) { saveCacheDao.insert(any()) }
    }

    @Test
    fun `cacheCurrentSave must create a per-channel row when the hash exists in a different channel (audit Bug A4)`() = runTest {
        val save = File(tempDir, "game.srm").apply { writeBytes(ByteArray(1024) { 0x77 }) }
        val existingInCheckpoint = SaveCacheEntity(
            id = 999L,
            gameId = 1L,
            emulatorId = "retroarch",
            cachedAt = Instant.now(),
            saveSize = 1024L,
            cachePath = "1/checkpoint/game.srm",
            channelName = "checkpoint",
            contentHash = "shared-H",
        )
        coEvery { saveCacheDao.getByGameAndHash(1L, 0L, any(), any()) } returns existingInCheckpoint

        val result = manager.cacheCurrentSave(
            gameId = 1L,
            emulatorId = "retroarch",
            savePath = save.absolutePath,
            channelName = "manual-clone",
            skipDuplicateCheck = false,
        )

        assertTrue(
            "Cloning a save into a new channel must Create a per-channel row, not be rejected as a cross-channel Duplicate (audit Bug A4): got $result",
            result is SaveCacheManager.CacheResult.Created
        )
        coVerify(exactly = 1) { saveCacheDao.insert(any()) }
    }

    @Test
    fun `cacheAsRollback must create a per-channel row when the hash exists in a different channel (audit Bug A4)`() = runTest {
        val save = File(tempDir, "game.srm").apply { writeBytes(ByteArray(2048) { 0x55 }) }
        val existingInChannel = SaveCacheEntity(
            id = 888L,
            gameId = 1L,
            emulatorId = "retroarch",
            cachedAt = Instant.now(),
            saveSize = 2048L,
            cachePath = "1/some-channel/game.srm",
            channelName = "checkpoint",
            contentHash = "shared-H",
        )
        coEvery { saveCacheDao.getByGameAndHash(1L, 0L, any(), any()) } returns existingInChannel

        val result = manager.cacheAsRollback(
            gameId = 1L,
            emulatorId = "retroarch",
            savePath = save.absolutePath,
        )

        assertTrue(
            "cacheAsRollback must Create a rollback row even when an identical hash sits in another channel (audit Bug A4): got $result",
            result is SaveCacheManager.CacheResult.Created
        )
    }

    private fun libraryGame(id: Long, rommId: Long?) {
        coEvery { gameDao.getById(id) } returns com.nendo.argosy.data.local.entity.GameEntity(
            id = id, title = "Game $id", sortTitle = "game $id", platformId = 1L, platformSlug = "snes",
            rommId = rommId, igdbId = null, localPath = "/roms/game$id.sfc",
            source = if (rommId == null) com.nendo.argosy.data.model.GameSource.LOCAL_ONLY else com.nendo.argosy.data.model.GameSource.ROMM_SYNCED
        )
    }

    @Test
    fun `a local game's save is cached for the device and never queued for upload`() = runTest {
        libraryGame(1L, rommId = null)
        coEvery { syncPreferencesRepository.getRommUserId() } returns 3L
        val save = File(tempDir, "game.srm").apply { writeBytes(ByteArray(128) { 9 }) }
        val captured = slot<SaveCacheEntity>()
        coEvery { saveCacheDao.insert(capture(captured)) } returns 1L

        manager.cacheCurrentSave(gameId = 1L, emulatorId = "retroarch", savePath = save.absolutePath, needsRemoteSync = true)

        assertEquals(null, captured.captured.ownerUserId)
        assertFalse(captured.captured.needsRemoteSync)
        assertFalse(captured.captured.cachePath.startsWith("u3/"))
        coVerify { ownershipTracker.record(save.absolutePath, "retroarch", any(), 1L, any(), deviceScoped = true) }
    }

    @Test
    fun `a server-backed game's save keeps the account owner and its upload flag`() = runTest {
        libraryGame(1L, rommId = 40L)
        coEvery { syncPreferencesRepository.getRommUserId() } returns 3L
        val save = File(tempDir, "game.srm").apply { writeBytes(ByteArray(128) { 9 }) }
        val captured = slot<SaveCacheEntity>()
        coEvery { saveCacheDao.insert(capture(captured)) } returns 1L

        manager.cacheCurrentSave(gameId = 1L, emulatorId = "retroarch", savePath = save.absolutePath, needsRemoteSync = true)

        assertEquals(3L, captured.captured.ownerUserId)
        assertTrue(captured.captured.needsRemoteSync)
        assertTrue(captured.captured.cachePath.startsWith("u3/"))
        coVerify { ownershipTracker.record(save.absolutePath, "retroarch", any(), 1L, any(), deviceScoped = false) }
    }

    @Test
    fun `a copied slot is queued for upload only for a server-backed game`() = runTest {
        libraryGame(1L, rommId = null)
        assertFalse(copyToChannelCapturing("speedrun").needsRemoteSync)

        libraryGame(1L, rommId = 40L)
        assertTrue(copyToChannelCapturing("speedrun2").needsRemoteSync)
    }

    @Test
    fun `a rollback of a save another game last wrote is filed under that game`() = runTest {
        libraryGame(1L, rommId = 40L)
        libraryGame(2L, rommId = null)
        val save = File(tempDir, "shared.srm").apply { writeBytes(ByteArray(64) { 4 }) }
        coEvery { ownershipTracker.otherGameAt(save.absolutePath, "retroarch", 1L) } returns 2L
        coEvery { syncPreferencesRepository.getRommUserId() } returns 3L
        val captured = slot<SaveCacheEntity>()
        coEvery { saveCacheDao.insert(capture(captured)) } returns 1L

        manager.cacheAsRollback(gameId = 1L, emulatorId = "retroarch", savePath = save.absolutePath)

        assertEquals(2L, captured.captured.gameId)
        assertEquals(null, captured.captured.ownerUserId)
        assertTrue(captured.captured.isRollback)
    }

    @Test
    fun `a rollback of a save another version last had is filed under that version`() = runTest {
        libraryGame(1L, rommId = 40L)
        val french = com.nendo.argosy.data.sync.SaveVersion(1L, 62L)
        val save = File(tempDir, "both.srm").apply { writeBytes(ByteArray(64) { 5 }) }
        coEvery {
            ownershipTracker.otherVersionAt(save.absolutePath, "retroarch", com.nendo.argosy.data.sync.SaveVersionKeys.mainOf(1L))
        } returns french
        val captured = slot<SaveCacheEntity>()
        coEvery { saveCacheDao.insert(capture(captured)) } returns 1L

        manager.cacheAsRollback(gameId = 1L, emulatorId = "retroarch", savePath = save.absolutePath)

        assertEquals(french.romFileId, captured.captured.romFileId)
        assertTrue(captured.captured.isRollback)
    }

    private fun gci(dir: File, name: String, gameCode: String, internal: String, fill: Byte): File =
        File(dir, name).apply {
            val bytes = ByteArray(0x2040) { fill }
            gameCode.toByteArray().copyInto(bytes, 0)
            "8P".toByteArray().copyInto(bytes, 4)
            ByteArray(32).also { internal.toByteArray().copyInto(it) }.copyInto(bytes, 8)
            writeBytes(bytes)
        }

    @Test
    fun `a GameCube save of several files caches every member of the game as one archive`() = runTest {
        val card = File(tempDir, "GC/USA/Card A").apply { mkdirs() }
        val first = gci(card, "8P-GFZE-fzc.dat.gci", "GFZE", "fzc.dat", 1)
        gci(card, "8P-GFZE-f_zero.dat.gci", "GFZE", "f_zero.dat", 2)
        gci(card, "8P-GFZE-ghost1.dat.gci", "GFZE", "ghost1.dat", 3)
        gci(card, "01-GZLE-gczelda.gci", "GZLE", "gczelda", 4)
        val captured = slot<SaveCacheEntity>()
        coEvery { saveCacheDao.insert(capture(captured)) } returns 1L

        val result = manager.cacheCurrentSave(gameId = 1L, emulatorId = "builtin", savePath = first.absolutePath)

        assertTrue(result is SaveCacheManager.CacheResult.Created)
        assertTrue(captured.captured.cachePath.endsWith(".zip"))
        val zip = File(tempDir, "save_cache/${captured.captured.cachePath}")
        val entries = org.apache.commons.compress.archivers.zip.ZipFile(zip).use { z -> z.entries.toList().map { it.name }.sorted() }
        assertEquals(listOf("8P-GFZE-f_zero.dat.gci", "8P-GFZE-fzc.dat.gci", "8P-GFZE-ghost1.dat.gci"), entries)
        assertEquals(captured.captured.contentHash, manager.calculateLocalSaveHash(first.absolutePath, 1L, "builtin"))
    }

    @Test
    fun `a GameCube save of one file caches and hashes the raw file`() = runTest {
        val card = File(tempDir, "GC/USA/Card A").apply { mkdirs() }
        val only = gci(card, "01-GZLE-gczelda.gci", "GZLE", "gczelda", 4)
        val captured = slot<SaveCacheEntity>()
        coEvery { saveCacheDao.insert(capture(captured)) } returns 1L

        manager.cacheCurrentSave(gameId = 1L, emulatorId = "builtin", savePath = only.absolutePath)

        assertTrue(captured.captured.cachePath.endsWith("01-GZLE-gczelda.gci"))
        assertEquals(SaveArchiver(mockk(relaxed = true), realFsFal()).calculateFileHash(only), captured.captured.contentHash)
    }

    @Test
    fun `restoring a GameCube bundle with duplicate copies succeeds when every file lands intact`() = runTest {
        val staging = File(tempDir, "staging").apply { mkdirs() }
        val members = listOf(
            gci(staging, "8P-GFZE-fzc.dat.gci", "GFZE", "fzc.dat", 1),
            gci(staging, "8P-GFZE-f_zero.dat.gci", "GFZE", "f_zero.dat", 2),
            gci(staging, "8P-GFZE-f_zero.dat0.gci", "GFZE", "f_zero.dat", 2)
        )
        val archive = File(tempDir, "save_cache/u1/9981/legacy/save.zip").apply { parentFile?.mkdirs() }
        java.util.zip.ZipOutputStream(archive.outputStream()).use { zip ->
            members.forEach { member ->
                zip.putNextEntry(java.util.zip.ZipEntry(member.name))
                zip.write(member.readBytes())
                zip.closeEntry()
            }
        }
        coEvery { saveCacheDao.getById(36L) } returns SaveCacheEntity(
            id = 36L, gameId = 9981L, emulatorId = "argosy", cachedAt = Instant.EPOCH, saveSize = archive.length(),
            cachePath = "u1/9981/legacy/save.zip", contentHash = "d4f78be74cc3297bbb60d83b0d330981"
        )
        val card = File(tempDir, "GC/USA/Card A").apply { mkdirs() }

        assertTrue(manager.restoreSave(36L, File(card, "8P-GFZE-fzc.dat.gci").absolutePath, "argosy"))
        assertEquals(members.map { it.name }.sorted(), card.list()?.sorted())
    }

    private fun bundleOf(vararg members: File): File =
        File(tempDir, "bundle_${members.size}.zip").also { archive ->
            java.util.zip.ZipOutputStream(archive.outputStream()).use { zip ->
                members.forEach { member ->
                    zip.putNextEntry(java.util.zip.ZipEntry(member.name))
                    zip.write(member.readBytes())
                    zip.closeEntry()
                }
            }
        }

    @Test
    fun `a GameCube bundle check fails when a member is missing from the card`() {
        val staging = File(tempDir, "staging").apply { mkdirs() }
        val fzc = gci(staging, "8P-GFZE-fzc.dat.gci", "GFZE", "fzc.dat", 1)
        val fZero = gci(staging, "8P-GFZE-f_zero.dat.gci", "GFZE", "f_zero.dat", 2)
        val archive = bundleOf(fzc, fZero)

        assertFalse(manager.placedMatchesArchive(archive, listOf(fzc.path)))
        assertTrue(manager.placedMatchesArchive(archive, listOf(fzc.path, fZero.path)))
    }

    @Test
    fun `a GameCube bundle check fails when a written file differs from the archive`() {
        val staging = File(tempDir, "staging").apply { mkdirs() }
        val fzc = gci(staging, "8P-GFZE-fzc.dat.gci", "GFZE", "fzc.dat", 1)
        val archive = bundleOf(fzc)
        fzc.appendBytes(byteArrayOf(9))

        assertFalse(manager.placedMatchesArchive(archive, listOf(fzc.path)))
    }

    @Test
    fun `a GameCube bundle restore fails when a member does not land`() = runTest {
        val staging = File(tempDir, "staging").apply { mkdirs() }
        val members = listOf(
            gci(staging, "8P-GFZE-fzc.dat.gci", "GFZE", "fzc.dat", 1),
            gci(staging, "8P-GFZE-f_zero.dat.gci", "GFZE", "f_zero.dat", 2)
        )
        val archive = File(tempDir, "save_cache/u1/9981/blocked/save.zip").apply { parentFile?.mkdirs() }
        java.util.zip.ZipOutputStream(archive.outputStream()).use { zip ->
            members.forEach { member ->
                zip.putNextEntry(java.util.zip.ZipEntry(member.name))
                zip.write(member.readBytes())
                zip.closeEntry()
            }
        }
        coEvery { saveCacheDao.getById(37L) } returns SaveCacheEntity(
            id = 37L, gameId = 9981L, emulatorId = "argosy", cachedAt = Instant.EPOCH, saveSize = archive.length(),
            cachePath = "u1/9981/blocked/save.zip", contentHash = "unused"
        )
        val card = File(tempDir, "GC/USA/Card A").apply { mkdirs() }
        File(card, "8P-GFZE-f_zero.dat.gci").apply { mkdirs() }.resolve("blocker").writeBytes(byteArrayOf(0))

        assertFalse(manager.restoreSave(37L, File(card, "8P-GFZE-fzc.dat.gci").absolutePath, "argosy"))
    }

    @Test
    fun `a new GameCube file changes the unit hash even when the first file is untouched`() = runTest {
        val card = File(tempDir, "GC/USA/Card A").apply { mkdirs() }
        val first = gci(card, "8P-GFZE-fzc.dat.gci", "GFZE", "fzc.dat", 1)
        gci(card, "8P-GFZE-f_zero.dat.gci", "GFZE", "f_zero.dat", 2)
        val before = manager.calculateLocalSaveHash(first.absolutePath, 1L, "builtin")

        gci(card, "8P-GFZE-ghost1.dat.gci", "GFZE", "ghost1.dat", 3)

        assertFalse(before == manager.calculateLocalSaveHash(first.absolutePath, 1L, "builtin"))
    }
}
