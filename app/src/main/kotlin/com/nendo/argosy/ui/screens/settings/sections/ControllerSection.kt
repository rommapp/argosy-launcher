package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.ControlsPreferences
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.delegates.ControlsSettingsDelegate
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.routeAdjustVibrationStrength
import com.nendo.argosy.ui.screens.setup.components.ButtonCheckPanel
import com.nendo.argosy.ui.theme.Dimens
import kotlin.math.roundToInt

internal val controllerSettings = SettingsSectionList(
    spacedGroups = true,
    groups = listOf(
        SettingsGroup(
            key = "thisController",
            titleRes = R.string.settings_controller_section_this_controller,
            items = thisControllerRows()
        ),
        SettingsGroup(
            key = "vibrationTouchpad",
            titleRes = R.string.settings_controller_section_vibration_touchpad,
            items = vibrationTouchpadRows()
        ),
        SettingsGroup(
            key = "virtualControllers",
            titleRes = R.string.settings_vpad_section,
            items = virtualControllerRows()
        )
    )
)

@Composable
fun ControllerSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(controllerSettings, uiState, viewModel)
    if (uiState.controls.showButtonCheck) ButtonCheckModal(viewModel)
}

private fun thisControllerRows(): List<SettingsRow> = listOf(
    SettingsRow.Choice(
        key = "layout",
        labelRes = R.string.settings_navigation_controller_layout_title,
        options = ControlsSettingsDelegate.LAYOUT_OPTIONS,
        optionLabelRes = { ControlsSettingsDelegate.layoutDisplayNameRes(it) },
        current = { it.controls.controllerLayout },
        change = { vm, layout -> vm.controlsDelegate.setControllerLayout(vm.viewModelScope, layout) },
        subtitle = { controllerLayoutSubtitle(it) }
    ),
    SettingsRow.Choice(
        key = "buttonIcons",
        labelRes = R.string.settings_navigation_button_icons_title,
        options = ControlsSettingsDelegate.ICON_OPTIONS,
        optionLabelRes = { ControlsSettingsDelegate.iconsDisplayNameRes(it) },
        current = { it.controls.buttonIcons },
        change = { vm, icons -> vm.controlsDelegate.setButtonIcons(vm.viewModelScope, icons) }
    ),
    SettingsRow.Toggle(
        key = "swapAB",
        labelRes = R.string.settings_navigation_swap_ab_title,
        isOn = { it.controls.swapAB },
        change = { vm, on -> vm.controlsDelegate.setSwapAB(vm.viewModelScope, on) },
        confirmResult = { InputResult.toggled(it) }
    ),
    SettingsRow.Toggle(
        key = "swapXY",
        labelRes = R.string.settings_navigation_swap_xy_title,
        isOn = { it.controls.swapXY },
        change = { vm, on -> vm.controlsDelegate.setSwapXY(vm.viewModelScope, on) },
        confirmResult = { InputResult.toggled(it) }
    ),
    SettingsRow.Toggle(
        key = "swapStartSelect",
        labelRes = R.string.settings_navigation_swap_start_select_title,
        isOn = { it.controls.swapStartSelect },
        change = { vm, on -> vm.controlsDelegate.setSwapStartSelect(vm.viewModelScope, on) },
        confirmResult = { InputResult.toggled(it) }
    ),
    SettingsRow.Link(
        key = "checkButtons",
        labelRes = R.string.settings_navigation_check_buttons_title,
        icon = Icons.Default.SportsEsports,
        open = { it.openButtonCheck() },
        focusesOnTap = false,
        confirmResult = InputResult.handled(SoundType.OPEN_MODAL)
    ),
    SettingsRow.Action(
        key = "forgetController",
        labelRes = R.string.settings_navigation_forget_controller_title,
        perform = { it.controlsDelegate.forgetActiveController(it.viewModelScope) },
        subtitle = { stringResource(R.string.settings_navigation_forget_controller_subtitle) },
        visibleWhen = { it.controls.controllerProfileSaved }
    )
)

private fun vibrationTouchpadRows(): List<SettingsRow> = listOf(
    SettingsRow.Toggle(
        key = "haptic",
        labelRes = R.string.settings_navigation_haptic_title,
        isOn = { it.controls.hapticEnabled },
        change = { vm, on -> vm.controlsDelegate.setHapticEnabled(vm.viewModelScope, on) },
        confirmResult = { on -> InputResult.toggled(on, if (on) SoundType.TOGGLE else SoundType.SILENT) }
    ),
    SettingsRow.Slider(
        key = "vibration",
        labelRes = R.string.settings_navigation_vibration_title,
        value = { (it.controls.vibrationStrength * ControlsPreferences.HAPTIC_STRENGTH_STEPS).roundToInt() + 1 },
        range = 1..ControlsPreferences.HAPTIC_STRENGTH_STEPS + 1,
        stepSize = 1,
        change = { vm, steps -> routeAdjustVibrationStrength(vm, steps * ControlsPreferences.HAPTIC_STRENGTH_STEP) },
        visibleWhen = { it.controls.hapticEnabled }
    ),
    SettingsRow.Toggle(
        key = "ignoreControllerTouchpad",
        labelRes = R.string.settings_navigation_ignore_controller_touchpad_title,
        isOn = { it.controls.ignoreControllerTouchpad },
        change = { vm, on -> vm.controlsDelegate.setIgnoreControllerTouchpad(vm.viewModelScope, on) },
        subtitle = { stringResource(R.string.settings_navigation_ignore_controller_touchpad_subtitle) },
        confirmResult = { InputResult.toggled(it) }
    )
)

@Composable
private fun controllerLayoutSubtitle(uiState: SettingsUiState): String {
    val detected = uiState.controls.detectedLayout
    val device = uiState.controls.detectedDeviceName
    return when {
        detected != null && device != null ->
            stringResource(R.string.settings_navigation_controller_layout_detected_device, detected, device)
        detected != null -> stringResource(R.string.settings_navigation_controller_layout_detected, detected)
        else -> stringResource(R.string.settings_navigation_controller_layout_undetected)
    }
}

@Composable
private fun ButtonCheckModal(viewModel: SettingsViewModel) {
    val check by viewModel.buttonCheck.state.collectAsState()
    Modal(
        title = stringResource(R.string.settings_navigation_check_buttons_title),
        subtitle = stringResource(R.string.setup_check_purpose),
        baseWidth = Dimens.modalWidthXl,
        onDismiss = { viewModel.closeButtonCheck() }
    ) {
        ButtonCheckPanel(
            state = check,
            controller = viewModel.buttonCheck,
            continueLabel = R.string.settings_navigation_check_buttons_done,
            backLabel = null,
            onExit = { viewModel.closeButtonCheck() }
        )
    }
}
