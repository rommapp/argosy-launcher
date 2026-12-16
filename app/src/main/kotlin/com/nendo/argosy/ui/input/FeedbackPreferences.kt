package com.nendo.argosy.ui.input

import com.nendo.argosy.data.preferences.UserPreferences

fun applyFeedbackPreferences(
    prefs: UserPreferences,
    hapticManager: HapticFeedbackManager,
    soundManager: SoundFeedbackManager
) {
    hapticManager.setEnabled(prefs.controls.hapticEnabled)
    hapticManager.setStrength(prefs.controls.hapticStrength)
    soundManager.setEnabled(prefs.controls.soundEnabled)
    soundManager.setVolume(prefs.controls.soundVolume)
    soundManager.setSoundConfigs(prefs.controls.soundConfigs)
}
