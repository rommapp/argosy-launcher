package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.screens.settings.ControlsState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.DrawerPagesPopup
import com.nendo.argosy.ui.screens.settings.components.NavRingPopup
import com.nendo.argosy.ui.screens.settings.components.ShortcutCaptureModal
import com.nendo.argosy.ui.screens.settings.components.SystemComboCaptureModal
import com.nendo.argosy.ui.screens.setup.components.ButtonCheckPanel
import com.nendo.argosy.ui.theme.Dimens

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
