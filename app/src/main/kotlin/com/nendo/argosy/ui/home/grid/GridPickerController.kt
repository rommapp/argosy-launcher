package com.nendo.argosy.ui.home.grid

import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.GridPickerKind

/**
 * One set of commands for whichever full-screen picker is open over the grid, so the gamepad and
 * touch drive every picker the same way. Each command answers false when it did nothing.
 */
class GridPickerController(
    private val grid: CustomGridCoordinator,
    private val filters: TileFilterController,
    private val read: () -> CustomGridState,
    private val write: ((CustomGridState) -> CustomGridState) -> Unit
) {

    val kind: GridPickerKind? get() = read().activePicker

    fun move(delta: Int): Boolean = when (kind) {
        GridPickerKind.TILE -> moveTilePicker(delta)
        GridPickerKind.PAGE -> {
            grid.movePageChooserFocus(delta)
            true
        }
        GridPickerKind.FOLDER -> {
            grid.moveFolderChooserFocus(delta)
            true
        }
        GridPickerKind.FILTER -> filters.move(delta)
        null -> false
    }

    private fun moveTilePicker(delta: Int): Boolean {
        val current = read()
        val hasTabs = current.pickerCategories.size > 1
        when {
            current.pickerTabsFocused -> {
                if (delta < 0) return false
                write { it.copy(pickerTabsFocused = false, pickerSearchFocused = true) }
            }
            current.pickerSearchFocused && delta < 0 -> {
                if (!hasTabs) return false
                write { it.copy(pickerTabsFocused = true, pickerSearchFocused = false) }
            }
            else -> grid.movePickerFocus(delta)
        }
        return true
    }

    /**
     * Left and Right change source while the tab row holds the cursor.
     */
    fun moveSideways(delta: Int): Boolean {
        val current = read()
        if (current.activePicker != GridPickerKind.TILE || !current.pickerTabsFocused) return false
        return cycleTab(delta)
    }

    fun cycleTab(delta: Int): Boolean {
        val current = read()
        if (current.activePicker != GridPickerKind.TILE || current.pickerCategories.size < 2) return false
        grid.cyclePickerCategory(delta)
        return true
    }

    fun selectTab(index: Int) {
        val current = read()
        if (current.activePicker != GridPickerKind.TILE) return
        val category = current.pickerCategories.getOrNull(index) ?: return
        grid.setPickerCategory(category)
    }

    fun confirm() {
        when (kind) {
            GridPickerKind.TILE -> if (read().pickerTabsFocused) {
                write { it.copy(pickerTabsFocused = false, pickerSearchFocused = false) }
            } else {
                grid.confirmPickerSelection()
            }
            GridPickerKind.PAGE -> grid.confirmPageChooser()
            GridPickerKind.FOLDER -> grid.confirmFolderChooser()
            GridPickerKind.FILTER -> filters.confirm()
            null -> Unit
        }
    }

    fun selectRow(index: Int) {
        when (kind) {
            GridPickerKind.TILE -> read().pickerEntries.getOrNull(index)?.let(grid::selectPickerEntry)
            GridPickerKind.PAGE -> {
                grid.focusPageChooserEntry(index)
                grid.confirmPageChooser()
            }
            GridPickerKind.FOLDER -> grid.confirmFolderChooser(index)
            GridPickerKind.FILTER -> filters.confirm(index)
            null -> Unit
        }
    }

    fun back() {
        when (kind) {
            GridPickerKind.TILE -> if (!grid.backOutOfPickerLibrary()) grid.backFromPicker()
            GridPickerKind.PAGE -> grid.backOutOfPageChooser()
            GridPickerKind.FOLDER -> grid.closeFolderChooser()
            GridPickerKind.FILTER -> filters.close()
            null -> Unit
        }
    }

    fun dismiss() {
        when (kind) {
            GridPickerKind.TILE -> grid.closePicker()
            GridPickerKind.PAGE -> grid.closePageChooser()
            GridPickerKind.FOLDER -> grid.closeFolderChooser()
            GridPickerKind.FILTER -> filters.close()
            null -> Unit
        }
    }

    fun openSearch(): Boolean = when (kind) {
        GridPickerKind.TILE -> {
            write { it.copy(pickerTabsFocused = false) }
            grid.openPickerSearch()
            true
        }
        GridPickerKind.PAGE -> if (read().pageChooser?.offersSearch == true) {
            grid.openPageChooserKeyboard()
            true
        } else {
            false
        }
        else -> false
    }

    fun closeKeyboard() {
        when (kind) {
            GridPickerKind.TILE -> grid.closePickerKeyboard()
            GridPickerKind.PAGE -> grid.closePageChooserKeyboard()
            else -> Unit
        }
    }

    fun setQuery(query: String) {
        when (kind) {
            GridPickerKind.TILE -> grid.setPickerQuery(query)
            GridPickerKind.PAGE -> grid.setPageChooserQuery(query)
            else -> Unit
        }
    }

    fun jumpLetter(forward: Boolean): Boolean {
        if (kind != GridPickerKind.TILE) return false
        grid.jumpPickerLetter(forward)
        return true
    }
}
