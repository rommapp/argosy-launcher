package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.ui.graphics.vector.ImageVector
import com.nendo.argosy.R
import com.nendo.argosy.data.local.entity.HotkeyAction

@get:StringRes
val HotkeyAction.labelRes: Int
    get() = when (this) {
        HotkeyAction.IN_GAME_MENU -> R.string.settings_hotkeys_action_in_game_menu
        HotkeyAction.RESET_GAME -> R.string.settings_hotkeys_action_reset_game
        HotkeyAction.QUICK_SAVE -> R.string.settings_hotkeys_action_quick_save
        HotkeyAction.QUICK_LOAD -> R.string.settings_hotkeys_action_quick_load
        HotkeyAction.FAST_FORWARD -> R.string.settings_hotkeys_action_fast_forward
        HotkeyAction.REWIND -> R.string.settings_hotkeys_action_rewind
        HotkeyAction.QUICK_SUSPEND -> R.string.settings_hotkeys_action_quick_suspend
        HotkeyAction.CYCLE_CORE_OPTION -> R.string.settings_hotkeys_action_cycle_core_option
        HotkeyAction.SEND_CORE_INPUT -> R.string.settings_hotkeys_action_core_input
        HotkeyAction.SPEEDRUN_SPLIT -> R.string.settings_hotkeys_action_split
        HotkeyAction.SPEEDRUN_UNDO_SPLIT -> R.string.settings_hotkeys_action_undo_split
        HotkeyAction.SPEEDRUN_SKIP_SPLIT -> R.string.settings_hotkeys_action_skip_split
        HotkeyAction.SPEEDRUN_TOGGLE_TIMER -> R.string.settings_hotkeys_action_toggle_timer
        HotkeyAction.SPEEDRUN_RESET_TIMER -> R.string.settings_hotkeys_action_reset_timer
        HotkeyAction.SUN_BRIGHTER -> R.string.settings_hotkeys_action_sun_brighter
        HotkeyAction.SUN_DIMMER -> R.string.settings_hotkeys_action_sun_dimmer
        HotkeyAction.RECENTER_GYRO_AIM -> R.string.settings_hotkeys_action_recenter_gyro_aim
        HotkeyAction.NEXT_SCREEN_LAYOUT -> R.string.settings_hotkeys_action_next_screen_layout
    }

/**
 * The mark on a touch button for this hotkey.
 */
val HotkeyAction.touchButtonIcon: ImageVector
    get() = when (this) {
        HotkeyAction.FAST_FORWARD -> Icons.Default.FastForward
        HotkeyAction.REWIND -> Icons.Default.FastRewind
        HotkeyAction.QUICK_SAVE -> Icons.Default.Save
        HotkeyAction.QUICK_LOAD -> Icons.Default.Restore
        HotkeyAction.IN_GAME_MENU -> Icons.Default.Menu
        HotkeyAction.NEXT_SCREEN_LAYOUT -> Icons.Default.ViewAgenda
        else -> Icons.Default.TouchApp
    }
