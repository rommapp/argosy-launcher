package com.nendo.argosy.hardware

import android.view.Display
import com.nendo.argosy.util.AttachedScreen

/**
 * The numbers of the screens whose brightness and volume can be set: the default display, then the
 * second built-in panel, null on a device without one.
 */
data class DeviceScreens(val primary: Int = 1, val secondary: Int? = null)

internal fun List<AttachedScreen>.secondBuiltInPanel(): AttachedScreen? =
    firstOrNull { it.builtIn && it.displayId != Display.DEFAULT_DISPLAY }

internal fun deviceScreensOf(attached: List<AttachedScreen>): DeviceScreens = DeviceScreens(
    primary = attached.firstOrNull { it.displayId == Display.DEFAULT_DISPLAY }?.number ?: 1,
    secondary = attached.secondBuiltInPanel()?.number
)
