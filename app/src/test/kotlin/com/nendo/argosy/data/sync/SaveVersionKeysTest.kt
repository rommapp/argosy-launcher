package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.MainRomFile
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.sync.fixtures.FakeSaveVersionDao
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveVersionKeysTest {

    private val dao = FakeSaveVersionDao(localPath = US)
    private val gameFileDao = mockk<GameFileDao>()
    private val keys = SaveVersionKeys(dao, gameFileDao)

    private fun file(id: Long, rommFileId: Long?) = GameFileEntity(
        id = id, gameId = GAME, rommFileId = rommFileId, fileName = "f", filePath = "p", category = "game", fileSize = 1L
    )

    @Test
    fun `a file is known by its RomM ID, or by its own row when RomM has none`() {
        assertEquals(61L, SaveVersionKeys.ofFile(file(id = 5L, rommFileId = 61L)))
        assertEquals(-5L, SaveVersionKeys.ofFile(file(id = 5L, rommFileId = null)))
        assertEquals(0L, SaveVersionKeys.ofMainFile(null))
    }

    @Test
    fun `a session of a version takes that version's key and any other the main file's`() = runTest {
        dao.mainFile = 61L
        coEvery { gameFileDao.getById(5L) } returns file(id = 5L, rommFileId = 62L)
        coEvery { gameFileDao.getById(6L) } returns file(id = 6L, rommFileId = null)
        coEvery { gameFileDao.getById(7L) } returns null

        assertEquals(61L, keys.ofSession(GAME, null))
        assertEquals(62L, keys.ofSession(GAME, 5L))
        assertEquals(-6L, keys.ofSession(GAME, 6L))
        assertEquals(-7L, keys.ofSession(GAME, 7L))
    }

    @Test
    fun `the first known main file is recorded and every table's waiting records take it`() = runTest {
        keys.recordMainFile(GAME, US, 61L)

        assertEquals(61L, dao.mainFile)
        assertEquals(TABLES, dao.filled.map { it.first }.toSet())
        assertEquals(setOf(61L), dao.filled.map { it.second }.toSet())
    }

    @Test
    fun `another main file is recorded and leaves the records of one RomM still lists alone`() = runTest {
        dao.mainFile = 61L
        dao.fileRows = listOf(file(id = 5L, rommFileId = 61L))

        keys.recordMainFile(GAME, US, 62L)

        assertEquals(62L, dao.mainFile)
        assertTrue(dao.filled.isEmpty())
    }

    @Test
    fun `a main file that replaced one RomM no longer lists takes its records`() = runTest {
        dao.mainFile = 61L

        keys.recordMainFile(GAME, US, 62L)

        assertEquals(62L, dao.mainFile)
        assertEquals(TABLES, dao.filled.map { it.first }.toSet())
        assertEquals(setOf(61L), dao.movedFrom)
    }

    @Test
    fun `a file resolved for another path never becomes the main file`() = runTest {
        keys.recordMainFile(GAME, "/roms/Emerald (France).gba", 62L)
        keys.recordMainFile(GAME, null, 62L)

        assertEquals(0L, dao.mainFile)
        assertTrue(dao.filled.isEmpty())
    }

    @Test
    fun `the file rows name the main file only when one of them is certain`() = runTest {
        keys.recordMainFileFromRows(GAME)
        assertEquals(0L, dao.mainFile)

        dao.recorded = MainRomFile(US, 61L)
        keys.recordMainFileFromRows(GAME)
        assertEquals(61L, dao.mainFile)
    }

    private fun row(id: Long, rommFileId: Long?, name: String) = file(id, rommFileId).copy(fileName = name)

    @Test
    fun `a file listed under a new ID keeps its row and takes its records and the main file along`() = runTest {
        coEvery { gameFileDao.getByRommFileId(any()) } returns null
        dao.mainFile = 61L
        dao.fileRows = listOf(row(5L, 61L, "US.gba"), row(6L, 62L, "France.gba"))

        keys.adoptListedFiles(GAME, ROM, mapOf(71L to "US.gba", 62L to "France.gba"), isComplete = true)

        assertEquals(listOf(5L to 71L, 6L to 62L), dao.fileRows.map { it.id to it.rommFileId })
        assertEquals(71L, dao.mainFile)
        assertEquals(setOf(61L), dao.movedFrom)
        assertEquals(TABLES, dao.filled.filter { it.second == 71L }.map { it.first }.toSet())
    }

    @Test
    fun `a file RomM did not have takes the ID it is listed under`() = runTest {
        coEvery { gameFileDao.getByRommFileId(any()) } returns null
        dao.mainFile = 61L
        dao.fileRows = listOf(row(6L, null, "France.gba"))

        keys.adoptListedFiles(GAME, ROM, mapOf(61L to "US.gba", 62L to "France.gba"), isComplete = false)

        assertEquals(62L, dao.fileRows.single().rommFileId)
        assertEquals(setOf(-6L), dao.movedFrom)
        assertEquals(61L, dao.mainFile)
    }

    @Test
    fun `nothing moves when a name fits more than one file, the ID has a row or the list is partial`() = runTest {
        coEvery { gameFileDao.getByRommFileId(any()) } returns null
        dao.fileRows = listOf(row(5L, 61L, "US.gba"), row(6L, 62L, "US.gba"))
        keys.adoptListedFiles(GAME, ROM, mapOf(71L to "US.gba"), isComplete = true)

        dao.fileRows = listOf(row(5L, 61L, "US.gba"))
        keys.adoptListedFiles(GAME, ROM, mapOf(71L to "US.gba", 72L to "US.gba"), isComplete = true)
        keys.adoptListedFiles(GAME, ROM, mapOf(71L to "US.gba"), isComplete = false)

        coEvery { gameFileDao.getByRommFileId(71L) } returns row(9L, 71L, "US.gba")
        keys.adoptListedFiles(GAME, ROM, mapOf(71L to "US.gba"), isComplete = true)

        assertTrue(dao.filled.isEmpty())
        assertEquals(61L, dao.fileRows.single().rommFileId)
    }

    @Test
    fun `a version is named by its game alone while it is the main file`() = runTest {
        coEvery { gameFileDao.getById(5L) } returns file(id = 5L, rommFileId = 62L)
        coEvery { gameFileDao.getById(6L) } returns file(id = 6L, rommFileId = null)

        val versions = listOf(null, 5L, 6L).map { keys.versionOfSession(GAME, it) }

        assertEquals(listOf("7", "7_62", "7_-6"), versions.map { it.storageName })
        assertEquals(versions, versions.map { SaveVersion.ofStorageName(it.storageName) })
        assertEquals(listOf(null, null), listOf("7.tmp", "7_62.tmp").map(SaveVersion::ofStorageName))
    }

    private companion object {
        const val ROM = 70L
        const val GAME = 7L
        const val US = "/roms/Emerald (USA).gba"
        val TABLES = setOf(
            "save_cache", "save_sync", "save_channels", "snapshot_channels", "save_ownership", "state_cache",
            "state_ownership", "pending_sync_queue", "pending_conflicts"
        )
    }
}
