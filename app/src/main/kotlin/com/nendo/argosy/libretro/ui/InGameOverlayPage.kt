package com.nendo.argosy.libretro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.hardware.HardwareStatsReader
import com.nendo.argosy.ui.common.OverlayPageActions
import com.nendo.argosy.ui.common.OverlayPageCommand
import com.nendo.argosy.ui.common.OverlayPageFocus
import com.nendo.argosy.ui.common.OverlayPageRow
import com.nendo.argosy.ui.common.OverlayPageSection
import com.nendo.argosy.ui.common.OverlayPageUi
import com.nendo.argosy.ui.common.OverlayPlace
import com.nendo.argosy.ui.common.glyph
import com.nendo.argosy.ui.common.nameRes
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.SegmentedPreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.components.overlay.GameOverlayReadings
import com.nendo.argosy.ui.components.overlay.OverlayLiveInputs
import com.nendo.argosy.ui.components.overlay.OverlayReadoutCaption
import com.nendo.argosy.ui.components.overlay.OverlayReadoutGrid
import com.nendo.argosy.ui.components.overlay.rememberGameOverlayReadings
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.rowPaddingHorizontal
import com.nendo.argosy.ui.theme.Dimens

private sealed interface InGameOverlayEntryItem {
    val key: String

    data class Header(val titleRes: Int) : InGameOverlayEntryItem {
        override val key: String get() = "header_$titleRes"
    }

    data class Item(val index: Int, val row: OverlayPageRow) : InGameOverlayEntryItem {
        override val key: String get() = row.key
    }
}

private fun inGameOverlayEntries(page: OverlayPageUi): List<InGameOverlayEntryItem> = buildList {
    add(InGameOverlayEntryItem.Header(R.string.overlay_page_title))
    var section: OverlayPageSection? = null
    page.rows.forEachIndexed { index, row ->
        if (row.section != section) {
            section = row.section
            row.section.titleRes?.let { add(InGameOverlayEntryItem.Header(it)) }
        }
        add(InGameOverlayEntryItem.Item(index, row))
    }
}

@Composable
internal fun InGameOverlayPage(
    page: OverlayPageUi,
    focus: () -> OverlayPageFocus?,
    live: OverlayLiveInputs,
    hardwareReader: HardwareStatsReader?,
    listState: LazyListState,
    onFocus: (OverlayPageFocus) -> Unit,
    onRun: (OverlayPageCommand?) -> Unit
) {
    val entries = remember(page) { inGameOverlayEntries(page) }
    val readings = rememberGameOverlayReadings(
        layout = page.layout,
        sessionStartMs = live.sessionStartMs,
        lastSaveAtMs = live.lastSaveAtMs,
        counterFps = live.fps,
        hardwareReader = hardwareReader,
        pacing = null
    )
    val currentFocus = rememberUpdatedState(focus)
    val focusedEntry by remember(entries) {
        derivedStateOf {
            val row = currentFocus.value()?.row
            entries.indexOfFirst { it is InGameOverlayEntryItem.Item && it.index == row }
        }
    }
    FocusedScroll(listState = listState, focusedIndex = focusedEntry)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        items(entries, key = { it.key }) { entry ->
            when (entry) {
                is InGameOverlayEntryItem.Header -> GroupHeader(
                    title = stringResource(entry.titleRes),
                    ruled = true,
                    modifier = Modifier.padding(vertical = Dimens.spacingXs)
                )
                is InGameOverlayEntryItem.Item -> {
                    val rowFocus = focus()
                    val isFocused = rowFocus?.row == entry.index
                    val run: (OverlayPageCommand?) -> Unit = { command ->
                        onFocus(OverlayPageFocus(entry.index))
                        onRun(command)
                    }
                    InGameOverlayPageRow(
                        row = entry.row,
                        page = page,
                        isFocused = isFocused,
                        focusedChip = if (isFocused) rowFocus?.chip ?: -1 else -1,
                        onChip = { chip, command ->
                            onFocus(OverlayPageFocus(entry.index, chip))
                            onRun(command)
                        },
                        onRun = run,
                        readings = readings
                    )
                }
            }
        }
    }
}

@Composable
private fun InGameOverlayPageRow(
    row: OverlayPageRow,
    page: OverlayPageUi,
    isFocused: Boolean,
    focusedChip: Int,
    onChip: (Int, OverlayPageCommand?) -> Unit,
    onRun: (OverlayPageCommand?) -> Unit,
    readings: GameOverlayReadings
) {
    when (row) {
        OverlayPageRow.Scope, OverlayPageRow.Detail, OverlayPageRow.Style -> SegmentedPreference(
            title = stringResource(
                when (row) {
                    OverlayPageRow.Scope -> R.string.overlay_page_applies_to
                    OverlayPageRow.Detail -> R.string.overlay_setting_detail
                    else -> R.string.overlay_setting_style
                }
            ),
            options = OverlayPageActions.options(row).map { stringResource(it) },
            selectedIndex = OverlayPageActions.selectedIndex(row, page),
            isFocused = isFocused,
            onSelect = { onRun(OverlayPageActions.select(row, it, page)) }
        )

        is OverlayPageRow.Position -> {
            val place = OverlayPlace.of(page.layout.placement(row.group))
            ActionPreference(
                title = stringResource(row.group.nameRes),
                icon = place.glyph,
                isFocused = isFocused,
                trailingText = stringResource(place.labelRes),
                onClick = { onRun(OverlayPageCommand.OpenPlaces(row.group)) }
            )
        }

        is OverlayPageRow.Readouts -> Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = rowPaddingHorizontal),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            val readouts = page.readouts(row.group)
            OverlayReadoutCaption(
                group = row.group,
                focused = readouts.getOrNull(focusedChip),
                hasRoot = page.hasRoot
            )
            OverlayReadoutGrid(
                readouts = readouts,
                layout = page.layout,
                readings = readings,
                hardware = readings.hardware,
                focusedChip = focusedChip,
                onChipClick = { chip ->
                    onChip(chip, readouts.getOrNull(chip)?.let { OverlayPageActions.toggle(it, page.layout) })
                }
            )
        }

        OverlayPageRow.Drag -> SwitchPreference(
            title = stringResource(R.string.overlay_setting_draggable),
            isEnabled = page.layout.draggable,
            isFocused = isFocused,
            onToggle = { onRun(OverlayPageActions.setDraggable(it)) }
        )

        OverlayPageRow.SaveChanges -> ActionPreference(
            title = stringResource(R.string.overlay_setting_save_per_game),
            icon = Icons.Default.Save,
            isFocused = isFocused,
            onClick = { onRun(OverlayPageCommand.Save) }
        )

        OverlayPageRow.ClearPerGame -> ActionPreference(
            title = stringResource(R.string.overlay_setting_clear_per_game),
            icon = Icons.Default.Restore,
            isFocused = isFocused,
            isDangerous = true,
            onClick = { onRun(OverlayPageCommand.AskClear) }
        )
    }
}
