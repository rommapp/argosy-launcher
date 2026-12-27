package com.nendo.argosy.ui.screens.media.delegates

import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.ui.gamebuttons.GameButtonOverridesController
import com.nendo.argosy.ui.input.GamePress
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.armsFaceHold
import com.nendo.argosy.ui.input.gamePressAction
import kotlinx.coroutines.CoroutineScope
import javax.inject.Inject

/**
 * What the gamepad buttons do to a film or show in a list, read from the player's button table.
 */
class MediaButtons @Inject constructor(
    private val preferences: UserPreferencesRepository,
    private val controlsPreferences: ControlsPreferencesRepository
) {
    fun actionFor(press: GamePress): GameButtonAction =
        gamePressAction(preferences.gameButtons, GameButtonView.MEDIA, press)

    fun armsHold(event: GamepadEvent): Boolean = armsFaceHold(preferences.gameButtons, GameButtonView.MEDIA, event)

    fun overrides(scope: CoroutineScope) =
        GameButtonOverridesController(GameButtonView.MEDIA, scope, preferences, controlsPreferences)
}
