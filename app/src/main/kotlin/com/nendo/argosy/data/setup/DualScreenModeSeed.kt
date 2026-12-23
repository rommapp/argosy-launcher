package com.nendo.argosy.data.setup

import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.util.ScreenCatalog
import javax.inject.Inject

/**
 * Turns dual-screen mode on for a device with two lit built-in screens, unless the player has
 * already set it.
 */
class DualScreenModeSeed @Inject constructor(
    private val screenCatalog: ScreenCatalog,
    private val displayPreferences: DisplayPreferencesRepository
) {
    suspend fun run() {
        if (screenCatalog.litScreens().count { it.builtIn } < 2) return
        displayPreferences.setDualScreenEnabled(true, onlyIfUnset = true)
    }
}
