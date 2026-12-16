package com.nendo.argosy.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardTextBridgeTest {

    private class Field(var text: String, var cursor: Int) : EditorSink {
        val calls = mutableListOf<String>()

        override fun replaceRange(start: Int, end: Int, text: String) {
            calls += "range $start $end $text"
            this.text = this.text.substring(0, start) + text + this.text.substring(end)
            cursor = start + text.length
        }

        override fun replaceAroundCursor(before: Int, after: Int, text: String) {
            calls += "around $before $after $text"
            val start = cursor - before
            this.text = this.text.substring(0, start) + text + this.text.substring(cursor + after)
            cursor = start + text.length
        }

        override fun select(index: Int) {
            calls += "select $index"
            cursor = index
        }

        override fun moveCursor(delta: Int) {
            calls += "move $delta"
            cursor += delta
        }
    }

    @Test
    fun `typing at the end of a shared field inserts only the new character`() {
        val field = Field("hello", 5)
        val bridge = KeyboardTextBridge(field, "hello", 5, fieldOffset = 0)
        bridge.onEdit("hellos", 6)
        assertEquals(listOf("range 5 5 s"), field.calls)
        assertEquals("hellos", field.text)
    }

    @Test
    fun `typing in the middle of a run of equal letters lands at the caret`() {
        val field = Field("aa", 0)
        val bridge = KeyboardTextBridge(field, "aa", 0, fieldOffset = 0)
        bridge.onEdit("aaa", 1)
        assertEquals(listOf("range 0 0 a"), field.calls)
        assertEquals(1, field.cursor)
    }

    @Test
    fun `backspace in a run of equal letters deletes before the caret`() {
        val field = Field("aa", 1)
        val bridge = KeyboardTextBridge(field, "aa", 1, fieldOffset = 0)
        bridge.onEdit("a", 0)
        assertEquals(listOf("range 0 1 "), field.calls)
        assertEquals(0, field.cursor)
    }

    @Test
    fun `a composed syllable replaces the one before it`() {
        val field = Field("가", 1)
        val bridge = KeyboardTextBridge(field, "가", 1, fieldOffset = 0)
        bridge.onEdit("간", 1)
        assertEquals("간", field.text)
        assertEquals(1, field.cursor)
    }

    @Test
    fun `a shared field offset shifts every position`() {
        val field = Field("0123456789hi", 12)
        val bridge = KeyboardTextBridge(field, "hi", 2, fieldOffset = 10)
        bridge.onEdit("hit", 3)
        bridge.onCaretChanged(0)
        assertEquals(listOf("range 12 12 t", "select 10"), field.calls)
        assertEquals("0123456789hit", field.text)
    }

    @Test
    fun `a blind field takes edits at its cursor and moves by steps`() {
        val field = Field("abc", 3)
        val bridge = KeyboardTextBridge(field, "", 0, fieldOffset = null)
        bridge.onEdit("x", 1)
        bridge.onEdit("xy", 2)
        bridge.onCaretChanged(1)
        bridge.onEdit("y", 0)
        assertEquals("abcy", field.text)
        assertEquals(listOf("around 0 0 x", "around 0 0 y", "move -1", "around 1 0 "), field.calls)
    }

    @Test
    fun `only a shared field reports foreign selections`() {
        val shared = KeyboardTextBridge(Field("ab", 2), "ab", 2, fieldOffset = 0)
        assertFalse(shared.isForeignSelection(2, 2))
        assertTrue(shared.isForeignSelection(0, 0))
        assertTrue(shared.isForeignSelection(0, 2))
        val blind = KeyboardTextBridge(Field("ab", 2), "", 0, fieldOffset = null)
        assertFalse(blind.isForeignSelection(0, 0))
    }
}
