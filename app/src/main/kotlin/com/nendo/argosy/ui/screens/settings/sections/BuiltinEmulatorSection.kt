package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.common.OverlaySettingRow
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.SegmentedPreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.screens.settings.ARCHITECTURE_OPTIONS
import com.nendo.argosy.ui.screens.settings.components.LocalSettingsTouchFocus
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.screens.settings.components.settingsRowItem
import com.nendo.argosy.ui.screens.settings.EmulatorState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.screens.settings.search.SearchableSetting
import com.nendo.argosy.ui.theme.Dimens

internal enum class BuiltinEmulatorItem(
    val key: String,
    @StringRes override val labelRes: Int
) : SearchableSetting {
    ENABLE("builtin_toggle", R.string.settings_builtin_enable_title),
    ARCHITECTURE("builtin_architecture", R.string.settings_builtin_architecture_title),
    VIDEO("builtin_video", R.string.settings_builtin_video_title),
    CONTROLS("builtin_controls", R.string.settings_builtin_controls_title),
    SAVES("builtin_saves", R.string.settings_builtin_saves_title),
    CORE_MANAGEMENT("builtin_cores", R.string.settings_builtin_cores_title),
    CORE_OPTIONS("builtin_core_options", R.string.settings_builtin_core_options_title),
    TWO_COLUMN("builtin_two_column_menu", R.string.settings_builtin_two_column_title);

    val focusIndex: Int get() = ordinal

    fun isShown(emulators: EmulatorState): Boolean = when (this) {
        ENABLE -> true
        else -> emulators.builtinLibretroEnabled
    }
}

internal val builtinEmulatorLayout = SettingsLayout<BuiltinEmulatorItem, EmulatorState>(
    allItems = BuiltinEmulatorItem.entries,
    isFocusable = { true },
    visibleWhen = { item, emulators -> item.isShown(emulators) }
)

internal fun builtinOverlayRows(state: SettingsUiState): List<OverlaySettingRow> =
    if (state.emulators.builtinLibretroEnabled) state.overlay.rows else emptyList()

internal fun builtinOverlayFirstFocusIndex(state: SettingsUiState): Int =
    builtinEmulatorLayout.focusableItems(state.emulators).size

internal fun builtinOverlayRowAt(focusIndex: Int, state: SettingsUiState): OverlaySettingRow? =
    builtinOverlayRows(state).getOrNull(focusIndex - builtinOverlayFirstFocusIndex(state))

internal fun builtinEmulatorMaxFocusIndex(state: SettingsUiState): Int =
    (builtinOverlayFirstFocusIndex(state) + builtinOverlayRows(state).size - 1).coerceAtLeast(0)

@Composable
fun BuiltinEmulatorSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val emulators = uiState.emulators
    val builtinEnabled = emulators.builtinLibretroEnabled
    val listState = rememberLazyListState()
    val overlayRows = remember(uiState.overlay, builtinEnabled) { builtinOverlayRows(uiState) }
    val overlayFirstFocusIndex = builtinOverlayFirstFocusIndex(uiState)

    val overlayHeaderOffset =
        if (overlayRows.isNotEmpty() && uiState.focusedIndex >= overlayFirstFocusIndex) 1 else 0

    FocusedScroll(
        listState = listState,
        focusedIndex = uiState.focusedIndex + overlayHeaderOffset,
        isTouchMode = LocalSettingsTouchFocus.current.isTouchMode
    )

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        settingsRowItem(key = BuiltinEmulatorItem.ENABLE.key, focusIndex = BuiltinEmulatorItem.ENABLE.focusIndex) {
            SwitchPreference(
                title = stringResource(BuiltinEmulatorItem.ENABLE.labelRes),
                subtitle = stringResource(R.string.settings_builtin_enable_subtitle),
                isEnabled = builtinEnabled,
                isFocused = uiState.focusedIndex == BuiltinEmulatorItem.ENABLE.focusIndex,
                onToggle = { viewModel.setBuiltinLibretroEnabled(it) }
            )
        }
        if (BuiltinEmulatorItem.ARCHITECTURE.isShown(emulators)) {
            settingsRowItem(
                key = BuiltinEmulatorItem.ARCHITECTURE.key,
                focusIndex = BuiltinEmulatorItem.ARCHITECTURE.focusIndex
            ) {
                val architectureOptions = remember { ARCHITECTURE_OPTIONS }
                SegmentedPreference(
                    title = stringResource(BuiltinEmulatorItem.ARCHITECTURE.labelRes),
                    options = architectureOptions,
                    selectedIndex = architectureOptions.indexOf(emulators.architectureDisplay),
                    isFocused = uiState.focusedIndex == BuiltinEmulatorItem.ARCHITECTURE.focusIndex,
                    onSelect = { viewModel.setBuiltinArchitecture(architectureOptions[it]) }
                )
            }
            settingsRowItem(key = BuiltinEmulatorItem.VIDEO.key, focusIndex = BuiltinEmulatorItem.VIDEO.focusIndex) {
                ActionPreference(
                    title = stringResource(BuiltinEmulatorItem.VIDEO.labelRes),
                    subtitle = stringResource(R.string.settings_builtin_video_subtitle),
                    isFocused = uiState.focusedIndex == BuiltinEmulatorItem.VIDEO.focusIndex,
                    onClick = {
                        viewModel.setFocusIndex(BuiltinEmulatorItem.VIDEO.focusIndex)
                        viewModel.navigateToBuiltinVideo()
                    }
                )
            }
            settingsRowItem(key = BuiltinEmulatorItem.CONTROLS.key, focusIndex = BuiltinEmulatorItem.CONTROLS.focusIndex) {
                ActionPreference(
                    title = stringResource(BuiltinEmulatorItem.CONTROLS.labelRes),
                    subtitle = stringResource(R.string.settings_builtin_controls_subtitle),
                    isFocused = uiState.focusedIndex == BuiltinEmulatorItem.CONTROLS.focusIndex,
                    onClick = {
                        viewModel.setFocusIndex(BuiltinEmulatorItem.CONTROLS.focusIndex)
                        viewModel.navigateToBuiltinControls()
                    }
                )
            }
            settingsRowItem(key = BuiltinEmulatorItem.SAVES.key, focusIndex = BuiltinEmulatorItem.SAVES.focusIndex) {
                ActionPreference(
                    title = stringResource(BuiltinEmulatorItem.SAVES.labelRes),
                    subtitle = stringResource(R.string.settings_builtin_saves_subtitle),
                    isFocused = uiState.focusedIndex == BuiltinEmulatorItem.SAVES.focusIndex,
                    onClick = {
                        viewModel.setFocusIndex(BuiltinEmulatorItem.SAVES.focusIndex)
                        viewModel.navigateToBuiltinSaves()
                    }
                )
            }
            settingsRowItem(
                key = BuiltinEmulatorItem.CORE_MANAGEMENT.key,
                focusIndex = BuiltinEmulatorItem.CORE_MANAGEMENT.focusIndex
            ) {
                val updatesAvailable = emulators.coreUpdatesAvailable
                ActionPreference(
                    title = stringResource(BuiltinEmulatorItem.CORE_MANAGEMENT.labelRes),
                    subtitle = stringResource(
                        R.string.settings_builtin_cores_subtitle,
                        emulators.installedCoreCount,
                        emulators.totalCoreCount
                    ),
                    isFocused = uiState.focusedIndex == BuiltinEmulatorItem.CORE_MANAGEMENT.focusIndex,
                    onClick = {
                        viewModel.setFocusIndex(BuiltinEmulatorItem.CORE_MANAGEMENT.focusIndex)
                        viewModel.navigateToCoreManagement()
                    },
                    badge = if (updatesAvailable > 0) {
                        pluralStringResource(
                            R.plurals.settings_builtin_cores_updates_badge,
                            updatesAvailable,
                            updatesAvailable
                        )
                    } else {
                        null
                    }
                )
            }
            settingsRowItem(
                key = BuiltinEmulatorItem.CORE_OPTIONS.key,
                focusIndex = BuiltinEmulatorItem.CORE_OPTIONS.focusIndex
            ) {
                ActionPreference(
                    title = stringResource(BuiltinEmulatorItem.CORE_OPTIONS.labelRes),
                    isFocused = uiState.focusedIndex == BuiltinEmulatorItem.CORE_OPTIONS.focusIndex,
                    onClick = {
                        viewModel.setFocusIndex(BuiltinEmulatorItem.CORE_OPTIONS.focusIndex)
                        viewModel.navigateToCoreOptions()
                    }
                )
            }
            settingsRowItem(
                key = BuiltinEmulatorItem.TWO_COLUMN.key,
                focusIndex = BuiltinEmulatorItem.TWO_COLUMN.focusIndex
            ) {
                SwitchPreference(
                    title = stringResource(BuiltinEmulatorItem.TWO_COLUMN.labelRes),
                    isEnabled = emulators.ingameMenuTwoColumn,
                    isFocused = uiState.focusedIndex == BuiltinEmulatorItem.TWO_COLUMN.focusIndex,
                    onToggle = { viewModel.setIngameMenuTwoColumn(it) }
                )
            }
        }
        if (overlayRows.isNotEmpty()) {
            item(key = "builtin_overlay_header") {
                Spacer(modifier = Modifier.height(Dimens.spacingMd))
                GroupHeader(stringResource(R.string.settings_builtin_section_overlay))
            }
            overlaySettingRowItems(
                rows = overlayRows,
                layout = uiState.overlay.layout,
                firstFocusIndex = overlayFirstFocusIndex,
                focusedIndex = uiState.focusedIndex,
                viewModel = viewModel
            )
        }
    }
}
