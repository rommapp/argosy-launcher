package com.nendo.argosy.ui.input

import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import android.view.MotionEvent
import com.nendo.argosy.core.input.ConnectedControllerTracker
import com.nendo.argosy.core.input.ControllerProfile
import com.nendo.argosy.core.input.ControllerProfiles
import com.nendo.argosy.core.input.HomeKeys
import com.nendo.argosy.core.input.actionKey
import com.nendo.argosy.core.input.forDevice
import com.nendo.argosy.core.input.isMutedByPadDriver
import com.nendo.argosy.hardware.pad.MutedPadDevices
import com.nendo.argosy.core.input.VirtualPad
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.hardware.SystemHotkeyDetector
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

interface RawInputInterceptor {
    fun setRawKeyEventListener(listener: ((KeyEvent) -> Boolean)?)

    /**
     * Installs [filter] in the raw key listener slot. A key the filter returns true for is consumed;
     * a key it declines continues through normal mapping and dispatch, where a raw key listener's
     * decline goes back to the platform unmapped. Null clears the slot.
     */
    fun setRawKeyEventFilter(filter: ((KeyEvent) -> Boolean)?)
    fun setRawMotionEventListener(listener: ((MotionEvent) -> Boolean)?)

    /**
     * The event [keyCode] dispatches as when it comes from the input device [deviceId], read
     * through that pad's button swaps.
     */
    fun mapKeyToEvent(keyCode: Int, deviceId: Int): GamepadEvent?
}

data class GamepadInput(
    val event: GamepadEvent,
    val isRepeat: Boolean = false,
    val signature: InputSignature? = null,
    val confirmSource: ConfirmSource = ConfirmSource.GAMEPAD
)

sealed interface GamepadEvent {
    data object Up : GamepadEvent
    data object Down : GamepadEvent
    data object Left : GamepadEvent
    data object Right : GamepadEvent
    data object Confirm : GamepadEvent
    data object Back : GamepadEvent
    data object SecondaryAction : GamepadEvent
    data object ContextMenu : GamepadEvent
    data object PrevSection : GamepadEvent
    data object NextSection : GamepadEvent
    data object PrevTrigger : GamepadEvent
    data object NextTrigger : GamepadEvent
    data object Menu : GamepadEvent
    data object Select : GamepadEvent
    data object LeftStickClick : GamepadEvent
    data object RightStickClick : GamepadEvent
    data object RightStickUp : GamepadEvent
    data object RightStickDown : GamepadEvent
    data object RightStickLeft : GamepadEvent
    data object RightStickRight : GamepadEvent
    data object Home : GamepadEvent
    data object LongConfirm : GamepadEvent
    data object LongSelect : GamepadEvent
    data object LongSecondaryAction : GamepadEvent
    data object LongContextMenu : GamepadEvent
    data object LongBack : GamepadEvent
}

/**
 * A Home key press as Argosy's own screens read it: [TAP] is released before
 * [SystemHotkeyDetector.GUIDE_HOLD_MS], [HOLD] is still down when that time passes.
 */
enum class HomePress { TAP, HOLD }

@Singleton
class GamepadInputHandler @Inject constructor(
    controlsPreferencesRepository: ControlsPreferencesRepository,
    private val controllerTracker: ConnectedControllerTracker
) : RawInputInterceptor {

    private val _events = MutableSharedFlow<GamepadInput>(extraBufferCapacity = 16)
    private val _homeEvents = Channel<HomePress>(Channel.BUFFERED)
    private val _shortcutEvents = Channel<UiShortcut>(Channel.BUFFERED)
    private val scope = SafeCoroutineScope(Dispatchers.Main.immediate, "GamepadInputHandler")

    @Volatile
    private var controllerProfiles = ControllerProfiles()
    private var openNavigationKey: Int? = null
    private var openQuickPanelKey: Int? = null

    private var shortcutGate: UiShortcutGate? = null
    private var claimedShortcutKey: Int? = null

    private val selectModifier = SelectModifier()

    private var rawKeyEventListener: ((KeyEvent) -> Boolean)? = null
    private var rawKeyDeclinesPassThrough = false
    private var rawMotionEventListener: ((MotionEvent) -> Boolean)? = null

    init {
        scope.launch {
            controlsPreferencesRepository.preferences.collect { prefs ->
                controllerProfiles = prefs.controllerProfiles
                selectModifier.comboMap = SelectModifier.comboMapFrom(prefs.selectLCombo, prefs.selectRCombo)
                openNavigationKey = prefs.openNavigationKey.takeIf(UiShortcutKeys::isBindable)
                openQuickPanelKey = prefs.openQuickPanelKey.takeIf(UiShortcutKeys::isBindable)
            }
        }
    }

    fun eventFlow(): Flow<GamepadInput> = _events.asSharedFlow()
    fun homeEventFlow(): Flow<HomePress> = _homeEvents.receiveAsFlow()
    fun shortcutEventFlow(): Flow<UiShortcut> = _shortcutEvents.receiveAsFlow()

    fun attachShortcutGate(gate: UiShortcutGate) {
        shortcutGate = gate
    }

    fun detachShortcutGate(gate: UiShortcutGate) {
        if (shortcutGate === gate) shortcutGate = null
    }

    /**
     * Credits [event] to the virtual pad latch and the active controller. Call it for input this
     * handler never receives directly, such as a key forwarded to the companion screen.
     */
    fun observeInput(event: InputEvent) {
        VirtualPad.observe(event)
        controllerTracker.noteInput(event)
    }

    fun injectEvent(event: GamepadEvent, isRepeat: Boolean) {
        emitWithDebounce(event, isRepeat)
    }

    private val pressSpacing = PressSpacing()
    private var inputBlockedUntil = 0L

    fun blockInputFor(durationMs: Long) {
        inputBlockedUntil = System.currentTimeMillis() + durationMs
    }

    fun emitHomeEvent() {
        _homeEvents.trySend(HomePress.TAP)
    }

    /**
     * Reads a key [HomeKeys.isHome] accepts as a tap or a hold on [homeEventFlow]: a release
     * before [SystemHotkeyDetector.GUIDE_HOLD_MS] sends [HomePress.TAP], reaching that time while
     * down sends [HomePress.HOLD] and its release sends nothing. Every Home key it is given is
     * consumed.
     */
    fun handleHomeKey(event: KeyEvent): Boolean {
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) deferHomePress()
            KeyEvent.ACTION_UP -> {
                val tapped = homeDeferred
                releaseHomePress()
                if (tapped) _homeEvents.trySend(HomePress.TAP)
            }
        }
        return true
    }

    override fun setRawKeyEventListener(listener: ((KeyEvent) -> Boolean)?) {
        installRawKeyListener(listener, passDeclined = false)
    }

    override fun setRawKeyEventFilter(filter: ((KeyEvent) -> Boolean)?) {
        installRawKeyListener(filter, passDeclined = true)
    }

    private fun installRawKeyListener(listener: ((KeyEvent) -> Boolean)?, passDeclined: Boolean) {
        rawKeyEventListener = listener
        rawKeyDeclinesPassThrough = passDeclined && listener != null
        if (listener != null) {
            selectHoldJob?.cancel()
            selectModifier.reset()
            releaseBackPress()
            releaseHomePress()
            claimedShortcutKey = null
        }
    }

    override fun setRawMotionEventListener(listener: ((MotionEvent) -> Boolean)?) {
        rawMotionEventListener = listener
        if (listener != null) resetStickMotion()
    }

    private var confirmDownTime = 0L
    private var confirmFired = false
    private var confirmDeferred = false
    private var confirmSource = ConfirmSource.GAMEPAD
    private var confirmDeferJob: Job? = null
    private var selectHoldJob: Job? = null
    private var faceHeld: GamepadEvent? = null
    private var faceHoldFired = false
    private var faceHoldJob: Job? = null
    private var backPressClaimed = false
    private var backDeferred = false
    private var backDeferJob: Job? = null
    private var homeDeferred = false
    private var homeDeferJob: Job? = null
    private val longPressThresholdMs = LONG_PRESS_THRESHOLD_MS

    private val padDirections = mutableMapOf<Int, AxisDirectionTracker>()
    private var heldDeviceId: Int? = null
    private var heldDirection: GamepadEvent? = null
    private var directionRepeatJob: Job? = null
    private val directionRepeatDelayMs = 400L
    private val directionRepeatIntervalMs = 150L

    /**
     * Left-stick sample to directional event conversion once a raw motion listener declines it.
     * [deliver] gets a direction entered with isRepeat false, then the held direction per repeat
     * tick with isRepeat true until neutral. The result is true while the stick holds a direction,
     * so a hat sample with the stick at rest reaches the platform's DPAD key synthesis.
     */
    fun processStickMotion(
        event: MotionEvent,
        steerRightStick: Boolean,
        deliver: (GamepadEvent, Boolean) -> Unit
    ): Boolean {
        if (releaseIfRemoved(event.deviceId)) return true
        observeInput(event)
        if (!event.isFromSource(InputDevice.SOURCE_CLASS_JOYSTICK)) return false
        if (handleMotionEvent(event)) {
            resetStickMotion()
            return true
        }
        if (steerRightStick) processRightStickMotion(event) else releaseRightStick()

        val deviceId = event.deviceId
        val stick = padDirections.getOrPut(deviceId) { AxisDirectionTracker() }
        val stickEdge = stick.update(
            event.getAxisValue(MotionEvent.AXIS_X),
            event.getAxisValue(MotionEvent.AXIS_Y)
        )
        val direction = stick.direction
        if (direction == null) padDirections.remove(deviceId)
        val ownerId = heldDeviceId
        if (direction == null && ownerId != null && ownerId != deviceId) return false

        heldDeviceId = if (direction == null) null else deviceId
        updateDirectionRepeat(direction, deliver)

        stickEdge?.let { deliver(it, false) }
        return direction != null
    }

    fun resetStickMotion() {
        padDirections.clear()
        heldDeviceId = null
        heldDirection = null
        directionRepeatJob?.cancel()
        directionRepeatJob = null
        releaseRightStick()
    }

    /**
     * Releases the stick directions and repeats [deviceId] still holds when it was removed or the
     * pad daemon has grabbed it; neither sends a neutral sample. True when its input is to be
     * swallowed.
     */
    fun releaseIfRemoved(deviceId: Int?): Boolean {
        if (deviceId == null) return false
        if (!controllerTracker.wasRemoved(deviceId) && !isMutedByPadDaemon(deviceId)) return false
        padDirections.remove(deviceId)
        if (heldDeviceId == deviceId) {
            heldDeviceId = null
            heldDirection = null
            directionRepeatJob?.cancel()
            directionRepeatJob = null
        }
        if (rightStickDeviceId == deviceId) releaseRightStick()
        return true
    }

    private fun isMutedByPadDaemon(deviceId: Int): Boolean {
        val muted = MutedPadDevices.devices.value
        if (muted.isEmpty()) return false
        return InputDevice.getDevice(deviceId)?.isMutedByPadDriver(muted) == true
    }

    private fun updateDirectionRepeat(direction: GamepadEvent?, deliver: (GamepadEvent, Boolean) -> Unit) {
        if (direction == heldDirection) return
        heldDirection = direction
        directionRepeatJob?.cancel()
        directionRepeatJob = if (direction == null) {
            null
        } else {
            scope.launch {
                delay(directionRepeatDelayMs)
                while (isActive && !releaseIfRemoved(heldDeviceId)) {
                    deliver(direction, true)
                    delay(directionRepeatIntervalMs)
                }
            }
        }
    }

    private var rightStickDeviceId: Int? = null

    private val rightStick = RightStickStepper(scope) { event, isRepeat -> emitRightStick(event, isRepeat) }
    private val rightStickHorizontal = RightStickStepper(scope, ::rightStickHorizontalStepFor) { event, isRepeat ->
        emitRightStick(event, isRepeat)
    }

    private fun emitRightStick(event: GamepadEvent, isRepeat: Boolean) {
        if (isRepeat && releaseIfRemoved(rightStickDeviceId)) return
        emitWithDebounce(event, isRepeat)
    }

    private fun processRightStickMotion(event: MotionEvent) {
        if (event.source and InputDevice.SOURCE_JOYSTICK == 0) return
        rightStickDeviceId = event.deviceId
        rightStick.onAxis(event.getAxisValue(MotionEvent.AXIS_RZ))
        rightStickHorizontal.onAxis(event.getAxisValue(MotionEvent.AXIS_Z))
    }

    private fun releaseRightStick() {
        rightStickDeviceId = null
        rightStick.release()
        rightStickHorizontal.release()
    }

    fun handleMotionEvent(event: MotionEvent): Boolean {
        rawMotionEventListener?.let { listener ->
            return listener(event)
        }
        return false
    }

    /**
     * Confirm is deferred by the long-press threshold on a coroutine timer rather than decided on
     * release: controllers send repeated ACTION_DOWN and an unreliable ACTION_UP, so the timer
     * firing while the button is still held is what turns a Confirm into a LongConfirm. Back is
     * deferred the same way whenever the attached [UiShortcutGate] allows a long Back, and a hold
     * past the threshold opens the quick panel instead of going back.
     */
    fun handleKeyEvent(event: KeyEvent): Boolean {
        if (event.actionKey() != null) return false
        if (releaseIfRemoved(event.deviceId)) return true
        if (event.action == KeyEvent.ACTION_DOWN) {
            observeInput(event)
            com.nendo.argosy.util.Logger.verbose("GamepadInput") { "KeyEvent: keyCode=${event.keyCode}, scanCode=${event.scanCode}, device=${event.device?.name}, deviceId=${event.deviceId}, source=${event.source}" }
        }

        rawKeyEventListener?.let { listener ->
            val consumed = listener(event)
            if (consumed || !rawKeyDeclinesPassThrough) return consumed
        }

        if (claimShortcutKey(event)) return true
        if (HomeKeys.isHome(event)) return handleHomeKey(event)

        val gamepadEvent = mapKeyToEvent(event.keyCode, event.deviceId) ?: return false

        if (gamepadEvent == GamepadEvent.Back && handleBackPress(event)) return true

        if (gamepadEvent == GamepadEvent.Confirm && event.action == KeyEvent.ACTION_DOWN) {
            if (event.repeatCount == 0) {
                confirmDownTime = System.currentTimeMillis()
                confirmFired = false
                confirmDeferred = true
                val source = confirmSourceOf(event.keyCode)
                confirmSource = source
                confirmDeferJob?.cancel()
                confirmDeferJob = scope.launch {
                    delay(longPressThresholdMs)
                    if (confirmDeferred && !confirmFired) {
                        confirmFired = true
                        confirmDeferred = false
                        emitWithDebounce(GamepadEvent.LongConfirm, confirmSource = source)
                    }
                }
                return true
            } else if (confirmDeferred) {
                return true
            } else {
                return true
            }
        }
        if (gamepadEvent == GamepadEvent.Confirm && event.action == KeyEvent.ACTION_UP) {
            confirmDeferJob?.cancel()
            if (confirmDeferred && !confirmFired) {
                confirmFired = true
                confirmDeferred = false
                emitWithDebounce(GamepadEvent.Confirm, confirmSource = confirmSource)
            }
            return true
        }
        if (handleFaceHold(event, gamepadEvent)) return true

        val isRepeat = event.repeatCount > 0
        val holdArmed = gamepadEvent == GamepadEvent.Select &&
            event.action == KeyEvent.ACTION_DOWN &&
            !isRepeat &&
            com.nendo.argosy.ui.dualscreen.selectHoldSwapsRoles()
        if (gamepadEvent == GamepadEvent.Select) trackSelectHold(event.action, isRepeat, holdArmed)

        val emitted = selectModifier.filter(gamepadEvent, event.action, isRepeat, holdArmed) ?: return true
        if (event.action == KeyEvent.ACTION_UP) {
            emitWithDebounce(emitted)
            return true
        }

        val signature = InputSignature.of(event)
        emitWithDebounce(emitted, isRepeat, signature, pressedAtMs = event.eventTime)
        return true
    }

    private fun shortcutFor(keyCode: Int): UiShortcut? = when (keyCode) {
        openNavigationKey -> UiShortcut.OPEN_NAVIGATION
        openQuickPanelKey -> UiShortcut.OPEN_QUICK_PANEL
        else -> null
    }

    private fun claimShortcutKey(event: KeyEvent): Boolean {
        val shortcut = shortcutFor(event.keyCode) ?: return false
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> when {
                event.repeatCount > 0 -> claimedShortcutKey == event.keyCode
                shortcutGate?.hotkeysAllowed() != true -> false
                else -> {
                    claimedShortcutKey = event.keyCode
                    _shortcutEvents.trySend(shortcut)
                    true
                }
            }
            KeyEvent.ACTION_UP -> {
                if (claimedShortcutKey != event.keyCode) {
                    false
                } else {
                    claimedShortcutKey = null
                    true
                }
            }
            else -> false
        }
    }

    private fun handleBackPress(event: KeyEvent): Boolean = when (event.action) {
        KeyEvent.ACTION_DOWN -> when {
            event.repeatCount > 0 -> backPressClaimed
            shortcutGate?.longBackAllowed() != true -> {
                releaseBackPress()
                false
            }
            else -> {
                deferBackPress()
                true
            }
        }
        KeyEvent.ACTION_UP -> {
            if (!backPressClaimed) {
                false
            } else {
                val shortPress = backDeferred
                releaseBackPress()
                if (shortPress) emitWithDebounce(GamepadEvent.Back)
                true
            }
        }
        else -> backPressClaimed
    }

    private fun deferBackPress() {
        backDeferJob?.cancel()
        backPressClaimed = true
        backDeferred = true
        backDeferJob = scope.launch {
            kotlinx.coroutines.delay(longPressThresholdMs)
            if (!backDeferred) return@launch
            backDeferred = false
            if (shortcutGate?.longBackAllowed() == true) {
                _shortcutEvents.trySend(UiShortcut.OPEN_QUICK_PANEL)
            } else {
                emitWithDebounce(GamepadEvent.Back)
            }
        }
    }

    private fun releaseBackPress() {
        backDeferJob?.cancel()
        backDeferJob = null
        backPressClaimed = false
        backDeferred = false
    }

    private fun deferHomePress() {
        homeDeferJob?.cancel()
        homeDeferred = true
        homeDeferJob = scope.launch {
            delay(SystemHotkeyDetector.GUIDE_HOLD_MS)
            if (!homeDeferred) return@launch
            homeDeferred = false
            _homeEvents.trySend(HomePress.HOLD)
        }
    }

    private fun releaseHomePress() {
        homeDeferJob?.cancel()
        homeDeferJob = null
        homeDeferred = false
    }

    private fun handleFaceHold(event: KeyEvent, gamepadEvent: GamepadEvent): Boolean {
        val longEvent = when (gamepadEvent) {
            GamepadEvent.SecondaryAction -> GamepadEvent.LongSecondaryAction
            GamepadEvent.ContextMenu -> GamepadEvent.LongContextMenu
            GamepadEvent.Back -> GamepadEvent.LongBack
            else -> return false
        }
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> when {
                event.repeatCount > 0 -> faceHeld == gamepadEvent
                shortcutGate?.faceHoldArmed(gamepadEvent) != true -> false
                else -> {
                    faceHoldJob?.cancel()
                    faceHeld = gamepadEvent
                    faceHoldFired = false
                    faceHoldJob = scope.launch {
                        delay(longPressThresholdMs)
                        if (faceHeld == gamepadEvent && !faceHoldFired) {
                            faceHoldFired = true
                            emitWithDebounce(longEvent)
                        }
                    }
                    true
                }
            }
            KeyEvent.ACTION_UP -> {
                if (faceHeld != gamepadEvent) {
                    false
                } else {
                    faceHoldJob?.cancel()
                    val shortPress = !faceHoldFired
                    faceHeld = null
                    if (shortPress) emitWithDebounce(gamepadEvent)
                    true
                }
            }
            else -> faceHeld == gamepadEvent
        }
    }

    private fun trackSelectHold(action: Int, isRepeat: Boolean, holdArmed: Boolean) {
        if (action == KeyEvent.ACTION_UP) {
            selectHoldJob?.cancel()
            return
        }
        if (action != KeyEvent.ACTION_DOWN || isRepeat) return
        selectHoldJob?.cancel()
        if (!holdArmed) return
        selectHoldJob = scope.launch {
            kotlinx.coroutines.delay(longPressThresholdMs)
            if (selectModifier.claimHold()) emitWithDebounce(GamepadEvent.LongSelect)
        }
    }

    private fun emitWithDebounce(
        event: GamepadEvent,
        isRepeat: Boolean = false,
        signature: InputSignature? = null,
        confirmSource: ConfirmSource = ConfirmSource.GAMEPAD,
        pressedAtMs: Long = SystemClock.uptimeMillis()
    ) {
        if (System.currentTimeMillis() < inputBlockedUntil) return
        if (!pressSpacing.accept(event, isRepeat, pressedAtMs)) return
        _events.tryEmit(GamepadInput(event, isRepeat, signature, confirmSource))
    }

    override fun mapKeyToEvent(keyCode: Int, deviceId: Int): GamepadEvent? =
        profileForDevice(deviceId).gamepadEventFor(keyCode)

    private fun profileForDevice(deviceId: Int): ControllerProfile = controllerProfiles.forDevice(deviceId)
}

const val LONG_PRESS_THRESHOLD_MS = 500L

fun ControllerProfile.gamepadEventFor(keyCode: Int): GamepadEvent? =
    mapKeycodeToGamepadEvent(keyCode, swapAB, swapXY, swapStartSelect)

fun mapKeycodeToGamepadEvent(
    keyCode: Int,
    swapAB: Boolean = false,
    swapXY: Boolean = false,
    swapStartSelect: Boolean = false
): GamepadEvent? = when (keyCode) {
    KeyEvent.KEYCODE_DPAD_UP -> GamepadEvent.Up
    KeyEvent.KEYCODE_DPAD_DOWN -> GamepadEvent.Down
    KeyEvent.KEYCODE_DPAD_LEFT -> GamepadEvent.Left
    KeyEvent.KEYCODE_DPAD_RIGHT -> GamepadEvent.Right

    KeyEvent.KEYCODE_BUTTON_A -> if (swapAB) GamepadEvent.Back else GamepadEvent.Confirm
    KeyEvent.KEYCODE_ENTER,
    KeyEvent.KEYCODE_DPAD_CENTER -> GamepadEvent.Confirm

    KeyEvent.KEYCODE_BUTTON_B -> if (swapAB) GamepadEvent.Confirm else GamepadEvent.Back
    KeyEvent.KEYCODE_ESCAPE,
    KeyEvent.KEYCODE_BACK -> GamepadEvent.Back

    KeyEvent.KEYCODE_BUTTON_X -> if (swapXY) GamepadEvent.SecondaryAction else GamepadEvent.ContextMenu
    KeyEvent.KEYCODE_BUTTON_Y -> if (swapXY) GamepadEvent.ContextMenu else GamepadEvent.SecondaryAction

    KeyEvent.KEYCODE_BUTTON_L1 -> GamepadEvent.PrevSection
    KeyEvent.KEYCODE_BUTTON_R1 -> GamepadEvent.NextSection

    KeyEvent.KEYCODE_BUTTON_L2 -> GamepadEvent.PrevTrigger
    KeyEvent.KEYCODE_BUTTON_R2 -> GamepadEvent.NextTrigger

    KeyEvent.KEYCODE_BUTTON_START -> if (swapStartSelect) GamepadEvent.Select else GamepadEvent.Menu
    KeyEvent.KEYCODE_BUTTON_SELECT -> if (swapStartSelect) GamepadEvent.Menu else GamepadEvent.Select

    KeyEvent.KEYCODE_BUTTON_THUMBL -> GamepadEvent.LeftStickClick
    KeyEvent.KEYCODE_BUTTON_THUMBR -> GamepadEvent.RightStickClick
    KeyEvent.KEYCODE_HOME,
    KeyEvent.KEYCODE_BUTTON_MODE -> GamepadEvent.Home

    else -> null
}

fun gamepadEventToKeyCode(event: GamepadEvent): Int? = when (event) {
    GamepadEvent.Up -> KeyEvent.KEYCODE_DPAD_UP
    GamepadEvent.Down -> KeyEvent.KEYCODE_DPAD_DOWN
    GamepadEvent.Left -> KeyEvent.KEYCODE_DPAD_LEFT
    GamepadEvent.Right -> KeyEvent.KEYCODE_DPAD_RIGHT
    else -> null
}
