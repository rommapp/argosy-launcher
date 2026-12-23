package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.GripReserveMode
import com.nendo.argosy.domain.model.GripAutoController
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.GripControllerModal
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.routeAdjustGripReservePercent
import com.nendo.argosy.ui.theme.GRIP_RESERVE_MAX_PERCENT
import com.nendo.argosy.ui.theme.GRIP_RESERVE_MIN_PERCENT

internal const val GRIP_RESERVE_PERCENT_STEP = 2

internal val controllerGripSettings = SettingsSectionList(
    groups = listOf(
        SettingsGroup(
            key = "grip",
            titleRes = null,
            items = listOf(
                SettingsRow.Choice(
                    key = "gripMode",
                    labelRes = R.string.settings_grip_mode_title,
                    options = GripReserveMode.entries,
                    optionLabelRes = ::gripModeLabelRes,
                    current = { it.display.gripReserveMode },
                    change = { vm, mode -> vm.displayDelegate.setGripReserveMode(vm.viewModelScope, mode) },
                    subtitle = { stringResource(gripModeSubtitleRes(it.display.gripReserveMode)) }
                ),
                SettingsRow.Link(
                    key = "gripControllers",
                    labelRes = R.string.settings_grip_controllers_title,
                    icon = Icons.Outlined.Gamepad,
                    open = { it.displayDelegate.showGripControllerModal() },
                    subtitle = { gripAutoControllerSubtitle(it.display.gripAutoControllers.controllers) },
                    focusesOnTap = false,
                    confirmResult = InputResult.handled(SoundType.OPEN_MODAL),
                    visibleWhen = { it.display.gripReserveMode == GripReserveMode.AUTO }
                ),
                SettingsRow.Slider(
                    key = "gripReservePercent",
                    labelRes = R.string.settings_grip_reserved_height_title,
                    value = { it.display.gripReservePercent },
                    range = GRIP_RESERVE_MIN_PERCENT..GRIP_RESERVE_MAX_PERCENT,
                    stepSize = GRIP_RESERVE_PERCENT_STEP,
                    change = ::routeAdjustGripReservePercent,
                    suffix = "%",
                    confirmResult = InputResult.HANDLED,
                    visibleWhen = { it.display.gripReserveMode != GripReserveMode.OFF }
                )
            )
        )
    )
)

@Composable
fun ControllerGripSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val display = uiState.display

    SettingsSectionPane(controllerGripSettings, uiState, viewModel)

    if (display.showGripControllerModal) {
        GripControllerModal(
            controllers = display.gripAutoControllers.controllers,
            onAdd = { id, name -> viewModel.addGripAutoController(id, name) },
            onRemove = { id -> viewModel.removeGripAutoController(id) },
            onDismiss = { viewModel.hideGripControllerModal() }
        )
    }
}

@Composable
internal fun gripAutoControllerSubtitle(controllers: List<GripAutoController>): String =
    when (controllers.size) {
        0 -> stringResource(R.string.settings_grip_controllers_subtitle_empty)
        1 -> controllers.first().name
        else -> pluralStringResource(
            R.plurals.settings_grip_controllers_subtitle_count,
            controllers.size,
            controllers.size
        )
    }

@StringRes
private fun gripModeLabelRes(mode: GripReserveMode): Int = when (mode) {
    GripReserveMode.OFF -> R.string.settings_grip_mode_off
    GripReserveMode.ON -> R.string.settings_grip_mode_on
    GripReserveMode.AUTO -> R.string.settings_grip_mode_auto
}

@StringRes
private fun gripModeSubtitleRes(mode: GripReserveMode): Int = when (mode) {
    GripReserveMode.OFF -> R.string.settings_grip_mode_subtitle_off
    GripReserveMode.ON -> R.string.settings_grip_mode_subtitle_on
    GripReserveMode.AUTO -> R.string.settings_grip_mode_subtitle_auto
}
