package com.nendo.argosy.ui.screensaver

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.nendo.argosy.hardware.FocusAccessibilityService
import com.nendo.argosy.hardware.PowerActions
import com.nendo.argosy.hardware.PowerRoute
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import javax.inject.Inject

private const val LONGEST_SCREEN_TIMEOUT_MS = 30 * 60_000L
private const val MARGIN_MS = 10_000L
private const val USUAL_SCREEN_TIMEOUT_MS = 60_000

/**
 * How long Android gets to turn the screen off by itself. A [screenTimeoutMs] set to never leaves it no
 * time at all.
 */
fun waitForAndroidMs(screenTimeoutMs: Long): Long =
    if (screenTimeoutMs > LONGEST_SCREEN_TIMEOUT_MS) 0L else screenTimeoutMs + MARGIN_MS

class ScreensaverSleep @Inject constructor(
    @ApplicationContext private val context: Context,
    private val power: PowerActions
) {
    suspend fun sleepIfAndroidDoesNot() {
        val timeout = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, USUAL_SCREEN_TIMEOUT_MS)
        delay(waitForAndroidMs(timeout.toLong()))
        if (!ScreensaverStage.isShowing.value) return
        val route = if (FocusAccessibilityService.instance != null) PowerRoute.ACCESSIBILITY else power.currentRoute()
        if (PowerRoute.sleepAvailable(route, Build.VERSION.SDK_INT)) power.sleep(route)
    }
}
