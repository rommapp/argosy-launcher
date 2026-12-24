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
    fun `another main file is recorded and leaves every record alone`() = runTest {
        dao.mainFile = 61L

        keys.recordMainFile(GAME, US, 62L)

        assertEquals(62L, dao.mainFile)
        assertTrue(dao.filled.isEmpty())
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

    private companion object {
        const val GAME = 7L
        const val US = "/roms/Emerald (USA).gba"
        val TABLES = setOf(
            "save_cache", "save_sync", "save_channels", "snapshot_channels", "save_ownership", "state_cache",
            "state_ownership", "pending_sync_queue", "pending_conflicts"
        )
    }
}
