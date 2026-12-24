package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.SaveVersionDao
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.sync.fixtures.removedVersionRows
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class VersionFileRowsTest {

    private val gameFileDao = mockk<GameFileDao>(relaxed = true)
    private val versions = mockk<SaveVersionDao>(relaxed = true)
    private val rows = VersionFileRows(gameFileDao, versions, removedVersionRows())
    private val inserted = mutableListOf<GameFileEntity>()

    @Before
    fun setUp() {
        coEvery { gameFileDao.getById(any()) } returns null
        coEvery { gameFileDao.insert(capture(inserted)) } returns 1L
        coEvery { gameFileDao.insertAll(any()) } answers { inserted += firstArg<List<GameFileEntity>>() }
    }

    private fun file(id: Long = 0L, rommFileId: Long? = null, name: String = "Hyrule (France).sfc", gameId: Long = GAME) =
        GameFileEntity(
            id = id, gameId = gameId, rommFileId = rommFileId, fileName = name, filePath = "roms", category = "translation",
            fileSize = 1L, isLaunchTarget = true
        )

    private fun verifyNothingMoved() = coVerify(exactly = 0) { versions.moveRecords(any(), any(), any()) }

    @Test
    fun `a local version that is scanned again keeps its row ID, and its records with it`() = runTest {
        rows.remove(file(id = 40L))
        rows.insert(file())

        assertEquals(40L, inserted.single().id)
        verifyNothingMoved()
    }

    @Test
    fun `a file RomM lists again keeps its row ID under another name`() = runTest {
        rows.rememberRemoved(listOf(file(id = 40L, rommFileId = 62L)))
        rows.insertAll(listOf(file(rommFileId = 62L, name = "Hyrule (FR).sfc"), file(rommFileId = 63L, name = "Hyrule (DE).sfc")))

        assertEquals(listOf(40L, 0L), inserted.map { it.id })
        verifyNothingMoved()
    }

    @Test
    fun `records move to the RomM ID a file comes back with`() = runTest {
        rows.remove(file(id = 40L))
        rows.remove(file(id = 41L, rommFileId = 70L, name = "Hyrule (DE).sfc"))
        rows.insertAll(listOf(file(rommFileId = 62L), file(rommFileId = 71L, name = "Hyrule (DE).sfc")))

        assertEquals(listOf(40L, 41L), inserted.map { it.id })
        coVerify { versions.moveRecords(GAME, -40L, 62L) }
        coVerify { versions.moveRecords(GAME, 70L, 71L) }
    }

    @Test
    fun `a row is taken back once, and never by another game or by a name two files share`() = runTest {
        rows.remove(file(id = 40L))
        rows.insert(file(gameId = GAME + 1))
        rows.insertAll(listOf(file(rommFileId = 62L), file(rommFileId = 63L)))
        assertEquals(listOf(0L, 0L, 0L), inserted.map { it.id })

        rows.insert(file())
        rows.insert(file())
        assertEquals(listOf(40L, 0L), inserted.takeLast(2).map { it.id })
    }

    @Test
    fun `a local row folded into RomM's keeps its ID unless RomM's was downloaded`() = runTest {
        val local = file(id = 40L).copy(localPath = "/roms/fr.sfc")
        val listed = file(id = 50L, rommFileId = 62L)

        assertEquals(40L, rows.fold(local, listed).id)
        coVerify { versions.moveRecords(GAME, -40L, 62L) }
        coVerify { gameFileDao.deleteById(50L) }

        assertEquals(50L, rows.fold(local, listed.copy(downloadedAt = java.time.Instant.EPOCH)).id)
        coVerify { gameFileDao.deleteById(40L) }
    }

    private companion object {
        const val GAME = 7L
    }
}
