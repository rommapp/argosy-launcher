package com.nendo.argosy

import com.nendo.argosy.data.preferences.SessionStateStore
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.hardware.ScreenCaptureManager
import com.nendo.argosy.ui.audio.AmbientAudioManager
import com.nendo.argosy.ui.audio.BgmPlaylistCoordinator
import com.nendo.argosy.ui.screens.settings.delegates.VolumeLevels
import com.nendo.argosy.ui.screens.settings.delegates.levelIn
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SaveDebugLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class MainActivityPreferencesObserver(
    private val preferencesRepository: UserPreferencesRepository,
    private val ambientAudioManager: AmbientAudioManager,
    private val bgmPlaylistCoordinator: BgmPlaylistCoordinator,
    private val sessionStateStore: SessionStateStore,
    private val dualScreenManager: DualScreenManager,
    private val displayAffinityHelper: com.nendo.argosy.util.DisplayAffinityHelper,
    private val screenCaptureManager: ScreenCaptureManager,
    private val onDualScreenChanged: (Boolean) -> Unit,
    private val hasWindowFocus: () -> Boolean,
) {

    private var previousPrimaryColor: Int? = null
    private var previousDualScreenEnabled: Boolean? = null
    private var previousWantScreenCapture: Boolean? = null

    fun collectIn(scope: CoroutineScope) {
        scope.launch {
            preferencesRepository.preferences.collect { prefs ->
                Logger.configure(
                    versionName = BuildConfig.VERSION_NAME,
                    logDirectory = prefs.app.fileLoggingPath,
                    enabled = prefs.app.fileLoggingEnabled,
                    level = prefs.app.fileLogLevel
                )
                SaveDebugLogger.configure(
                    versionName = BuildConfig.VERSION_NAME,
                    logDirectory = prefs.app.fileLoggingPath,
                    enabled = prefs.sync.saveDebugLoggingEnabled
                )
                ambientAudioManager.setEnabled(prefs.controls.ambientAudioEnabled)
                ambientAudioManager.setVolume(levelIn(prefs.controls.ambientAudioVolume, VolumeLevels.AMBIENT_AUDIO))
                ambientAudioManager.setShuffle(prefs.controls.ambientAudioShuffle)
                ambientAudioManager.setRepeat(prefs.controls.ambientAudioRepeat)
                ambientAudioManager.setPlayInBackground(prefs.controls.ambientAudioPlayInBackground)
                bgmPlaylistCoordinator.activate()
                if (prefs.controls.ambientAudioEnabled && hasWindowFocus()) {
                    ambientAudioManager.fadeIn()
                }

                if (prefs.display.primaryColor != previousPrimaryColor) {
                    sessionStateStore.setPrimaryColor(prefs.display.primaryColor)
                }
                previousPrimaryColor = prefs.display.primaryColor

                if (prefs.display.dualScreenEnabled != previousDualScreenEnabled) {
                    displayAffinityHelper.dualScreenEnabled = prefs.display.dualScreenEnabled
                    sessionStateStore.setDualScreenEnabled(prefs.display.dualScreenEnabled)
                    onDualScreenChanged(displayAffinityHelper.hasSecondaryDisplay)
                    dualScreenManager.applyDualScreenEnabled(
                        prefs.display.dualScreenEnabled,
                        isToggle = previousDualScreenEnabled != null
                    )
                }
                previousDualScreenEnabled = prefs.display.dualScreenEnabled

                val wantScreenCapture = shouldInitializeScreenCapture(prefs)
                if (previousWantScreenCapture != null && wantScreenCapture != previousWantScreenCapture) {
                    if (wantScreenCapture) {
                        if (screenCaptureManager.hasPermission.value && !screenCaptureManager.isCapturing.value) {
                            screenCaptureManager.startCapture()
                        }
                    } else if (screenCaptureManager.isCapturing.value) {
                        screenCaptureManager.stopCapture()
                    }
                }
                previousWantScreenCapture = wantScreenCapture

                sessionStateStore.setSaveSyncEnabled(prefs.sync.saveSyncEnabled)
            }
        }
    }
}
