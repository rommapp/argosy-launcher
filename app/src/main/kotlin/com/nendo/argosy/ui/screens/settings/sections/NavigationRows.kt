package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.navigation.NavRing
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow

internal val navigationGameButtonsRow = SettingsRow.Link(
    key = "gameButtons",
    labelRes = R.string.settings_navigation_game_buttons_title,
    icon = Icons.Outlined.Gamepad,
    open = { it.navigateToGameButtons() },
    subtitle = { stringResource(R.string.settings_navigation_game_buttons_subtitle) },
    focusesOnTap = false
)

internal val navigationControlsRow = SettingsRow.Link(
    key = "controls",
    labelRes = R.string.settings_navigation_controls_title,
    icon = Icons.Default.SportsEsports,
    open = { it.navigateToControls() },
    subtitle = { stringResource(R.string.settings_navigation_controls_subtitle) },
    focusesOnTap = false
)

internal fun menuAndNavBarRows(): List<SettingsRow> = listOf(
    SettingsRow.Toggle(
        key = "quickNavigation",
        labelRes = R.string.settings_navigation_quick_navigation_title,
        isOn = { it.controls.quickNavigation },
        change = { vm, on -> vm.controlsDelegate.setQuickNavigation(vm.viewModelScope, on) },
        subtitle = { stringResource(R.string.settings_navigation_quick_navigation_subtitle) },
        confirmResult = { InputResult.toggled(it) }
    ),
    SettingsRow.Toggle(
        key = "navBarAutoHide",
        labelRes = R.string.settings_navigation_nav_bar_keep_title,
        isOn = { !it.controls.navBarAutoHide },
        change = { vm, keep -> vm.controlsDelegate.setNavBarAutoHide(vm.viewModelScope, !keep) },
        subtitle = { stringResource(R.string.settings_navigation_nav_bar_keep_subtitle) },
        confirmResult = { InputResult.toggled(it) },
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
        confirmResult = InputResult.handled(SoundType.OPEN_MODAL),
        keywordsRes = R.string.settings_search_keywords_navigation_pages
    ),
    SettingsRow.Choice(
        key = "menuWrap",
        labelRes = R.string.settings_navigation_menu_wrap_title,
        options = MenuWrapMode.entries,
        optionLabelRes = ::menuWrapLabelRes,
        current = { it.controls.menuWrapMode },
        change = { vm, mode -> vm.controlsDelegate.setMenuWrapMode(vm.viewModelScope, mode) },
        subtitle = { stringResource(R.string.settings_navigation_menu_wrap_subtitle) }
    )
)

@StringRes
private fun menuWrapLabelRes(mode: MenuWrapMode): Int = when (mode) {
    MenuWrapMode.OFF -> R.string.settings_navigation_menu_wrap_off
    MenuWrapMode.HARD_STOP -> R.string.settings_navigation_menu_wrap_hard_stop
    MenuWrapMode.AUTO -> R.string.settings_navigation_menu_wrap_auto
}
