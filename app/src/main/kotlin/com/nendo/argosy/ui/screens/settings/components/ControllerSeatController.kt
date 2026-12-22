package com.nendo.argosy.ui.screens.settings.components

import android.view.InputDevice
import com.nendo.argosy.core.input.ControllerDetector
import com.nendo.argosy.core.input.GrabbedPad
import com.nendo.argosy.core.input.heldDeviceOf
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

data class SeatHolder(
    val controllerId: String,
    val name: String?,
    val deviceId: Int? = null,
    val builtIn: Boolean = false
)

/**
 * The seat screen's seats. [unplugged] holds seated pads that have left and keep their seat until
 * [UNPLUG_GRACE_MS] passes. [focus] is the seat a remote or D-pad points at, [READY_FOCUS] for
 * the ready line, or null before the D-pad is used.
 */
data class ControllerSeatState(
    val seats: List<SeatHolder?> = List(ControllerSeating.PORT_COUNT) { null },
    val unplugged: Set<String> = emptySet(),
    val focus: Int? = null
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
            SeatHolder(pad.controllerId, pad.name, deviceIdOf(pad.descriptor), pad.isBuiltIn)
        }
    }

fun claimSeat(seats: List<SeatHolder?>, holder: SeatHolder): List<SeatHolder?> {
    if (seats.any { it?.controllerId == holder.controllerId }) return seats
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
    private val onSeatsChanged: suspend () -> Unit = {}
) {
    private val _state = MutableStateFlow(ControllerSeatState())
    val state: StateFlow<ControllerSeatState> = _state.asStateFlow()
    private val writes = Mutex()
    private val heldShoulders = mutableMapOf<String, Set<GamepadEvent>>()
    private var replacesSavedOrder = false
    private var openedFresh = false
    private var connected: Set<String> = emptySet()
    private var presence: Job? = null
    private val unplugTimers = mutableMapOf<String, Job>()

    /**
     * Opens the seat screen. With [keeping], the screen starts with those seats taken and later
     * changes edit the saved order; without it, the first claim replaces the saved order.
     */
    fun open(keeping: List<SeatHolder?>? = null) {
        close()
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
        heldShoulders.clear()
    }

    /**
     * Takes the pads connected now. A seated pad missing from [controllerIds] is marked unplugged
     * and loses its seat after [UNPLUG_GRACE_MS] unless it returns first.
     */
    fun onPadsPresent(controllerIds: Set<String>) {
        connected = controllerIds
        val away = _state.value.seats.mapNotNullTo(mutableSetOf()) { holder ->
            holder?.controllerId?.takeIf { it !in controllerIds }
        }
        (unplugTimers.keys - away).forEach { unplugTimers.remove(it)?.cancel() }
        (away - unplugTimers.keys).forEach { id ->
            unplugTimers[id] = scope.launch {
                delay(UNPLUG_GRACE_MS)
                unplugTimers.remove(id)
                release(id)
            }
        }
        _state.update { it.copy(unplugged = away) }
    }

    fun onPadKey(event: GamepadEvent?, isDown: Boolean, pad: InputDevice?): SeatKeyOutcome =
        onPadKey(
            event,
            isDown,
            pad?.let {
                SeatHolder(seatedControllerIdOf(it), heldDeviceOf(it).name, it.id, ControllerDetector.isBuiltInPad(it))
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
        _state.update { it.copy(seats = after) }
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
        _state.update { state ->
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
        _state.value = ControllerSeatState()
        val roster = rosterNow()
        scope.launch {
            writes.withLock {
                repository.clearControllerOrder()
                repository.setSeatRoster(roster)
                onSeatsChanged()
            }
        }
    }

    private fun rosterNow(): Set<String> =
        connected + _state.value.seats.mapNotNull { holder ->
            holder?.controllerId?.takeIf { it !in _state.value.unplugged }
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
