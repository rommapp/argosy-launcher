package com.nendo.argosy.ui.components

import com.nendo.argosy.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorRowFittingTest {

    @Test
    fun `a picker row without a subtitle or picture takes one line`() {
        assertTrue(PickerRow(key = "a", title = "Launcher music").isSingleLine)
        assertTrue(PickerRow(key = "b", title = "Track", subtitle = " ").isSingleLine)
    }

    @Test
    fun `a subtitle or a picture keeps the two line height`() {
        assertFalse(PickerRow(key = "a", title = "Track", subtitle = "Ico").isSingleLine)
        assertFalse(PickerRow(key = "b", titleRes = R.string.ui_folder_chooser_new, subtitleRes = R.string.ui_folder_chooser_new_subtitle).isSingleLine)
        assertFalse(PickerRow(key = "c", title = "None", themeSubtitle = "The launcher's own backdrop").isSingleLine)
        assertFalse(PickerRow(key = "d", title = "Ico", imagePath = "/c.png").isSingleLine)
        assertFalse(PickerRow(key = "e", title = "Files", packageName = "com.example").isSingleLine)
        assertFalse(PickerRow(key = "f", title = "Film", posterUrl = "https://h/p.jpg").isSingleLine)
    }

    @Test
    fun `stat rows that fit under the title all show`() {
        assertEquals(3, fittingStatRows(available = 100, headerHeights = listOf(20, 16), statHeights = listOf(16, 16, 16), gap = 4))
    }

    @Test
    fun `the rows that would cross the bottom drop from the bottom up`() {
        assertEquals(2, fittingStatRows(available = 80, headerHeights = listOf(20, 16), statHeights = listOf(16, 16, 16), gap = 4))
        assertEquals(1, fittingStatRows(available = 79, headerHeights = listOf(20, 16), statHeights = listOf(16, 16, 16), gap = 4))
        assertEquals(1, fittingStatRows(available = 60, headerHeights = listOf(20, 16), statHeights = listOf(16, 16, 16), gap = 4))
        assertEquals(0, fittingStatRows(available = 50, headerHeights = listOf(20, 16), statHeights = listOf(16, 16, 16), gap = 4))
    }

    @Test
    fun `a row exactly filling the space fits and with no header the first row takes no gap`() {
        assertEquals(1, fittingStatRows(available = 60, headerHeights = listOf(20, 16), statHeights = listOf(16), gap = 4))
        assertEquals(2, fittingStatRows(available = 36, headerHeights = emptyList(), statHeights = listOf(16, 16), gap = 4))
    }

    @Test
    fun `a taller row ahead of shorter ones stops the run`() {
        assertEquals(0, fittingStatRows(available = 50, headerHeights = listOf(20), statHeights = listOf(40, 8), gap = 4))
    }

    @Test
    fun `the preview cell fits the tighter axis`() {
        assertEquals(96f, previewCellSize(width = 200f, height = 100f, columns = 2, rows = 1, gap = 8f), 0.001f)
        assertEquals(46f, previewCellSize(width = 400f, height = 100f, columns = 1, rows = 2, gap = 8f), 0.001f)
        assertEquals(0f, previewCellSize(width = 0f, height = 100f, columns = 1, rows = 1, gap = 8f), 0.001f)
        assertEquals(0f, previewCellSize(width = 100f, height = 100f, columns = 0, rows = 1, gap = 8f), 0.001f)
    }
}
