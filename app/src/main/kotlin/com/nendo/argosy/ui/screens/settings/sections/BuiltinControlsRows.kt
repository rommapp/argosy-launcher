package com.nendo.argosy.ui.screens.settings.sections

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.local.entity.FastForwardMode
import com.nendo.argosy.data.local.entity.PlatformLibretroSettingsEntity
import com.nendo.argosy.data.local.entity.SelectAsBackMode
import com.nendo.argosy.data.platform.PlatformWeightRegistry
import com.nendo.argosy.data.preferences.GyroAimSensitivity
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.CyclePreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.screens.settings.BuiltinControlsState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.inPlatformContext
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsItem
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsRowText
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.SPEEDRUN_PANEL_WIDTH_RANGE
import com.nendo.argosy.ui.screens.settings.routeAdjustBuiltinGyroAimSensitivity
import com.nendo.argosy.ui.screens.settings.routeAdjustSpeedrunPanelWidth
import com.nendo.argosy.ui.screens.settings.routeResetAllPlatformControlSettings
import com.nendo.argosy.ui.screens.settings.routeSelectControllerType
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinAnalogAsDpad
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinConfirmReturnHome
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinDpadAsAnalog
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinFastForwardMode
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinFastForwardPreservePitch
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinGyroAimInvertX
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinGyroAimInvertY
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinLimitHotkeysToPlayer1
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinMotionEnabled
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinRumbleEnabled
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinSelectAsBack
import com.nendo.argosy.ui.screens.settings.routeSetSpeedrunPanelSide
import com.nendo.argosy.ui.screens.settings.routeSetSpeedrunStartOnReset
import com.nendo.argosy.ui.screens.settings.routeShowControllerOrderModal
import com.nendo.argosy.ui.screens.settings.routeShowHotkeysModal
import com.nendo.argosy.ui.screens.settings.routeShowInputMappingModal
import com.nendo.argosy.ui.screens.settings.routeStepControllerType
import com.nendo.argosy.ui.screens.settings.routeUpdatePlatformControlSetting
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme

private const val PANEL_WIDTH_STEP = 5
private const val PANEL_SIDE_LEFT = "Left"
private const val PANEL_SIDE_RIGHT = "Right"

private enum class PlatformControl(
    val key: String,
    val storedField: String,
    @StringRes val labelRes: Int,
    val stored: (PlatformLibretroSettingsEntity) -> Boolean?,
    val global: (BuiltinControlsState) -> Boolean
) {
    RUMBLE(
        "rumble", "rumbleEnabled", R.string.settings_builtin_controls_rumble_title,
        { it.rumbleEnabled }, { it.rumbleEnabled }
    ),
    MOTION(
        "motion", "motionEnabled", R.string.settings_builtin_controls_motion_title,
        { it.motionEnabled }, { it.motionEnabled }
    ),
    ANALOG_AS_DPAD(
        "analogAsDpad", "analogAsDpad", R.string.settings_builtin_controls_analog_as_dpad_title,
        { it.analogAsDpad }, { it.analogAsDpad }
    ),
    DPAD_AS_ANALOG(
        "dpadAsAnalog", "dpadAsAnalog", R.string.settings_builtin_controls_dpad_as_analog_title,
        { it.dpadAsAnalog }, { it.dpadAsAnalog }
    );

    fun isOverridden(state: SettingsUiState): Boolean =
        !state.builtinVideo.isGlobalContext && state.platformContextSettings?.let(stored) != null
}

internal val builtinControlsSettings = SettingsSectionList(
    groups = listOf(
        controlsGroup(
            key = "controllers",
            titleRes = R.string.settings_builtin_controls_section_controllers,
            rows = controllerRows(),
            isFirst = true
        ),
        controlsGroup("sticks", R.string.settings_builtin_controls_section_sticks, stickRows()),
        controlsGroup("hotkeys", R.string.settings_builtin_controls_section_hotkeys, hotkeyRows()),
        controlsGroup("speedrun", R.string.settings_builtin_controls_section_speedrun, speedrunRows()),
        controlsGroup("touchControls", R.string.settings_builtin_controls_section_touch, builtinTouchRows())
    )
)

internal fun builtinControlsOverrideResettable(state: SettingsUiState): Boolean {
    val focusedKey = builtinControlsSettings.focusedRow(state)?.key
    return PlatformControl.entries.any { it.key == focusedKey && it.isOverridden(state) }
}

internal fun globalControlsState(state: SettingsUiState): SettingsUiState {
    val controls = state.builtinControls.inPlatformContext(platformSlug = null, hasControlOverrides = false)
    return state.copy(builtinControls = controls.copy(controllerPorts = emptyList()))
}

private fun controlsGroup(
    key: String,
    @StringRes titleRes: Int,
    rows: List<SettingsRow>,
    isFirst: Boolean = false
) = SettingsGroup(
    key = key,
    titleRes = titleRes,
    drawsHeading = false,
    items = listOf<SettingsItem>(
        SettingsItem.Display(key = "${key}Header", content = { ControlsHeading(titleRes, spaceAbove = !isFirst) })
    ) + rows
)

private fun controllerRows(): List<SettingsRow> = listOf(
    SettingsRow.Link(
        key = "controllerOrder",
        labelRes = R.string.settings_builtin_controls_order_title,
        icon = Icons.Default.SortByAlpha,
        open = ::routeShowControllerOrderModal,
        subtitle = { controllerOrderSubtitle(it.builtinControls.controllerOrderCount) },
        focusesOnTap = false,
        confirmResult = InputResult.handled(SoundType.SELECT)
    ),
    SettingsRow.Link(
        key = "inputMapping",
        labelRes = R.string.settings_builtin_controls_mapping_title,
        icon = Icons.Default.Gamepad,
        open = ::routeShowInputMappingModal,
        focusesOnTap = false,
        confirmResult = InputResult.handled(SoundType.SELECT)
    ),
    controllerTypeRow(port = 0),
    controllerTypeRow(port = 1),
    controllerTypeRow(port = 2),
    controllerTypeRow(port = 3),
    platformControlRow(
        PlatformControl.RUMBLE,
        setGlobal = ::routeSetBuiltinRumbleEnabled,
        visibleWhen = { it.builtinControls.showRumble }
    ),
    platformControlRow(
        PlatformControl.MOTION,
        setGlobal = ::routeSetBuiltinMotionEnabled,
        plainSubtitle = { stringResource(R.string.settings_builtin_controls_motion_subtitle) },
        visibleWhen = { it.builtinControls.showMotion }
    ),
    SettingsRow.Slider(
        key = "gyroAimSensitivity",
        labelRes = R.string.settings_builtin_controls_gyro_sensitivity_title,
        value = { it.builtinControls.gyroAimSensitivity },
        range = GyroAimSensitivity.MIN..GyroAimSensitivity.MAX,
        stepSize = GyroAimSensitivity.STEP,
        change = ::routeAdjustBuiltinGyroAimSensitivity,
        valueLabel = { context, state -> percentLabel(context, state.builtinControls.gyroAimSensitivity) },
        boundarySound = true,
        visibleWhen = { it.builtinControls.showMotion }
    ),
    SettingsRow.Toggle(
        key = "gyroAimInvertX",
        labelRes = R.string.settings_builtin_controls_gyro_invert_x_title,
        isOn = { it.builtinControls.gyroAimInvertX },
        change = ::routeSetBuiltinGyroAimInvertX,
        visibleWhen = { it.builtinControls.showMotion }
    ),
    SettingsRow.Toggle(
        key = "gyroAimInvertY",
        labelRes = R.string.settings_builtin_controls_gyro_invert_y_title,
        isOn = { it.builtinControls.gyroAimInvertY },
        change = ::routeSetBuiltinGyroAimInvertY,
        visibleWhen = { it.builtinControls.showMotion }
    ),
    selectAsBackRow()
)

private fun stickRows(): List<SettingsRow> = listOf(
    platformControlRow(
        PlatformControl.ANALOG_AS_DPAD,
        setGlobal = ::routeSetBuiltinAnalogAsDpad,
        platformDefault = { !platformHasAnalog(it) },
        plainSubtitle = { uiState ->
            if (uiState.builtinVideo.isGlobalContext || platformHasAnalog(uiState)) {
                null
            } else {
                stringResource(R.string.settings_builtin_controls_platform_default)
            }
        },
        visibleWhen = { it.builtinControls.showStickMappings }
    ),
    platformControlRow(
        PlatformControl.DPAD_AS_ANALOG,
        setGlobal = ::routeSetBuiltinDpadAsAnalog,
        platformDefault = { false },
        visibleWhen = { it.builtinControls.showStickMappings && it.builtinControls.showDpadAsAnalog }
    )
)

private fun hotkeyRows(): List<SettingsRow> = listOf(
    SettingsRow.Link(
        key = "hotkeys",
        labelRes = R.string.settings_builtin_controls_hotkeys_title,
        icon = Icons.Default.Keyboard,
        open = ::routeShowHotkeysModal,
        focusesOnTap = false,
        confirmResult = InputResult.handled(SoundType.SELECT)
    ),
    SettingsRow.Toggle(
        key = "limitHotkeys",
        labelRes = R.string.settings_builtin_controls_limit_hotkeys_title,
        isOn = { it.builtinControls.limitHotkeysToPlayer1 },
        change = ::routeSetBuiltinLimitHotkeysToPlayer1
    ),
    SettingsRow.Toggle(
        key = "confirmReturnHome",
        labelRes = R.string.settings_builtin_controls_confirm_return_title,
        isOn = { it.builtinControls.confirmReturnHome },
        change = ::routeSetBuiltinConfirmReturnHome,
        subtitle = { stringResource(R.string.settings_builtin_controls_confirm_return_subtitle) }
    ),
    SettingsRow.Toggle(
        key = "toggleFastForward",
        labelRes = R.string.settings_builtin_controls_toggle_ff_title,
        isOn = { it.builtinControls.fastForwardMode == FastForwardMode.TOGGLE },
        change = { vm, on ->
            routeSetBuiltinFastForwardMode(vm, if (on) FastForwardMode.TOGGLE else FastForwardMode.HOLD)
        },
        subtitle = { stringResource(R.string.settings_builtin_controls_toggle_ff_subtitle) }
    ),
    SettingsRow.Toggle(
        key = "preserveFastForwardPitch",
        labelRes = R.string.settings_builtin_controls_ff_pitch_title,
        isOn = { it.builtinControls.fastForwardPreservePitch },
        change = ::routeSetBuiltinFastForwardPreservePitch,
        subtitle = { stringResource(R.string.settings_builtin_controls_ff_pitch_subtitle) }
    ),
    resetAllRow()
)

private fun speedrunRows(): List<SettingsRow> = listOf(
    SettingsRow.Toggle(
        key = "speedrunStartOnReset",
        labelRes = R.string.settings_speedrun_start_on_reset_title,
        isOn = { it.builtinControls.speedrunStartOnReset },
        change = ::routeSetSpeedrunStartOnReset,
        subtitle = { stringResource(R.string.settings_speedrun_start_on_reset_subtitle) }
    ),
    SettingsRow.Toggle(
        key = "speedrunPanelSide",
        labelRes = R.string.settings_speedrun_panel_side_title,
        isOn = { it.builtinControls.speedrunPanelSide == PANEL_SIDE_LEFT },
        change = { vm, on -> routeSetSpeedrunPanelSide(vm, if (on) PANEL_SIDE_LEFT else PANEL_SIDE_RIGHT) }
    ),
    SettingsRow.Slider(
        key = "speedrunPanelWidth",
        labelRes = R.string.settings_speedrun_panel_width_title,
        value = { it.builtinControls.speedrunPanelWidthPercent },
        range = SPEEDRUN_PANEL_WIDTH_RANGE,
        stepSize = PANEL_WIDTH_STEP,
        change = ::routeAdjustSpeedrunPanelWidth,
        valueLabel = { context, state -> percentLabel(context, state.builtinControls.speedrunPanelWidthPercent) },
        subtitle = { stringResource(R.string.settings_speedrun_panel_width_subtitle) },
        boundarySound = true
    )
)

private fun platformHasAnalog(state: SettingsUiState): Boolean =
    state.builtinVideo.currentPlatformContext?.let { PlatformWeightRegistry.hasAnalogStick(it.platformSlug) } == true

private fun platformControlRow(
    control: PlatformControl,
    setGlobal: (SettingsViewModel, Boolean) -> Unit,
    platformDefault: (SettingsUiState) -> Boolean = { control.global(it.builtinControls) },
    plainSubtitle: SettingsRowText? = null,
    visibleWhen: (SettingsUiState) -> Boolean
): SettingsRow {
    fun isOn(state: SettingsUiState): Boolean = if (state.builtinVideo.isGlobalContext) {
        control.global(state.builtinControls)
    } else {
        state.platformContextSettings?.let(control.stored) ?: platformDefault(state)
    }

    fun write(viewModel: SettingsViewModel, state: SettingsUiState, on: Boolean) {
        if (state.builtinVideo.isGlobalContext) {
            setGlobal(viewModel, on)
        } else {
            routeUpdatePlatformControlSetting(viewModel, control.storedField, on)
        }
    }

    return SettingsRow.Custom(
        key = control.key,
        labelRes = control.labelRes,
        visibleWhen = visibleWhen,
        onConfirm = { vm, state ->
            write(vm, state, !isOn(state))
            InputResult.handled(SoundType.TOGGLE)
        },
        onAdjust = { _, _, _ -> InputResult.UNHANDLED },
        onSecondaryAction = { vm, state ->
            if (control.isOverridden(state)) {
                routeUpdatePlatformControlSetting(vm, control.storedField, null)
                InputResult.HANDLED
            } else {
                null
            }
        },
        content = { uiState, viewModel, isFocused, _ ->
            SwitchPreference(
                title = stringResource(control.labelRes),
                subtitle = if (control.isOverridden(uiState)) {
                    stringResource(R.string.settings_builtin_controls_platform_override)
                } else {
                    plainSubtitle?.invoke(uiState)
                },
                isEnabled = isOn(uiState),
                isFocused = isFocused,
                onToggle = { write(viewModel, uiState, it) }
            )
        }
    )
}

internal fun percentLabel(context: Context, percent: Int): String =
    context.getString(R.string.settings_builtin_controls_percent_value, percent)

private fun controllerTypeRow(port: Int): SettingsRow = SettingsRow.Custom(
    key = "controllerType$port",
    labelRes = R.string.settings_builtin_controls_controller_type_title,
    visibleWhen = { state -> state.builtinControls.controllerPorts.any { it.port == port } },
    onConfirm = { _, _ -> InputResult.handled(SoundType.OPEN_MODAL) },
    onAdjust = { vm, _, direction -> routeStepControllerType(vm, port, direction) },
    content = { uiState, viewModel, isFocused, _ -> ControllerTypeRow(port, uiState, viewModel, isFocused) }
)

@Composable
private fun ControllerTypeRow(
    port: Int,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    isFocused: Boolean
) {
    val choice = uiState.builtinControls.controllerPorts.firstOrNull { it.port == port } ?: return
    val autoLabel = stringResource(
        R.string.settings_builtin_controls_controller_type_auto,
        choice.deviceNames.getOrElse(choice.autoIndex) { "" }
    )
    val options = remember(choice, autoLabel) {
        choice.deviceNames.mapIndexed { index, name -> if (index == choice.autoIndex) autoLabel else name }
    }
    CyclePreference(
        title = stringResource(R.string.settings_builtin_controls_controller_type_title, port + 1),
        value = options.getOrElse(choice.selectedIndex) { "" },
        subtitle = stringResource(R.string.settings_builtin_controls_controller_type_subtitle),
        isFocused = isFocused,
        options = options,
        onSelect = { index -> routeSelectControllerType(viewModel, port, index) }
    )
}

private fun selectAsBackRow(): SettingsRow = SettingsRow.Choice(
    key = "selectAsBack",
    labelRes = R.string.settings_builtin_controls_select_as_back_title,
    options = SelectAsBackMode.entries,
    optionLabelRes = { it.labelRes },
    current = { it.builtinControls.selectAsBack },
    change = ::routeSetBuiltinSelectAsBack,
    subtitle = { stringResource(R.string.settings_builtin_controls_select_as_back_subtitle) }
)

private fun resetAllRow(): SettingsRow = SettingsRow.Custom(
    key = "resetAllToGlobal",
    labelRes = R.string.settings_builtin_controls_reset_all,
    visibleWhen = { it.builtinControls.showResetAll },
    onConfirm = { vm, _ ->
        routeResetAllPlatformControlSettings(vm)
        InputResult.handled(SoundType.SELECT)
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    content = { _, viewModel, isFocused, _ ->
        Spacer(modifier = Modifier.height(Dimens.spacingMd))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(Dimens.spacingSm))
        OptionItem(
            label = stringResource(R.string.settings_builtin_controls_reset_all),
            isFocused = isFocused,
            isDangerous = true,
            onClick = { routeResetAllPlatformControlSettings(viewModel) }
        )
    }
)

@Composable
private fun controllerOrderSubtitle(assigned: Int): String? = if (assigned > 0) {
    pluralStringResource(R.plurals.settings_builtin_controls_order_assigned, assigned, assigned)
} else {
    null
}

@Composable
private fun ControlsHeading(@StringRes titleRes: Int, spaceAbove: Boolean) {
    if (spaceAbove) Spacer(modifier = Modifier.height(Dimens.spacingMd))
    Text(
        text = stringResource(titleRes).uppercase(),
        style = MaterialTheme.typography.titleSmall,
        color = LocalArgosyTheme.current.accentInk,
        modifier = Modifier.padding(
            start = Dimens.spacingSm,
            top = Dimens.spacingXs,
            bottom = Dimens.spacingXs
        )
    )
}
