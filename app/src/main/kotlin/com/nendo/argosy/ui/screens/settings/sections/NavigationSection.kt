package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.runtime.Composable
import com.nendo.argosy.R
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList

internal val navigationSettings = SettingsSectionList(
    spacedGroups = true,
    groups = listOf(
        SettingsGroup(
            key = "gamepad",
            titleRes = R.string.settings_navigation_section_gamepad,
            items = listOf(navigationGameButtonsRow, navigationControlsRow)
        ),
        SettingsGroup(
            key = "menusNavBar",
            titleRes = R.string.settings_navigation_section_menus_nav_bar,
            items = menuAndNavBarRows()
        )
    )
)

@Composable
fun NavigationSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(navigationSettings, uiState, viewModel)
    NavigationModals(uiState.controls, viewModel)
}
