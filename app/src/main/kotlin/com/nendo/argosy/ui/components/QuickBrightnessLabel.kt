package com.nendo.argosy.ui.components

import android.content.Context
import com.nendo.argosy.R

internal fun quickBrightnessLabel(
    context: Context,
    state: QuickSettingsState,
    item: QuickSettingsItem
): String {
    val screens = state.deviceScreens
    val number = if (item == QuickSettingsItem.SecondScreenBrightness) screens.secondary else screens.primary
    if (!state.isDualScreenActive || number == null) return context.getString(R.string.ui_quick_settings_brightness)
    return context.getString(R.string.ui_quick_settings_brightness_screen, number)
}
