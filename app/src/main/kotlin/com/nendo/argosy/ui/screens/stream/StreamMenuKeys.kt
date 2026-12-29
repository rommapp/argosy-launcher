package com.nendo.argosy.ui.screens.stream

import android.view.KeyEvent
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.data.repository.InputConfigRepository
import com.nendo.argosy.hardware.SystemHotkeyAction
import com.nendo.argosy.hardware.SystemHotkeyConfig
import com.nendo.argosy.hardware.SystemHotkeyDetector
import com.nendo.argosy.libretro.HotkeyManager
import com.nendo.argosy.libretro.HotkeyScopeResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class StreamKey(
    val keyCode: Int,
    val action: Int,
    val repeatCount: Int,
    val deviceId: Int,
    val controllerId: String?
)

/**
 * The presses that open something of Argosy's over a streamed game: a Back tap or the In-Game Menu
 * hotkey for the stream controls, a Back hold or its combo for the quick panel, and the Game
 * Switcher combo. Keys before the last one of a combo still reach the game.
 */
class StreamMenuKeys(
    private val scope: CoroutineScope,
    private val inputConfig: InputConfigRepository,
    private val systemCombosFor: (deviceId: Int) -> SystemHotkeyConfig,
    private val onMenu: () -> Unit,
    private val onQuickPanel: () -> Unit,
    private val onGameSwitcher: () -> Unit
) {
    private val menuHotkey = HotkeyManager(inputConfig, scope).apply {
        setPlatformMappedButtons(mapOf(STREAM_PAD to StreamGamepadBridge.GAMEPLAY_KEYS))
        setDispatch { onMenu() }
    }
    private val overlayCombos = mutableMapOf<Int, SystemHotkeyDetector>()
    private var backHoldJob: Job? = null
    private var backHoldFired = false

    suspend fun load(platformSlug: String?) {
        inputConfig.initializeDefaultHotkeys()
        val resolved = HotkeyScopeResolver.resolve(
            inputConfig.getHotkeys(),
            platformSlug,
            coreId = null,
            parseCombo = inputConfig::parseHotkeyCombo
        )
        menuHotkey.setHotkeys(resolved.filter { it.isEnabled && it.action == HotkeyAction.IN_GAME_MENU })
    }

    /**
     * Whether [key] was taken and must not reach the game.
     */
    fun onKey(key: StreamKey): Boolean {
        if (key.keyCode == KeyEvent.KEYCODE_BACK) return onBackKey(key)
        val combos = overlayCombos.getOrPut(key.deviceId, ::newDetector)
        return when (key.action) {
            KeyEvent.ACTION_DOWN ->
                combos.onKeyDown(key.keyCode, key.repeatCount > 0, key.deviceId) ||
                    (key.repeatCount == 0 && completesMenuHotkey(key))
            KeyEvent.ACTION_UP -> {
                menuHotkey.onKeyUp(key.keyCode)
                combos.onKeyUp(key.keyCode)
            }
            else -> false
        }
    }

    /**
     * Forgets every key that is down, for when their releases will not arrive here.
     */
    fun clear() {
        backHoldJob?.cancel()
        backHoldJob = null
        menuHotkey.releasePressedKeys()
        overlayCombos.values.forEach { it.reset() }
    }

    private fun completesMenuHotkey(key: StreamKey): Boolean {
        menuHotkey.onKeyDown(key.keyCode, key.controllerId) ?: return false
        onMenu()
        return true
    }

    private fun newDetector() = SystemHotkeyDetector(
        config = { deviceId -> overlaysOnly(systemCombosFor(deviceId)) },
        foreignAppInFront = { false },
        scheduleHold = { _, _ -> },
        cancelHold = {},
        perform = { action ->
            when (action) {
                SystemHotkeyAction.QUICK_PANEL -> onQuickPanel()
                SystemHotkeyAction.RESUME -> onGameSwitcher()
                else -> Unit
            }
        },
        builtInGameInFront = { true }
    )

    private fun overlaysOnly(config: SystemHotkeyConfig) = SystemHotkeyConfig.DISABLED.copy(
        enabled = config.enabled,
        quickPanelCombo = config.quickPanelCombo,
        resumeCombo = config.resumeCombo
    )

    private fun onBackKey(key: StreamKey): Boolean {
        when (key.action) {
            KeyEvent.ACTION_DOWN -> if (key.repeatCount == 0) {
                backHoldJob?.cancel()
                backHoldFired = false
                backHoldJob = scope.launch {
                    delay(BACK_HOLD_MS)
                    backHoldFired = true
                    onQuickPanel()
                }
            }
            KeyEvent.ACTION_UP -> {
                val job = backHoldJob ?: return true
                job.cancel()
                backHoldJob = null
                if (!backHoldFired) onMenu()
            }
        }
        return true
    }

    private companion object {
        const val STREAM_PAD = "stream"
        const val BACK_HOLD_MS = 500L
    }
}
