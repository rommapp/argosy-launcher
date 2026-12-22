package com.nendo.argosy.data.emulator.config.binding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BindingUndoStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `records survive a save and load, null values included`() {
        val store = BindingUndoStore(temp.newFolder("undo"))
        val records = listOf(
            KeyUndo("/a.cfg", "input_player1_reserved_device", previous = null, written = "e1c4:0001"),
            KeyUndo("/a.cfg", "input_plays_as_device_1", previous = "2", written = null),
            CreatedFileUndo("/b.cfg", "abc123")
        )

        assertTrue(store.save("com.retroarch", records))

        assertEquals(records, store.load("com.retroarch"))
        assertEquals(listOf("com.retroarch"), store.packages())
    }

    @Test
    fun `saving no records clears the package`() {
        val store = BindingUndoStore(temp.newFolder("undo"))
        store.save("com.retroarch", listOf(CreatedFileUndo("/b.cfg", "abc")))

        assertTrue(store.save("com.retroarch", emptyList()))

        assertTrue(store.packages().isEmpty())
        assertTrue(store.load("com.retroarch").isEmpty())
    }

    @Test
    fun `a merged key keeps the value it held before Argosy first wrote it`() {
        val store = BindingUndoStore(temp.newFolder("undo"))
        val first = listOf(KeyUndo("/a.cfg", "k", previous = "user", written = "argosy"))
        val second = listOf(
            KeyUndo("/a.cfg", "k", previous = "changed", written = "argosy2"),
            KeyUndo("/a.cfg", "other", previous = null, written = "1")
        )

        val merged = store.merge(first, second)

        assertEquals(
            listOf(
                KeyUndo("/a.cfg", "k", previous = "user", written = "argosy2"),
                KeyUndo("/a.cfg", "other", previous = null, written = "1")
            ),
            merged
        )
    }
}
