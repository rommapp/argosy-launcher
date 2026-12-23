package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.domain.model.ArgosyPermission
import com.nendo.argosy.hardware.SystemHotkeyAction
import com.nendo.argosy.hardware.vpad.VpadState
import com.nendo.argosy.libretro.HotkeyManager
import com.nendo.argosy.ui.common.virtualPadStateLabelRes
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.InfoPreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.UiShortcut
import com.nendo.argosy.ui.input.UiShortcutKeys
import com.nendo.argosy.ui.screens.settings.ControlsState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.delegates.VirtualControllersUi
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.shortcutKey
import com.nendo.argosy.ui.theme.LocalArgosyTheme

/**
 * The shortcut the focused row assigns, or null when the focused row is not a shortcut.
 */
internal fun focusedShortcut(state: SettingsUiState): UiShortcut? {
    val key = navigationSettings.focusedRow(state)?.key
    return UiShortcut.entries.firstOrNull { it.rowKey == key }
}

/**
 * The system action whose combo the focused row records, or null when the focused row is not a
 * combo.
 */
internal fun focusedSystemCombo(state: SettingsUiState): SystemHotkeyAction? {
    val key = navigationSettings.focusedRow(state)?.key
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
        SystemHotkeyAction.SCREENSHOT -> "systemScreenshotCombo"
    }

@StringRes
internal fun shortcutTitleRes(shortcut: UiShortcut): Int = when (shortcut) {
    UiShortcut.OPEN_NAVIGATION -> R.string.settings_navigation_open_navigation_title
    UiShortcut.OPEN_QUICK_PANEL -> R.string.settings_navigation_open_quick_panel_title
}

@StringRes
internal fun systemComboTitleRes(action: SystemHotkeyAction): Int = when (action) {
    SystemHotkeyAction.HOME -> R.string.settings_navigation_system_home_title
    SystemHotkeyAction.BACK -> R.string.settings_navigation_system_back_title
    SystemHotkeyAction.SCREENSHOT -> R.string.settings_navigation_system_screenshot_title
}

@StringRes
private fun systemComboSubtitleRes(action: SystemHotkeyAction): Int = when (action) {
    SystemHotkeyAction.HOME -> R.string.settings_navigation_system_home_subtitle
    SystemHotkeyAction.BACK -> R.string.settings_navigation_system_back_subtitle
    SystemHotkeyAction.SCREENSHOT -> R.string.settings_navigation_system_screenshot_subtitle
}

internal fun virtualControllerRows(): List<SettingsRow> = listOf(
    SettingsRow.Toggle(
        key = "virtualControllers",
        labelRes = R.string.settings_vpad_toggle_title,
        isOn = { it.controls.virtualControllers.enabled },
        change = { vm, _ -> vm.virtualControllers.toggle() },
        subtitle = {
            stringResource(
                if (it.controls.virtualControllers.turnOffPending) {
                    R.string.settings_vpad_toggle_turns_off_later
                } else {
                    R.string.settings_vpad_toggle_subtitle
                }
            )
        },
        confirmResult = { on ->
            if (on) InputResult.handled(SoundType.OPEN_MODAL) else InputResult.toggled(false)
        },
        visibleWhen = { it.controls.virtualControllers.available }
    ),
    SettingsRow.Action(
        key = "virtualControllersCloseGame",
        labelRes = R.string.settings_vpad_close_and_turn_off_title,
        perform = { it.virtualControllers.closeGameAndTurnOff() },
        subtitle = { stringResource(R.string.settings_vpad_close_and_turn_off_subtitle) },
        visibleWhen = { it.controls.virtualControllers.available && it.controls.virtualControllers.turnOffPending }
    ),
    SettingsRow.Custom(
        key = "virtualControllersStatus",
        labelRes = R.string.settings_vpad_status_title,
        onConfirm = { _, _ -> InputResult.handled(SoundType.SILENT) },
        onAdjust = { _, _, _ -> InputResult.UNHANDLED },
        visibleWhen = { it.controls.virtualControllers.available },
        content = { uiState, _, isFocused, _ ->
            VirtualControllersStatusRow(uiState.controls.virtualControllers, isFocused)
        }
    ),
    SettingsRow.Link(
        key = "emulatorBindings",
        labelRes = R.string.settings_vpad_bindings_title,
        icon = Icons.Outlined.Gamepad,
        open = { it.virtualControllers.openBindingsList() },
        subtitle = { stringResource(R.string.settings_vpad_bindings_subtitle) },
        focusesOnTap = false,
        confirmResult = InputResult.handled(SoundType.OPEN_MODAL),
        visibleWhen = { it.controls.virtualControllers.available }
    ),
    SettingsRow.Action(
        key = "restoreEmulatorControls",
        labelRes = R.string.settings_vpad_restore_title,
        perform = { it.virtualControllers.restoreNow() },
        subtitle = {
            stringResource(
                if (it.controls.virtualControllers.restoreAfterFailure) {
                    R.string.settings_vpad_restore_after_failure
                } else {
                    R.string.settings_vpad_restore_subtitle
                }
            )
        },
        visibleWhen = { it.controls.virtualControllers.available && it.controls.virtualControllers.showsRestore }
    )
)

internal fun quickPanelInEmulatorsRow() = SettingsRow.Custom(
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

internal fun shortcutRow(shortcut: UiShortcut) = SettingsRow.Custom(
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

internal fun systemComboRow(action: SystemHotkeyAction) = SettingsRow.Custom(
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
private fun VirtualControllersStatusRow(vpad: VirtualControllersUi, isFocused: Boolean) {
    val seats = vpad.seats.map { stringResource(R.string.settings_vpad_status_seat, it.player, it.name) }
    val seatLines = when {
        vpad.otherPackage != null -> vpad.otherPackage
        seats.isNotEmpty() -> seats.joinToString("\n")
        vpad.state == VpadState.RUNNING && vpad.gatekeeper -> stringResource(R.string.settings_vpad_status_no_seats)
        else -> null
    }
    val remapsNote = stringResource(R.string.settings_vpad_status_external_remaps_off).takeIf { vpad.externalRemapsOff }
    val rootNote = stringResource(R.string.settings_vpad_status_root_lost).takeIf { vpad.rootLost }
    InfoPreference(
        title = stringResource(R.string.settings_vpad_status_title),
        value = stringResource(virtualPadStateLabelRes(vpad.state, vpad.gatekeeper)),
        subtitle = listOfNotNull(seatLines, remapsNote, rootNote).joinToString("\n").ifEmpty { null },
        isFocused = isFocused
    )
}
