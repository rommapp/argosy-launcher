package com.nendo.argosy.hardware.pad

import android.content.Context
import com.nendo.argosy.core.input.VirtualPadStatus
import com.nendo.argosy.core.input.VirtualPads
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.emulator.background.BackgroundGames
import com.nendo.argosy.data.emulator.config.binding.BindingRestoreSummary
import com.nendo.argosy.data.emulator.config.binding.ControllerBindings
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.hardware.vpad.MapperSkipList
import com.nendo.argosy.hardware.vpad.VpadConfig
import com.nendo.argosy.hardware.vpad.VpadLauncher
import com.nendo.argosy.hardware.vpad.VpadMode
import com.nendo.argosy.hardware.vpad.VpadStartRefusal
import com.nendo.argosy.hardware.vpad.VpadState
import com.nendo.argosy.util.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the pad daemon and the emulator bindings should do next, from the switch, the daemon's
 * state and whether a game is live. [TURN_OFF] restores every binding and drops the daemon to
 * NSO-only; [RESTORE] restores bindings with the switch left on.
 */
enum class BindingAction { NONE, TURN_OFF, RESTORE, AWAIT_CONFIRM }

/**
 * The user's virtual controllers switch and the recovery of emulator bindings (layer 6): turning
 * the feature on and off, deferring the turn-off while a game is live, and restoring bindings when
 * the daemon is suspended or keeps failing.
 */
@Singleton
class VirtualControllersSwitch @Inject constructor(
    @ApplicationContext private val context: Context,
    private val controlsPreferences: ControlsPreferencesRepository,
    private val bindings: ControllerBindings,
    private val playSessionTracker: dagger.Lazy<PlaySessionTracker>,
    private val backgroundGames: dagger.Lazy<BackgroundGames>
) {
    private val passLock = Mutex()
    private val skipList by lazy { MapperSkipList(context) }
    private val failedBootFile: File get() = File(VpadLauncher.directory(context), FAILED_BOOT_FILE)

    private val _restoreConfirmed = MutableStateFlow(false)
    private val _lastRestore = MutableStateFlow<BindingRestoreSummary?>(null)

    /**
     * The outcome of the last restore pass, null before one ran in this process.
     */
    val lastRestore: StateFlow<BindingRestoreSummary?> = _lastRestore.asStateFlow()

    /**
     * Starts the pad daemon in the mode the switch asks for. With the switch off while the daemon
     * still runs as gatekeeper, the mode is left for [start] to change once no game is live.
     */
    suspend fun startDaemon(): VpadStartRefusal? = withContext(Dispatchers.IO) {
        val enabled = controlsPreferences.preferences.first().virtualControllersEnabled
        val running = VpadConfig.mode(VpadConfig.read(VpadLauncher.directory(context)))
        skipList.sync(withVirtualPads = enabled || running == VpadMode.GATEKEEPER)
        VpadLauncher.start(context, startMode(enabled, running))
    }

    /**
     * Turns virtual controllers on: stores the switch, starts the daemon as gatekeeper and binds
     * every installed emulator Argosy writes a binding for. Returns why the daemon did not start.
     */
    suspend fun turnOn(): VpadStartRefusal? = withContext(Dispatchers.IO) {
        skipList.sync(withVirtualPads = true)
        val refusal = VpadLauncher.start(context, VpadMode.GATEKEEPER)
        if (refusal != null) {
            skipList.sync(withVirtualPads = false)
            return@withContext refusal
        }
        controlsPreferences.setVirtualControllersEnabled(true)
        _restoreConfirmed.value = false
        bindings.bindInstalled()
        null
    }

    /**
     * Turns virtual controllers off. The bindings are restored and the daemon drops to NSO-only at
     * once when no game is live, else as soon as the game closes. Returns whether it was deferred.
     */
    suspend fun turnOff(): Boolean = withContext(Dispatchers.IO) {
        controlsPreferences.setVirtualControllersEnabled(false)
        val live = gameLive()
        if (!live) runPass(enabled = false, status = VirtualPads.status.value, sessionLive = false)
        live
    }

    /**
     * Closes every live game, then finishes turning virtual controllers off.
     */
    suspend fun closeGamesAndTurnOff() = withContext(Dispatchers.IO) {
        controlsPreferences.setVirtualControllersEnabled(false)
        backgroundGames.get().refresh().filter { it.game != null }.forEach { backgroundGames.get().close(it) }
        runPass(enabled = false, status = VirtualPads.status.value, sessionLive = false)
    }

    /**
     * Restores emulator bindings now, the way the status row's restore action asks: emulators
     * holding a game restore once it closes.
     */
    suspend fun restoreNow(): BindingRestoreSummary = withContext(Dispatchers.IO) {
        _restoreConfirmed.value = true
        bindings.restoreAll().also { _lastRestore.value = it }
    }

    /**
     * Follows the switch, the daemon state and the play session for the life of [scope], applying a
     * deferred turn-off and restoring bindings when layer 6 calls for it. The handheld's own key
     * mapper leaves the virtual pads alone for as long as they exist.
     */
    fun start(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            combine(
                controlsPreferences.preferences.map { it.virtualControllersEnabled },
                VirtualPads.status.map { it.running }
            ) { enabled, running -> enabled || running }
                .distinctUntilChanged()
                .collect { skipList.sync(withVirtualPads = it) }
        }
        scope.launch(Dispatchers.IO) {
            bindings.loadRestoreOwed()
            combine(
                controlsPreferences.preferences.map { it.virtualControllersEnabled }.distinctUntilChanged(),
                VirtualPads.status,
                playSessionTracker.get().activeSession.map { it != null }.distinctUntilChanged(),
                _restoreConfirmed
            ) { enabled, status, sessionLive, _ -> Triple(enabled, status, sessionLive) }
                .collectLatest { (enabled, status, sessionLive) ->
                    val needsWork = (!enabled && status.mode == VpadMode.GATEKEEPER) || bindings.restoreOwed.value
                    if (needsWork) runPass(enabled, status, sessionLive)
                }
        }
    }

    private suspend fun runPass(enabled: Boolean, status: VirtualPadStatus, sessionLive: Boolean) = passLock.withLock {
        val confirmed = _restoreConfirmed.value || failedOnEarlierBoot(status)
        val wanted = actionFor(enabled, status.state, live = false, failureConfirmed = confirmed)
        if (wanted == BindingAction.NONE || wanted == BindingAction.AWAIT_CONFIRM) return@withLock
        val action = actionFor(enabled, status.state, live = sessionLive || gameLive(), failureConfirmed = confirmed)
        Logger.info(TAG, "binding pass | enabled=$enabled state=${status.state} action=$action")
        when (action) {
            BindingAction.NONE, BindingAction.AWAIT_CONFIRM -> Unit
            BindingAction.RESTORE -> _lastRestore.value = bindings.restoreAll()
            BindingAction.TURN_OFF -> {
                _lastRestore.value = bindings.restoreAll()
                if (status.mode == VpadMode.GATEKEEPER) VpadLauncher.start(context, VpadMode.NSO_ONLY)
            }
        }
    }

    private suspend fun gameLive(): Boolean {
        if (playSessionTracker.get().activeSession.value != null) return true
        return backgroundGames.get().refresh().any { it.game != null }
    }

    private fun failedOnEarlierBoot(status: VirtualPadStatus): Boolean {
        if (status.state != VpadState.FAILED) {
            if (failedBootFile.exists()) failedBootFile.delete()
            return false
        }
        val boot = MutedPadDevices.bootStartedAt().toString()
        val recorded = runCatching { failedBootFile.readText().trim() }.getOrNull()
        if (recorded == null) {
            runCatching { failedBootFile.writeText(boot) }
            return false
        }
        return recorded != boot
    }

    companion object {
        private const val TAG = "VirtualControllers"
        private const val FAILED_BOOT_FILE = "failed_boot"

        /**
         * The daemon mode an app start asks for: gatekeeper while the switch is on, NSO-only while
         * it is off, and null to keep a running gatekeeper until a deferred turn-off applies.
         */
        fun startMode(enabled: Boolean, configured: VpadMode): VpadMode? = when {
            enabled -> VpadMode.GATEKEEPER
            configured == VpadMode.GATEKEEPER -> null
            else -> VpadMode.NSO_ONLY
        }

        /**
         * Layer 6: a switched-off feature turns off once no game is live; a suspended daemon
         * restores at once; a failed one restores only once [failureConfirmed]. A live game defers
         * every write, since restoring closes the emulator.
         */
        fun actionFor(enabled: Boolean, state: String, live: Boolean, failureConfirmed: Boolean): BindingAction = when {
            live -> BindingAction.NONE
            !enabled -> BindingAction.TURN_OFF
            state == VpadState.SUSPENDED -> BindingAction.RESTORE
            state == VpadState.FAILED -> if (failureConfirmed) BindingAction.RESTORE else BindingAction.AWAIT_CONFIRM
            else -> BindingAction.NONE
        }
    }
}
