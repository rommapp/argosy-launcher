package com.nendo.argosy.libretro

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.nendo.argosy.core.input.VirtualPads
import com.nendo.argosy.core.input.controllerIdOf
import com.nendo.argosy.core.input.isArgosyVirtual
import com.nendo.argosy.data.repository.InputSource
import com.nendo.argosy.data.repository.MappedKeys
import com.swordfish.libretrodroid.KeyMapper

data class SyntheticKeyEvent(
    val keyCode: Int,
    val action: Int,
    val port: Int,
    val axis: Int
)

class ControllerInputMapper : KeyMapper {
    private var extendedMappings: Map<String, Map<InputSource, Int>> = emptyMap()
    private val activeAnalogDirections = mutableMapOf<String, MutableSet<InputSource.AnalogDirection>>()
    private var portResolver: ((InputDevice) -> Int)? = null
    var platformSlug: String? = null

    fun setPortResolver(resolver: (InputDevice) -> Int) {
        portResolver = resolver
    }

    fun setExtendedMappings(mappings: Map<String, Map<InputSource, Int>>) {
        extendedMappings = mappings
    }

    fun setExtendedMappingForController(controllerId: String, mapping: Map<InputSource, Int>) {
        extendedMappings = extendedMappings + (controllerId to mapping)
    }

    fun clearMappings() {
        extendedMappings = emptyMap()
        activeAnalogDirections.clear()
    }

    override fun mapKey(device: InputDevice, keyCode: Int): Int =
        resolveMappedKey(mappingFor(device), keyCode, platformSlug)

    private fun mappingFor(device: InputDevice): Map<InputSource, Int>? {
        if (VirtualPads.running && device.isArgosyVirtual()) return null
        val controllerId = controllerIdOf(device)
        extendedMappings[controllerId]?.let { return it }
        if (device.vendorId == 0 && device.productId == 0) return null
        val model = "${device.vendorId}:${device.productId}:"
        return extendedMappings.entries.firstOrNull { it.key.startsWith(model) }?.value
    }

    fun processMotionEvent(event: MotionEvent): List<SyntheticKeyEvent> {
        val device = event.device ?: return emptyList()
        val controllerId = controllerIdOf(device)
        val mapping = mappingFor(device) ?: return emptyList()

        val port = portResolver?.invoke(device) ?: 0
        val results = mutableListOf<SyntheticKeyEvent>()

        val analogMappings = mapping.entries
            .filter { it.key is InputSource.AnalogDirection }
            .associate { (it.key as InputSource.AnalogDirection) to it.value }

        if (analogMappings.isEmpty()) return emptyList()

        val currentActive = activeAnalogDirections.getOrPut(controllerId) { mutableSetOf() }
        val newActive = mutableSetOf<InputSource.AnalogDirection>()

        for ((analogDir, retroButton) in analogMappings) {
            val axisValue = event.getAxisValue(analogDir.axis)
            val isPressed = if (analogDir.positive) {
                axisValue > InputSource.ANALOG_THRESHOLD
            } else {
                axisValue < -InputSource.ANALOG_THRESHOLD
            }

            if (isPressed) {
                newActive.add(analogDir)
                if (analogDir !in currentActive) {
                    val keyCode = retroButtonToAndroidKeyCode(retroButton)
                    results.add(SyntheticKeyEvent(keyCode, KeyEvent.ACTION_DOWN, port, analogDir.axis))
                }
            }
        }

        for (analogDir in currentActive) {
            if (analogDir !in newActive) {
                val retroButton = analogMappings[analogDir] ?: continue
                val keyCode = retroButtonToAndroidKeyCode(retroButton)
                results.add(SyntheticKeyEvent(keyCode, KeyEvent.ACTION_UP, port, analogDir.axis))
            }
        }

        activeAnalogDirections[controllerId] = newActive

        return results
    }

    fun hasAnalogMappingForAxis(device: InputDevice, axis: Int): Boolean {
        val mapping = mappingFor(device) ?: return false
        return mapping.keys.any { it is InputSource.AnalogDirection && it.axis == axis }
    }

    /**
     * The keycode a game receives from the trigger on [axis], or [KeyEvent.KEYCODE_UNKNOWN] when the
     * player left it unbound. [triggerKeyCode] is the button that trigger presses.
     */
    fun keyForTriggerAxis(device: InputDevice, axis: Int, triggerKeyCode: Int): Int =
        mappingFor(device)?.get(InputSource.AnalogDirection(axis, positive = true))
            ?.let(::retroButtonToAndroidKeyCode)
            ?: mapKey(device, triggerKeyCode)

    /**
     * The retro button this device's resolved mapping sends [keyCode] to, or null when no mapping
     * was resolved or the key is unbound within it.
     */
    fun retroButtonFor(device: InputDevice, keyCode: Int): Int? =
        mappingFor(device)
            ?.takeIf { it.isNotEmpty() }
            ?.get(InputSource.Button(keyCode))

    fun getMappedButtonsForController(controllerId: String): Set<Int> {
        val mapping = extendedMappings[controllerId] ?: return emptySet()
        return mapping.entries
            .filter { it.key is InputSource.Button }
            .map { (it.key as InputSource.Button).keyCode }
            .toSet()
    }

    companion object {
        fun resolveMappedKey(mapping: Map<InputSource, Int>?, keyCode: Int, platformSlug: String? = null): Int =
            MappedKeys.resolve(mapping, keyCode, platformSlug)

        fun retroButtonToAndroidKeyCode(retroButton: Int): Int = MappedKeys.keyCodeOf(retroButton)
    }
}
