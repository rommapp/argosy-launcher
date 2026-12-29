package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.SelectSwapMode
import com.nendo.argosy.domain.model.ArgosyPermission
import com.nendo.argosy.hardware.SystemHotkeyAction
import com.nendo.argosy.libretro.HotkeyManager
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.UiShortcut
import com.nendo.argosy.ui.input.UiShortcutKeys
import com.nendo.argosy.ui.screens.settings.ControlsState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.components.ShortcutCaptureModal
import com.nendo.argosy.ui.screens.settings.components.SystemComboCaptureModal
import com.nendo.argosy.ui.screens.settings.delegates.ControlsSettingsDelegate
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.shortcutKey
import com.nendo.argosy.ui.theme.LocalArgosyTheme

internal val shortcutsSettings = SettingsSectionList(
    spacedGroups = true,
    groups = listOf(
        SettingsGroup(
            key = "inArgosy",
            titleRes = R.string.settings_shortcuts_section_in_argosy,
            items = argosyShortcutRows()
        ),
        SettingsGroup(
            key = "otherApps",
            titleRes = R.string.settings_shortcuts_section_other_apps,
            items = otherAppShortcutRows()
        )
    )
)

@Composable
fun ShortcutsSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(shortcutsSettings, uiState, viewModel)
    ShortcutsModals(uiState.controls, viewModel)
}

internal fun focusedShortcut(state: SettingsUiState): UiShortcut? {
    val key = shortcutsSettings.focusedRow(state)?.key
    return UiShortcut.entries.firstOrNull { it.rowKey == key }
}

internal fun focusedSystemCombo(state: SettingsUiState): SystemHotkeyAction? {
    val key = shortcutsSettings.focusedRow(state)?.key
    return SystemHotkeyAction.entries.firstOrNull { it.rowKey == key }
}

private val UiShortcut.rowKey: String
    get() = when (this) {
        UiShortcut.OPEN_NAVIGATION -> "openNavigationKey"
        UiShortcut.OPEN_QUICK_PANEL -> "openQuickPanelKey"
    }

private val SystemHotkeyAction.rowKey: String
    get() = when (this) {
        SystemHotkeyAction.HOME -> "systemHomeCombo"
        SystemHotkeyAction.BACK -> "systemBackCombo"
        SystemHotkeyAction.QUICK_PANEL -> "systemQuickPanelCombo"
        SystemHotkeyAction.RESUME -> "systemResumeCombo"
        SystemHotkeyAction.SCREENSHOT -> "systemScreenshotCombo"
    }

@StringRes
private fun shortcutTitleRes(shortcut: UiShortcut): Int = when (shortcut) {
    UiShortcut.OPEN_NAVIGATION -> R.string.settings_navigation_open_navigation_title
    UiShortcut.OPEN_QUICK_PANEL -> R.string.settings_navigation_open_quick_panel_title
}

@StringRes
private fun systemComboTitleRes(action: SystemHotkeyAction): Int = when (action) {
    SystemHotkeyAction.HOME -> R.string.settings_navigation_system_home_title
    SystemHotkeyAction.BACK -> R.string.settings_navigation_system_back_title
    SystemHotkeyAction.QUICK_PANEL -> R.string.settings_navigation_system_quick_panel_title
    SystemHotkeyAction.RESUME -> R.string.settings_navigation_system_resume_title
    SystemHotkeyAction.SCREENSHOT -> R.string.settings_navigation_system_screenshot_title
}

@StringRes
private fun systemComboSubtitleRes(action: SystemHotkeyAction): Int = when (action) {
    SystemHotkeyAction.HOME -> R.string.settings_navigation_system_home_subtitle
    SystemHotkeyAction.BACK -> R.string.settings_navigation_system_back_subtitle
    SystemHotkeyAction.QUICK_PANEL -> R.string.settings_navigation_system_quick_panel_subtitle
    SystemHotkeyAction.RESUME -> R.string.settings_navigation_system_resume_subtitle
    SystemHotkeyAction.SCREENSHOT -> R.string.settings_navigation_system_screenshot_subtitle
}

private fun argosyShortcutRows(): List<SettingsRow> = listOf(
    SettingsRow.Choice(
        key = "selectLCombo",
        labelRes = R.string.settings_navigation_select_l_combo_title,
        options = ControlsSettingsDelegate.COMBO_OPTIONS,
        optionLabelRes = { ControlsSettingsDelegate.comboDisplayNameRes(it) },
        current = { it.controls.selectLCombo },
        change = { vm, combo -> vm.controlsDelegate.setSelectLCombo(vm.viewModelScope, combo) },
        keywordsRes = R.string.settings_search_keywords_quick_settings
    ),
    SettingsRow.Choice(
        key = "selectRCombo",
        labelRes = R.string.settings_navigation_select_r_combo_title,
        options = ControlsSettingsDelegate.COMBO_OPTIONS,
        optionLabelRes = { ControlsSettingsDelegate.comboDisplayNameRes(it) },
        current = { it.controls.selectRCombo },
        change = { vm, combo -> vm.controlsDelegate.setSelectRCombo(vm.viewModelScope, combo) },
        keywordsRes = R.string.settings_search_keywords_quick_settings
    ),
    shortcutRow(UiShortcut.OPEN_NAVIGATION),
    shortcutRow(UiShortcut.OPEN_QUICK_PANEL),
    SettingsRow.Choice(
        key = "selectSwap",
        labelRes = R.string.settings_navigation_select_swap_title,
        options = SelectSwapMode.entries,
        optionLabelRes = { it.labelRes },
        current = { it.controls.selectSwapMode },
        change = { vm, mode -> vm.controlsDelegate.setSelectSwapMode(vm.viewModelScope, mode) },
        visibleWhen = { it.controls.hasSecondaryDisplay }
    )
)

private fun otherAppShortcutRows(): List<SettingsRow> = listOf(
    SettingsRow.Action(
        key = "systemHotkeysAccess",
        labelRes = R.string.settings_navigation_system_hotkeys_access_title,
        perform = { it.permissionsDelegate.openAccessibilitySettings() },
        subtitle = { stringResource(R.string.settings_navigation_system_hotkeys_access_subtitle) },
        trailingText = {
            stringResource(
                if (it.permissions.snapshot.isGranted(ArgosyPermission.ACCESSIBILITY)) {
                    R.string.settings_navigation_system_hotkeys_access_on
                } else {
                    R.string.settings_navigation_system_hotkeys_access_needed
                }
            )
        }
    ),
    quickPanelInEmulatorsRow(),
    SettingsRow.Toggle(
        key = "homeButtonInGames",
        labelRes = R.string.settings_navigation_home_button_in_games_title,
        isOn = { it.controls.homeButtonInGames },
        change = { vm, on -> vm.controlsDelegate.setHomeButtonInGames(vm.viewModelScope, on) },
        subtitle = { stringResource(R.string.settings_navigation_home_button_in_games_subtitle) },
        confirmResult = { InputResult.toggled(it) }
    ),
    SettingsRow.Toggle(
        key = "systemHotkeys",
        labelRes = R.string.settings_navigation_system_hotkeys_title,
        isOn = { it.controls.systemHotkeysEnabled },
        change = { vm, on -> vm.controlsDelegate.setSystemHotkeysEnabled(vm.viewModelScope, on) },
        subtitle = { stringResource(R.string.settings_navigation_system_hotkeys_subtitle) },
        confirmResult = { InputResult.toggled(it) }
    ),
    systemComboRow(SystemHotkeyAction.HOME),
    systemComboRow(SystemHotkeyAction.BACK),
    systemComboRow(SystemHotkeyAction.QUICK_PANEL),
    systemComboRow(SystemHotkeyAction.RESUME),
    systemComboRow(SystemHotkeyAction.SCREENSHOT)
)

private fun quickPanelInEmulatorsRow() = SettingsRow.Custom(
    key = "quickPanelInEmulators",
    labelRes = R.string.settings_interface_quick_panel_in_emulators_title,
    onConfirm = { vm, state ->
        val turnedOn = !state.display.quickPanelInEmulators
        vm.setQuickPanelInEmulators(turnedOn)
        InputResult.toggled(turnedOn)
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    content = { uiState, viewModel, isFocused, _ ->
        val isOn = uiState.display.quickPanelInEmulators
        val serviceOff = isOn && !uiState.permissions.snapshot.isGranted(ArgosyPermission.ACCESSIBILITY)
        SwitchPreference(
            title = stringResource(R.string.settings_interface_quick_panel_in_emulators_title),
            subtitle = stringResource(
                if (serviceOff) {
                    R.string.settings_interface_quick_panel_in_emulators_service_off
                } else {
                    R.string.settings_interface_quick_panel_in_emulators_subtitle
                }
            ),
            subtitleColor = if (serviceOff) LocalArgosyTheme.current.statusWarning else null,
            isEnabled = isOn,
            isFocused = isFocused,
            onToggle = { viewModel.setQuickPanelInEmulators(it) }
        )
    }
)

private fun shortcutRow(shortcut: UiShortcut) = SettingsRow.Custom(
    key = shortcut.rowKey,
    labelRes = shortcutTitleRes(shortcut),
    onConfirm = { vm, _ ->
        vm.controlsDelegate.startShortcutCapture(shortcut)
        InputResult.handled(SoundType.OPEN_MODAL)
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    onSecondaryAction = { vm, _ ->
        vm.controlsDelegate.clearShortcutKey(vm.viewModelScope, shortcut)
        InputResult.HANDLED
    },
    content = { uiState, viewModel, isFocused, _ ->
        val keyCode = uiState.controls.shortcutKey(shortcut)
        ActionPreference(
            title = stringResource(shortcutTitleRes(shortcut)),
            isFocused = isFocused,
            trailingText = if (UiShortcutKeys.isBindable(keyCode)) {
                HotkeyManager.getKeyName(keyCode)
            } else {
                stringResource(R.string.settings_navigation_shortcut_unassigned)
            },
            onClick = { viewModel.controlsDelegate.startShortcutCapture(shortcut) }
        )
    }
)

private fun systemComboRow(action: SystemHotkeyAction) = SettingsRow.Custom(
    key = action.rowKey,
    labelRes = systemComboTitleRes(action),
    onConfirm = { vm, _ ->
        vm.controlsDelegate.startSystemComboCapture(action)
        InputResult.handled(SoundType.OPEN_MODAL)
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    onSecondaryAction = { vm, state ->
        if (state.controls.isSystemComboCustom(action)) {
            vm.controlsDelegate.resetSystemCombo(vm.viewModelScope, action)
            InputResult.HANDLED
        } else {
            null
        }
    },
    visibleWhen = { it.controls.systemHotkeysEnabled },
    content = { uiState, viewModel, isFocused, _ ->
        ActionPreference(
            title = stringResource(systemComboTitleRes(action)),
            subtitle = stringResource(systemComboSubtitleRes(action)),
            isFocused = isFocused,
            trailingText = systemComboText(action, uiState.controls),
            showResetButton = uiState.controls.isSystemComboCustom(action),
            onReset = { viewModel.controlsDelegate.resetSystemCombo(viewModel.viewModelScope, action) },
            onClick = { viewModel.controlsDelegate.startSystemComboCapture(action) }
        )
    }
)

@Composable
private fun systemComboText(action: SystemHotkeyAction, controls: ControlsState): String {
    val combo = controls.systemCombo(action)
    return when {
        combo.isEmpty() -> stringResource(R.string.settings_navigation_shortcut_unassigned)
        action == SystemHotkeyAction.HOME -> HotkeyManager.formatCombo(combo)
        else -> combo.joinToString(" + ") { HotkeyManager.getKeyName(it) }
    }
}

@Composable
private fun ShortcutsModals(controls: ControlsState, viewModel: SettingsViewModel) {
    controls.shortcutCaptureTarget?.let { target ->
        ShortcutCaptureModal(
            actionTitle = stringResource(shortcutTitleRes(target)),
            onAssign = { keyCode -> viewModel.assignShortcutKey(target, keyCode) },
            onDismiss = { viewModel.cancelShortcutCapture() }
        )
    }
    controls.systemComboCaptureTarget?.let { action ->
        SystemComboCaptureModal(
            actionTitle = stringResource(systemComboTitleRes(action)),
            onAssign = { keyCodes -> viewModel.assignSystemCombo(action, keyCodes) },
            onDismiss = { viewModel.cancelSystemComboCapture() }
        )
    }
}
