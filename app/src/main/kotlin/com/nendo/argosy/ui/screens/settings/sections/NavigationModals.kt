package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.runtime.Composable
import com.nendo.argosy.ui.screens.settings.ControlsState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.DrawerPagesPopup
import com.nendo.argosy.ui.screens.settings.components.NavRingPopup

@Composable
internal fun NavigationModals(controls: ControlsState, viewModel: SettingsViewModel) {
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
}
