package com.nendo.argosy.ui.inputtour

import com.nendo.argosy.data.preferences.ActiveControllerProfiles
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.ui.controls.ControlsGuideState
import com.nendo.argosy.ui.screens.settings.delegates.PermissionsSettingsDelegate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Feeds the input tour the player's game buttons, Quick Navigation, Select combos, Quick Panel in
 * Other Emulators and the Button Icons choice of the pad in use, and carries out what the tour
 * writes or opens.
 */
class InputTourDelegate @Inject constructor(
    private val controlsPreferencesRepository: ControlsPreferencesRepository,
    private val activeControllerProfiles: ActiveControllerProfiles,
    private val permissions: PermissionsSettingsDelegate
) {
    private lateinit var scope: CoroutineScope

    private val settings: InputTourSettings = object : InputTourSettings {
        override fun writeButtonIcons(icons: String) {
            scope.launch { activeControllerProfiles.setButtonIcons(icons) }
        }

        override fun writeQuickPanelInEmulators(enabled: Boolean) {
            scope.launch { controlsPreferencesRepository.setQuickPanelInEmulators(enabled) }
        }

        override fun openAccessibilitySettings() {
            permissions.openAccessibilitySettings()
        }

        override fun refreshAccessibilityService() {
            scope.launch {
                val on = withContext(Dispatchers.IO) { permissions.isAccessibilityEnabled() }
                tour.syncAccessibilityService(on)
            }
        }
    }

    val tour: InputTourController = InputTourController(settings)

    fun bind(scope: CoroutineScope) {
        this.scope = scope
        scope.launch {
            combine(controlsPreferencesRepository.preferences, activeControllerProfiles.active) { prefs, active ->
                TourSettingsSnapshot(
                    guide = ControlsGuideState(
                        buttons = prefs.gameButtons,
                        quickNavigation = prefs.quickNavigation,
                        selectLCombo = prefs.selectLCombo,
                        selectRCombo = prefs.selectRCombo
                    ),
                    buttonIcons = active.profile.buttonIcons,
                    quickPanelInEmulators = prefs.quickPanelInEmulators
                )
            }.distinctUntilChanged().collect { snapshot ->
                tour.syncSettings(snapshot.guide, snapshot.buttonIcons, snapshot.quickPanelInEmulators)
            }
        }
    }

    private data class TourSettingsSnapshot(
        val guide: ControlsGuideState,
        val buttonIcons: String,
        val quickPanelInEmulators: Boolean
    )
}
