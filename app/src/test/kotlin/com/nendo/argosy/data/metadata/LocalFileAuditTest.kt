package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.local.entity.LocalFileRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalFileAuditTest {

    private class FakeRows(rows: List<LocalFileRow>) : LocalFileRows {
        val rows = rows.associateBy { it.id }.toMutableMap()
        val writes = mutableListOf<Pair<List<Long>, Boolean>>()

        override suspend fun all(): List<LocalFileRow> = rows.values.toList()

        override suspend fun setFilePresent(rows: List<LocalFileRow>, present: Boolean) {
            writes += rows.map { it.id } to present
            rows.forEach { this.rows[it.id] = it.copy(hasFileOnDisk = present) }
        }
    }

    private class FakeProbe(
        private val folderReadable: Boolean = true,
        private val present: Set<String> = emptySet(),
        private val unreadable: Set<String> = emptySet()
    ) : LocalPathProbe {
        override fun isFolderReadable(path: String) = folderReadable
        override fun exists(path: String) = path in present
        override fun isGenuinelyAbsent(path: String) = path !in present && path !in unreadable
    }

    private fun row(id: Long, path: String?, present: Boolean = true) =
        LocalFileRow(id = id, platformId = -1001, localPath = path, hasFileOnDisk = present)

    private fun audit(rows: FakeRows, probe: FakeProbe) = LocalFileAudit(rows, { probe }, Dispatchers.Unconfined)

    @Test
    fun `a game whose file is gone is flagged and one whose file is back is cleared`() = runBlocking {
        val rows = FakeRows(listOf(row(1, "/roms/a.sfc"), row(2, "/roms/b.sfc", present = false), row(3, "/roms/c.sfc")))
        val result = audit(rows, FakeProbe(present = setOf("/roms/b.sfc", "/roms/c.sfc"))).check("/roms")

        assertEquals(MissingCheckResult(MissingCheckOutcome.CHECKED, flagged = 1, restored = 1), result)
        assertEquals(false, rows.rows.getValue(1).hasFileOnDisk)
        assertEquals(true, rows.rows.getValue(2).hasFileOnDisk)
        assertEquals(true, rows.rows.getValue(3).hasFileOnDisk)
    }

    @Test
    fun `an unreadable rom folder flags nothing`() = runBlocking {
        val rows = FakeRows(listOf(row(1, "/roms/a.sfc"), row(2, "/roms/b.sfc")))
        val result = audit(rows, FakeProbe(folderReadable = false, present = setOf("/roms/b.sfc"))).check("/roms")

        assertEquals(MissingCheckOutcome.FOLDER_UNREACHABLE, result.outcome)
        assertTrue(rows.writes.isEmpty())
    }

    @Test
    fun `every local file missing in one pass flags nothing`() = runBlocking {
        val rows = FakeRows(listOf(row(1, "/roms/a.sfc"), row(2, "/roms/b.sfc"), row(3, null)))
        val result = audit(rows, FakeProbe()).check("/roms")

        assertEquals(MissingCheckOutcome.ALL_MISSING, result.outcome)
        assertTrue(rows.writes.isEmpty())
    }

    @Test
    fun `a file on a volume that cannot answer is left as it was`() = runBlocking {
        val rows = FakeRows(listOf(row(1, "/sd/a.sfc"), row(2, "/roms/b.sfc")))
        val result = audit(rows, FakeProbe(present = setOf("/roms/b.sfc"), unreadable = setOf("/sd/a.sfc"))).check("/roms")

        assertEquals(MissingCheckResult(MissingCheckOutcome.CHECKED), result)
        assertTrue(rows.writes.isEmpty())
    }

    @Test
    fun `a game with no known path counts as missing`() = runBlocking {
        val rows = FakeRows(listOf(row(1, null), row(2, "/roms/b.sfc")))
        audit(rows, FakeProbe(present = setOf("/roms/b.sfc"))).check("/roms")

        assertEquals(listOf(listOf(1L) to false), rows.writes)
    }
}
