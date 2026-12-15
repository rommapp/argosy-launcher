package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayDetail
import com.nendo.argosy.ui.common.OverlaySettingRow
import com.nendo.argosy.ui.common.OverlaySettingRows
import com.nendo.argosy.ui.components.SegmentedPreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.stepOption
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.settingsRowItems

internal val overlayRowCatalog: List<OverlaySettingRow>
    get() = OverlaySettingRows.visible(
        layout = GameOverlayLayout(enabled = true, detail = OverlayDetail.EXPANDED),
        canDrag = true,
        hasRoot = true
    )

@Composable
internal fun OverlaySettingRowView(
    row: OverlaySettingRow,
    layout: GameOverlayLayout,
    isFocused: Boolean,
    viewModel: SettingsViewModel
) {
    when (row) {
        is OverlaySettingRow.Toggle -> SwitchPreference(
            title = stringResource(row.label),
            subtitle = row.description?.let { stringResource(it) },
            isEnabled = row.isOn(layout),
            isFocused = isFocused,
            onToggle = { on -> viewModel.editOverlay { row.set(it, on) } }
        )
        is OverlaySettingRow.Choice -> SegmentedPreference(
            title = stringResource(row.label),
            options = row.options.map { stringResource(it) },
            selectedIndex = row.selected(layout),
            isFocused = isFocused,
            onSelect = { index -> viewModel.editOverlay { row.select(it, index) } }
        )
    }
}

internal fun LazyListScope.overlaySettingRowItems(
    rows: List<OverlaySettingRow>,
    layout: GameOverlayLayout,
    firstFocusIndex: Int,
    focusedIndex: Int,
    viewModel: SettingsViewModel
) {
    settingsRowItems(
        items = rows,
        key = { it.key },
        focusIndexOf = { firstFocusIndex + rows.indexOf(it) }
    ) { row ->
        OverlaySettingRowView(
            row = row,
            layout = layout,
            isFocused = focusedIndex == firstFocusIndex + rows.indexOf(row),
            viewModel = viewModel
        )
    }
}

internal fun overlayRowConfirm(viewModel: SettingsViewModel, row: OverlaySettingRow): InputResult = when (row) {
    is OverlaySettingRow.Toggle -> {
        viewModel.editOverlay { row.set(it, !row.isOn(it)) }
        InputResult.HANDLED
    }
    is OverlaySettingRow.Choice -> InputResult.handled(SoundType.SILENT)
}

internal fun overlayRowAdjust(
    viewModel: SettingsViewModel,
    row: OverlaySettingRow,
    layout: GameOverlayLayout,
    direction: Int
): InputResult = when (row) {
    is OverlaySettingRow.Choice -> stepOption(row.options.indices.toList(), row.selected(layout), direction) { index ->
        viewModel.editOverlay { row.select(it, index) }
    }
    else -> InputResult.UNHANDLED
}
