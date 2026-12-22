package com.nendo.argosy.libretro

import android.view.InputDevice
import android.view.KeyEvent
import com.nendo.argosy.core.input.controllerIdOf
import com.nendo.argosy.data.repository.MappedKeys
import com.swordfish.libretrodroid.KeyMapper

class ControllerKeyMapper : KeyMapper {
    private var controllerMappings: Map<String, Map<Int, Int>> = emptyMap()

    fun setMappings(mappings: Map<String, Map<Int, Int>>) {
        controllerMappings = mappings
    }

    fun setMappingForController(controllerId: String, mapping: Map<Int, Int>) {
        controllerMappings = controllerMappings + (controllerId to mapping)
    }

    fun clearMappings() {
        controllerMappings = emptyMap()
    }

    override fun mapKey(device: InputDevice, keyCode: Int): Int {
        val mapping = controllerMappings[controllerIdOf(device)]

        if (mapping != null) {
            val targetRetroButton = mapping[keyCode]
            if (targetRetroButton != null) {
                return retroButtonToAndroidKeyCode(targetRetroButton)
            }
        }

        return defaultSwap(keyCode)
    }

    private fun defaultSwap(keyCode: Int): Int {
        return when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BUTTON_A
            KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_BUTTON_B
            KeyEvent.KEYCODE_BUTTON_X -> KeyEvent.KEYCODE_BUTTON_Y
            KeyEvent.KEYCODE_BUTTON_Y -> KeyEvent.KEYCODE_BUTTON_X
            else -> keyCode
        }
    }

    companion object {
        fun retroButtonToAndroidKeyCode(retroButton: Int): Int = MappedKeys.keyCodeOf(retroButton)
    }
}
