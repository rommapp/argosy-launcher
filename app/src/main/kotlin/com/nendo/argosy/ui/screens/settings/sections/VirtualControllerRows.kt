package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.hardware.vpad.VpadState
import com.nendo.argosy.ui.common.virtualPadStateLabelRes
import com.nendo.argosy.ui.components.InfoPreference
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.delegates.VirtualControllersUi
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow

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

@Composable
private fun VirtualControllersStatusRow(vpad: VirtualControllersUi, isFocused: Boolean) {
    val context = LocalContext.current
    val seats = remember(vpad.seats, context) {
        vpad.seats.joinToString("\n") { context.getString(R.string.settings_vpad_status_seat, it.player, it.name) }
    }
    val seatLines = when {
        vpad.otherPackage != null -> vpad.otherPackage
        vpad.seats.isNotEmpty() -> seats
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
