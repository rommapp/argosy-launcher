package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.SegmentedPreference
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.stepOption
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.screens.settings.ARCHITECTURE_OPTIONS
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsItem
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsRowText
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinArchitecture
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinLibretroEnabled
import com.nendo.argosy.ui.screens.settings.routeSetIngameMenuTwoColumn
import com.nendo.argosy.ui.theme.Dimens

internal val builtinEnableRow = SettingsRow.Toggle(
    key = "builtin_toggle",
    labelRes = R.string.settings_builtin_enable_title,
    isOn = { it.emulators.builtinLibretroEnabled },
    change = ::routeSetBuiltinLibretroEnabled,
    subtitle = { stringResource(R.string.settings_builtin_enable_subtitle) },
    confirmResult = { InputResult.HANDLED }
)

internal val builtinVideoRow = pageRow(
    key = "builtin_video",
    labelRes = R.string.settings_builtin_video_title,
    subtitle = { stringResource(R.string.settings_builtin_video_subtitle) },
    open = { it.emulatorDelegate.navigateToBuiltinVideo(it.viewModelScope) }
)

internal val builtinControlsRow = pageRow(
    key = "builtin_controls",
    labelRes = R.string.settings_builtin_controls_title,
    subtitle = { stringResource(R.string.settings_builtin_controls_subtitle) },
    open = { it.emulatorDelegate.navigateToBuiltinControls(it.viewModelScope) }
)

internal val builtinSavesRow = pageRow(
    key = "builtin_saves",
    labelRes = R.string.settings_builtin_saves_title,
    subtitle = { stringResource(R.string.settings_builtin_saves_subtitle) },
    open = { it.emulatorDelegate.navigateToBuiltinSaves(it.viewModelScope) }
)

internal val builtinCoreOptionsRow = pageRow(
    key = "builtin_core_options",
    labelRes = R.string.settings_builtin_core_options_title,
    open = { it.emulatorDelegate.navigateToCoreOptions(it.viewModelScope) }
)

internal val builtinOverlayEditorRow = SettingsRow.Action(
    key = "builtin_overlay_editor",
    labelRes = R.string.overlay_page_customize,
    perform = { it.navigateToGameOverlay() },
    focusesOnTap = true,
    visibleWhen = { isBuiltinOn(it) }
)

internal val builtinEmulatorSettings = SettingsSectionList(
    groups = listOf(
        SettingsGroup(
            key = "builtin",
            titleRes = null,
            items = listOf(
                builtinEnableRow,
                architectureRow(),
                builtinVideoRow,
                builtinControlsRow,
                builtinSavesRow,
                coreManagementRow(),
                builtinCoreOptionsRow,
                SettingsRow.Toggle(
                    key = "builtin_two_column_menu",
                    labelRes = R.string.settings_builtin_two_column_title,
                    isOn = { it.emulators.ingameMenuTwoColumn },
                    change = ::routeSetIngameMenuTwoColumn,
                    confirmResult = { InputResult.HANDLED },
                    visibleWhen = ::isBuiltinOn
                ),
                SettingsItem.Display(
                    key = "builtin_overlay_header",
                    visibleWhen = ::isBuiltinOn,
                    content = { OverlayHeading() }
                ),
                SettingsRow.Toggle(
                    key = "builtin_overlay",
                    labelRes = R.string.overlay_setting_enabled,
                    isOn = { it.overlay.layout.enabled },
                    change = { vm, on -> vm.editOverlay { it.copy(enabled = on) } },
                    confirmResult = { on -> InputResult.toggled(on) },
                    visibleWhen = ::isBuiltinOn
                ),
                builtinOverlayEditorRow
            )
        )
    )
)

@Composable
fun BuiltinEmulatorSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(builtinEmulatorSettings, uiState, viewModel)
}

private fun isBuiltinOn(state: SettingsUiState): Boolean = state.emulators.builtinLibretroEnabled

private fun pageRow(
    key: String,
    @StringRes labelRes: Int,
    open: (SettingsViewModel) -> Unit,
    subtitle: SettingsRowText? = null
) = SettingsRow.Action(
    key = key,
    labelRes = labelRes,
    perform = open,
    subtitle = subtitle,
    focusesOnTap = true,
    visibleWhen = ::isBuiltinOn
)

private fun architectureRow() = SettingsRow.Custom(
    key = "builtin_architecture",
    labelRes = R.string.settings_builtin_architecture_title,
    visibleWhen = ::isBuiltinOn,
    onConfirm = { _, _ -> InputResult.handled(SoundType.SILENT) },
    onAdjust = { vm, state, direction ->
        stepOption(ARCHITECTURE_OPTIONS, state.emulators.architectureDisplay, direction) {
            routeSetBuiltinArchitecture(vm, it)
        }
    },
    content = { uiState, viewModel, isFocused, _ ->
        val options = remember { ARCHITECTURE_OPTIONS }
        SegmentedPreference(
            title = stringResource(R.string.settings_builtin_architecture_title),
            options = options,
            selectedIndex = options.indexOf(uiState.emulators.architectureDisplay),
            isFocused = isFocused,
            onSelect = { routeSetBuiltinArchitecture(viewModel, options[it]) }
        )
    }
)

private fun coreManagementRow() = SettingsRow.Custom(
    key = "builtin_cores",
    labelRes = R.string.settings_builtin_cores_title,
    keywordsRes = R.string.settings_cores_search_keywords,
    visibleWhen = ::isBuiltinOn,
    onConfirm = { vm, _ ->
        vm.emulatorDelegate.navigateToCoreManagement(vm.viewModelScope)
        InputResult.HANDLED
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    content = { uiState, viewModel, isFocused, focusIndex ->
        val emulators = uiState.emulators
        ActionPreference(
            title = stringResource(R.string.settings_builtin_cores_title),
            subtitle = stringResource(
                R.string.settings_builtin_cores_subtitle,
                emulators.installedCoreCount,
                emulators.totalCoreCount
            ),
            isFocused = isFocused,
            badge = coreUpdatesBadge(emulators.coreUpdatesAvailable),
            onClick = {
                viewModel.setFocusIndex(focusIndex)
                viewModel.emulatorDelegate.navigateToCoreManagement(viewModel.viewModelScope)
            }
        )
    }
)

@Composable
private fun coreUpdatesBadge(updates: Int): String? =
    if (updates > 0) pluralStringResource(R.plurals.settings_builtin_cores_updates_badge, updates, updates) else null

@Composable
private fun OverlayHeading() {
    Spacer(modifier = Modifier.height(Dimens.spacingMd))
    GroupHeader(
        title = stringResource(R.string.settings_builtin_section_overlay),
        modifier = Modifier.padding(vertical = Dimens.spacingXs),
        inset = false
    )
}
