package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.ControlsPreferences
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.data.preferences.SelectSwapMode
import com.nendo.argosy.domain.model.ArgosyPermission
import com.nendo.argosy.hardware.SystemHotkeyAction
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.UiShortcut
import com.nendo.argosy.ui.navigation.NavRing
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.delegates.ControlsSettingsDelegate
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.routeAdjustVibrationStrength
import kotlin.math.roundToInt

internal val navigationControlsRow = SettingsRow.Link(
    key = "controls",
    labelRes = R.string.settings_navigation_controls_title,
    icon = Icons.Default.SportsEsports,
    open = { it.navigateToControls() },
    focusesOnTap = false
)

internal val navigationGameButtonsRow = SettingsRow.Link(
    key = "gameButtons",
    labelRes = R.string.settings_navigation_game_buttons_title,
    icon = Icons.Outlined.Gamepad,
    open = { it.navigateToGameButtons() },
    subtitle = { stringResource(R.string.settings_navigation_game_buttons_subtitle) },
    focusesOnTap = false
)

internal val navigationSettings = SettingsSectionList(
    spacedGroups = true,
    groups = listOf(
        SettingsGroup(
            key = "virtualControllers",
            titleRes = R.string.settings_vpad_section,
            items = virtualControllerRows()
        ),
        SettingsGroup(
            key = "controller",
            titleRes = R.string.settings_navigation_section_controller,
            items = controllerRows(),
            spacerWhen = { it.controls.virtualControllers.available }
        ),
        SettingsGroup(
            key = "feedback",
            titleRes = R.string.settings_navigation_section_feedback,
            items = feedbackRows()
        ),
        SettingsGroup(
            key = "menus",
            titleRes = R.string.settings_navigation_section_menus,
            items = menuRows()
        ),
        SettingsGroup(
            key = "navBar",
            titleRes = R.string.settings_navigation_section_nav_bar,
            items = navBarRows()
        ),
        SettingsGroup(
            key = "shortcuts",
            titleRes = R.string.settings_navigation_section_shortcuts,
            items = UiShortcut.entries.map(::shortcutRow)
        ),
        SettingsGroup(
            key = "system",
            titleRes = R.string.settings_navigation_section_system_buttons,
            items = systemRows()
        )
    )
)

@Composable
fun NavigationSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(navigationSettings, uiState, viewModel)
    NavigationModals(uiState.controls, viewModel)
}

private fun toggled(turnedOn: Boolean): InputResult = InputResult.toggled(turnedOn)

private fun controllerRows() = listOf(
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
        confirmResult = ::toggled
    ),
    SettingsRow.Toggle(
        key = "swapXY",
        labelRes = R.string.settings_navigation_swap_xy_title,
        isOn = { it.controls.swapXY },
        change = { vm, on -> vm.controlsDelegate.setSwapXY(vm.viewModelScope, on) },
        confirmResult = ::toggled
    ),
    SettingsRow.Toggle(
        key = "swapStartSelect",
        labelRes = R.string.settings_navigation_swap_start_select_title,
        isOn = { it.controls.swapStartSelect },
        change = { vm, on -> vm.controlsDelegate.setSwapStartSelect(vm.viewModelScope, on) },
        confirmResult = ::toggled
    ),
    SettingsRow.Action(
        key = "forgetController",
        labelRes = R.string.settings_navigation_forget_controller_title,
        perform = { it.controlsDelegate.forgetActiveController(it.viewModelScope) },
        subtitle = { stringResource(R.string.settings_navigation_forget_controller_subtitle) },
        visibleWhen = { it.controls.controllerProfileSaved }
    ),
    SettingsRow.Link(
        key = "checkButtons",
        labelRes = R.string.settings_navigation_check_buttons_title,
        icon = Icons.Default.SportsEsports,
        open = { it.openButtonCheck() },
        focusesOnTap = false,
        confirmResult = InputResult.handled(SoundType.OPEN_MODAL)
    ),
    SettingsRow.Toggle(
        key = "ignoreControllerTouchpad",
        labelRes = R.string.settings_navigation_ignore_controller_touchpad_title,
        isOn = { it.controls.ignoreControllerTouchpad },
        change = { vm, on -> vm.controlsDelegate.setIgnoreControllerTouchpad(vm.viewModelScope, on) },
        subtitle = { stringResource(R.string.settings_navigation_ignore_controller_touchpad_subtitle) },
        confirmResult = ::toggled
    )
)

private fun feedbackRows() = listOf(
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
    )
)

private fun menuRows() = listOf(
    navigationControlsRow,
    navigationGameButtonsRow,
    SettingsRow.Choice(
        key = "menuWrap",
        labelRes = R.string.settings_navigation_menu_wrap_title,
        options = MenuWrapMode.entries,
        optionLabelRes = ::menuWrapLabelRes,
        current = { it.controls.menuWrapMode },
        change = { vm, mode -> vm.controlsDelegate.setMenuWrapMode(vm.viewModelScope, mode) },
        subtitle = { stringResource(R.string.settings_navigation_menu_wrap_subtitle) }
    ),
    SettingsRow.Action(
        key = "drawerPages",
        labelRes = R.string.settings_navigation_drawer_pages_title,
        perform = { it.controlsDelegate.showDrawerPagesModal() },
        subtitle = { stringResource(R.string.settings_navigation_drawer_pages_subtitle) },
        trailingText = {
            stringResource(
                R.string.settings_navigation_drawer_pages_count,
                NavRing.PAGES.size - it.controls.drawerHiddenPages.size,
                NavRing.PAGES.size
            )
        },
        confirmResult = InputResult.handled(SoundType.OPEN_MODAL)
    ),
    SettingsRow.Choice(
        key = "selectLCombo",
        labelRes = R.string.settings_navigation_select_l_combo_title,
        options = ControlsSettingsDelegate.COMBO_OPTIONS,
        optionLabelRes = { ControlsSettingsDelegate.comboDisplayNameRes(it) },
        current = { it.controls.selectLCombo },
        change = { vm, combo -> vm.controlsDelegate.setSelectLCombo(vm.viewModelScope, combo) }
    ),
    SettingsRow.Choice(
        key = "selectRCombo",
        labelRes = R.string.settings_navigation_select_r_combo_title,
        options = ControlsSettingsDelegate.COMBO_OPTIONS,
        optionLabelRes = { ControlsSettingsDelegate.comboDisplayNameRes(it) },
        current = { it.controls.selectRCombo },
        change = { vm, combo -> vm.controlsDelegate.setSelectRCombo(vm.viewModelScope, combo) }
    ),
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

private fun navBarRows() = listOf(
    SettingsRow.Toggle(
        key = "quickNavigation",
        labelRes = R.string.settings_navigation_quick_navigation_title,
        isOn = { it.controls.quickNavigation },
        change = { vm, on -> vm.controlsDelegate.setQuickNavigation(vm.viewModelScope, on) },
        subtitle = { stringResource(R.string.settings_navigation_quick_navigation_subtitle) },
        confirmResult = ::toggled
    ),
    SettingsRow.Toggle(
        key = "navBarAutoHide",
        labelRes = R.string.settings_navigation_nav_bar_keep_title,
        isOn = { !it.controls.navBarAutoHide },
        change = { vm, keep -> vm.controlsDelegate.setNavBarAutoHide(vm.viewModelScope, !keep) },
        subtitle = { stringResource(R.string.settings_navigation_nav_bar_keep_subtitle) },
        confirmResult = ::toggled,
        visibleWhen = { it.controls.quickNavigation }
    ),
    SettingsRow.Action(
        key = "navBarPages",
        labelRes = R.string.settings_navigation_nav_bar_pages_title,
        perform = { it.controlsDelegate.showNavRingModal() },
        subtitle = { stringResource(R.string.settings_navigation_nav_bar_pages_subtitle) },
        trailingText = {
            stringResource(
                R.string.settings_navigation_nav_bar_pages_count,
                it.controls.navRingVisible.size,
                it.controls.navRingRows.size
            )
        },
        confirmResult = InputResult.handled(SoundType.OPEN_MODAL),
        visibleWhen = { it.controls.quickNavigation }
    )
)

private fun systemRows() = listOf(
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
    SettingsRow.Toggle(
        key = "homeButtonInGames",
        labelRes = R.string.settings_navigation_home_button_in_games_title,
        isOn = { it.controls.homeButtonInGames },
        change = { vm, on -> vm.controlsDelegate.setHomeButtonInGames(vm.viewModelScope, on) },
        subtitle = { stringResource(R.string.settings_navigation_home_button_in_games_subtitle) },
        confirmResult = ::toggled
    ),
    quickPanelInEmulatorsRow(),
    SettingsRow.Toggle(
        key = "systemHotkeys",
        labelRes = R.string.settings_navigation_system_hotkeys_title,
        isOn = { it.controls.systemHotkeysEnabled },
        change = { vm, on -> vm.controlsDelegate.setSystemHotkeysEnabled(vm.viewModelScope, on) },
        subtitle = { stringResource(R.string.settings_navigation_system_hotkeys_subtitle) },
        confirmResult = ::toggled
    ),
    systemComboRow(SystemHotkeyAction.HOME),
    systemComboRow(SystemHotkeyAction.BACK),
    systemComboRow(SystemHotkeyAction.SCREENSHOT)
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

@StringRes
private fun menuWrapLabelRes(mode: MenuWrapMode): Int = when (mode) {
    MenuWrapMode.OFF -> R.string.settings_navigation_menu_wrap_off
    MenuWrapMode.HARD_STOP -> R.string.settings_navigation_menu_wrap_hard_stop
    MenuWrapMode.AUTO -> R.string.settings_navigation_menu_wrap_auto
}
