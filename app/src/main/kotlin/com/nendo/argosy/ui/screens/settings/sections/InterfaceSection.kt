package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.AppLanguage
import com.nendo.argosy.data.preferences.FilePickerMode
import com.nendo.argosy.data.preferences.LockScreenStyle
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.data.preferences.ScreenOrientationMode
import com.nendo.argosy.data.preferences.SystemKeyboardSize
import com.nendo.argosy.data.preferences.UiScaleStep
import com.nendo.argosy.domain.model.ArgosyPermission
import com.nendo.argosy.ime.ArgosyKeyboardStatus
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.InfoPreference
import com.nendo.argosy.ui.components.PowerMeter
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.delegates.DisplaySettingsDelegate
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsItem
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.menu.resourceLabel
import com.nendo.argosy.ui.screens.settings.routeCycleAppLanguage
import com.nendo.argosy.ui.screens.settings.routeSetAppLanguage
import kotlinx.coroutines.CoroutineScope

internal val interfaceControllerGripRow = SettingsRow.Link(
    key = "controllerGrip",
    labelRes = R.string.settings_interface_controller_grip_title,
    icon = Icons.Outlined.Gamepad,
    open = { it.navigateToControllerGrip() },
    subtitle = { stringResource(R.string.settings_interface_controller_grip_subtitle) }
)

internal val interfaceHomeScreenRow = SettingsRow.Link(
    key = "homeScreen",
    labelRes = R.string.settings_interface_home_screen_title,
    icon = Icons.Outlined.Home,
    open = { it.navigateToHomeScreen() },
    subtitle = { stringResource(R.string.settings_interface_home_screen_subtitle) }
)

internal val interfaceLibraryViewRow = SettingsRow.Link(
    key = "libraryView",
    labelRes = R.string.settings_interface_library_view_title,
    icon = Icons.Outlined.GridView,
    open = { it.navigateToLibraryView() },
    subtitle = { stringResource(R.string.settings_interface_library_view_subtitle) }
)

internal val interfaceBoxArtRow = SettingsRow.Link(
    key = "boxArt",
    labelRes = R.string.settings_interface_box_art_title,
    icon = Icons.Outlined.Image,
    open = { it.navigateToBoxArt() },
    subtitle = { stringResource(R.string.settings_interface_box_art_subtitle) }
)

internal val interfacePresentationRow = SettingsRow.Link(
    key = "presentation",
    labelRes = R.string.settings_interface_presentation_title,
    icon = Icons.Outlined.Slideshow,
    open = { it.navigateToPresentation() },
    subtitle = { stringResource(R.string.settings_interface_presentation_subtitle) },
    visibleWhen = {
        it.display.dualScreenEnabled && it.display.hasSecondaryDisplay && !it.display.secondaryDisplayUnsupported
    }
)

internal val interfaceOverlayEditorRow = SettingsRow.Link(
    key = "overlayEditor",
    labelRes = R.string.overlay_page_customize,
    icon = Icons.Outlined.Tune,
    open = { it.navigateToGameOverlay() },
    visibleWhen = { it.overlay.layout.enabled }
)

internal val interfaceSettings = SettingsSectionList(
    groups = listOf(
        generalGroup(),
        screensGroup(),
        statusBarGroup(),
        recapsGroup(),
        notificationsGroup(),
        overlayGroup()
    )
)

@Composable
fun InterfaceSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.refreshUsageStatsPermission()
            viewModel.refreshDefaultHome()
            viewModel.refreshArgosyKeyboard()
        }
    }

    val windowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(windowFocused) {
        if (windowFocused) viewModel.refreshArgosyKeyboard()
    }

    SettingsSectionPane(interfaceSettings, uiState, viewModel)
}

private fun generalGroup() = SettingsGroup(
    key = "general",
    titleRes = R.string.settings_interface_section_general,
    items = listOf(
        SettingsRow.ListChoice(
            key = "language",
            labelRes = R.string.settings_main_language_title,
            options = { AppLanguage.entries },
            optionLabel = resourceLabel(::languageLabelRes),
            current = { it.appLanguage },
            step = ::routeCycleAppLanguage,
            select = { vm, language -> routeSetAppLanguage(vm, language.tag) }
        ),
        displaySwitch(
            key = "reducedMotion",
            labelRes = R.string.settings_interface_reduced_motion,
            subtitleRes = R.string.settings_interface_reduced_motion_subtitle,
            isOn = { it.reduceAnimations },
            change = DisplaySettingsDelegate::setReduceAnimations
        ),
        SettingsRow.ListChoice(
            key = "uiScale",
            labelRes = R.string.settings_interface_ui_scale_title,
            options = { UiScaleStep.entries },
            optionLabel = { context, scale -> context.getString(scale.labelRes) },
            current = { it.display.uiScaleStep },
            step = { vm, places -> vm.displayDelegate.cycleUiScaleStep(vm.viewModelScope, places) },
            select = { vm, scale -> vm.displayDelegate.setUiScaleStep(vm.viewModelScope, scale) }
        ),
        displaySwitch(
            key = "hideSystemNavigationBar",
            labelRes = R.string.settings_interface_hide_system_nav_bar_title,
            subtitleRes = R.string.settings_interface_hide_system_nav_bar_subtitle,
            isOn = { it.hideSystemNavigationBar },
            change = DisplaySettingsDelegate::setHideSystemNavigationBar
        ),
        displaySwitch(
            key = "hideSystemStatusBar",
            labelRes = R.string.settings_interface_hide_system_status_bar_title,
            subtitleRes = R.string.settings_interface_hide_system_status_bar_subtitle,
            isOn = { it.hideSystemStatusBar },
            change = DisplaySettingsDelegate::setHideSystemStatusBar
        ),
        interfaceControllerGripRow,
        SettingsRow.ListChoice(
            key = "screenOrientation",
            labelRes = R.string.settings_interface_screen_orientation_title,
            options = { ScreenOrientationMode.entries },
            optionLabel = resourceLabel(::screenOrientationLabelRes),
            current = { it.display.screenOrientation },
            step = { vm, places -> vm.displayDelegate.cycleScreenOrientation(vm.viewModelScope, places) },
            select = { vm, mode -> vm.displayDelegate.setScreenOrientation(vm.viewModelScope, mode) },
            subtitle = { stringResource(R.string.settings_interface_screen_orientation_subtitle) }
        ),
        SettingsRow.ListChoice(
            key = "filePicker",
            labelRes = R.string.settings_interface_file_picker_title,
            options = { FilePickerMode.entries },
            optionLabel = resourceLabel(::filePickerLabelRes),
            current = { it.display.filePicker },
            step = { vm, places -> vm.displayDelegate.cycleFilePicker(vm.viewModelScope, places) },
            select = { vm, mode -> vm.displayDelegate.setFilePicker(vm.viewModelScope, mode) },
            subtitle = { stringResource(R.string.settings_interface_file_picker_subtitle) }
        )
    )
)

private fun screensGroup() = SettingsGroup(
    key = "screens",
    titleRes = R.string.settings_interface_section_screens,
    items = listOf(
        interfaceHomeScreenRow,
        interfaceLibraryViewRow,
        interfaceBoxArtRow,
        interfacePresentationRow,
        displaySwitch(
            key = "lockScreenArt",
            labelRes = R.string.settings_interface_lock_screen_art_title,
            subtitleRes = R.string.settings_interface_lock_screen_art_subtitle,
            isOn = { it.lockScreen.showsArt },
            change = DisplaySettingsDelegate::setLockScreenArt
        ),
        SettingsRow.ListChoice(
            key = "lockScreenStyle",
            labelRes = R.string.settings_interface_lock_screen_style_title,
            options = { LockScreenStyle.entries },
            optionLabel = resourceLabel(::lockScreenStyleLabelRes),
            current = { it.display.lockScreen.style },
            step = { vm, places -> vm.displayDelegate.cycleLockScreenStyle(vm.viewModelScope, places) },
            select = { vm, style -> vm.displayDelegate.setLockScreenStyle(vm.viewModelScope, style) },
            subtitle = { stringResource(lockScreenStyleCostRes(it.display.lockScreen.style)) },
            alwaysList = true,
            optionLeading = { style ->
                PowerMeter(lockScreenStylePower(style), stringResource(lockScreenStyleCostRes(style)))
            },
            visibleWhen = ::drawsLockScreen
        ),
        displaySwitch(
            key = "homeApp",
            labelRes = R.string.settings_interface_home_app_title,
            subtitleRes = R.string.settings_interface_home_app_subtitle,
            isOn = { it.homeAppAvailable },
            change = DisplaySettingsDelegate::setHomeAppAvailable,
            visibleWhen = { !it.isDefaultHome }
        ),
        SettingsItem.Display(key = "homeAppLocked", visibleWhen = { it.display.isDefaultHome }) {
            InfoPreference(
                title = stringResource(R.string.settings_interface_home_app_title),
                value = stringResource(R.string.settings_interface_home_app_locked_value),
                subtitle = stringResource(R.string.settings_interface_home_app_locked_subtitle),
                isFocused = false
            )
        },
        argosyKeyboardRow(),
        SettingsRow.ListChoice(
            key = "keyboardSize",
            labelRes = R.string.settings_interface_keyboard_size_title,
            options = { SystemKeyboardSize.entries },
            optionLabel = resourceLabel(::systemKeyboardSizeLabelRes),
            current = { it.argosyKeyboard.size },
            step = { vm, places -> vm.argosyKeyboardDelegate.cycleSize(vm.viewModelScope, places) },
            select = { vm, size -> vm.argosyKeyboardDelegate.setSize(vm.viewModelScope, size) },
            subtitle = { stringResource(R.string.settings_interface_keyboard_size_subtitle) }
        )
    )
)

private fun statusBarGroup() = SettingsGroup(
    key = "statusBar",
    titleRes = R.string.settings_interface_section_status_bar,
    items = listOf(
        displaySwitch(
            key = "statusClock",
            labelRes = R.string.settings_interface_status_clock_title,
            isOn = { it.showStatusClock },
            change = DisplaySettingsDelegate::setShowStatusClock
        ),
        displaySwitch(
            key = "statusBattery",
            labelRes = R.string.settings_interface_status_battery_title,
            isOn = { it.showStatusBattery },
            change = DisplaySettingsDelegate::setShowStatusBattery
        ),
        displaySwitch(
            key = "statusNetwork",
            labelRes = R.string.settings_interface_status_network_title,
            isOn = { it.showStatusNetwork },
            change = DisplaySettingsDelegate::setShowStatusNetwork
        ),
        displaySwitch(
            key = "compactStatusBar",
            labelRes = R.string.settings_interface_compact_status_bar_title,
            subtitleRes = R.string.settings_interface_compact_status_bar_subtitle,
            isOn = { it.compactStatusBar },
            change = DisplaySettingsDelegate::setCompactStatusBar
        )
    )
)

private fun recapsGroup() = SettingsGroup(
    key = "recaps",
    titleRes = R.string.settings_interface_section_recaps,
    items = listOf(
        displaySwitch(
            key = "preLaunchRecaps",
            labelRes = R.string.settings_interface_pre_launch_recaps_title,
            subtitleRes = R.string.settings_interface_pre_launch_recaps_subtitle,
            isOn = { it.preLaunchRecaps },
            change = DisplaySettingsDelegate::setPreLaunchRecaps
        ),
        displaySwitch(
            key = "monthlyRecap",
            labelRes = R.string.settings_interface_monthly_recap_title,
            subtitleRes = R.string.settings_interface_monthly_recap_subtitle,
            isOn = { it.monthlyRecap },
            change = DisplaySettingsDelegate::setMonthlyRecap
        )
    )
)

private fun notificationsGroup() = SettingsGroup(
    key = "notifications",
    titleRes = R.string.settings_interface_section_notifications,
    items = listOf(
        displaySwitch(
            key = "notifications",
            labelRes = R.string.settings_interface_notifications_title,
            subtitleRes = R.string.settings_interface_notifications_subtitle,
            isOn = { it.notificationsEnabled },
            change = DisplaySettingsDelegate::setNotificationsEnabled
        ),
        SettingsRow.ListChoice(
            key = "noticeCorner",
            labelRes = R.string.settings_interface_notice_corner_title,
            options = { NoticeCorner.entries },
            optionLabel = resourceLabel(::noticeCornerLabelRes),
            current = { it.display.noticeCorner },
            step = { vm, places -> vm.displayDelegate.cycleNoticeCorner(vm.viewModelScope, places) },
            select = { vm, corner -> vm.displayDelegate.setNoticeCorner(vm.viewModelScope, corner) }
        ),
        displaySwitch(
            key = "notifyDownloadsFinished",
            labelRes = R.string.settings_interface_notify_downloads_finished_title,
            isOn = { it.notifyDownloadsFinished },
            change = DisplaySettingsDelegate::setNotifyDownloadsFinished,
            visibleWhen = { it.notificationsEnabled }
        ),
        displaySwitch(
            key = "notifyBattery",
            labelRes = R.string.settings_interface_notify_battery_title,
            subtitleRes = R.string.settings_interface_notify_battery_subtitle,
            isOn = { it.notifyBattery },
            change = DisplaySettingsDelegate::setNotifyBattery
        ),
        displaySwitch(
            key = "notifyCharging",
            labelRes = R.string.settings_interface_notify_charging_title,
            subtitleRes = R.string.settings_interface_notify_charging_subtitle,
            isOn = { it.notifyCharging },
            change = DisplaySettingsDelegate::setNotifyCharging,
            visibleWhen = { it.notificationsEnabled }
        ),
        displaySwitch(
            key = "notifyControllers",
            labelRes = R.string.settings_interface_notify_controllers_title,
            subtitleRes = R.string.settings_interface_notify_controllers_subtitle,
            isOn = { it.notifyControllers },
            change = DisplaySettingsDelegate::setNotifyControllers,
            visibleWhen = { it.notificationsEnabled }
        )
    )
)

private fun overlayGroup() = SettingsGroup(
    key = "overlay",
    titleRes = R.string.settings_interface_section_overlay,
    items = listOf(
        SettingsRow.Toggle(
            key = "overlayEnabled",
            labelRes = R.string.overlay_setting_enabled,
            isOn = { it.overlay.layout.enabled },
            change = { vm, on -> vm.editOverlay { it.copy(enabled = on) } },
            confirmResult = { on -> InputResult.toggled(on) }
        ),
        interfaceOverlayEditorRow
    )
)

private fun drawsLockScreen(state: SettingsUiState): Boolean {
    val permissions = state.permissions.snapshot
    return ArgosyPermission.LIVE_WALLPAPER in permissions.relevant &&
        permissions.isGranted(ArgosyPermission.LIVE_WALLPAPER)
}

private fun displaySwitch(
    key: String,
    @StringRes labelRes: Int,
    isOn: (DisplayState) -> Boolean,
    change: (DisplaySettingsDelegate, CoroutineScope, Boolean) -> Unit,
    @StringRes subtitleRes: Int? = null,
    visibleWhen: (DisplayState) -> Boolean = { true }
) = SettingsRow.Toggle(
    key = key,
    labelRes = labelRes,
    isOn = { isOn(it.display) },
    change = { vm, on -> change(vm.displayDelegate, vm.viewModelScope, on) },
    subtitle = { subtitleRes?.let { stringResource(it) } },
    confirmResult = { InputResult.HANDLED },
    visibleWhen = { visibleWhen(it.display) }
)

private fun argosyKeyboardRow() = SettingsRow.Custom(
    key = "argosyKeyboard",
    labelRes = R.string.settings_interface_argosy_keyboard_title,
    visibleWhen = {
        it.display.isDefaultHome && it.argosyKeyboard.status != ArgosyKeyboardStatus.UNAVAILABLE
    },
    onConfirm = { vm, state ->
        if (state.argosyKeyboard.status == ArgosyKeyboardStatus.ACTIVE) {
            InputResult.handled(SoundType.SILENT)
        } else {
            vm.argosyKeyboardDelegate.activate(vm.viewModelScope)
            InputResult.HANDLED
        }
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    content = { uiState, viewModel, isFocused, focusIndex ->
        val status = uiState.argosyKeyboard.status
        val title = stringResource(R.string.settings_interface_argosy_keyboard_title)
        val value = stringResource(argosyKeyboardValueRes(status))
        val subtitle = stringResource(argosyKeyboardSubtitleRes(status))
        if (status == ArgosyKeyboardStatus.ACTIVE) {
            InfoPreference(title = title, value = value, subtitle = subtitle, isFocused = isFocused)
        } else {
            ActionPreference(
                title = title,
                subtitle = subtitle,
                trailingText = value,
                isFocused = isFocused,
                onClick = {
                    viewModel.setFocusIndex(focusIndex)
                    viewModel.argosyKeyboardDelegate.activate(viewModel.viewModelScope)
                }
            )
        }
    }
)
