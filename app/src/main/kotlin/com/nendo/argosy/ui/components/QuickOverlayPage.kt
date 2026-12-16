package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Style
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.model.OverlayGroup
import com.nendo.argosy.ui.common.OverlayPageActions
import com.nendo.argosy.ui.common.OverlayPageCommand
import com.nendo.argosy.ui.common.OverlayPageRow
import com.nendo.argosy.ui.common.OverlayPageSection
import com.nendo.argosy.ui.common.OverlayPageUi
import com.nendo.argosy.ui.common.OverlayPlace
import com.nendo.argosy.ui.common.glyph
import com.nendo.argosy.ui.common.nameRes
import com.nendo.argosy.ui.components.overlay.GameOverlayReadings
import com.nendo.argosy.ui.components.overlay.OverlayReadoutCaption
import com.nendo.argosy.ui.components.overlay.OverlayReadoutGrid
import com.nendo.argosy.ui.components.overlay.rememberGameOverlayReadings
import com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost
import com.nendo.argosy.ui.primitives.FocusedEnumPickerRequest
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.rowPaddingHorizontal
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.util.scrollEdgeFade

private sealed interface OverlayPageEntry {
    val key: String

    data class Header(val titleRes: Int) : OverlayPageEntry {
        override val key: String get() = "header_$titleRes"
    }

    data class Item(val index: Int, val row: OverlayPageRow) : OverlayPageEntry {
        override val key: String get() = row.key
    }
}

private fun overlayPageEntries(page: OverlayPageUi): List<OverlayPageEntry> = buildList {
    var section: OverlayPageSection? = null
    page.rows.forEachIndexed { index, row ->
        if (row.section != section) {
            section = row.section
            row.section.titleRes?.let { add(OverlayPageEntry.Header(it)) }
        }
        add(OverlayPageEntry.Item(index, row))
    }
}

@Composable
internal fun QuickOverlayPage(
    overlay: QuickOverlayUi,
    hardware: HardwareStatsUi?,
    controller: QuickSettingsController
) {
    val page = overlay.page
    val pageController = controller.overlayPage
    val entries = remember(page) { overlayPageEntries(page) }
    val listState = rememberLazyListState()
    val rowsFocused = LocalQuickPanelRowsFocused.current
    val focusState = pageController.focus.collectAsState()
    val live by controller.overlayLiveInputs.collectAsState()
    val readings = rememberGameOverlayReadings(
        layout = page.layout,
        sessionStartMs = live.sessionStartMs,
        lastSaveAtMs = live.lastSaveAtMs,
        counterFps = live.fps,
        hardwareReader = null,
        pacing = null
    )
    val focusedEntry by remember(entries) {
        derivedStateOf { entries.indexOfFirst { it is OverlayPageEntry.Item && it.index == focusState.value.row } }
    }
    FocusedScroll(listState = listState, focusedIndex = focusedEntry)

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .scrollEdgeFade(listState),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        items(entries, key = { it.key }) { entry ->
            when (entry) {
                is OverlayPageEntry.Header -> GroupHeader(
                    title = stringResource(entry.titleRes),
                    modifier = Modifier.quickPanelHeaderPadding(),
                    ruled = true,
                    inset = false
                )
                is OverlayPageEntry.Item -> {
                    val focus = focusState.value
                    val isFocused = rowsFocused && focus.row == entry.index
                    QuickOverlayPageRow(
                        row = entry.row,
                        page = page,
                        isFocused = isFocused,
                        focusedChip = if (isFocused) focus.chip else -1,
                        readings = readings,
                        hardware = hardware,
                        onFocus = { chip ->
                            controller.focusRows()
                            pageController.focusRow(entry.row, chip)
                        },
                        controller = pageController
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickOverlayPageRow(
    row: OverlayPageRow,
    page: OverlayPageUi,
    isFocused: Boolean,
    focusedChip: Int,
    readings: GameOverlayReadings,
    hardware: HardwareStatsUi?,
    onFocus: (Int) -> Unit,
    controller: QuickOverlayPageController
) {
    val focusRow = { onFocus(0) }
    when (row) {
        OverlayPageRow.Scope, OverlayPageRow.Detail, OverlayPageRow.Style -> QuickSegmentedRow(
            icon = when (row) {
                OverlayPageRow.Scope -> Icons.Default.SportsEsports
                OverlayPageRow.Detail -> Icons.Default.Layers
                else -> Icons.Default.Style
            },
            label = stringResource(
                when (row) {
                    OverlayPageRow.Scope -> R.string.overlay_page_applies_to
                    OverlayPageRow.Detail -> R.string.overlay_setting_detail
                    else -> R.string.overlay_setting_style
                }
            ),
            options = OverlayPageActions.options(row).map { stringResource(it) },
            selectedIndex = OverlayPageActions.selectedIndex(row, page),
            isFocused = isFocused,
            onFocus = focusRow,
            onSelect = { controller.select(row, it) },
            inline = !LocalQuickPanelNarrow.current
        )

        is OverlayPageRow.Position -> QuickPlaceRow(
            group = row.group,
            place = OverlayPlace.of(page.layout.placement(row.group)),
            isFocused = isFocused,
            onFocus = focusRow,
            onPick = { controller.pickPlace(row.group, it) }
        )

        is OverlayPageRow.Readouts -> {
            val readouts = page.readouts(row.group)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacingSm + rowPaddingHorizontal),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                OverlayReadoutCaption(
                    group = row.group,
                    focused = readouts.getOrNull(focusedChip),
                    hasRoot = page.hasRoot
                )
                OverlayReadoutGrid(
                    readouts = readouts,
                    layout = page.layout,
                    readings = readings,
                    hardware = hardware,
                    focusedChip = focusedChip,
                    onChipClick = { index ->
                        onFocus(index)
                        readouts.getOrNull(index)?.let { controller.setReadout(it, !it.isOn(page.layout)) }
                    }
                )
            }
        }

        OverlayPageRow.Drag -> QuickToggleRow(
            icon = Icons.Default.OpenWith,
            label = stringResource(R.string.overlay_setting_draggable),
            checked = page.layout.draggable,
            isFocused = isFocused,
            onFocus = focusRow,
            onToggle = controller::setDraggable
        )

        OverlayPageRow.SaveChanges -> QuickDetailRow(
            icon = Icons.Default.Save,
            label = stringResource(R.string.overlay_setting_save_per_game),
            isFocused = isFocused,
            onClick = {
                focusRow()
                controller.run(OverlayPageCommand.Save)
            }
        )

        OverlayPageRow.ClearPerGame -> QuickDetailRow(
            icon = Icons.Default.Restore,
            label = stringResource(R.string.overlay_setting_clear_per_game),
            isFocused = isFocused,
            onClick = {
                focusRow()
                controller.run(OverlayPageCommand.AskClear)
            }
        )
    }
}

@Composable
private fun QuickPlaceRow(
    group: OverlayGroup,
    place: OverlayPlace,
    isFocused: Boolean,
    onFocus: () -> Unit,
    onPick: (OverlayPlace) -> Unit
) {
    var listOpen by remember { mutableStateOf(false) }
    val label = stringResource(group.nameRes)
    FocusedEnumPickerRequest(isFocused = isFocused, canOpen = true) { listOpen = true }
    QuickDetailRow(
        icon = place.glyph,
        label = label,
        isFocused = isFocused,
        onClick = {
            onFocus()
            listOpen = true
        },
        valueText = stringResource(place.labelRes)
    )
    EnumPickerModal(
        title = label,
        options = OverlayPlace.entries.map { stringResource(it.labelRes) },
        selectedIndex = place.ordinal,
        onSelect = { index ->
            listOpen = false
            onPick(OverlayPlace.entries[index])
        },
        onDismiss = { listOpen = false },
        visible = listOpen,
        optionLeading = { index -> RowIcon(icon = OverlayPlace.entries[index].glyph, focused = false) }
    )
}

@Composable
fun QuickOverlayModals(controller: QuickOverlayPageController) {
    val prompt by controller.clearPrompt.collectAsState()
    ArgosyConfirmModalHost(
        visible = prompt,
        title = stringResource(R.string.overlay_page_clear_title),
        message = stringResource(R.string.overlay_page_clear_message),
        confirmLabel = stringResource(R.string.overlay_page_clear_confirm),
        onConfirm = controller::confirmClear,
        onDismiss = controller::dismissClear,
        destructive = true
    )
}
