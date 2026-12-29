package com.nendo.argosy.ui.screens.settings.components

import android.view.InputDevice
import android.view.KeyEvent
import com.nendo.argosy.core.input.ControllerDetector
import com.nendo.argosy.core.input.GrabbedPad
import com.nendo.argosy.core.input.heldDeviceOf
import com.nendo.argosy.core.input.pads.JoyConButtons
import com.nendo.argosy.core.input.pads.JoyConIds
import com.nendo.argosy.core.input.pads.JoyCons
import com.nendo.argosy.core.input.pads.SeatScreens
import com.nendo.argosy.core.input.physicalDeviceOf
import com.nendo.argosy.core.input.seatedControllerIdOf
import com.nendo.argosy.data.repository.InputConfigRepository
import com.nendo.argosy.libretro.ControllerSeating
import com.nendo.argosy.ui.input.GamepadEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A seated controller. [otherHalfDeviceId] is the right half of a Joy-Con pair, whose left half is
 * [deviceId].
 */
data class SeatHolder(
    val controllerId: String,
    val name: String?,
    val deviceId: Int? = null,
    val builtIn: Boolean = false,
    val otherHalfDeviceId: Int? = null
)

/**
 * The seat screen's seats. [unplugged] holds seated pads that have left and keep their seat until
 * [UNPLUG_GRACE_MS] passes. [focus] is the seat a remote or D-pad points at, [READY_FOCUS] for
 * the ready line, or null before the D-pad is used. [looseJoyCons] are the halves without a seat.
 */
data class ControllerSeatState(
    val seats: List<SeatHolder?> = List(ControllerSeating.PORT_COUNT) { null },
    val unplugged: Set<String> = emptySet(),
    val focus: Int? = null,
    val looseJoyCons: LooseJoyCons = LooseJoyCons()
)

const val UNPLUG_GRACE_MS = 10_000L
const val READY_FOCUS = ControllerSeating.PORT_COUNT

enum class SeatKeyOutcome { NONE, CLAIMED, RELEASED, CLEARED, READY, CLOSE, MOVED }

/**
 * The seats the daemon's pads hold now, indexed by port, for reopening the seat screen after a
 * seated pad left.
 */
fun seatsHeldBy(
    pads: List<GrabbedPad>,
    deviceIdOf: (descriptor: String) -> Int? = { physicalDeviceOf(it)?.id }
): List<SeatHolder?> =
    List(ControllerSeating.PORT_COUNT) { port ->
        pads.firstOrNull { it.player == port + 1 }?.let { pad ->
            val deviceIds = JoyConIds.descriptorsOf(pad.descriptor).map(deviceIdOf)
            SeatHolder(pad.controllerId, pad.name, deviceIds.first(), pad.isBuiltIn, deviceIds.getOrNull(1))
        }
    }

fun claimSeat(seats: List<SeatHolder?>, holder: SeatHolder): List<SeatHolder?> {
    if (seats.any { it != null && JoyConIds.sharesPad(it.controllerId, holder.controllerId) }) return seats
    val open = seats.indexOfFirst { it == null }
    if (open < 0) return seats
    return seats.toMutableList().also { it[open] = holder }
}

/**
 * Switch-style seating: a controller takes the next open seat with L and R held together, or
 * with A, and a connected controller nobody seats stays out of play. A on a seated controller
 * finishes. Each change is written to the saved controller order, with the pads connected at the
 * time as the seat roster. A seated pad that leaves keeps its seat for [UNPLUG_GRACE_MS]. The
 * D-pad moves [ControllerSeatState.focus]; A from a source that is not a controller, such as a TV
 * remote, frees the focused seat when it is taken and finishes otherwise.
 */
class ControllerSeatController(
    private val repository: InputConfigRepository,
    private val scope: CoroutineScope,
    private val halvesAmong: (Set<String>) -> Set<String> = JoyCons::halvesAmong,
    private val onSeatsChanged: suspend () -> Unit = {}
) {
    private val _state = MutableStateFlow(ControllerSeatState())
    val state: StateFlow<ControllerSeatState> = _state.asStateFlow()
    private val writes = Mutex()
    private val heldShoulders = mutableMapOf<String, Set<GamepadEvent>>()
    private var replacesSavedOrder = false
    private var openedFresh = false
    private var connected: Set<String> = emptySet()
    private var connectedHalves: Set<String> = emptySet()
    private val joyConChords = JoyConSeatChords()
    private var presence: Job? = null
    private val unplugTimers = mutableMapOf<String, Job>()

    /**
     * Opens the seat screen. With [keeping], the screen starts with those seats taken and later
     * changes edit the saved order; without it, the first claim replaces the saved order.
     */
    fun open(keeping: List<SeatHolder?>? = null) {
        close()
        SeatScreens.onOpened(this)
        replacesSavedOrder = keeping == null
        openedFresh = keeping == null
        _state.value = keeping
            ?.let { seats -> ControllerSeatState(seats = List(ControllerSeating.PORT_COUNT) { seats.getOrNull(it) }) }
            ?: ControllerSeatState()
        presence = scope.launch {
            repository.observeSeatPads().collect { pads -> onPadsPresent(pads.mapTo(mutableSetOf()) { it.controllerId }) }
        }
    }

    /**
     * Whether Back may close the screen. A screen opened to replace the seats always may; one
     * opened over seats already taken may only while a seated controller is still connected.
     */
    fun canClose(): Boolean = openedFresh || _state.value.let { state ->
        state.seats.any { it != null && it.controllerId !in state.unplugged }
    }

    fun close() {
        presence?.cancel()
        presence = null
        unplugTimers.values.forEach { it.cancel() }
        unplugTimers.clear()
        onShown(false)
    }

    /**
     * Whether the screen is in front of the player. Behind another app it stops counting as open
     * and forgets held buttons, and keeps its seats.
     */
    fun onShown(shown: Boolean) {
        if (shown && presence != null) {
            SeatScreens.onOpened(this)
            return
        }
        heldShoulders.clear()
        joyConChords.clear()
        SeatScreens.onClosed(this)
    }

    /**
     * Takes the pads connected now. A seated pad missing from [controllerIds] is marked unplugged
     * and loses its seat after [UNPLUG_GRACE_MS] unless it returns first. A Joy-Con pair is missing
     * once either half is.
     */
    fun onPadsPresent(controllerIds: Set<String>) {
        connected = JoyConIds.padsOf(controllerIds)
        connectedHalves = halvesAmong(connected)
        joyConChords.onLeft(connected)
        val away = _state.value.seats.mapNotNullTo(mutableSetOf()) { holder ->
            holder?.controllerId?.takeIf { !connected.containsAll(JoyConIds.padsOf(it)) }
        }
        (unplugTimers.keys - away).forEach { unplugTimers.remove(it)?.cancel() }
        (away - unplugTimers.keys).forEach { id ->
            unplugTimers[id] = scope.launch {
                delay(UNPLUG_GRACE_MS)
                unplugTimers.remove(id)
                release(id)
            }
        }
        updateState { it.copy(unplugged = away) }
    }

    private fun updateState(change: (ControllerSeatState) -> ControllerSeatState) = _state.update { before ->
        val after = change(before)
        val seated = JoyConIds.padsOf(after.seats.mapNotNull { it?.controllerId })
        val loose = (connectedHalves - seated).mapNotNullTo(mutableSetOf(), JoyConIds::sideOf)
        after.copy(looseJoyCons = LooseJoyCons(loose, nothingElse = connected.isNotEmpty() && connected == connectedHalves))
    }

    /**
     * Applies one key transition of a Joy-Con half. [eventFor] reads a keycode the way the player
     * set up that half. A half without a seat takes one with its chords, never with A.
     */
    fun onJoyConKey(key: JoyConKey, isDown: Boolean, eventFor: (keyCode: Int) -> GamepadEvent?): SeatKeyOutcome {
        val id = key.half.controllerId
        val asked = joyConChords.onKey(key, isDown) { half -> holderOf(half) == null }
        if (asked != null) return claim(asked)
        val holder = holderOf(id)
        if (holder == null && key.seats) return SeatKeyOutcome.NONE
        val isTurned = if (holder == null) key.onlyPad else holder.controllerId == id
        val keyCode = JoyConButtons.keyCodeFor(key.half.side, key.scanCode, isTurned)
        if (keyCode == KeyEvent.KEYCODE_UNKNOWN) return SeatKeyOutcome.NONE
        val event = eventFor(keyCode)
        if (holder == null && event == GamepadEvent.Confirm) return SeatKeyOutcome.NONE
        return onPadKey(event, isDown, holder ?: SeatHolder(id, key.name, key.half.deviceId))
    }

    private fun holderOf(controllerId: String): SeatHolder? =
        _state.value.seats.firstOrNull { it != null && JoyConIds.sharesPad(it.controllerId, controllerId) }

    fun onPadKey(event: GamepadEvent?, isDown: Boolean, pad: InputDevice?): SeatKeyOutcome =
        onPadKey(
            event,
            isDown,
            pad?.let {
                SeatHolder(seatedControllerIdOf(it), JoyCons.nameOf(heldDeviceOf(it)), it.id, ControllerDetector.isBuiltInPad(it))
            }
        )

    /**
     * Applies one key transition from the seat screen, from [pad] or from a source that is not a
     * controller when null.
     */
    fun onPadKey(event: GamepadEvent?, isDown: Boolean, pad: SeatHolder?): SeatKeyOutcome {
        if (event == GamepadEvent.PrevSection || event == GamepadEvent.NextSection) {
            return pad?.let { trackShoulder(it, event, isDown) } ?: SeatKeyOutcome.NONE
        }
        if (!isDown) return SeatKeyOutcome.NONE
        return when (event) {
            GamepadEvent.Left -> moveFocus(-1)
            GamepadEvent.Right -> moveFocus(1)
            GamepadEvent.Up -> if ((_state.value.focus ?: READY_FOCUS) == READY_FOCUS) focusOn(0) else SeatKeyOutcome.NONE
            GamepadEvent.Down -> if (_state.value.focus != READY_FOCUS) focusOn(READY_FOCUS) else SeatKeyOutcome.NONE
            GamepadEvent.Back -> if (pad != null && isSeated(pad.controllerId)) {
                release(pad.controllerId)
                SeatKeyOutcome.RELEASED
            } else if (canClose()) {
                SeatKeyOutcome.CLOSE
            } else {
                SeatKeyOutcome.NONE
            }
            GamepadEvent.SecondaryAction -> {
                clearAll()
                SeatKeyOutcome.CLEARED
            }
            GamepadEvent.Confirm -> when {
                pad == null && focusedSeat() != null -> {
                    focusedSeat()?.let(::releaseSeat)
                    SeatKeyOutcome.RELEASED
                }
                pad == null || isSeated(pad.controllerId) -> {
                    writeRoster()
                    SeatKeyOutcome.READY
                }
                else -> claim(pad)
            }
            else -> SeatKeyOutcome.NONE
        }
    }

    private fun trackShoulder(pad: SeatHolder, shoulder: GamepadEvent, isDown: Boolean): SeatKeyOutcome {
        val held = heldShoulders[pad.controllerId].orEmpty()
        val now = if (isDown) held + shoulder else held - shoulder
        heldShoulders[pad.controllerId] = now
        val chord = isDown && GamepadEvent.PrevSection in now && GamepadEvent.NextSection in now
        return if (chord) claim(pad) else SeatKeyOutcome.NONE
    }

    private fun moveFocus(delta: Int): SeatKeyOutcome =
        focusOn(((_state.value.focus ?: READY_FOCUS) + delta).mod(READY_FOCUS + 1))

    private fun focusOn(focus: Int): SeatKeyOutcome {
        _state.update { it.copy(focus = focus) }
        return SeatKeyOutcome.MOVED
    }

    private fun focusedSeat(): Int? = _state.value.let { state ->
        state.focus?.takeIf { state.seats.getOrNull(it) != null }
    }

    private fun isSeated(controllerId: String): Boolean =
        _state.value.seats.any { it?.controllerId == controllerId }

    private fun claim(pad: SeatHolder): SeatKeyOutcome {
        val before = _state.value.seats
        val after = claimSeat(before, pad)
        if (after == before) return SeatKeyOutcome.NONE
        updateState { it.copy(seats = after) }
        persist(pad.controllerId, pad.name ?: pad.controllerId, after.indexOfFirst { it?.controllerId == pad.controllerId })
        return SeatKeyOutcome.CLAIMED
    }

    private fun release(controllerId: String) {
        val port = _state.value.seats.indexOfFirst { it?.controllerId == controllerId }
        if (port >= 0) releaseSeat(port)
    }

    fun releaseSeat(port: Int) {
        val holder = _state.value.seats.getOrNull(port) ?: return
        unplugTimers.remove(holder.controllerId)?.cancel()
        updateState { state ->
            state.copy(
                seats = state.seats.toMutableList().also { it[port] = null },
                unplugged = state.unplugged - holder.controllerId
            )
        }
        persist(holder.controllerId, holder.name ?: holder.controllerId, null)
    }

    fun clearAll() {
        replacesSavedOrder = false
        unplugTimers.values.forEach { it.cancel() }
        unplugTimers.clear()
        updateState { ControllerSeatState() }
        val roster = rosterNow()
        scope.launch {
            writes.withLock {
                repository.clearControllerOrder()
                repository.setSeatRoster(roster)
                onSeatsChanged()
            }
        }
    }

    private fun rosterNow(): Set<String> {
        val seated = _state.value.seats.mapNotNull { holder ->
            holder?.controllerId?.takeIf { it !in _state.value.unplugged }
        }
        return JoyConIds.asSeated(connected, seated)
    }

    private fun writeRoster() {
        val roster = rosterNow()
        scope.launch { writes.withLock { repository.setSeatRoster(roster) } }
    }

    private fun persist(controllerId: String, name: String, port: Int?) {
        val clearFirst = replacesSavedOrder
        replacesSavedOrder = false
        val roster = rosterNow()
        scope.launch {
            writes.withLock {
                if (clearFirst) repository.clearControllerOrder()
                repository.seatController(controllerId, name, port)
                repository.setSeatRoster(roster)
                onSeatsChanged()
            }
        }
    }
}
