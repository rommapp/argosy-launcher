package com.nendo.argosy.ime

/**
 * The edits another app's text field accepts. [replaceRange] works in the field's own offsets;
 * [replaceAroundCursor] deletes [before] characters before the cursor and [after] after it, then
 * types the text there.
 */
interface EditorSink {
    fun replaceRange(start: Int, end: Int, text: String)
    fun replaceAroundCursor(before: Int, after: Int, text: String)
    fun select(index: Int)
    fun moveCursor(delta: Int)
}

/**
 * Turns the keyboard's whole-text edits into edits on another app's field. With [fieldOffset] the
 * field shared its text, starting at that offset, and every edit is placed by position; without it
 * the field is blind, edits land at the field's cursor, and the cursor moves by arrow presses.
 */
class KeyboardTextBridge(
    private val sink: EditorSink,
    initialText: String,
    initialCaret: Int,
    private val fieldOffset: Int?
) {
    var text: String = initialText
        private set
    var caret: Int = initialCaret.coerceIn(0, initialText.length)
        private set

    fun onEdit(next: String, nextCaret: Int) {
        val target = nextCaret.coerceIn(0, next.length)
        if (next == text) {
            onCaretChanged(target)
            return
        }
        val oldLength = text.length
        val suffix = minOf(commonSuffix(text, next), next.length - target)
        val prefix = minOf(commonPrefix(text, next), target, oldLength - suffix, next.length - suffix)
        val inserted = next.substring(prefix, next.length - suffix)
        if (fieldOffset != null) {
            sink.replaceRange(fieldOffset + prefix, fieldOffset + oldLength - suffix, inserted)
        } else {
            val before = (caret - prefix).coerceAtLeast(0)
            val after = (oldLength - suffix - caret).coerceAtLeast(0)
            sink.replaceAroundCursor(before, after, inserted)
        }
        text = next
        caret = prefix + inserted.length
        onCaretChanged(target)
    }

    fun onCaretChanged(next: Int) {
        val target = next.coerceIn(0, text.length)
        if (target == caret) return
        if (fieldOffset != null) sink.select(fieldOffset + target) else sink.moveCursor(target - caret)
        caret = target
    }

    /**
     * Whether a selection the field reports is one this bridge did not make, meaning the app
     * changed its own text or cursor. A blind field never reports one the bridge can place.
     */
    fun isForeignSelection(selectionStart: Int, selectionEnd: Int): Boolean {
        val offset = fieldOffset ?: return false
        return selectionStart != selectionEnd || selectionStart != offset + caret
    }

    fun adopt(fieldText: String, fieldCaret: Int) {
        text = fieldText
        caret = fieldCaret.coerceIn(0, fieldText.length)
    }

    private fun commonPrefix(a: String, b: String): Int {
        val limit = minOf(a.length, b.length)
        var i = 0
        while (i < limit && a[i] == b[i]) i++
        return i
    }

    private fun commonSuffix(a: String, b: String): Int {
        val limit = minOf(a.length, b.length)
        var i = 0
        while (i < limit && a[a.length - 1 - i] == b[b.length - 1 - i]) i++
        return i
    }
}
