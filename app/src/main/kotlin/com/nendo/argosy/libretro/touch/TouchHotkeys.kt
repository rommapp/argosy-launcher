package com.nendo.argosy.libretro.touch

import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.platform.PlatformWeightRegistry
import com.nendo.argosy.libretro.DsScreenLayoutOptions
import com.nendo.argosy.libretro.LibretroCoreRegistry

/**
 * The hotkeys a touch layout can hold as buttons, in the order the editor lists them.
 */
val TOUCH_HOTKEY_ACTIONS = listOf(
    HotkeyAction.FAST_FORWARD,
    HotkeyAction.REWIND,
    HotkeyAction.QUICK_SAVE,
    HotkeyAction.QUICK_LOAD,
    HotkeyAction.IN_GAME_MENU,
    HotkeyAction.NEXT_SCREEN_LAYOUT
)

/**
 * The [TOUCH_HOTKEY_ACTIONS] that work while two consoles are linked.
 */
val LINK_MATCH_HOTKEYS = listOf(HotkeyAction.IN_GAME_MENU)

/**
 * The [TOUCH_HOTKEY_ACTIONS] that [platformSlug] supports on at least one of [coreIds].
 */
fun touchHotkeysFor(
    platformSlug: String,
    coreIds: List<String>,
    hwCoreSaveStatesEnabled: Boolean
): List<HotkeyAction> {
    val hasStates = PlatformDefinitions.getCanonicalSlug(platformSlug) !in
        LibretroCoreRegistry.PLATFORMS_WITHOUT_STATE_SUPPORT &&
        coreIds.any { LibretroCoreRegistry.coreStatesAllowed(it, hwCoreSaveStatesEnabled) }
    val rewinds = PlatformWeightRegistry.getWeight(platformSlug) != PlatformWeightRegistry.Weight.HEAVY
    return TOUCH_HOTKEY_ACTIONS.filter { action ->
        when (action) {
            HotkeyAction.REWIND -> rewinds && hasStates
            HotkeyAction.QUICK_SAVE, HotkeyAction.QUICK_LOAD -> hasStates
            HotkeyAction.NEXT_SCREEN_LAYOUT -> coreIds.any(DsScreenLayoutOptions::appliesTo)
            else -> true
        }
    }
}
