package com.nendo.argosy.libretro

import android.os.SystemClock
import android.view.KeyEvent
import com.nendo.argosy.core.input.HomeKeys
import com.nendo.argosy.data.local.entity.CoreInputMode
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.data.local.entity.HotkeyEntity
import com.nendo.argosy.data.repository.InputConfigRepository
import com.nendo.argosy.hardware.ComboCompletion
import com.nendo.argosy.hardware.vpad.EatenCombos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray

/**
 * Matches pressed keys against the resolved in-game hotkeys. [onFiringCombos] receives
 * [firingCombos] whenever the hotkeys, the player 1 rule or the platform-mapped buttons change.
 */
class HotkeyManager(
    private val inputConfigRepository: InputConfigRepository,
    private val scope: CoroutineScope? = null,
    private val onFiringCombos: (Map<String, List<List<Int>>>) -> Unit = {}
) {
    private var hotkeys: List<HotkeyConfig> = emptyList()
    private val pressedKeys = mutableSetOf<Int>()
    private var triggeredConfig: HotkeyConfig? = null
    private var limitToPlayer1 = true
    private var player1ControllerId: String? = null
    private var platformMappedButtonsByController: Map<String, Set<Int>> = emptyMap()
    private var dispatchCallback: ((HotkeyConfig) -> Unit)? = null

    private var pendingHoldJob: Job? = null
    private var pendingComboKeyCodes: Set<Int> = emptySet()
    private var pendingInstant: HotkeyConfig? = null
    private var pendingHold: HotkeyConfig? = null
    private var pendingHoldMs: Long = 0
    private var pendingComboStartTime: Long = 0
    private var holdHasFired: Boolean = false

    data class HotkeyConfig(
        val action: HotkeyAction,
        val keyCodes: Set<Int>,
        val controllerId: String?,
        val isEnabled: Boolean,
        val holdMs: Long,
        val coreOptionKey: String? = null,
        val coreOptionDirection: Int = 1,
        val coreOptionValues: List<String> = emptyList(),
        val coreInputRetropadId: Int? = null,
        val coreInputMode: CoreInputMode = CoreInputMode.PULSE
    )

    fun setHotkeys(entities: List<HotkeyEntity>) {
        hotkeys = entities.map { entity ->
            HotkeyConfig(
                action = entity.action,
                keyCodes = parseComboJson(entity.buttonComboJson).toSet(),
                controllerId = entity.controllerId,
                isEnabled = entity.isEnabled,
                holdMs = entity.holdMs,
                coreOptionKey = entity.coreOptionKey,
                coreOptionDirection = entity.coreOptionDirection,
                coreOptionValues = entity.coreOptionValuesJson?.let { parseStringListJson(it) } ?: emptyList(),
                coreInputRetropadId = entity.coreInputRetropadId,
                coreInputMode = entity.coreInputMode
            )
        }
        onFiringCombos(firingCombos())
    }

    fun setLimitToPlayer1(limit: Boolean) {
        limitToPlayer1 = limit
        onFiringCombos(firingCombos())
    }

    fun setPlayer1ControllerId(controllerId: String?) {
        player1ControllerId = controllerId
        onFiringCombos(firingCombos())
    }

    fun setPlatformMappedButtons(buttonsByController: Map<String, Set<Int>>) {
        platformMappedButtonsByController = buttonsByController
        onFiringCombos(firingCombos())
    }

    /**
     * The key sets whose completing press [onKeyDown] matches, per controller id that a hotkey, the
     * player 1 rule or a platform mapping names, and under [EatenCombos.ANY_CONTROLLER] for any
     * other pad. Each set is sorted.
     */
    fun firingCombos(): Map<String, List<List<Int>>> {
        val named = platformMappedButtonsByController.keys + listOfNotNull(player1ControllerId) +
            hotkeys.mapNotNull { it.controllerId }
        return named.associateWith { firingCombosFor(it) } + (EatenCombos.ANY_CONTROLLER to firingCombosFor(null))
    }

    private fun firingCombosFor(controllerId: String?): List<List<Int>> {
        if (ignoresController(controllerId)) return emptyList()
        return hotkeys
            .filter { hotkey ->
                reaches(hotkey, controllerId) && hotkey.keyCodes.isNotEmpty() &&
                    hotkey.keyCodes.all(::isHotkeyKey) && !yieldsToGameplay(hotkey, controllerId)
            }
            .map { it.keyCodes.sorted() }
            .distinct()
    }

    private fun ignoresController(controllerId: String?): Boolean =
        limitToPlayer1 && player1ControllerId != null && controllerId != player1ControllerId

    private fun reaches(hotkey: HotkeyConfig, controllerId: String?): Boolean =
        hotkey.isEnabled && (hotkey.controllerId == null || hotkey.controllerId == controllerId)

    private fun yieldsToGameplay(hotkey: HotkeyConfig, controllerId: String?): Boolean =
        hotkey.keyCodes.size == 1 && isPlatformMappedButton(hotkey.keyCodes.first(), controllerId)

    /**
     * Register the dispatcher used for async firing (hold-timer completion and
     * deferred tap-on-release). Instant hotkeys with no hold sibling still fire
     * via [onKeyDown]'s return value so the existing synchronous call path keeps
     * working.
     */
    fun setDispatch(callback: (HotkeyConfig) -> Unit) {
        dispatchCallback = callback
    }

    fun onKeyDown(keyCode: Int, controllerId: String?): HotkeyConfig? {
        if (!isHotkeyKey(keyCode)) return null
        if (ignoresController(controllerId)) return null

        val alreadyPressed = pressedKeys.toSet()
        pressedKeys.add(keyCode)
        triggeredConfig = null

        val newlyMatched = hotkeys.filter { hotkey ->
            reaches(hotkey, controllerId) &&
                ComboCompletion.anyOrderCompletes(hotkey.keyCodes, keyCode, alreadyPressed) &&
                !yieldsToGameplay(hotkey, controllerId)
        }

        if (newlyMatched.isEmpty()) return null

        val instantHotkey = newlyMatched.filter { it.holdMs == 0L }.maxByOrNull { it.keyCodes.size }
        val holdHotkey = newlyMatched.filter { it.holdMs > 0L }.maxByOrNull { it.keyCodes.size }

        return when {
            holdHotkey == null && instantHotkey != null -> {
                triggeredConfig = instantHotkey
                instantHotkey
            }
            holdHotkey != null -> {
                startPending(holdHotkey, instantHotkey)
                null
            }
            else -> null
        }
    }

    /**
     * True while this press could still complete a longer combo, so the caller must hold it back
     * from the core instead of forwarding it.
     *
     * A combo is only recognised once its last key arrives, so without this the earlier keys reach
     * the game first: opening the menu with START+SELECT rotates the screen on Handy and starts the
     * game from a title screen. Call after [onKeyDown] has returned no hotkey.
     */
    fun isPotentialComboKey(keyCode: Int, controllerId: String?): Boolean {
        if (!isHotkeyKey(keyCode)) return false
        if (ignoresController(controllerId)) return false
        if (keyCode in pendingComboKeyCodes) return true
        return hotkeys.any { hotkey ->
            hotkey.isEnabled &&
                hotkey.keyCodes.size > 1 &&
                keyCode in hotkey.keyCodes &&
                (hotkey.controllerId == null || hotkey.controllerId == controllerId) &&
                !pressedKeys.containsAll(hotkey.keyCodes)
        }
    }

    /**
     * True while another member of a combo containing this key is down, so the combo may still
     * complete and the key has to stay held back past the usual window.
     */
    fun isComboInFlight(keyCode: Int): Boolean {
        if (keyCode in pendingComboKeyCodes) return true
        return hotkeys.any { hotkey ->
            hotkey.isEnabled &&
                hotkey.keyCodes.size > 1 &&
                keyCode in hotkey.keyCodes &&
                hotkey.keyCodes.any { it != keyCode && it in pressedKeys }
        }
    }

    /**
     * True when this key on its own is bound to the in-game menu. The menu consumes its own
     * hotkey while open, so a second press closes it instead of reaching the system, where an
     * unhandled guide button can act as Home.
     */
    fun isMenuToggleKey(keyCode: Int, controllerId: String?): Boolean {
        if (!isHotkeyKey(keyCode)) return false
        if (ignoresController(controllerId)) return false
        if (isPlatformMappedButton(keyCode, controllerId)) return false
        return hotkeys.any { hotkey ->
            hotkey.isEnabled &&
                hotkey.action == HotkeyAction.IN_GAME_MENU &&
                hotkey.keyCodes.size == 1 &&
                keyCode in hotkey.keyCodes &&
                (hotkey.controllerId == null || hotkey.controllerId == controllerId)
        }
    }

    private fun isPlatformMappedButton(keyCode: Int, controllerId: String?): Boolean {
        val controllerButtons = controllerId?.let(platformMappedButtonsByController::get)
        return controllerButtons?.contains(keyCode)
            ?: platformMappedButtonsByController.values.any { keyCode in it }
    }

    private fun startPending(holdHotkey: HotkeyConfig, instantHotkey: HotkeyConfig?) {
        cancelPending()
        pendingInstant = instantHotkey
        pendingHold = holdHotkey
        pendingComboKeyCodes = holdHotkey.keyCodes
        pendingHoldMs = holdHotkey.holdMs
        pendingComboStartTime = SystemClock.elapsedRealtime()
        holdHasFired = false

        val launchScope = scope
        if (launchScope != null) {
            pendingHoldJob = launchScope.launch {
                delay(holdHotkey.holdMs)
                if (pressedKeys.containsAll(pendingComboKeyCodes) && pendingHold == holdHotkey) {
                    holdHasFired = true
                    triggeredConfig = holdHotkey
                    dispatchCallback?.invoke(holdHotkey)
                }
            }
        }
    }

    private fun cancelPending() {
        pendingHoldJob?.cancel()
        pendingHoldJob = null
    }

    private fun clearPending() {
        cancelPending()
        pendingInstant = null
        pendingHold = null
        pendingComboKeyCodes = emptySet()
        pendingHoldMs = 0
        pendingComboStartTime = 0
        holdHasFired = false
    }

    fun onKeyUp(keyCode: Int): HotkeyConfig? {
        val wasInCombo = keyCode in pendingComboKeyCodes
        pressedKeys.remove(keyCode)

        if (wasInCombo && !holdHasFired && pendingHold != null) {
            val elapsed = SystemClock.elapsedRealtime() - pendingComboStartTime
            val instant = pendingInstant
            val tapQualifies = instant != null && elapsed < TAP_THRESHOLD_MS
            clearPending()
            if (tapQualifies) {
                triggeredConfig = instant
                dispatchCallback?.invoke(instant!!)
                return instant
            }
        }

        val config = triggeredConfig
        if (pressedKeys.isEmpty()) {
            triggeredConfig = null
            clearPending()
        }
        return config
    }

    fun isHotkeyActive(action: HotkeyAction): Boolean {
        val hotkey = hotkeys.find { it.action == action && it.isEnabled } ?: return false
        return hotkey.keyCodes.isNotEmpty() && pressedKeys.containsAll(hotkey.keyCodes)
    }

    fun getTriggeredAction(): HotkeyAction? = triggeredConfig?.action

    fun clearState() {
        triggeredConfig = null
        clearPending()
    }

    /**
     * Forgets which keys are down. Key ups stop arriving while a menu is open, and a combo left
     * half-pressed makes its hotkey read as still active and rejects the next press of it.
     */
    fun releasePressedKeys() {
        pressedKeys.clear()
        triggeredConfig = null
        clearPending()
    }

    private fun parseComboJson(jsonStr: String): List<Int> {
        return try {
            val result = mutableListOf<Int>()
            val jsonArray = JSONArray(jsonStr)
            for (i in 0 until jsonArray.length()) {
                result.add(jsonArray.getInt(i))
            }
            result
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun parseStringListJson(jsonStr: String): List<String> {
        return try {
            val result = mutableListOf<String>()
            val jsonArray = JSONArray(jsonStr)
            for (i in 0 until jsonArray.length()) {
                result.add(jsonArray.getString(i))
            }
            result
        } catch (e: Exception) {
            emptyList()
        }
    }

    companion object {
        /**
         * Max elapsed ms between combo-press and combo-release that still counts as
         * a "tap" when an instant+hold pair shares a combo. Above this but below the
         * hold's own threshold, both actions are discarded -- the user didn't commit
         * to either.
         */
        private const val TAP_THRESHOLD_MS = 200L

        private val HOTKEY_ORDER: List<Int> = listOf(
            KeyEvent.KEYCODE_BUTTON_L2,
            KeyEvent.KEYCODE_BUTTON_L1,
            KeyEvent.KEYCODE_BUTTON_THUMBL,
            KeyEvent.KEYCODE_BUTTON_SELECT,
            KeyEvent.KEYCODE_BUTTON_START,
            KeyEvent.KEYCODE_BUTTON_THUMBR,
            KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_R2,
            KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_X,
            KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_C,
            KeyEvent.KEYCODE_BUTTON_Z,
            KeyEvent.KEYCODE_BACK
        )

        private val RESERVED_KEYS: Set<Int> = HomeKeys.SYSTEM + KeyEvent.KEYCODE_UNKNOWN

        fun isHotkeyKey(keyCode: Int): Boolean = keyCode !in RESERVED_KEYS

        /**
         * Canonical left-to-right ordering of a combo so Start+Select and
         * Select+Start persist and render identically. Unknown keycodes (not in
         * [HOTKEY_ORDER]) sort last by numeric value.
         */
        fun canonicalizeCombo(keyCodes: List<Int>): List<Int> =
            keyCodes.distinct().sortedWith(
                compareBy(
                    { HOTKEY_ORDER.indexOf(it).let { idx -> if (idx >= 0) idx else Int.MAX_VALUE } },
                    { it }
                )
            )

        fun getKeyName(keyCode: Int): String {
            return when (keyCode) {
                KeyEvent.KEYCODE_BUTTON_A -> "A"
                KeyEvent.KEYCODE_BUTTON_B -> "B"
                KeyEvent.KEYCODE_BUTTON_C -> "M1"
                KeyEvent.KEYCODE_BUTTON_X -> "X"
                KeyEvent.KEYCODE_BUTTON_Y -> "Y"
                KeyEvent.KEYCODE_BUTTON_Z -> "M2"
                KeyEvent.KEYCODE_BUTTON_L1 -> "L1"
                KeyEvent.KEYCODE_BUTTON_R1 -> "R1"
                KeyEvent.KEYCODE_BUTTON_L2 -> "L2"
                KeyEvent.KEYCODE_BUTTON_R2 -> "R2"
                KeyEvent.KEYCODE_BUTTON_START -> "Start"
                KeyEvent.KEYCODE_BUTTON_SELECT -> "Select"
                KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"
                KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3"
                KeyEvent.KEYCODE_BACK -> "Back"
                KeyEvent.KEYCODE_BUTTON_MODE -> "Mode"
                in KeyEvent.KEYCODE_BUTTON_1..KeyEvent.KEYCODE_BUTTON_16 ->
                    "B${keyCode - KeyEvent.KEYCODE_BUTTON_1 + 1}"
                else -> KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")
            }
        }

        fun formatCombo(keyCodes: List<Int>): String {
            if (keyCodes.isEmpty()) return "Not set"
            return canonicalizeCombo(keyCodes).joinToString(" + ") { getKeyName(it) }
        }
    }
}
