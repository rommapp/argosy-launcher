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
    TWO_COLUMN("builtin_two_column_menu", R.string.settings_builtin_two_column_title),
    OVERLAY("builtin_overlay", R.string.overlay_setting_enabled),
    OVERLAY_EDITOR("builtin_overlay_editor", R.string.overlay_page_customize);

    val focusIndex: Int get() = ordinal

    fun isShown(state: BuiltinEmulatorLayoutState): Boolean = when (this) {
        ENABLE -> true
        OVERLAY_EDITOR -> state.emulators.builtinLibretroEnabled && state.overlayEnabled
        else -> state.emulators.builtinLibretroEnabled
    }
}

internal data class BuiltinEmulatorLayoutState(
    val emulators: EmulatorState,
    val overlayEnabled: Boolean = false
) {
    companion object {
        fun from(state: SettingsUiState) = BuiltinEmulatorLayoutState(
            emulators = state.emulators,
            overlayEnabled = state.overlay.layout.enabled
        )
    }
}

internal val builtinEmulatorLayout = SettingsLayout<BuiltinEmulatorItem, BuiltinEmulatorLayoutState>(
    allItems = BuiltinEmulatorItem.entries,
    isFocusable = { true },
    visibleWhen = { item, state -> item.isShown(state) }
)

internal fun builtinEmulatorMaxFocusIndex(state: SettingsUiState): Int =
    builtinEmulatorLayout.maxFocusIndex(BuiltinEmulatorLayoutState.from(state)).coerceAtLeast(0)

@Composable
fun BuiltinEmulatorSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val emulators = uiState.emulators
    val builtinEnabled = emulators.builtinLibretroEnabled
    val listState = rememberLazyListState()
    val overlayEnabled = uiState.overlay.layout.enabled
    val layoutState = BuiltinEmulatorLayoutState(emulators, overlayEnabled)
    val overlayHeaderOffset =
        if (builtinEnabled && uiState.focusedIndex >= BuiltinEmulatorItem.OVERLAY.focusIndex) 1 else 0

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
        if (BuiltinEmulatorItem.ARCHITECTURE.isShown(layoutState)) {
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
        if (BuiltinEmulatorItem.OVERLAY.isShown(layoutState)) {
            item(key = "builtin_overlay_header") {
                Spacer(modifier = Modifier.height(Dimens.spacingMd))
                GroupHeader(
                    title = stringResource(R.string.settings_builtin_section_overlay),
                    modifier = Modifier.padding(vertical = Dimens.spacingXs),
                    inset = false
                )
            }
            settingsRowItem(key = BuiltinEmulatorItem.OVERLAY.key, focusIndex = BuiltinEmulatorItem.OVERLAY.focusIndex) {
                SwitchPreference(
                    title = stringResource(BuiltinEmulatorItem.OVERLAY.labelRes),
                    isEnabled = overlayEnabled,
                    isFocused = uiState.focusedIndex == BuiltinEmulatorItem.OVERLAY.focusIndex,
                    onToggle = { on -> viewModel.editOverlay { it.copy(enabled = on) } }
                )
            }
            if (overlayEnabled) {
                settingsRowItem(
                    key = BuiltinEmulatorItem.OVERLAY_EDITOR.key,
                    focusIndex = BuiltinEmulatorItem.OVERLAY_EDITOR.focusIndex
                ) {
                    ActionPreference(
                        title = stringResource(BuiltinEmulatorItem.OVERLAY_EDITOR.labelRes),
                        isFocused = uiState.focusedIndex == BuiltinEmulatorItem.OVERLAY_EDITOR.focusIndex,
                        onClick = {
                            viewModel.setFocusIndex(BuiltinEmulatorItem.OVERLAY_EDITOR.focusIndex)
                            viewModel.navigateToGameOverlay()
                        }
                    )
                }
            }
        }
    }
}
