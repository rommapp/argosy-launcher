package com.nendo.argosy.data.setup

import android.os.Build
import com.nendo.argosy.data.preferences.AppPreferencesRepository
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.util.DisplayAffinityHelper
import com.nendo.argosy.util.ScreenCatalog
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Turns dual-screen mode on for a device sold with two screens, unless the player has already set
 * it. On any other device a new install starts on one screen, whatever displays Android reports.
 */
class DualScreenModeSeed @Inject constructor(
    private val screenCatalog: ScreenCatalog,
    private val displayPreferences: DisplayPreferencesRepository,
    private val appPreferences: AppPreferencesRepository,
    private val syncPreferences: SyncPreferencesRepository
) {
    suspend fun run(model: String? = Build.MODEL) {
        if (!DisplayAffinityHelper.isKnownDualScreenDevice(model)) {
            if (isNewInstall()) displayPreferences.setDualScreenEnabled(false)
            return
        }
        if (screenCatalog.litScreens().count { it.builtIn } < 2) return
        displayPreferences.setDualScreenEnabled(true, onlyIfUnset = true)
    }

    private suspend fun isNewInstall(): Boolean {
        val sync = syncPreferences.preferences.first()
        return !sync.librarySourceConfirmed && !sync.localLibraryConfirmed &&
            !appPreferences.preferences.first().setupFlowFinished
    }
}
