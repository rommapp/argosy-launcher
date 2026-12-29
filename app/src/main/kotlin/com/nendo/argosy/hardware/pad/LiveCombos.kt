package com.nendo.argosy.hardware.pad

import android.view.KeyEvent
import com.nendo.argosy.hardware.SystemHotkeyConfig
import com.nendo.argosy.hardware.vpad.ActionCodes
import com.nendo.argosy.hardware.vpad.ComboKind
import com.nendo.argosy.hardware.vpad.EatenCombo
import com.nendo.argosy.hardware.vpad.EatenCombos

/**
 * The combos that fire an Argosy action right now, per physical controller id, which the pad
 * daemon keeps off the Pn. The Home hold combo is never among them.
 */
object LiveCombos {
    /**
     * [systemFor] gives the system combos of a controller id, null for a pad with no saved profile.
     * [systemReaderBound] says whether the accessibility service reads them at all, and
     * [foreignAppInFront] whether Back and guide act. [inGame] holds the firing hotkey combos of the
     * built-in session that takes the keys, null when none does. The overlay combos act with either.
     */
    fun resolve(
        systemFor: (String?) -> SystemHotkeyConfig,
        systemReaderBound: Boolean,
        foreignAppInFront: Boolean,
        padIds: Set<String>,
        inGame: Map<String, List<List<Int>>>?
    ): Map<String, List<EatenCombo>> {
        val named = padIds + inGame?.keys.orEmpty() - EatenCombos.ANY_CONTROLLER
        val controllers = named.map<String, String?> { it } + null
        return controllers.associate { controllerId ->
            val system = if (systemReaderBound) {
                system(systemFor(controllerId), foreignAppInFront, overGame = foreignAppInFront || inGame != null)
            } else {
                emptyList()
            }
            val hotkeys = inGame?.let { it[controllerId ?: EatenCombos.ANY_CONTROLLER] ?: it[EatenCombos.ANY_CONTROLLER] }
                .orEmpty()
                .map { EatenCombo(ComboKind.ANY_ORDER, it) }
            val readable = (system + hotkeys).distinct().filter { combo -> combo.keyCodes.all { it in ActionCodes.KEYCODES } }
            (controllerId ?: EatenCombos.ANY_CONTROLLER) to readable
        }
    }

    private fun system(config: SystemHotkeyConfig, foreignAppInFront: Boolean, overGame: Boolean): List<EatenCombo> {
        if (!config.enabled) return emptyList()
        return buildList {
            if (config.screenshotCombo.isNotEmpty()) add(EatenCombo(ComboKind.LAST_COMPLETES, config.screenshotCombo))
            if (overGame) config.overlayCombos.forEach { add(EatenCombo(ComboKind.LAST_COMPLETES, it)) }
            if (foreignAppInFront) {
                add(EatenCombo(ComboKind.SINGLE, listOf(KeyEvent.KEYCODE_BUTTON_MODE)))
                if (config.backCombo.isNotEmpty()) add(EatenCombo(ComboKind.LAST_COMPLETES, config.backCombo))
            }
        }
    }
}
