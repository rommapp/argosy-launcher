package com.nendo.argosy.ui.screens.settings.sections

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageCachesColumnsTest {

    private val info = StorageCachesLayoutInfo(
        storageCachesLayout,
        StorageCachesLayoutState(steamVisible = false, pendingUploadsVisible = false)
    )

    private fun focusOf(item: StorageCachesItem): Int = info.layout.focusIndexOf(item, info.state)

    private fun itemAt(index: Int?): StorageCachesItem? = index?.let { storageCachesItemAtFocusIndex(it, info) }

    private val kept = storageCachesColumnFocusIndices(info, StorageCachesColumn.KEPT)
    private val clearable = storageCachesColumnFocusIndices(info, StorageCachesColumn.CLEARABLE)

    @Test
    fun `the two columns hold every focus stop between them and share none`() {
        val all = info.layout.focusableItems(info.state).indices.toList()

        assertEquals(all, (kept + clearable).sorted())
        assertTrue(kept.intersect(clearable.toSet()).isEmpty())
    }

    @Test
    fun `the settings and the kept rows share the first column and every clear sits in the second`() {
        assertEquals(StorageCachesItem.StateCacheToggle, itemAt(kept.first()))
        assertTrue(itemAt(kept.last()) is StorageCachesItem.InfoRow)
        assertEquals(StorageCachesItem.SaveCacheClear, itemAt(clearable.first()))
        assertTrue(clearable.none { itemAt(it) is StorageCachesItem.InfoRow })
    }

    @Test
    fun `a column draws its header first and never the totals line or a leading gap`() {
        StorageCachesColumn.entries.forEach { column ->
            val items = storageCachesColumnItems(info, column)

            assertTrue(items.first() is StorageCachesItem.Header)
            assertFalse(items.contains(StorageCachesItem.TotalsHead))
        }
    }

    @Test
    fun `down from the last setting lands on the first kept row, not on a clear`() {
        val target = storageCachesColumnStep(info, focusOf(StorageCachesItem.SaveCacheLimit)) { position, _ ->
            position + 1
        }

        assertTrue(itemAt(target) is StorageCachesItem.InfoRow)
    }

    @Test
    fun `up and down stay inside the column at either end`() {
        val top = storageCachesColumnStep(info, clearable.first()) { position, _ -> position - 1 }
        val bottom = storageCachesColumnStep(info, clearable.last()) { position, _ -> position + 1 }

        assertEquals(clearable.first(), top)
        assertEquals(clearable.last(), bottom)
    }

    @Test
    fun `right from a setting lands on the clear at the same height`() {
        val target = storageCachesCrossTarget(info, kept[1], StorageCachesColumn.CLEARABLE)

        assertEquals(clearable[1], target)
    }

    @Test
    fun `left from a clear lands on the first column at the same height`() {
        val target = storageCachesCrossTarget(info, clearable[2], StorageCachesColumn.KEPT)

        assertEquals(kept[2], target)
    }

    @Test
    fun `crossing from below the other column's end lands on its last row`() {
        val longer = if (kept.size > clearable.size) kept else clearable
        val shorter = if (kept.size > clearable.size) clearable else kept
        val toward = if (kept.size > clearable.size) StorageCachesColumn.CLEARABLE else StorageCachesColumn.KEPT

        assertEquals(shorter.last(), storageCachesCrossTarget(info, longer.last(), toward))
    }

    @Test
    fun `a press toward the column focus is already in travels nowhere`() {
        assertNull(storageCachesCrossTarget(info, kept.first(), StorageCachesColumn.KEPT))
        assertNull(storageCachesCrossTarget(info, clearable.first(), StorageCachesColumn.CLEARABLE))
    }

    @Test
    fun `the column without focus rests on the row focus would cross to`() {
        assertEquals(clearable[1], storageCachesColumnAnchor(info, StorageCachesColumn.CLEARABLE, kept[1]))
        assertEquals(kept[1], storageCachesColumnAnchor(info, StorageCachesColumn.KEPT, kept[1]))
        assertEquals(-1, storageCachesColumnAnchor(info, StorageCachesColumn.KEPT, -1))
    }
}
