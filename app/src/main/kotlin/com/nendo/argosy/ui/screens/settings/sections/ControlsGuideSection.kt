package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.ui.controls.ControlsGuideState
import com.nendo.argosy.ui.controls.ControlsGuideView
import com.nendo.argosy.ui.screens.settings.ControlsState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsItem
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList

internal val controlsGuideSettings = SettingsSectionList(
    wideRowGaps = true,
    groups = listOf(
        SettingsGroup(
            key = "controls",
            titleRes = null,
            items = listOf(
                SettingsRow.Choice(
                    key = "controlsGuideView",
                    labelRes = R.string.controls_guide_view_title,
                    options = GameButtonView.entries,
                    optionLabelRes = ::viewLabelRes,
                    current = { it.controls.controlsGuideView },
                    change = { vm, view -> vm.controlsDelegate.setControlsGuideView(view) }
                ),
                SettingsItem.Display(key = "controlsGuide", content = { ControlsGuide(it.controls) }),
                SettingsRow.Link(
                    key = "controlsGuideChange",
                    labelRes = R.string.controls_guide_change_title,
                    icon = Icons.Outlined.Gamepad,
                    open = { it.navigateToGameButtons() },
                    focusesOnTap = false
                )
            )
        )
    )
)

@Composable
fun ControlsGuideSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(controlsGuideSettings, uiState, viewModel)
}

@Composable
private fun ControlsGuide(controls: ControlsState) {
    val guide = remember(controls) {
        ControlsGuideState(
            buttons = controls.gameButtons,
            view = controls.controlsGuideView,
            quickNavigation = controls.quickNavigation,
            selectLCombo = controls.selectLCombo,
            selectRCombo = controls.selectRCombo
        )
    }
    ControlsGuideView(
        state = guide,
        gamepadConnected = controls.detectedDeviceName != null
    )
}

@StringRes
private fun viewLabelRes(view: GameButtonView): Int = when (view) {
    GameButtonView.HOME -> R.string.controls_guide_view_home
    GameButtonView.LIBRARY -> R.string.controls_guide_view_library
    GameButtonView.COLLECTIONS -> R.string.controls_guide_view_collections
    GameButtonView.MEDIA -> R.string.controls_guide_view_media
}
