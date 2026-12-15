package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.model.OverlayGroup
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
import com.nendo.argosy.ui.components.EnumPickerModal
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.SegmentedPreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.components.overlay.GameOverlayReadings
import com.nendo.argosy.ui.components.overlay.OverlayReadoutCaption
import com.nendo.argosy.ui.components.overlay.OverlayReadoutGrid
import com.nendo.argosy.ui.components.overlay.OverlayScreenMap
import com.nendo.argosy.ui.components.overlay.rememberOverlaySampleReadings
import com.nendo.argosy.ui.primitives.FocusedEnumPickerRequest
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.rowPaddingHorizontal
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.LocalSettingsTouchFocus
import com.nendo.argosy.ui.screens.settings.components.SettingsRowTapArea
import com.nendo.argosy.ui.screens.settings.overlayEditedGroup
import com.nendo.argosy.ui.screens.settings.overlayEditorFocus
import com.nendo.argosy.ui.theme.AspectRatioClass
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private sealed interface OverlayEditorEntry {
    val key: String

    data class Header(val titleRes: Int) : OverlayEditorEntry {
        override val key: String get() = "header_$titleRes"
    }

    data class Item(val index: Int, val row: OverlayPageRow) : OverlayEditorEntry {
        override val key: String get() = row.key
    }
}

private fun overlayEditorEntries(page: OverlayPageUi): List<OverlayEditorEntry> = buildList {
    var section: OverlayPageSection? = null
    page.rows.forEachIndexed { index, row ->
        if (row.section != section) {
            section = row.section
            row.section.titleRes?.let { add(OverlayEditorEntry.Header(it)) }
        }
        add(OverlayEditorEntry.Item(index, row))
    }
}

@Composable
fun OverlayEditorSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val page = uiState.overlay.page
    val focus = uiState.overlayEditorFocus
    val entries = remember(page) { overlayEditorEntries(page) }
    val readings = rememberOverlaySampleReadings(page.layout)
    val listState = rememberLazyListState()
    val tokens = ComponentDefaults.OverlayPage
    val narrow = LocalUiScale.current.aspectRatioClass.let {
        it != AspectRatioClass.ULTRA_WIDE && it != AspectRatioClass.WIDE
    }
    val columnWidth = if (narrow) tokens.editorColumnWidthNarrowDp.dp else tokens.editorColumnWidthDp.dp
    val mapWidth = if (narrow) tokens.mapWidthNarrowDp.dp else tokens.mapWidthDp.dp
    val focusedEntry = entries.indexOfFirst { it is OverlayEditorEntry.Item && it.index == focus.row }

    FocusedScroll(
        listState = listState,
        focusedIndex = focusedEntry,
        isTouchMode = LocalSettingsTouchFocus.current.isTouchMode
    )

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimens.spacingMd),
        horizontalArrangement = Arrangement.spacedBy(tokens.editorPaneGapDp.dp)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .widthIn(max = columnWidth)
                .weight(1.5f, fill = false)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            items(entries, key = { it.key }) { entry ->
                when (entry) {
                    is OverlayEditorEntry.Header -> GroupHeader(
                        title = stringResource(entry.titleRes),
                        modifier = Modifier.padding(vertical = Dimens.spacingXs),
                        inset = false
                    )
                    is OverlayEditorEntry.Item -> SettingsRowTapArea(entry.index) {
                        val isFocused = focus.row == entry.index
                        OverlayEditorRow(
                            row = entry.row,
                            page = page,
                            isFocused = isFocused,
                            focusedChip = if (isFocused) focus.chip else -1,
                            readings = readings,
                            onFocus = { chip -> viewModel.focusOverlayEditor(OverlayPageFocus(entry.index, chip)) },
                            onRun = viewModel::runOverlayCommand
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            contentAlignment = Alignment.TopCenter
        ) {
            OverlayScreenMap(
                layout = page.layout,
                readings = readings,
                outlined = overlayEditedGroup(page, focus),
                backdropPath = uiState.overlay.backdropPath,
                modifier = Modifier.widthIn(max = mapWidth).fillMaxWidth(),
                onPlaceTap = viewModel::tapOverlayMap
            )
        }
    }
}

@Composable
private fun OverlayEditorRow(
    row: OverlayPageRow,
    page: OverlayPageUi,
    isFocused: Boolean,
    focusedChip: Int,
    readings: GameOverlayReadings,
    onFocus: (Int) -> Unit,
    onRun: (OverlayPageCommand?) -> Unit
) {
    when (row) {
        OverlayPageRow.Detail, OverlayPageRow.Style -> SegmentedPreference(
            title = stringResource(
                if (row == OverlayPageRow.Detail) R.string.overlay_setting_detail else R.string.overlay_setting_style
            ),
            options = OverlayPageActions.options(row).map { stringResource(it) },
            selectedIndex = OverlayPageActions.selectedIndex(row, page),
            isFocused = isFocused,
            onSelect = {
                onFocus(0)
                onRun(OverlayPageActions.select(row, it, page))
            }
        )

        is OverlayPageRow.Position -> OverlayPlaceRow(
            group = row.group,
            place = OverlayPlace.of(page.layout.placement(row.group)),
            isFocused = isFocused,
            onFocus = { onFocus(0) },
            onPick = { onRun(OverlayPageActions.pickPlace(row.group, it)) }
        )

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
                    onFocus(chip)
                    onRun(readouts.getOrNull(chip)?.let { OverlayPageActions.toggle(it, page.layout) })
                }
            )
        }

        OverlayPageRow.Drag -> SwitchPreference(
            title = stringResource(R.string.overlay_setting_draggable),
            isEnabled = page.layout.draggable,
            isFocused = isFocused,
            onToggle = {
                onFocus(0)
                onRun(OverlayPageActions.setDraggable(it))
            }
        )

        OverlayPageRow.Scope, OverlayPageRow.SaveChanges, OverlayPageRow.ClearPerGame -> Unit
    }
}

@Composable
private fun OverlayPlaceRow(
    group: OverlayGroup,
    place: OverlayPlace,
    isFocused: Boolean,
    onFocus: () -> Unit,
    onPick: (OverlayPlace) -> Unit
) {
    var listOpen by remember { mutableStateOf(false) }
    val label = stringResource(group.nameRes)
    FocusedEnumPickerRequest(isFocused = isFocused, canOpen = true) { listOpen = true }
    ActionPreference(
        title = label,
        icon = place.glyph,
        isFocused = isFocused,
        trailingText = stringResource(place.labelRes),
        onClick = {
            onFocus()
            listOpen = true
        }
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
