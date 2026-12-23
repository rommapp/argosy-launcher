package com.nendo.argosy.ui.screens.settings.sections

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.DisplayRoleOverride
import com.nendo.argosy.data.preferences.EmulatorDisplayTarget
import com.nendo.argosy.data.preferences.ScreenOrientationMode
import com.nendo.argosy.domain.model.DockPin
import com.nendo.argosy.domain.model.NavigationMenuPin
import com.nendo.argosy.hardware.DisplayBadgeSize
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.ControlScreenNumbers
import com.nendo.argosy.ui.screens.settings.LaunchTargetKind
import com.nendo.argosy.ui.screens.settings.LaunchTargetScreens
import com.nendo.argosy.ui.screens.settings.NavigationMenuChoices
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.delegates.DisplaySettingsDelegate
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.menu.resourceLabel
import com.nendo.argosy.ui.screens.settings.routeAdjustScreenDimmerLevel
import com.nendo.argosy.ui.screens.settings.routeAdjustScreenDimmerTimeout
import com.nendo.argosy.ui.screens.settings.routeCycleDisplayRoleOverride
import com.nendo.argosy.ui.screens.settings.routeCycleDockPin
import com.nendo.argosy.ui.screens.settings.routeCycleLaunchTarget
import com.nendo.argosy.ui.screens.settings.routeCycleNavigationMenu
import com.nendo.argosy.ui.screens.settings.routeSelectDockPin
import com.nendo.argosy.ui.screens.settings.routeSelectLaunchTarget
import com.nendo.argosy.ui.screens.settings.routeSelectNavigationMenu
import com.nendo.argosy.ui.screens.settings.routeSetDisplayRoleOverride
import com.nendo.argosy.ui.screens.settings.routeSetDualScreenEnabled
import com.nendo.argosy.ui.screens.settings.screenRole

private val DIM_AFTER_MINUTES = (1..5).toList()

private data class ControlScreenOption(val choice: DisplayRoleOverride, val screens: ControlScreenNumbers)

private data class NavigationMenuOption(val pin: NavigationMenuPin, val choices: NavigationMenuChoices)

private data class LaunchTargetOption(val target: EmulatorDisplayTarget, val screens: LaunchTargetScreens)

internal val displaysAmbientLedRow = SettingsRow.Link(
    key = "ambientLedSettings",
    labelRes = R.string.settings_displays_ambient_led_title,
    icon = Icons.Outlined.WbTwilight,
    open = { it.navigateToAmbientLed() },
    visibleWhen = { it.display.ambientLedAvailable }
)

internal val displaysControllerGripRow = SettingsRow.Link(
    key = "controllerGrip",
    labelRes = R.string.settings_interface_controller_grip_title,
    icon = Icons.Outlined.Gamepad,
    open = { it.navigateToControllerGrip() },
    subtitle = { stringResource(R.string.settings_interface_controller_grip_subtitle) }
)

internal val displaysPresentationScreenRow = SettingsRow.Link(
    key = "presentation",
    labelRes = R.string.settings_displays_presentation_screen_title,
    icon = Icons.Outlined.Slideshow,
    open = { it.navigateToPresentation() },
    subtitle = { stringResource(R.string.settings_displays_presentation_screen_subtitle) },
    keywordsRes = R.string.settings_search_keywords_presentation_screen,
    visibleWhen = {
        it.display.dualScreenEnabled && it.display.hasSecondaryDisplay && !it.display.secondaryDisplayUnsupported
    }
)

internal val displaysSettings = SettingsSectionList(
    spacedGroups = true,
    groups = listOf(screenGroup(), screenSafetyGroup(), displaysGroup(), displayTargetsGroup())
)

@Composable
fun DisplaysSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(displaysSettings, uiState, viewModel)
}

private fun screenGroup() = SettingsGroup(
    key = "screen",
    titleRes = R.string.settings_displays_section_screen,
    items = listOf(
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
        displaysControllerGripRow,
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
        )
    )
)

private fun screenSafetyGroup() = SettingsGroup(
    key = "screenSafety",
    titleRes = R.string.settings_displays_section_screen_safety,
    items = listOf(
        SettingsRow.Toggle(
            key = "screenDimmer",
            labelRes = R.string.settings_displays_screen_dimmer_title,
            isOn = { it.storage.screenDimmerEnabled },
            change = { vm, _ -> vm.storageDelegate.toggleScreenDimmer(vm.viewModelScope) },
            subtitle = { stringResource(R.string.settings_displays_screen_dimmer_subtitle) },
            confirmResult = { InputResult.HANDLED }
        ),
        SettingsRow.ListChoice(
            key = "dimAfter",
            labelRes = R.string.settings_displays_dim_after_title,
            options = { DIM_AFTER_MINUTES },
            optionLabel = ::dimAfterLabel,
            current = { it.storage.screenDimmerTimeoutMinutes },
            step = ::routeAdjustScreenDimmerTimeout,
            select = { vm, minutes ->
                routeAdjustScreenDimmerTimeout(vm, minutes - vm.uiState.value.storage.screenDimmerTimeoutMinutes)
            }
        ),
        SettingsRow.Slider(
            key = "dimLevel",
            labelRes = R.string.settings_displays_dim_level_title,
            value = { it.storage.screenDimmerLevel },
            range = 40..70,
            stepSize = 1,
            change = ::routeAdjustScreenDimmerLevel,
            suffix = "%"
        ),
        SettingsRow.Toggle(
            key = "lidSleep",
            labelRes = R.string.settings_displays_lid_sleep_title,
            isOn = { it.display.lidSleepEnabled },
            change = { vm, on -> vm.displayDelegate.setLidSleepEnabled(vm.viewModelScope, on) },
            subtitle = { stringResource(R.string.settings_displays_lid_sleep_subtitle) },
            confirmResult = { InputResult.HANDLED },
            visibleWhen = { it.display.lidSleepSupported }
        )
    )
)

private fun displaysGroup() = SettingsGroup(
    key = "displays",
    titleRes = R.string.settings_displays_section_displays,
    items = listOf(
        SettingsRow.Toggle(
            key = "dualScreenEnabled",
            labelRes = R.string.settings_displays_dual_screen_title,
            isOn = { it.display.dualScreenEnabled },
            change = ::routeSetDualScreenEnabled,
            subtitle = { uiState ->
                if (uiState.display.secondaryDisplayUnsupported) {
                    stringResource(R.string.settings_displays_dual_screen_subtitle_unsupported)
                } else {
                    null
                }
            },
            confirmResult = { InputResult.HANDLED }
        ),
        SettingsRow.ListChoice(
            key = "displayRoles",
            labelRes = R.string.settings_displays_display_roles_title,
            options = { state ->
                val screens = state.display.controlScreens
                screens.choices.map { ControlScreenOption(it, screens) }
            },
            optionLabel = ::controlScreenLabel,
            current = { ControlScreenOption(it.display.displayRoleOverride, it.display.controlScreens) },
            step = ::routeCycleDisplayRoleOverride,
            select = { vm, option -> routeSetDisplayRoleOverride(vm, option.choice) },
            subtitle = { stringResource(R.string.settings_displays_display_roles_subtitle) },
            stepsWhileHeld = false,
            visibleWhen = ::usesSecondScreen
        ),
        SettingsRow.ListChoice(
            key = "navigationMenu",
            labelRes = R.string.settings_displays_navigation_menu_title,
            options = { state ->
                val choices = state.display.navigationMenu
                choices.options.map { NavigationMenuOption(it, choices) }
            },
            optionLabel = { context, option -> navigationMenuLabel(context, option.pin, option.choices) },
            current = { NavigationMenuOption(it.display.navigationMenu.pin, it.display.navigationMenu) },
            step = ::routeCycleNavigationMenu,
            select = { vm, option ->
                val options = vm.uiState.value.display.navigationMenu.options
                routeSelectNavigationMenu(vm, options.indexOf(option.pin))
            },
            subtitle = { stringResource(R.string.settings_displays_navigation_menu_subtitle) },
            onListVisible = ::showScreenNumbers,
            visibleWhen = ::usesSecondScreen
        ),
        SettingsRow.ListChoice(
            key = "dock",
            labelRes = R.string.settings_displays_dock_title,
            options = { DockPin.entries },
            optionLabel = resourceLabel(::dockPinLabelRes),
            current = { it.display.dockPin },
            step = ::routeCycleDockPin,
            select = { vm, pin -> routeSelectDockPin(vm, pin.ordinal) },
            subtitle = { stringResource(R.string.settings_displays_dock_subtitle) },
            visibleWhen = ::usesSecondScreen
        ),
        SettingsRow.Toggle(
            key = "dualScreenMatchSize",
            labelRes = R.string.settings_displays_match_screen_size_title,
            isOn = { it.display.dualScreenMatchSize },
            change = { vm, on -> vm.displayDelegate.setDualScreenMatchSize(vm.viewModelScope, on) },
            subtitle = { stringResource(R.string.settings_displays_match_screen_size_subtitle) },
            confirmResult = { InputResult.HANDLED },
            visibleWhen = { it.display.dualScreenEnabled && it.display.dualScreenMatchSizeAvailable }
        ),
        displaysPresentationScreenRow,
        SettingsRow.Link(
            key = "screenLayout",
            labelRes = R.string.settings_displays_screens_title,
            icon = Icons.Outlined.Monitor,
            open = { it.navigateToScreens() },
            subtitle = { stringResource(R.string.settings_displays_screens_subtitle) },
            visibleWhen = { it.display.hasPhysicalSecondaryDisplay }
        ),
        displaysAmbientLedRow
    )
)

private fun displayTargetsGroup() = SettingsGroup(
    key = "displayTargets",
    titleRes = R.string.settings_displays_section_display_targets,
    items = listOf(
        launchTargetRow(
            key = "gamesTarget",
            labelRes = R.string.settings_displays_games_target_title,
            kind = LaunchTargetKind.GAMES,
            stored = { it.display.gamesLaunchTarget }
        ),
        launchTargetRow(
            key = "appsTarget",
            labelRes = R.string.settings_displays_apps_target_title,
            kind = LaunchTargetKind.APPS,
            stored = { it.display.appsLaunchTarget }
        ),
        SettingsRow.Link(
            key = "byPlatformAndApp",
            labelRes = R.string.settings_displays_by_platform_and_app_title,
            icon = Icons.Outlined.Tv,
            open = { it.navigateToLaunchTargets() },
            subtitle = { launchTargetCountLabel(it.display.launchTargetSetCount) },
            visibleWhen = { it.display.hasPhysicalSecondaryDisplay }
        )
    )
)

private fun launchTargetRow(
    key: String,
    @StringRes labelRes: Int,
    kind: LaunchTargetKind,
    stored: (SettingsUiState) -> EmulatorDisplayTarget
) = SettingsRow.ListChoice(
    key = key,
    labelRes = labelRes,
    options = { state ->
        val screens = state.display.launchTargetScreens
        screens.options.map { LaunchTargetOption(it, screens) }
    },
    optionLabel = { context, option -> launchTargetLabel(context, option.target, option.screens) },
    current = { state ->
        val screens = state.display.launchTargetScreens
        LaunchTargetOption(screens.shown(stored(state)), screens)
    },
    step = { vm, places -> routeCycleLaunchTarget(vm, kind, places) },
    select = { vm, option ->
        val options = vm.uiState.value.display.launchTargetScreens.options
        routeSelectLaunchTarget(vm, kind, options.indexOf(option.target))
    },
    subtitle = { state -> noAppScreenLabel(state.display.launchTargetScreens, stored(state)) },
    onListVisible = ::showScreenNumbers,
    visibleWhen = { it.display.hasPhysicalSecondaryDisplay }
)

private fun usesSecondScreen(state: SettingsUiState): Boolean =
    state.display.dualScreenEnabled && !state.display.secondaryDisplayUnsupported

private fun showScreenNumbers(visible: Boolean) {
    val manager = DualScreenManagerHolder.instance
    if (visible) manager?.showScreenNumbers(DisplayBadgeSize.SMALL) else manager?.hideScreenNumbers()
}

private fun dimAfterLabel(context: Context, minutes: Int): String =
    context.resources.getQuantityString(R.plurals.settings_displays_dim_after_value, minutes, minutes)

private fun launchTargetLabel(context: Context, target: EmulatorDisplayTarget, screens: LaunchTargetScreens): String {
    val role = context.getString(screenRoleTitleRes(target.screenRole))
    val number = screens.numberFor(target) ?: return role
    return context.getString(R.string.settings_displays_launch_target_value, role, number)
}

@Composable
private fun noAppScreenLabel(screens: LaunchTargetScreens, stored: EmulatorDisplayTarget): String? {
    if (!screens.lacksAppScreen(screens.shown(stored))) return null
    return stringResource(
        R.string.settings_displays_launch_target_no_app_screen,
        launchTargetLabel(LocalContext.current, EmulatorDisplayTarget.PRESENTATION, screens)
    )
}

@Composable
private fun launchTargetCountLabel(count: Int): String = if (count == 0) {
    stringResource(R.string.settings_displays_by_platform_and_app_none)
} else {
    pluralStringResource(R.plurals.settings_displays_by_platform_and_app_count, count, count)
}

private fun navigationMenuLabel(context: Context, pin: NavigationMenuPin, choices: NavigationMenuChoices): String =
    when (pin) {
        NavigationMenuPin.Presentation -> context.getString(R.string.settings_displays_navigation_menu_presentation)
        is NavigationMenuPin.Panel -> choices.numberOf(pin)
            ?.let { context.getString(R.string.settings_displays_navigation_menu_screen, it) }
            ?: context.getString(R.string.settings_displays_navigation_menu_control)
        NavigationMenuPin.Control -> context.getString(R.string.settings_displays_navigation_menu_control)
    }

@StringRes
private fun screenOrientationLabelRes(mode: ScreenOrientationMode): Int = when (mode) {
    ScreenOrientationMode.AUTO -> R.string.settings_interface_screen_orientation_auto
    ScreenOrientationMode.LANDSCAPE -> R.string.settings_interface_screen_orientation_landscape
    ScreenOrientationMode.PORTRAIT -> R.string.settings_interface_screen_orientation_portrait
}

private fun controlScreenLabel(context: Context, option: ControlScreenOption): String =
    option.screens.numberFor(option.choice)
        ?.let { context.getString(R.string.settings_displays_display_roles_screen, it) }
        ?: context.getString(R.string.settings_displays_display_roles_auto)

@StringRes
private fun dockPinLabelRes(pin: DockPin): Int = when (pin) {
    DockPin.CONTROL -> R.string.settings_displays_dock_control
    DockPin.PRESENTATION -> R.string.settings_displays_dock_presentation
}
