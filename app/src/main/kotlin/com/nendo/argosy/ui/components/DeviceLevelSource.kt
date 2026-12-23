package com.nendo.argosy.ui.components

import com.nendo.argosy.hardware.BrightnessController
import com.nendo.argosy.hardware.DeviceScreens
import com.nendo.argosy.hardware.VolumeController
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val LEVEL_STEP = 0.05f
private const val VOLUME_ECHO_GUARD_MS = 250L
private const val BRIGHTNESS_ECHO_GUARD_MS = 750L
private const val SECOND_SCREEN_ECHO_GUARD_MS = 750L

enum class DeviceLevelTarget(val secondScreen: Boolean, val echoGuardMs: Long) {
    PRIMARY_BRIGHTNESS(secondScreen = false, echoGuardMs = BRIGHTNESS_ECHO_GUARD_MS),
    PRIMARY_VOLUME(secondScreen = false, echoGuardMs = VOLUME_ECHO_GUARD_MS),
    SECONDARY_BRIGHTNESS(secondScreen = true, echoGuardMs = SECOND_SCREEN_ECHO_GUARD_MS),
    SECONDARY_VOLUME(secondScreen = true, echoGuardMs = SECOND_SCREEN_ECHO_GUARD_MS);

    companion object {
        val PRIMARY: List<DeviceLevelTarget> = listOf(PRIMARY_BRIGHTNESS, PRIMARY_VOLUME)
    }
}

/**
 * The levels last read or set, and the numbers of the [screens] they belong to.
 */
data class DeviceLevels(
    val values: Map<DeviceLevelTarget, Float> = emptyMap(),
    val screens: DeviceScreens = DeviceScreens()
) {
    operator fun get(target: DeviceLevelTarget): Float? = values[target]

    fun withLevel(target: DeviceLevelTarget, value: Float?): DeviceLevels =
        copy(values = if (value == null) values - target else values + (target to value.coerceIn(0f, 1f)))
}

/**
 * Screen brightness and speaker levels for the quick panel and the in-game dashboard. Reads and
 * writes run on [dispatcher]; a read landing inside a target's echo window after an input keeps
 * the input. An unreadable second-screen level is absent; an unreadable primary level keeps the
 * last known value.
 */
class DeviceLevelSource(
    private val brightness: BrightnessController,
    private val volume: VolumeController,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val _levels = MutableStateFlow(DeviceLevels())
    val levels: StateFlow<DeviceLevels> = _levels.asStateFlow()

    private val inputAt = ConcurrentHashMap<DeviceLevelTarget, Long>()
    private val pending = DeviceLevelTarget.entries.associateWith { Channel<Float>(Channel.CONFLATED) }

    init {
        pending.forEach { (target, values) ->
            scope.launch(dispatcher) {
                for (value in values) apply(target, value)
            }
        }
    }

    fun refresh(targets: Collection<DeviceLevelTarget>) {
        scope.launch(dispatcher) {
            val read = targets.associateWith(::read)
            val screens = brightness.screens()
            val now = clock()
            _levels.update { current ->
                read.entries.fold(current.copy(screens = screens)) { levels, (target, value) ->
                    if (inEchoWindow(target, now)) levels else levels.withRead(target, value)
                }
            }
        }
    }

    /**
     * Shows [value] at once and queues it for the device; queued values for one target collapse to
     * the latest. A second-screen target that was never read is not written.
     */
    fun set(target: DeviceLevelTarget, value: Float) {
        if (target.secondScreen && _levels.value[target] == null) return
        val level = quantized(target, value)
        inputAt[target] = clock()
        _levels.update { it.withLevel(target, level) }
        pending.getValue(target).trySend(level)
    }

    /**
     * Moves [target] by [delta] steps; false when it is unread or already at the edge.
     */
    fun step(target: DeviceLevelTarget, delta: Int): Boolean {
        val current = _levels.value[target] ?: return false
        val steps = stepsOf(target)
        if (steps == null) {
            val next = (current + LEVEL_STEP * delta).coerceIn(0f, 1f)
            if (next == current) return false
            set(target, next)
            return true
        }
        if (steps <= 0) return false
        val index = (current * steps).roundToInt()
        val next = (index + delta).coerceIn(0, steps)
        if (next == index) return false
        set(target, next.toFloat() / steps)
        return true
    }

    private fun apply(target: DeviceLevelTarget, value: Float) {
        inputAt[target] = clock()
        val written = write(target, value)
        inputAt[target] = clock()
        if (written) return
        val stored = read(target)
        _levels.update { it.withRead(target, stored) }
    }

    private fun inEchoWindow(target: DeviceLevelTarget, now: Long): Boolean {
        val stamp = inputAt[target] ?: return false
        return now - stamp <= target.echoGuardMs
    }

    private fun DeviceLevels.withRead(target: DeviceLevelTarget, value: Float?): DeviceLevels =
        if (value == null && !target.secondScreen) this else withLevel(target, value)

    private fun quantized(target: DeviceLevelTarget, value: Float): Float {
        val coerced = value.coerceIn(0f, 1f)
        val steps = stepsOf(target) ?: return coerced
        if (steps <= 0) return 0f
        return (coerced * steps).roundToInt().toFloat() / steps
    }

    private fun stepsOf(target: DeviceLevelTarget): Int? = when (target) {
        DeviceLevelTarget.PRIMARY_VOLUME -> volume.maxVolume
        DeviceLevelTarget.SECONDARY_VOLUME -> VolumeController.SECONDARY_VOLUME_MAX
        DeviceLevelTarget.PRIMARY_BRIGHTNESS, DeviceLevelTarget.SECONDARY_BRIGHTNESS -> null
    }

    private fun read(target: DeviceLevelTarget): Float? = when (target) {
        DeviceLevelTarget.PRIMARY_BRIGHTNESS -> brightness.getBrightness().primary
        DeviceLevelTarget.PRIMARY_VOLUME -> volume.getVolume().primary
        DeviceLevelTarget.SECONDARY_BRIGHTNESS -> brightness.secondaryBrightness()
        DeviceLevelTarget.SECONDARY_VOLUME -> volume.secondaryVolume()
    }

    private fun write(target: DeviceLevelTarget, value: Float): Boolean = when (target) {
        DeviceLevelTarget.PRIMARY_BRIGHTNESS -> brightness.setPrimaryBrightness(value)
        DeviceLevelTarget.PRIMARY_VOLUME -> volume.setPrimaryVolume(value)
        DeviceLevelTarget.SECONDARY_BRIGHTNESS -> brightness.setSecondaryBrightness(value)
        DeviceLevelTarget.SECONDARY_VOLUME -> volume.setSecondaryVolume(value)
    }
}
