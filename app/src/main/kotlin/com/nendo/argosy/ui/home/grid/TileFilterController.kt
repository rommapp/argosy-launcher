package com.nendo.argosy.ui.home.grid

import com.nendo.argosy.domain.model.CompletionStatus
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.FeatureFilterOptions
import com.nendo.argosy.ui.components.FilterOption
import com.nendo.argosy.ui.components.FilterPickerState
import com.nendo.argosy.ui.components.RECENTLY_ADDED_DAYS
import com.nendo.argosy.ui.components.TileFilterRow
import com.nendo.argosy.ui.components.filterChoiceIndex
import com.nendo.argosy.ui.components.selectedFilterKeys
import com.nendo.argosy.ui.components.standingPlatformKeys
import com.nendo.argosy.ui.components.tileFilterRows
import com.nendo.argosy.ui.components.withFilterChoice
import com.nendo.argosy.ui.components.withFilterKeys
import com.nendo.argosy.ui.components.withFilterToggle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Tunes the focused tile's filters from its Tile level cards, and runs the multi-select filter
 * picker those cards open. The picker lives on [CustomGridState.filterPicker]; [retarget] stores a
 * changed target for a tile.
 */
class TileFilterController(
    private val scope: CoroutineScope,
    private val filterOptions: (suspend () -> FeatureFilterOptions)?,
    private val read: () -> CustomGridState,
    private val write: ((CustomGridState) -> CustomGridState) -> Unit,
    private val retarget: (Long, HomeTileTargetRef) -> Unit
) {

    fun setChoice(row: TileFilterRow, index: Int): Boolean = change(row) { withFilterChoice(it, row, index) }

    fun setToggle(row: TileFilterRow, on: Boolean): Boolean = change(row) { withFilterToggle(it, row, on) }

    /**
     * Steps the recently added card one window, stopping at either end.
     */
    fun step(row: TileFilterRow, delta: Int): Boolean {
        val tile = read().focusedTile ?: return false
        val next = filterChoiceIndex(tile.target, row) + delta
        if (next !in RECENTLY_ADDED_DAYS.indices) return false
        return setChoice(row, next)
    }

    private fun change(row: TileFilterRow, transform: (HomeTileTargetRef) -> HomeTileTargetRef): Boolean {
        val tile = read().focusedTile ?: return false
        if (row !in tileFilterRows(tile.target)) return false
        val changed = transform(tile.target)
        if (changed == tile.target) return false
        retarget(tile.id, changed)
        return true
    }

    fun openPicker(row: TileFilterRow) {
        val tile = read().focusedTile ?: return
        if (!row.isMultiSelect || row !in tileFilterRows(tile.target)) return
        write {
            it.copy(
                filterPicker = FilterPickerState(
                    tileId = tile.id,
                    row = row,
                    selected = selectedFilterKeys(tile.target, row)
                )
            )
        }
        scope.launch {
            val featureOptions = if (row == TileFilterRow.PLAY_STATUS) null else filterOptions?.invoke()
            val options = optionsFor(row, featureOptions)
            write { state ->
                val picker = state.filterPicker?.takeIf { it.tileId == tile.id && it.row == row }
                    ?: return@write state
                val selected = if (row == TileFilterRow.PLATFORMS && featureOptions != null) {
                    featureOptions.platforms.standingPlatformKeys(picker.selected)
                } else {
                    picker.selected
                }
                state.copy(filterPicker = picker.copy(options = options, selected = selected, isLoading = false))
            }
        }
    }

    private fun optionsFor(row: TileFilterRow, options: FeatureFilterOptions?): List<FilterOption> {
        if (row == TileFilterRow.PLAY_STATUS) {
            return CompletionStatus.entries.map { FilterOption(key = it.apiValue, labelRes = it.labelRes) }
        }
        if (options == null) return emptyList()
        return when (row) {
            TileFilterRow.PLATFORMS -> options.platforms.map { FilterOption(key = it.id.toString(), label = it.label) }
            TileFilterRow.GENRES -> options.genres.map { FilterOption(key = it, label = it) }
            TileFilterRow.SERIES -> options.series.map { FilterOption(key = it, label = it) }
            TileFilterRow.DEVELOPERS -> options.developers.map { FilterOption(key = it, label = it) }
            else -> emptyList()
        }
    }

    fun move(delta: Int): Boolean {
        val picker = read().filterPicker ?: return false
        if (picker.isLoading) return false
        write { state ->
            val current = state.filterPicker ?: return@write state
            state.copy(filterPicker = current.copy(focusIndex = (current.focusIndex + delta).mod(current.rowCount)))
        }
        return true
    }

    /**
     * Ticks or unticks the option at [index], or the focused row when null. Done stores the ticks
     * and closes the picker.
     */
    fun confirm(index: Int? = null) {
        val picker = read().filterPicker ?: return
        if (picker.isLoading) return
        val row = index ?: picker.focusIndex
        if (row == 0) {
            commit(picker)
            return
        }
        val option = picker.optionAt(row) ?: return
        write { state ->
            val current = state.filterPicker ?: return@write state
            val ticked = if (option.key in current.selected) current.selected - option.key else current.selected + option.key
            state.copy(filterPicker = current.copy(selected = ticked, focusIndex = row))
        }
    }

    fun close() = write { it.copy(filterPicker = null) }

    private fun commit(picker: FilterPickerState) {
        val tile = read().tiles.firstOrNull { it.id == picker.tileId }
        close()
        if (tile == null) return
        val changed = withFilterKeys(tile.target, picker.row, picker.selected)
        if (changed != tile.target) retarget(tile.id, changed)
    }
}
