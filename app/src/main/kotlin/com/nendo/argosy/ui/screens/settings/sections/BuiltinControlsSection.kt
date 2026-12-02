package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.platform.PlatformWeightRegistry
import com.nendo.argosy.data.repository.ControllerInfo
import com.nendo.argosy.data.repository.MappingPlatforms
import com.nendo.argosy.libretro.LibretroCoreRegistry
import com.nendo.argosy.libretro.coreoptions.CoreControlManifestRegistry
import com.nendo.argosy.ui.components.CyclePreference
import com.nendo.argosy.ui.components.SegmentedPreference
import com.nendo.argosy.data.local.entity.SelectAsBackMode
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.NavigationPreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.screens.gamedetail.components.OptionItem
import com.nendo.argosy.ui.screens.settings.BuiltinControlsState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.HotkeysModal
import com.nendo.argosy.ui.screens.settings.components.InputMappingModal
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.screens.settings.search.SearchableSetting
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme

internal sealed class BuiltinControlsItem(
    val key: String,
    val section: String,
    val visibleWhen: (BuiltinControlsState) -> Boolean = { true }
) {
    val isFocusable: Boolean get() = this is SearchableSetting

    class Header(
        key: String,
        section: String,
        val titleRes: Int,
        visibleWhen: (BuiltinControlsState) -> Boolean = { true }
    ) : BuiltinControlsItem(key, section, visibleWhen)

    sealed class Row(
        key: String,
        section: String,
        @StringRes override val labelRes: Int,
        visibleWhen: (BuiltinControlsState) -> Boolean = { true }
    ) : BuiltinControlsItem(key, section, visibleWhen), SearchableSetting

    data object ControllerOrder :
        Row("controllerOrder", "controllers", R.string.settings_builtin_controls_order_title)
    data object InputMapping :
        Row("inputMapping", "controllers", R.string.settings_builtin_controls_mapping_title)
    data class ControllerType(val port: Int) : Row(
        "controllerType$port",
        "controllers",
        R.string.settings_builtin_controls_controller_type_title,
        { state -> state.controllerPorts.any { it.port == port } }
    )
    data object Rumble :
        Row("rumble", "controllers", R.string.settings_builtin_controls_rumble_title, { it.showRumble })
    data object Motion :
        Row("motion", "controllers", R.string.settings_builtin_controls_motion_title, { it.showMotion })
    data object GyroAimSensitivity : Row(
        "gyroAimSensitivity",
        "controllers",
        R.string.settings_builtin_controls_gyro_sensitivity_title,
        { it.showMotion }
    )
    data object GyroAimInvertX : Row(
        "gyroAimInvertX",
        "controllers",
        R.string.settings_builtin_controls_gyro_invert_x_title,
        { it.showMotion }
    )
    data object GyroAimInvertY : Row(
        "gyroAimInvertY",
        "controllers",
        R.string.settings_builtin_controls_gyro_invert_y_title,
        { it.showMotion }
    )
    data object SelectAsBack :
        Row("selectAsBack", "controllers", R.string.settings_builtin_controls_select_as_back_title)
    data object AnalogAsDpad : Row(
        "analogAsDpad",
        "sticks",
        R.string.settings_builtin_controls_analog_as_dpad_title,
        { it.showStickMappings }
    )
    data object DpadAsAnalog : Row(
        "dpadAsAnalog",
        "sticks",
        R.string.settings_builtin_controls_dpad_as_analog_title,
        { it.showStickMappings && it.showDpadAsAnalog }
    )
    data object Hotkeys : Row("hotkeys", "hotkeys", R.string.settings_builtin_controls_hotkeys_title)
    data object LimitHotkeysToPlayer1 :
        Row("limitHotkeys", "hotkeys", R.string.settings_builtin_controls_limit_hotkeys_title)
    data object ConfirmReturnHome :
        Row("confirmReturnHome", "hotkeys", R.string.settings_builtin_controls_confirm_return_title)
    data object ToggleFastForward :
        Row("toggleFastForward", "hotkeys", R.string.settings_builtin_controls_toggle_ff_title)
    data object PreserveFastForwardPitch :
        Row("preserveFastForwardPitch", "hotkeys", R.string.settings_builtin_controls_ff_pitch_title)
    data object ResetAllToGlobal : Row(
        "resetAllToGlobal",
        "hotkeys",
        R.string.settings_builtin_controls_reset_all,
        { it.showResetAll }
    )

    data object SpeedrunStartOnReset :
        Row("speedrunStartOnReset", "speedrun", R.string.settings_speedrun_start_on_reset_title)
    data object SpeedrunPanelSide :
        Row("speedrunPanelSide", "speedrun", R.string.settings_speedrun_panel_side_title)
    data object SpeedrunPanelWidth :
        Row("speedrunPanelWidth", "speedrun", R.string.settings_speedrun_panel_width_title)

    data object TouchEnabled : Row("touchEnabled", "touchControls", R.string.settings_touch_enabled_title)
    data object TouchOpacityLandscape : Row(
        "touchOpacityLandscape",
        "touchControls",
        R.string.settings_touch_opacity_landscape_title,
        { it.touchEnabled }
    )
    data object TouchOpacityPortrait : Row(
        "touchOpacityPortrait",
        "touchControls",
        R.string.settings_touch_opacity_portrait_title,
        { it.touchEnabled }
    )
    data object TouchSizeScale :
        Row("touchSizeScale", "touchControls", R.string.settings_touch_size_title, { it.touchEnabled })
    data object TouchHaptic :
        Row("touchHaptic", "touchControls", R.string.settings_touch_haptic_title, { it.touchEnabled })
    data object TouchFadeOnIdle :
        Row("touchFadeOnIdle", "touchControls", R.string.settings_touch_fade_title, { it.touchEnabled })
    data object TouchSwapHanded : Row(
        "touchSwapHanded",
        "touchControls",
        R.string.settings_touch_swap_handed_title,
        { it.touchEnabled }
    )
    data object TouchLockOrientation :
        Row("touchLockOrientation", "touchControls", R.string.settings_touch_lock_orientation_title)
    data object TouchMirror180 :
        Row("touchMirror180", "touchControls", R.string.settings_touch_mirror_title, { it.touchEnabled })
    data object TouchColouredFaceButtons : Row(
        "touchColouredFaceButtons",
        "touchControls",
        R.string.settings_touch_coloured_faces_title,
        { it.touchEnabled }
    )
    data object TouchGenesis6Button :
        Row("touchGenesis6Button", "touchControls", R.string.settings_touch_genesis6_title)
    data object TouchCustomizeLayouts : Row(
        "touchCustomizeLayouts",
        "touchControls",
        R.string.settings_touch_customize_title,
        { it.touchEnabled }
    )

    companion object {
        private val ControllersHeader = Header(
            "controllersHeader",
            "controllers",
            R.string.settings_builtin_controls_section_controllers
        )
        private val SticksHeader = Header(
            "sticksHeader",
            "sticks",
            R.string.settings_builtin_controls_section_sticks
        ) { it.showStickMappings }
        private val HotkeysHeader =
            Header("hotkeysHeader", "hotkeys", R.string.settings_builtin_controls_section_hotkeys)
        private val SpeedrunHeader =
            Header("speedrunHeader", "speedrun", R.string.settings_builtin_controls_section_speedrun)
        private val TouchHeader =
            Header("touchControlsHeader", "touchControls", R.string.settings_builtin_controls_section_touch)

        val ALL: List<BuiltinControlsItem>
            get() = listOf(
                ControllersHeader,
                ControllerOrder,
                InputMapping,
                ControllerType(0),
                ControllerType(1),
                ControllerType(2),
                ControllerType(3),
                Rumble,
                Motion,
                GyroAimSensitivity,
                GyroAimInvertX,
                GyroAimInvertY,
                SelectAsBack,
                SticksHeader,
                AnalogAsDpad,
                DpadAsAnalog,
                HotkeysHeader,
                Hotkeys,
                LimitHotkeysToPlayer1,
                ConfirmReturnHome,
                ToggleFastForward,
                PreserveFastForwardPitch,
                ResetAllToGlobal,
                SpeedrunHeader,
                SpeedrunStartOnReset,
                SpeedrunPanelSide,
                SpeedrunPanelWidth,
                TouchHeader,
                TouchEnabled,
                TouchOpacityLandscape,
                TouchOpacityPortrait,
                TouchSizeScale,
                TouchHaptic,
                TouchFadeOnIdle,
                TouchSwapHanded,
                TouchLockOrientation,
                TouchMirror180,
                TouchColouredFaceButtons,
                TouchGenesis6Button,
                TouchCustomizeLayouts
            )
    }
}

internal val builtinControlsLayout = SettingsLayout<BuiltinControlsItem, BuiltinControlsState>(
    allItems = BuiltinControlsItem.ALL,
    isFocusable = { it.isFocusable },
    visibleWhen = { item, state -> item.visibleWhen(state) },
    sectionOf = { it.section },
    sectionTitleRes = {
        when (it) {
            "controllers" -> R.string.settings_builtin_controls_section_controllers
            "sticks" -> R.string.settings_builtin_controls_section_sticks
            "hotkeys" -> R.string.settings_builtin_controls_section_hotkeys
            "speedrun" -> R.string.settings_builtin_controls_section_speedrun
            "touchControls" -> R.string.settings_builtin_controls_section_touch
            else -> null
        }
    }
)

internal fun builtinControlsMaxFocusIndex(state: BuiltinControlsState): Int =
    builtinControlsLayout.maxFocusIndex(state)

internal fun builtinControlsItemAtFocusIndex(index: Int, state: BuiltinControlsState): BuiltinControlsItem? =
    builtinControlsLayout.itemAtFocusIndex(index, state)

internal fun builtinControlsSections(state: BuiltinControlsState) =
    builtinControlsLayout.buildSections(state)

@Composable
fun BuiltinControlsSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val controlsState = uiState.builtinControls
    val context = LocalContext.current
    val hotkeysFlow = remember(viewModel) { viewModel.observeHotkeys() }
    val hotkeys by hotkeysFlow.collectAsState(initial = emptyList())

    val videoState = uiState.builtinVideo
    val isGlobal = videoState.isGlobalContext
    val platformContext = videoState.currentPlatformContext
    val platformSettings = platformContext?.let {
        uiState.platformLibretro.platformSettings[it.platformId]
    }
    val effectiveRumble = if (isGlobal) controlsState.rumbleEnabled
        else platformSettings?.rumbleEnabled ?: controlsState.rumbleEnabled
    val effectiveMotion = if (isGlobal) controlsState.motionEnabled
        else platformSettings?.motionEnabled ?: controlsState.motionEnabled
    val platformSlug = platformContext?.platformSlug
    val platformHasAnalog = platformSlug != null && PlatformWeightRegistry.hasAnalogStick(platformSlug)
    val effectiveAnalogAsDpad = if (isGlobal) controlsState.analogAsDpad
        else platformSettings?.analogAsDpad
            ?: !platformHasAnalog
    val effectiveDpadAsAnalog = if (isGlobal) controlsState.dpadAsAnalog
        else platformSettings?.dpadAsAnalog ?: false

    val visibleItems = remember(controlsState) {
        builtinControlsLayout.visibleItems(controlsState)
    }
    val sections = remember(controlsState, context) {
        builtinControlsLayout.buildSections(controlsState, context)
    }

    fun isFocused(item: BuiltinControlsItem): Boolean =
        uiState.focusedIndex == builtinControlsLayout.focusIndexOf(item, controlsState)

    Box(modifier = Modifier.fillMaxSize()) {
        SectionPaneLayout(
            items = visibleItems,
            sections = sections,
            focusedIndex = uiState.focusedIndex,
            focusToListIndex = { builtinControlsLayout.focusToListIndex(it, controlsState) },
            itemKey = { it.key },
            isNavItem = { false },
            onSectionTap = { viewModel.setFocusIndex(it.focusStartIndex) },
            modifier = Modifier
                .fillMaxSize()
                .padding(Dimens.spacingMd),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) { item ->
            when (item) {
                is BuiltinControlsItem.Header -> {
                    if (item.section != "controllers") {
                        Spacer(modifier = Modifier.height(Dimens.spacingMd))
                    }
                    Text(
                        text = stringResource(item.titleRes).uppercase(),
                        style = MaterialTheme.typography.titleSmall,
                        color = LocalArgosyTheme.current.accentInk,
                        modifier = Modifier.padding(
                            start = Dimens.spacingSm,
                            top = Dimens.spacingXs,
                            bottom = Dimens.spacingXs
                        )
                    )
                }

                is BuiltinControlsItem.Rumble -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = if (!isGlobal && platformSettings?.rumbleEnabled != null) {
                        stringResource(R.string.settings_builtin_controls_platform_override)
                    } else {
                        stringResource(R.string.settings_builtin_controls_rumble_subtitle)
                    },
                    isEnabled = effectiveRumble,
                    isFocused = isFocused(item),
                    onToggle = {
                        if (isGlobal) viewModel.setBuiltinRumbleEnabled(it)
                        else viewModel.updatePlatformControlSetting("rumbleEnabled", it)
                    }
                )

                is BuiltinControlsItem.Motion -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = if (!isGlobal && platformSettings?.motionEnabled != null) {
                        stringResource(R.string.settings_builtin_controls_platform_override)
                    } else {
                        stringResource(R.string.settings_builtin_controls_motion_subtitle)
                    },
                    isEnabled = effectiveMotion,
                    isFocused = isFocused(item),
                    onToggle = {
                        if (isGlobal) viewModel.setBuiltinMotionEnabled(it)
                        else viewModel.updatePlatformControlSetting("motionEnabled", it)
                    }
                )

                is BuiltinControlsItem.GyroAimSensitivity -> CyclePreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_builtin_controls_gyro_sensitivity_subtitle),
                    value = stringResource(
                        R.string.settings_builtin_controls_percent_value,
                        controlsState.gyroAimSensitivity
                    ),
                    isFocused = isFocused(item),
                    onClick = { viewModel.stepBuiltinGyroAimSensitivity(1) },
                    onPrev = { viewModel.stepBuiltinGyroAimSensitivity(-1) }
                )

                is BuiltinControlsItem.GyroAimInvertX -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_builtin_controls_gyro_invert_x_subtitle),
                    isEnabled = controlsState.gyroAimInvertX,
                    isFocused = isFocused(item),
                    onToggle = { viewModel.setBuiltinGyroAimInvertX(it) }
                )

                is BuiltinControlsItem.GyroAimInvertY -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_builtin_controls_gyro_invert_y_subtitle),
                    isEnabled = controlsState.gyroAimInvertY,
                    isFocused = isFocused(item),
                    onToggle = { viewModel.setBuiltinGyroAimInvertY(it) }
                )

                is BuiltinControlsItem.ControllerOrder -> NavigationPreference(
                    icon = Icons.Default.SortByAlpha,
                    title = stringResource(item.labelRes),
                    subtitle = if (controlsState.controllerOrderCount > 0) {
                        pluralStringResource(
                            R.plurals.settings_builtin_controls_order_assigned,
                            controlsState.controllerOrderCount,
                            controlsState.controllerOrderCount
                        )
                    } else {
                        stringResource(R.string.settings_builtin_controls_order_subtitle)
                    },
                    isFocused = isFocused(item),
                    onClick = { viewModel.showControllerOrderModal() }
                )

                is BuiltinControlsItem.InputMapping -> NavigationPreference(
                    icon = Icons.Default.Gamepad,
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_builtin_controls_mapping_subtitle),
                    isFocused = isFocused(item),
                    onClick = { viewModel.showInputMappingModal() }
                )

                is BuiltinControlsItem.ControllerType -> {
                    val choice = controlsState.controllerPorts.firstOrNull { it.port == item.port }
                    if (choice != null) {
                        val autoLabel = stringResource(
                            R.string.settings_builtin_controls_controller_type_auto,
                            choice.deviceNames.getOrElse(choice.autoIndex) { "" }
                        )
                        val options = remember(choice, autoLabel) {
                            choice.deviceNames.mapIndexed { index, name ->
                                if (index == choice.autoIndex) autoLabel else name
                            }
                        }
                        CyclePreference(
                            title = stringResource(item.labelRes, item.port + 1),
                            value = options.getOrElse(choice.selectedIndex) { "" },
                            subtitle = stringResource(R.string.settings_builtin_controls_controller_type_subtitle),
                            isFocused = isFocused(item),
                            onClick = { viewModel.stepControllerType(item.port, 1) },
                            onPrev = { viewModel.stepControllerType(item.port, -1) },
                            options = options,
                            onSelect = { index -> viewModel.selectControllerType(item.port, index) }
                        )
                    }
                }

                is BuiltinControlsItem.AnalogAsDpad -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = if (!isGlobal && platformSettings?.analogAsDpad != null) {
                        stringResource(R.string.settings_builtin_controls_platform_override)
                    } else if (!isGlobal && !platformHasAnalog) {
                        stringResource(R.string.settings_builtin_controls_platform_default)
                    } else {
                        stringResource(R.string.settings_builtin_controls_analog_as_dpad_subtitle)
                    },
                    isEnabled = effectiveAnalogAsDpad,
                    isFocused = isFocused(item),
                    onToggle = {
                        if (isGlobal) viewModel.setBuiltinAnalogAsDpad(it)
                        else viewModel.updatePlatformControlSetting("analogAsDpad", it)
                    }
                )

                is BuiltinControlsItem.DpadAsAnalog -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = if (!isGlobal && platformSettings?.dpadAsAnalog != null) {
                        stringResource(R.string.settings_builtin_controls_platform_override)
                    } else {
                        stringResource(R.string.settings_builtin_controls_dpad_as_analog_subtitle)
                    },
                    isEnabled = effectiveDpadAsAnalog,
                    isFocused = isFocused(item),
                    onToggle = {
                        if (isGlobal) viewModel.setBuiltinDpadAsAnalog(it)
                        else viewModel.updatePlatformControlSetting("dpadAsAnalog", it)
                    }
                )

                is BuiltinControlsItem.Hotkeys -> NavigationPreference(
                    icon = Icons.Default.Keyboard,
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_builtin_controls_hotkeys_subtitle),
                    isFocused = isFocused(item),
                    onClick = { viewModel.showHotkeysModal() }
                )

                is BuiltinControlsItem.SelectAsBack -> SegmentedPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_builtin_controls_select_as_back_subtitle),
                    options = SelectAsBackMode.entries.map { stringResource(it.labelRes) },
                    selectedIndex = SelectAsBackMode.entries.indexOf(controlsState.selectAsBack),
                    isFocused = isFocused(item),
                    onSelect = { viewModel.setBuiltinSelectAsBack(SelectAsBackMode.entries[it]) }
                )

                is BuiltinControlsItem.LimitHotkeysToPlayer1 -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_builtin_controls_limit_hotkeys_subtitle),
                    isEnabled = controlsState.limitHotkeysToPlayer1,
                    isFocused = isFocused(item),
                    onToggle = { viewModel.setBuiltinLimitHotkeysToPlayer1(it) }
                )

                is BuiltinControlsItem.ConfirmReturnHome -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_builtin_controls_confirm_return_subtitle),
                    isEnabled = controlsState.confirmReturnHome,
                    isFocused = isFocused(item),
                    onToggle = { viewModel.setBuiltinConfirmReturnHome(it) }
                )

                is BuiltinControlsItem.ToggleFastForward -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_builtin_controls_toggle_ff_subtitle),
                    isEnabled = controlsState.fastForwardMode == com.nendo.argosy.data.local.entity.FastForwardMode.TOGGLE,
                    isFocused = isFocused(item),
                    onToggle = { enabled ->
                        viewModel.setBuiltinFastForwardMode(
                            if (enabled) com.nendo.argosy.data.local.entity.FastForwardMode.TOGGLE
                            else com.nendo.argosy.data.local.entity.FastForwardMode.HOLD
                        )
                    }
                )

                is BuiltinControlsItem.PreserveFastForwardPitch -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_builtin_controls_ff_pitch_subtitle),
                    isEnabled = controlsState.fastForwardPreservePitch,
                    isFocused = isFocused(item),
                    onToggle = { viewModel.setBuiltinFastForwardPreservePitch(it) }
                )

                is BuiltinControlsItem.ResetAllToGlobal -> {
                    Spacer(modifier = Modifier.height(Dimens.spacingMd))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(Dimens.spacingSm))
                    OptionItem(
                        label = stringResource(item.labelRes),
                        isFocused = isFocused(item),
                        isDangerous = true,
                        onClick = { viewModel.resetAllPlatformControlSettings() }
                    )
                }

                is BuiltinControlsItem.SpeedrunStartOnReset -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_speedrun_start_on_reset_subtitle),
                    isEnabled = controlsState.speedrunStartOnReset,
                    isFocused = isFocused(item),
                    onToggle = { viewModel.setSpeedrunStartOnReset(it) }
                )

                is BuiltinControlsItem.SpeedrunPanelSide -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_speedrun_panel_side_subtitle),
                    isEnabled = controlsState.speedrunPanelSide == "Left",
                    isFocused = isFocused(item),
                    onToggle = { viewModel.setSpeedrunPanelSide(if (it) "Left" else "Right") }
                )

                is BuiltinControlsItem.SpeedrunPanelWidth -> CyclePreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_speedrun_panel_width_subtitle),
                    value = stringResource(
                        R.string.settings_builtin_controls_percent_value,
                        controlsState.speedrunPanelWidthPercent
                    ),
                    isFocused = isFocused(item),
                    onClick = { viewModel.adjustSpeedrunPanelWidth(5) },
                    onPrev = { viewModel.adjustSpeedrunPanelWidth(-5) }
                )

                is BuiltinControlsItem.TouchEnabled -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_touch_enabled_subtitle),
                    isEnabled = controlsState.touchEnabled,
                    isFocused = isFocused(item),
                    onToggle = { viewModel.setTouchEnabled(it) }
                )
                is BuiltinControlsItem.TouchOpacityLandscape -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(
                        R.string.settings_touch_current_percent,
                        (controlsState.touchOpacityLandscape * 100).toInt()
                    ),
                    isEnabled = controlsState.touchOpacityLandscape > 0.5f,
                    isFocused = isFocused(item),
                    onToggle = {
                        viewModel.setTouchOpacityLandscape(if (it) 0.7f else 0.4f)
                    }
                )
                is BuiltinControlsItem.TouchOpacityPortrait -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(
                        R.string.settings_touch_current_percent,
                        (controlsState.touchOpacityPortrait * 100).toInt()
                    ),
                    isEnabled = controlsState.touchOpacityPortrait > 0.7f,
                    isFocused = isFocused(item),
                    onToggle = {
                        viewModel.setTouchOpacityPortrait(if (it) 1.0f else 0.7f)
                    }
                )
                is BuiltinControlsItem.TouchSizeScale -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(
                        R.string.settings_touch_current_percent,
                        (controlsState.touchSizeScale * 100).toInt()
                    ),
                    isEnabled = controlsState.touchSizeScale > 1.0f,
                    isFocused = isFocused(item),
                    onToggle = {
                        viewModel.setTouchSizeScale(if (it) 1.2f else 1.0f)
                    }
                )
                is BuiltinControlsItem.TouchHaptic -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_touch_haptic_subtitle),
                    isEnabled = controlsState.touchHaptic,
                    isFocused = isFocused(item),
                    onToggle = { viewModel.setTouchHaptic(it) }
                )
                is BuiltinControlsItem.TouchFadeOnIdle -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_touch_fade_subtitle),
                    isEnabled = controlsState.touchFadeOnIdle,
                    isFocused = isFocused(item),
                    onToggle = { viewModel.setTouchFadeOnIdle(it) }
                )
                is BuiltinControlsItem.TouchSwapHanded -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_touch_swap_handed_subtitle),
                    isEnabled = controlsState.touchSwapHanded,
                    isFocused = isFocused(item),
                    onToggle = { viewModel.setTouchSwapHanded(it) }
                )
                is BuiltinControlsItem.TouchLockOrientation -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_touch_lock_orientation_subtitle),
                    isEnabled = controlsState.touchLockOrientation,
                    isFocused = isFocused(item),
                    onToggle = { viewModel.setTouchLockOrientation(it) }
                )
                is BuiltinControlsItem.TouchMirror180 -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_touch_mirror_subtitle),
                    isEnabled = controlsState.touchMirror180,
                    isFocused = isFocused(item),
                    onToggle = { viewModel.setTouchMirror180(it) }
                )
                is BuiltinControlsItem.TouchColouredFaceButtons -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_touch_coloured_faces_subtitle),
                    isEnabled = controlsState.touchColouredFaceButtons,
                    isFocused = isFocused(item),
                    onToggle = { viewModel.setTouchColouredFaceButtons(it) }
                )
                is BuiltinControlsItem.TouchGenesis6Button -> SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_touch_genesis6_subtitle),
                    isEnabled = controlsState.touchGenesis6Button,
                    isFocused = isFocused(item),
                    onToggle = { viewModel.setTouchGenesis6Button(it) }
                )

                is BuiltinControlsItem.TouchCustomizeLayouts -> NavigationPreference(
                    icon = Icons.Default.Gamepad,
                    title = stringResource(item.labelRes),
                    subtitle = stringResource(R.string.settings_touch_customize_subtitle),
                    isFocused = isFocused(item),
                    onClick = { viewModel.showTouchLayoutEditor() }
                )

                else -> {}
            }
        }

        if (controlsState.showInputMappingModal) {
            val controllers by viewModel.connectedControllers.collectAsState()
            val activeController by viewModel.activeController.collectAsState()
            val lockedPlatformIndex = if (!isGlobal && platformSlug != null) {
                MappingPlatforms.indexForPlatformSlug(platformSlug)
            } else {
                null
            }
            InputMappingModal(
                controllers = controllers,
                activeController = activeController,
                onHoldActiveController = viewModel::holdActiveController,
                inputDispatcher = LocalInputDispatcher.current,
                lockedPlatformIndexFor = lockedPlatformIndex?.let { index -> { _: ControllerInfo -> index } },
                onGetMapping = { controller, platformId ->
                    viewModel.getControllerMapping(controller, platformId)
                },
                onSaveMapping = { controller, mapping, presetName, isAutoDetected, platformId ->
                    viewModel.saveControllerMapping(controller, mapping, presetName, isAutoDetected, platformId)
                },
                onApplyPreset = { controller, presetName ->
                    viewModel.applyControllerPreset(controller, presetName)
                },
                onDismiss = { viewModel.hideInputMappingModal() }
            )
        }

        if (controlsState.showHotkeysModal) {
            val coreInfo = if (!isGlobal && platformSlug != null) {
                LibretroCoreRegistry.getDefaultCoreForPlatform(platformSlug)
            } else {
                null
            }
            HotkeysModal(
                hotkeys = hotkeys,
                onSaveHotkey = { action, keyCodes, scopeType, scopeKey -> viewModel.saveHotkey(action, keyCodes, scopeType, scopeKey) },
                onClearHotkey = { action, scopeType, scopeKey -> viewModel.clearHotkey(action, scopeType, scopeKey) },
                onSetHoldMs = { action, holdMs, scopeType, scopeKey -> viewModel.setHotkeyHoldMs(action, holdMs, scopeType, scopeKey) },
                onDismiss = { viewModel.hideHotkeysModal() },
                coreId = coreInfo?.coreId,
                coreName = coreInfo?.displayName,
                platformSlug = if (!isGlobal) platformSlug else null,
                coreControls = coreInfo?.let { CoreControlManifestRegistry.getManifest(it.coreId)?.controls } ?: emptyList(),
                onSaveCoreControl = { retropadId, mode, keyCodes ->
                    coreInfo?.let { viewModel.saveCoreControlHotkey(it.coreId, retropadId, mode, keyCodes) }
                },
                onClearCoreBind = { id -> viewModel.deleteCoreBind(id) }
            )
        }

        if (controlsState.showTouchLayoutEditorModal) {
            com.nendo.argosy.ui.screens.touchlayout.TouchLayoutEditorModal(
                repository = viewModel.touchLayoutRepository,
                onDismiss = { viewModel.hideTouchLayoutEditor() }
            )
        }
    }
}
