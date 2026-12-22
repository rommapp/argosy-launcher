package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.ArgosyPermission
import com.nendo.argosy.data.preferences.ControlsPreferences
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.data.preferences.SelectSwapMode
import com.nendo.argosy.hardware.SystemHotkeyAction
import com.nendo.argosy.libretro.HotkeyManager
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.hardware.vpad.VpadState
import com.nendo.argosy.ui.common.virtualPadStateLabelRes
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.InfoPreference
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.screens.settings.delegates.VirtualControllersUi
import com.nendo.argosy.ui.components.NavigationPreference
import com.nendo.argosy.ui.screens.setup.components.ButtonCheckPanel
import com.nendo.argosy.ui.components.SegmentedPreference
import com.nendo.argosy.ui.components.SliderPreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.input.UiShortcut
import com.nendo.argosy.ui.input.UiShortcutKeys
import com.nendo.argosy.ui.screens.settings.ControlsState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.navigation.NavRing
import com.nendo.argosy.ui.screens.settings.components.DrawerPagesPopup
import com.nendo.argosy.ui.screens.settings.components.NavRingPopup
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import com.nendo.argosy.ui.screens.settings.components.ShortcutCaptureModal
import com.nendo.argosy.ui.screens.settings.components.SystemComboCaptureModal
import com.nendo.argosy.ui.screens.settings.delegates.ControlsSettingsDelegate
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.screens.settings.search.SearchableSetting
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import kotlin.math.roundToInt

internal sealed class NavigationItem(
    val key: String,
    val section: String,
    val visibleWhen: (ControlsState) -> Boolean = { true }
) {
    val isFocusable: Boolean get() = this is SearchableSetting

    class Header(
        key: String,
        section: String,
        val titleRes: Int,
        visibleWhen: (ControlsState) -> Boolean = { true }
    ) : NavigationItem(key, section, visibleWhen)

    class SectionSpacer(key: String, section: String, visibleWhen: (ControlsState) -> Boolean = { true })
        : NavigationItem(key, section, visibleWhen)

    sealed class Row(
        key: String,
        section: String,
        @StringRes override val labelRes: Int,
        visibleWhen: (ControlsState) -> Boolean = { true }
    ) : NavigationItem(key, section, visibleWhen), SearchableSetting

    data object VirtualControllers : Row(
        key = "virtualControllers",
        section = "vcontrollers",
        labelRes = R.string.settings_vpad_toggle_title,
        visibleWhen = { it.virtualControllers.available }
    )
    data object CloseGameAndTurnOff : Row(
        key = "virtualControllersCloseGame",
        section = "vcontrollers",
        labelRes = R.string.settings_vpad_close_and_turn_off_title,
        visibleWhen = { it.virtualControllers.available && it.virtualControllers.turnOffPending }
    )
    data object VirtualControllersStatus : Row(
        key = "virtualControllersStatus",
        section = "vcontrollers",
        labelRes = R.string.settings_vpad_status_title,
        visibleWhen = { it.virtualControllers.available }
    )
    data object EmulatorBindings : Row(
        key = "emulatorBindings",
        section = "vcontrollers",
        labelRes = R.string.settings_vpad_bindings_title,
        visibleWhen = { it.virtualControllers.available }
    )
    data object RestoreEmulatorControls : Row(
        key = "restoreEmulatorControls",
        section = "vcontrollers",
        labelRes = R.string.settings_vpad_restore_title,
        visibleWhen = { it.virtualControllers.available && it.virtualControllers.showsRestore }
    )

    data object ControllerLayout :
        Row("layout", "controller", R.string.settings_navigation_controller_layout_title)
    data object ButtonIcons :
        Row("buttonIcons", "controller", R.string.settings_navigation_button_icons_title)
    data object SwapAB : Row("swapAB", "controller", R.string.settings_navigation_swap_ab_title)
    data object SwapXY : Row("swapXY", "controller", R.string.settings_navigation_swap_xy_title)
    data object SwapStartSelect :
        Row("swapStartSelect", "controller", R.string.settings_navigation_swap_start_select_title)
    data object ForgetController : Row(
        key = "forgetController",
        section = "controller",
        labelRes = R.string.settings_navigation_forget_controller_title,
        visibleWhen = { it.controllerProfileSaved }
    )
    data object CheckButtons :
        Row("checkButtons", "controller", R.string.settings_navigation_check_buttons_title)
    data object IgnoreControllerTouchpad : Row(
        "ignoreControllerTouchpad",
        "controller",
        R.string.settings_navigation_ignore_controller_touchpad_title
    )

    data object HapticFeedback : Row("haptic", "feedback", R.string.settings_navigation_haptic_title)
    data object VibrationStrength : Row(
        key = "vibration",
        section = "feedback",
        labelRes = R.string.settings_navigation_vibration_title,
        visibleWhen = { it.hapticEnabled }
    )

    data object GameButtons :
        Row("gameButtons", "menus", R.string.settings_navigation_game_buttons_title)
    data object Controls :
        Row("controls", "menus", R.string.settings_navigation_controls_title)
    data object MenuWrap : Row("menuWrap","menus", R.string.settings_navigation_menu_wrap_title)
    data object DrawerPages :
        Row("drawerPages", "menus", R.string.settings_navigation_drawer_pages_title)
    data object SelectLCombo :
        Row("selectLCombo", "menus", R.string.settings_navigation_select_l_combo_title)
    data object SelectRCombo :
        Row("selectRCombo", "menus", R.string.settings_navigation_select_r_combo_title)
    data object SelectSwap : Row(
        key = "selectSwap",
        section = "menus",
        labelRes = R.string.settings_navigation_select_swap_title,
        visibleWhen = { it.hasSecondaryDisplay }
    )

    data object QuickNavigation :
        Row("quickNavigation", "navbar", R.string.settings_navigation_quick_navigation_title)
    data object NavBarKeep : Row(
        key = "navBarAutoHide",
        section = "navbar",
        labelRes = R.string.settings_navigation_nav_bar_keep_title,
        visibleWhen = { it.quickNavigation }
    )
    data object NavBarPages : Row(
        key = "navBarPages",
        section = "navbar",
        labelRes = R.string.settings_navigation_nav_bar_pages_title,
        visibleWhen = { it.quickNavigation }
    )

    data object OpenNavigationShortcut :
        Row("openNavigationKey", "shortcuts", R.string.settings_navigation_open_navigation_title)
    data object OpenQuickPanelShortcut :
        Row("openQuickPanelKey", "shortcuts", R.string.settings_navigation_open_quick_panel_title)

    data object SystemHotkeysAccess :
        Row("systemHotkeysAccess", "system", R.string.settings_navigation_system_hotkeys_access_title)
    data object HomeButtonInGames :
        Row("homeButtonInGames", "system", R.string.settings_navigation_home_button_in_games_title)
    data object QuickPanelInEmulators :
        Row("quickPanelInEmulators", "system", R.string.settings_interface_quick_panel_in_emulators_title)
    data object SystemHotkeys :
        Row("systemHotkeys", "system", R.string.settings_navigation_system_hotkeys_title)
    data object SystemHomeCombo : Row(
        key = "systemHomeCombo",
        section = "system",
        labelRes = R.string.settings_navigation_system_home_title,
        visibleWhen = { it.systemHotkeysEnabled }
    )
    data object SystemBackCombo : Row(
        key = "systemBackCombo",
        section = "system",
        labelRes = R.string.settings_navigation_system_back_title,
        visibleWhen = { it.systemHotkeysEnabled }
    )
    data object SystemScreenshotCombo : Row(
        key = "systemScreenshotCombo",
        section = "system",
        labelRes = R.string.settings_navigation_system_screenshot_title,
        visibleWhen = { it.systemHotkeysEnabled }
    )

    val shortcut: UiShortcut? get() = when (this) {
        OpenNavigationShortcut -> UiShortcut.OPEN_NAVIGATION
        OpenQuickPanelShortcut -> UiShortcut.OPEN_QUICK_PANEL
        else -> null
    }

    val systemHotkeyAction: SystemHotkeyAction? get() = when (this) {
        SystemHomeCombo -> SystemHotkeyAction.HOME
        SystemBackCombo -> SystemHotkeyAction.BACK
        SystemScreenshotCombo -> SystemHotkeyAction.SCREENSHOT
        else -> null
    }

    companion object {
        private val VirtualControllersHeader = Header(
            "virtualControllersHeader",
            "vcontrollers",
            R.string.settings_vpad_section,
            visibleWhen = { it.virtualControllers.available }
        )
        private val ControllerSpacer =
            SectionSpacer("controllerSpacer", "controller", visibleWhen = { it.virtualControllers.available })
        private val ControllerHeader =
            Header("controllerHeader", "controller", R.string.settings_navigation_section_controller)
        private val FeedbackSpacer = SectionSpacer("feedbackSpacer", "feedback")
        private val FeedbackHeader =
            Header("feedbackHeader", "feedback", R.string.settings_navigation_section_feedback)
        private val MenusSpacer = SectionSpacer("menusSpacer", "menus")
        private val MenusHeader = Header("menusHeader", "menus", R.string.settings_navigation_section_menus)
        private val NavBarSpacer = SectionSpacer("navBarSpacer", "navbar")
        private val NavBarHeader =
            Header("navBarHeader", "navbar", R.string.settings_navigation_section_nav_bar)
        private val ShortcutsSpacer = SectionSpacer("shortcutsSpacer", "shortcuts")
        private val ShortcutsHeader =
            Header("shortcutsHeader", "shortcuts", R.string.settings_navigation_section_shortcuts)
        private val SystemSpacer = SectionSpacer("systemSpacer", "system")
        private val SystemHeader =
            Header("systemHeader", "system", R.string.settings_navigation_section_system_buttons)
        val ALL: List<NavigationItem>
            get() = listOf(
                VirtualControllersHeader,
                VirtualControllers, CloseGameAndTurnOff, VirtualControllersStatus, EmulatorBindings,
                RestoreEmulatorControls,
                ControllerSpacer, ControllerHeader,
                ControllerLayout, ButtonIcons, SwapAB, SwapXY, SwapStartSelect, ForgetController,
                CheckButtons, IgnoreControllerTouchpad,
                FeedbackSpacer, FeedbackHeader,
                HapticFeedback, VibrationStrength,
                MenusSpacer, MenusHeader,
                Controls, GameButtons, MenuWrap, DrawerPages, SelectLCombo, SelectRCombo, SelectSwap,
                NavBarSpacer, NavBarHeader,
                QuickNavigation, NavBarKeep, NavBarPages,
                ShortcutsSpacer, ShortcutsHeader,
                OpenNavigationShortcut, OpenQuickPanelShortcut,
                SystemSpacer, SystemHeader,
                SystemHotkeysAccess, HomeButtonInGames, QuickPanelInEmulators,
                SystemHotkeys, SystemHomeCombo, SystemBackCombo, SystemScreenshotCombo
            )
    }
}

internal val navigationLayout = SettingsLayout<NavigationItem, ControlsState>(
    allItems = NavigationItem.ALL,
    isFocusable = { it.isFocusable },
    visibleWhen = { item, state -> item.visibleWhen(state) },
    sectionOf = { it.section },
    sectionTitleRes = {
        when (it) {
            "vcontrollers" -> R.string.settings_vpad_section
            "controller" -> R.string.settings_navigation_section_controller
            "feedback" -> R.string.settings_navigation_section_feedback
            "menus" -> R.string.settings_navigation_section_menus
            "navbar" -> R.string.settings_navigation_section_nav_bar
            "shortcuts" -> R.string.settings_navigation_section_shortcuts
            "system" -> R.string.settings_navigation_section_system_buttons
            else -> null
        }
    }
)

internal fun navigationMaxFocusIndex(controls: ControlsState): Int = navigationLayout.maxFocusIndex(controls)

internal fun navigationItemAtFocusIndex(index: Int, controls: ControlsState): NavigationItem? =
    navigationLayout.itemAtFocusIndex(index, controls)

internal fun navigationSections(controls: ControlsState) = navigationLayout.buildSections(controls)

private fun menuWrapLabelRes(mode: MenuWrapMode): Int = when (mode) {
    MenuWrapMode.OFF -> R.string.settings_navigation_menu_wrap_off
    MenuWrapMode.HARD_STOP -> R.string.settings_navigation_menu_wrap_hard_stop
    MenuWrapMode.AUTO -> R.string.settings_navigation_menu_wrap_auto
}

@Composable
fun NavigationSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val controls = uiState.controls
    val context = LocalContext.current

    val vpad = controls.virtualControllers
    val visibleItems = remember(
        controls.hapticEnabled, controls.hasSecondaryDisplay, controls.quickNavigation, controls.systemHotkeysEnabled,
        controls.controllerProfileSaved, vpad.available, vpad.turnOffPending, vpad.showsRestore
    ) {
        navigationLayout.visibleItems(controls)
    }
    val sections = remember(
        controls.hapticEnabled, controls.hasSecondaryDisplay, controls.quickNavigation, controls.systemHotkeysEnabled,
        controls.controllerProfileSaved, vpad.available, vpad.turnOffPending, vpad.showsRestore, context
    ) {
        navigationLayout.buildSections(controls, context)
    }

    fun isFocused(item: NavigationItem): Boolean =
        uiState.focusedIndex == navigationLayout.focusIndexOf(item, controls)

    SectionPaneLayout(
        items = visibleItems,
        sections = sections,
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { navigationLayout.focusToListIndex(it, controls) },
        itemKey = { it.key },
        isNavItem = { it is NavigationItem.SectionSpacer },
        isHeader = { it is NavigationItem.Header },
        onSectionTap = { viewModel.setFocusIndex(it.focusStartIndex) },
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) { item ->
        when (item) {
            is NavigationItem.Header -> GroupHeader(
                title = stringResource(item.titleRes),
                modifier = Modifier.padding(vertical = Dimens.spacingXs),
                inset = false
            )
            is NavigationItem.SectionSpacer -> Spacer(modifier = Modifier.height(Dimens.spacingMd))

            is NavigationItem.VirtualControllers -> SwitchPreference(
                title = stringResource(item.labelRes),
                subtitle = if (vpad.turnOffPending) {
                    stringResource(R.string.settings_vpad_toggle_turns_off_later)
                } else {
                    stringResource(R.string.settings_vpad_toggle_subtitle)
                },
                isEnabled = vpad.enabled,
                isFocused = isFocused(item),
                onToggle = { viewModel.virtualControllers.toggle() }
            )

            is NavigationItem.CloseGameAndTurnOff -> ActionPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_vpad_close_and_turn_off_subtitle),
                isFocused = isFocused(item),
                onClick = { viewModel.virtualControllers.closeGameAndTurnOff() }
            )

            is NavigationItem.VirtualControllersStatus -> VirtualControllersStatusRow(
                title = stringResource(item.labelRes),
                vpad = vpad,
                isFocused = isFocused(item)
            )

            is NavigationItem.EmulatorBindings -> NavigationPreference(
                icon = Icons.Outlined.Gamepad,
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_vpad_bindings_subtitle),
                isFocused = isFocused(item),
                onClick = { viewModel.virtualControllers.openBindingsList() }
            )

            is NavigationItem.RestoreEmulatorControls -> ActionPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(
                    if (vpad.restoreAfterFailure) {
                        R.string.settings_vpad_restore_after_failure
                    } else {
                        R.string.settings_vpad_restore_subtitle
                    }
                ),
                isFocused = isFocused(item),
                onClick = { viewModel.virtualControllers.restoreNow() }
            )

            is NavigationItem.ControllerLayout -> {
                val detected = controls.detectedLayout
                val device = controls.detectedDeviceName
                val subtitle = when {
                    detected != null && device != null ->
                        stringResource(R.string.settings_navigation_controller_layout_detected_device, detected, device)
                    detected != null ->
                        stringResource(R.string.settings_navigation_controller_layout_detected, detected)
                    else -> stringResource(R.string.settings_navigation_controller_layout_undetected)
                }
                SegmentedPreference(
                    title = stringResource(item.labelRes),
                    subtitle = subtitle,
                    options = ControlsSettingsDelegate.LAYOUT_OPTIONS.map {
                        stringResource(ControlsSettingsDelegate.layoutDisplayNameRes(it))
                    },
                    selectedIndex = ControlsSettingsDelegate.LAYOUT_OPTIONS.indexOf(controls.controllerLayout),
                    isFocused = isFocused(item),
                    onSelect = { viewModel.setControllerLayout(ControlsSettingsDelegate.LAYOUT_OPTIONS[it]) }
                )
            }

            is NavigationItem.ButtonIcons -> SegmentedPreference(
                title = stringResource(item.labelRes),
                options = ControlsSettingsDelegate.ICON_OPTIONS.map {
                    stringResource(ControlsSettingsDelegate.iconsDisplayNameRes(it))
                },
                selectedIndex = ControlsSettingsDelegate.ICON_OPTIONS.indexOf(controls.buttonIcons),
                isFocused = isFocused(item),
                onSelect = { viewModel.setButtonIcons(ControlsSettingsDelegate.ICON_OPTIONS[it]) }
            )

            is NavigationItem.SwapAB -> SwitchPreference(
                title = stringResource(item.labelRes),
                isEnabled = controls.swapAB,
                isFocused = isFocused(item),
                onToggle = { viewModel.setSwapAB(it) }
            )

            is NavigationItem.SwapXY -> SwitchPreference(
                title = stringResource(item.labelRes),
                isEnabled = controls.swapXY,
                isFocused = isFocused(item),
                onToggle = { viewModel.setSwapXY(it) }
            )

            is NavigationItem.SwapStartSelect -> SwitchPreference(
                title = stringResource(item.labelRes),
                isEnabled = controls.swapStartSelect,
                isFocused = isFocused(item),
                onToggle = { viewModel.setSwapStartSelect(it) }
            )

            is NavigationItem.ForgetController -> ActionPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_navigation_forget_controller_subtitle),
                isFocused = isFocused(item),
                onClick = { viewModel.forgetActiveController() }
            )

            is NavigationItem.CheckButtons -> NavigationPreference(
                icon = Icons.Default.SportsEsports,
                title = stringResource(item.labelRes),
                isFocused = isFocused(item),
                onClick = { viewModel.openButtonCheck() }
            )

            is NavigationItem.IgnoreControllerTouchpad -> SwitchPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_navigation_ignore_controller_touchpad_subtitle),
                isEnabled = controls.ignoreControllerTouchpad,
                isFocused = isFocused(item),
                onToggle = { viewModel.setIgnoreControllerTouchpad(it) }
            )

            is NavigationItem.QuickNavigation -> SwitchPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_navigation_quick_navigation_subtitle),
                isEnabled = controls.quickNavigation,
                isFocused = isFocused(item),
                onToggle = { viewModel.setQuickNavigation(it) }
            )

            is NavigationItem.NavBarKeep -> SwitchPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_navigation_nav_bar_keep_subtitle),
                isEnabled = !controls.navBarAutoHide,
                isFocused = isFocused(item),
                onToggle = { keep -> viewModel.setNavBarAutoHide(!keep) }
            )

            is NavigationItem.HapticFeedback -> SwitchPreference(
                title = stringResource(item.labelRes),
                isEnabled = controls.hapticEnabled,
                isFocused = isFocused(item),
                onToggle = { viewModel.setHapticEnabled(it) }
            )

            is NavigationItem.VibrationStrength -> SliderPreference(
                title = stringResource(item.labelRes),
                value = (controls.vibrationStrength * ControlsPreferences.HAPTIC_STRENGTH_STEPS).roundToInt() + 1,
                minValue = 1,
                maxValue = ControlsPreferences.HAPTIC_STRENGTH_STEPS + 1,
                isFocused = isFocused(item),
                onAdjust = {
                    viewModel.adjustVibrationStrength(
                        if (it < 0) -ControlsPreferences.HAPTIC_STRENGTH_STEP else ControlsPreferences.HAPTIC_STRENGTH_STEP
                    )
                }
            )

            is NavigationItem.Controls -> NavigationPreference(
                icon = Icons.Default.SportsEsports,
                title = stringResource(item.labelRes),
                isFocused = isFocused(item),
                onClick = { viewModel.navigateToControls() }
            )

            is NavigationItem.GameButtons -> NavigationPreference(
                icon = Icons.Outlined.Gamepad,
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_navigation_game_buttons_subtitle),
                isFocused = isFocused(item),
                onClick = { viewModel.navigateToGameButtons() }
            )

            is NavigationItem.MenuWrap -> SegmentedPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_navigation_menu_wrap_subtitle),
                options = MenuWrapMode.entries.map { stringResource(menuWrapLabelRes(it)) },
                selectedIndex = MenuWrapMode.entries.indexOf(controls.menuWrapMode),
                isFocused = isFocused(item),
                onSelect = { viewModel.setMenuWrapMode(MenuWrapMode.entries[it]) }
            )

            is NavigationItem.SelectLCombo -> SegmentedPreference(
                title = stringResource(item.labelRes),
                options = ControlsSettingsDelegate.COMBO_OPTIONS.map {
                    stringResource(ControlsSettingsDelegate.comboDisplayNameRes(it))
                },
                selectedIndex = ControlsSettingsDelegate.COMBO_OPTIONS.indexOf(controls.selectLCombo),
                isFocused = isFocused(item),
                onSelect = { viewModel.setSelectLCombo(ControlsSettingsDelegate.COMBO_OPTIONS[it]) }
            )

            is NavigationItem.SelectRCombo -> SegmentedPreference(
                title = stringResource(item.labelRes),
                options = ControlsSettingsDelegate.COMBO_OPTIONS.map {
                    stringResource(ControlsSettingsDelegate.comboDisplayNameRes(it))
                },
                selectedIndex = ControlsSettingsDelegate.COMBO_OPTIONS.indexOf(controls.selectRCombo),
                isFocused = isFocused(item),
                onSelect = { viewModel.setSelectRCombo(ControlsSettingsDelegate.COMBO_OPTIONS[it]) }
            )

            is NavigationItem.SelectSwap -> SegmentedPreference(
                title = stringResource(item.labelRes),
                options = SelectSwapMode.entries.map { stringResource(it.labelRes) },
                selectedIndex = SelectSwapMode.entries.indexOf(controls.selectSwapMode),
                isFocused = isFocused(item),
                onSelect = { viewModel.setSelectSwapMode(SelectSwapMode.entries[it]) }
            )

            is NavigationItem.NavBarPages -> ActionPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_navigation_nav_bar_pages_subtitle),
                isFocused = isFocused(item),
                trailingText = stringResource(
                    R.string.settings_navigation_nav_bar_pages_count,
                    controls.navRingVisible.size,
                    controls.navRingRows.size
                ),
                onClick = { viewModel.showNavRingModal() }
            )

            is NavigationItem.DrawerPages -> ActionPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_navigation_drawer_pages_subtitle),
                isFocused = isFocused(item),
                trailingText = stringResource(
                    R.string.settings_navigation_drawer_pages_count,
                    NavRing.PAGES.size - controls.drawerHiddenPages.size,
                    NavRing.PAGES.size
                ),
                onClick = { viewModel.showDrawerPagesModal() }
            )

            is NavigationItem.OpenNavigationShortcut -> ShortcutKeyPreference(
                title = stringResource(item.labelRes),
                keyCode = controls.openNavigationKey,
                isFocused = isFocused(item),
                onClick = { viewModel.startShortcutCapture(UiShortcut.OPEN_NAVIGATION) }
            )

            is NavigationItem.OpenQuickPanelShortcut -> ShortcutKeyPreference(
                title = stringResource(item.labelRes),
                keyCode = controls.openQuickPanelKey,
                isFocused = isFocused(item),
                onClick = { viewModel.startShortcutCapture(UiShortcut.OPEN_QUICK_PANEL) }
            )

            is NavigationItem.SystemHotkeys -> SwitchPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_navigation_system_hotkeys_subtitle),
                isEnabled = controls.systemHotkeysEnabled,
                isFocused = isFocused(item),
                onToggle = { viewModel.setSystemHotkeysEnabled(it) }
            )

            is NavigationItem.HomeButtonInGames -> SwitchPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_navigation_home_button_in_games_subtitle),
                isEnabled = controls.homeButtonInGames,
                isFocused = isFocused(item),
                onToggle = { viewModel.setHomeButtonInGames(it) }
            )

            is NavigationItem.QuickPanelInEmulators -> {
                val serviceOff = uiState.display.quickPanelInEmulators &&
                    !uiState.permissions.snapshot.isGranted(ArgosyPermission.ACCESSIBILITY)
                SwitchPreference(
                    title = stringResource(item.labelRes),
                    subtitle = if (serviceOff) {
                        stringResource(R.string.settings_interface_quick_panel_in_emulators_service_off)
                    } else {
                        stringResource(R.string.settings_interface_quick_panel_in_emulators_subtitle)
                    },
                    subtitleColor = if (serviceOff) LocalArgosyTheme.current.statusWarning else null,
                    isEnabled = uiState.display.quickPanelInEmulators,
                    isFocused = isFocused(item),
                    onToggle = { viewModel.setQuickPanelInEmulators(it) }
                )
            }

            is NavigationItem.SystemHotkeysAccess -> ActionPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_navigation_system_hotkeys_access_subtitle),
                isFocused = isFocused(item),
                trailingText = if (uiState.permissions.snapshot.isGranted(ArgosyPermission.ACCESSIBILITY)) {
                    stringResource(R.string.settings_navigation_system_hotkeys_access_on)
                } else {
                    stringResource(R.string.settings_navigation_system_hotkeys_access_needed)
                },
                onClick = { viewModel.openAccessibilitySettings() }
            )

            is NavigationItem.SystemHomeCombo -> SystemComboPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_navigation_system_home_subtitle),
                action = SystemHotkeyAction.HOME,
                controls = controls,
                isFocused = isFocused(item),
                viewModel = viewModel
            )

            is NavigationItem.SystemBackCombo -> SystemComboPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_navigation_system_back_subtitle),
                action = SystemHotkeyAction.BACK,
                controls = controls,
                isFocused = isFocused(item),
                viewModel = viewModel
            )

            is NavigationItem.SystemScreenshotCombo -> SystemComboPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_navigation_system_screenshot_subtitle),
                action = SystemHotkeyAction.SCREENSHOT,
                controls = controls,
                isFocused = isFocused(item),
                viewModel = viewModel
            )
        }
    }

    if (controls.showNavRingModal) {
        NavRingPopup(
            enabled = controls.navRingRoutes,
            hidden = controls.navRingHidden,
            focusIndex = controls.navRingFocusIndex,
            heldToken = controls.navRingHeld,
            onFocus = { viewModel.focusNavRing(it) },
            onToggle = { viewModel.toggleNavRing(it) },
            onLift = { viewModel.liftNavRing() },
            onLiftAt = { viewModel.liftNavRingAt(it) },
            onMoveTo = { token, index -> viewModel.moveNavRingTo(token, index) },
            onDrop = { viewModel.dropNavRing() },
            onBack = { viewModel.backNavRing() }
        )
    }

    if (controls.showDrawerPagesModal) {
        DrawerPagesPopup(
            hiddenPages = controls.drawerHiddenPages,
            focusIndex = controls.drawerPagesFocusIndex,
            onFocus = { viewModel.focusDrawerPage(it) },
            onToggle = { viewModel.toggleDrawerPage(it) },
            onDismiss = { viewModel.dismissDrawerPagesModal() }
        )
    }

    controls.shortcutCaptureTarget?.let { target ->
        ShortcutCaptureModal(
            actionTitle = stringResource(shortcutTitleRes(target)),
            onAssign = { keyCode -> viewModel.assignShortcutKey(target, keyCode) },
            onDismiss = { viewModel.cancelShortcutCapture() }
        )
    }

    if (controls.showButtonCheck) {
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

    controls.systemComboCaptureTarget?.let { action ->
        SystemComboCaptureModal(
            actionTitle = stringResource(systemComboTitleRes(action)),
            onAssign = { keyCodes -> viewModel.assignSystemCombo(action, keyCodes) },
            onDismiss = { viewModel.cancelSystemComboCapture() }
        )
    }
}

private fun shortcutTitleRes(shortcut: UiShortcut): Int = when (shortcut) {
    UiShortcut.OPEN_NAVIGATION -> R.string.settings_navigation_open_navigation_title
    UiShortcut.OPEN_QUICK_PANEL -> R.string.settings_navigation_open_quick_panel_title
}

private fun systemComboTitleRes(action: SystemHotkeyAction): Int = when (action) {
    SystemHotkeyAction.HOME -> R.string.settings_navigation_system_home_title
    SystemHotkeyAction.BACK -> R.string.settings_navigation_system_back_title
    SystemHotkeyAction.SCREENSHOT -> R.string.settings_navigation_system_screenshot_title
}

@Composable
private fun SystemComboPreference(
    title: String,
    subtitle: String,
    action: SystemHotkeyAction,
    controls: ControlsState,
    isFocused: Boolean,
    viewModel: SettingsViewModel
) {
    val combo = controls.systemCombo(action)
    ActionPreference(
        title = title,
        subtitle = subtitle,
        isFocused = isFocused,
        trailingText = when {
            combo.isEmpty() -> stringResource(R.string.settings_navigation_shortcut_unassigned)
            action == SystemHotkeyAction.HOME -> HotkeyManager.formatCombo(combo)
            else -> combo.joinToString(" + ") { HotkeyManager.getKeyName(it) }
        },
        showResetButton = controls.isSystemComboCustom(action),
        onReset = { viewModel.resetSystemCombo(action) },
        onClick = { viewModel.startSystemComboCapture(action) }
    )
}

@Composable
private fun VirtualControllersStatusRow(title: String, vpad: VirtualControllersUi, isFocused: Boolean) {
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
        title = title,
        value = stringResource(virtualPadStateLabelRes(vpad.state, vpad.gatekeeper)),
        subtitle = listOfNotNull(seatLines, remapsNote, rootNote).joinToString("\n").ifEmpty { null },
        isFocused = isFocused
    )
}

@Composable
private fun ShortcutKeyPreference(
    title: String,
    keyCode: Int,
    isFocused: Boolean,
    onClick: () -> Unit
) {
    ActionPreference(
        title = title,
        isFocused = isFocused,
        trailingText = if (UiShortcutKeys.isBindable(keyCode)) {
            HotkeyManager.getKeyName(keyCode)
        } else {
            stringResource(R.string.settings_navigation_shortcut_unassigned)
        },
        onClick = onClick
    )
}

