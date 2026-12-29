package com.nendo.argosy.libretro

import android.graphics.Bitmap
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.local.entity.CoreInputMode
import com.nendo.argosy.data.local.entity.FastForwardMode
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.libretro.ui.NetplayMenuRole
import com.nendo.argosy.ui.notification.InGameNotice
import com.nendo.argosy.ui.notification.NotificationSeverity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.swordfish.libretrodroid.GLRetroView

/**
 * Activity-level hotkey coordinator: detects per-key hotkey activations via
 * [HotkeyManager], routes triggered actions through the inner [HotkeyDispatcher],
 * and owns the runtime fast-forward / rewind state that those actions toggle.
 *
 * Lifecycle hooks ([onKeyDown], [onKeyUp]) are invoked by the activity from
 * its key dispatch overrides; the activity also calls [releaseFastForward]
 * when netplay rules need to drop accelerated playback.
 */
class LibretroHotkeyDispatcher(
    private val hotkeyManager: HotkeyManager,
    private val videoSettings: VideoSettingsManager,
    private val getRetroView: () -> GLRetroView,
    private val showNotice: (InGameNotice) -> Unit,
    private val isHardcoreMode: () -> Boolean,
    private val canSerialize: () -> Boolean,
    private val isNetplayInSession: () -> Boolean,
    private val getNetplayRole: () -> NetplayMenuRole?,
    private val onShowMenu: () -> Unit,
    private val onQuickSuspend: () -> Unit,
    private val onCycleCoreOption: (String, Int, List<String>) -> Unit,
    private val onSendCoreInput: (Int, CoreInputMode) -> Unit,
    private val onGameReset: () -> Unit,
    private val onSpeedrunSplit: () -> Unit,
    private val onSpeedrunUndoSplit: () -> Unit,
    private val onSpeedrunSkipSplit: () -> Unit,
    private val onSpeedrunToggleTimer: () -> Unit,
    private val onSpeedrunResetTimer: () -> Unit,
    private val onStepSunLevel: (Int) -> Unit,
    private val onRecenterGyroAim: () -> Unit,
    private val onNextScreenLayout: () -> Unit,
    private val quickSave: (screenshot: Bitmap?, onResult: (Boolean) -> Unit) -> Unit,
    private val quickLoad: (onResult: (Boolean) -> Unit) -> Unit,
    private val onHotkeyFired: () -> Unit = {}
) {
    var isFastForwarding: Boolean by androidx.compose.runtime.mutableStateOf(false)
        private set
    var isRewinding: Boolean = false
        private set
    private val heldTouchHotkeys = mutableSetOf<HotkeyAction>()

    private val inner = HotkeyDispatcher(
        videoSettings = videoSettings,
        hotkeyManager = hotkeyManager,
        getRetroView = getRetroView,
        showNotice = showNotice,
        isHardcoreMode = isHardcoreMode,
        canSerialize = canSerialize,
        isNetplayInSession = isNetplayInSession,
        getNetplayRole = getNetplayRole,
        onShowMenu = onShowMenu,
        onFastForwardChanged = ::handleFastForwardRequest,
        onRewindChanged = ::handleRewindRequest,
        onResetGame = ::handleResetRequest,
        onQuickSuspend = onQuickSuspend,
        onCycleCoreOption = onCycleCoreOption,
        onSendCoreInput = onSendCoreInput,
        onSpeedrunSplit = onSpeedrunSplit,
        onSpeedrunUndoSplit = onSpeedrunUndoSplit,
        onSpeedrunSkipSplit = onSpeedrunSkipSplit,
        onSpeedrunToggleTimer = onSpeedrunToggleTimer,
        onSpeedrunResetTimer = onSpeedrunResetTimer,
        onStepSunLevel = onStepSunLevel,
        onRecenterGyroAim = onRecenterGyroAim,
        onNextScreenLayout = onNextScreenLayout,
        quickSave = quickSave,
        quickLoad = quickLoad
    )

    init {
        hotkeyManager.setDispatch { config ->
            onHotkeyFired()
            inner.dispatch(config)
        }
    }

    fun onKeyDown(keyCode: Int, controllerId: String?): Boolean {
        val triggered = hotkeyManager.onKeyDown(keyCode, controllerId) ?: return false
        onHotkeyFired()
        return inner.dispatch(triggered)
    }

    fun isPotentialComboKey(keyCode: Int, controllerId: String?): Boolean =
        hotkeyManager.isPotentialComboKey(keyCode, controllerId)

    fun isComboInFlight(keyCode: Int): Boolean = hotkeyManager.isComboInFlight(keyCode)

    fun isMenuToggleKey(keyCode: Int, controllerId: String?): Boolean =
        hotkeyManager.isMenuToggleKey(keyCode, controllerId)

    fun onKeyUp(keyCode: Int) {
        hotkeyManager.onKeyUp(keyCode)
        endReleasedHolds()
    }

    /**
     * Runs [action] for a touch button that has just been pressed, under the same rules as its
     * controller hotkey. The button counts as held until [onTouchHotkeyUp].
     */
    fun onTouchHotkeyDown(action: HotkeyAction) {
        heldTouchHotkeys += action
        inner.dispatch(
            HotkeyManager.HotkeyConfig(
                action = action,
                keyCodes = emptySet(),
                controllerId = null,
                isEnabled = true,
                holdMs = 0
            )
        )
    }

    fun onTouchHotkeyUp(action: HotkeyAction) {
        if (heldTouchHotkeys.remove(action)) endReleasedHolds()
    }

    private fun endReleasedHolds() {
        val holdMode = videoSettings.fastForwardMode == FastForwardMode.HOLD
        if (holdMode && !isHeld(HotkeyAction.FAST_FORWARD)) releaseFastForward()
        if (!isHeld(HotkeyAction.REWIND)) releaseRewind()
    }

    private fun isHeld(action: HotkeyAction): Boolean =
        action in heldTouchHotkeys || hotkeyManager.isHotkeyActive(action)

    fun releaseFastForward() {
        if (isFastForwarding) {
            isFastForwarding = false
            getRetroView().frameSpeed = 1
        }
    }

    /**
     * Drops held-key state that key ups can no longer clear, and ends anything those keys were
     * driving. Held fast forward is the one that survives otherwise.
     */
    fun releaseHeldInput() {
        hotkeyManager.releasePressedKeys()
        heldTouchHotkeys.clear()
        releaseFastForward()
        releaseRewind()
    }

    private fun releaseRewind() {
        if (isRewinding) {
            isRewinding = false
            getRetroView().isRewinding = false
            if (isFastForwarding) getRetroView().frameSpeed = videoSettings.fastForwardSpeed
        }
    }

    private fun handleFastForwardRequest(requested: Boolean) {
        if (isNetplayInSession()) return
        if (!requested || !videoSettings.fastForwardEnabled) return
        val toggleMode = videoSettings.fastForwardMode == FastForwardMode.TOGGLE
        val rv = getRetroView()
        if (toggleMode && isFastForwarding) {
            isFastForwarding = false
            rv.frameSpeed = 1
        } else if (!isFastForwarding) {
            isFastForwarding = true
            rv.frameSpeed = videoSettings.fastForwardSpeed
        }
    }

    private fun handleRewindRequest(requested: Boolean) {
        if (isNetplayInSession()) return
        if (!requested || isRewinding) return
        val rv = getRetroView()
        isRewinding = true
        rv.isRewinding = true
        rv.frameSpeed = 1
    }

    private fun handleResetRequest() {
        if (isNetplayInSession()) return
        getRetroView().reset()
        onGameReset()
        showNotice(
            InGameNotice(
                severity = NotificationSeverity.INFO,
                title = NotificationText.Res(R.string.ingame_hotkey_reset_success_title)
            )
        )
    }
}
