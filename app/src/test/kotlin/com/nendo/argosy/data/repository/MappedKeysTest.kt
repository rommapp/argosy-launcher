package com.nendo.argosy.data.repository

import android.view.KeyEvent
import android.view.MotionEvent
import com.nendo.argosy.libretro.ControllerInputMapper
import org.junit.Assert.assertEquals
import org.junit.Test

class MappedKeysTest {

    private val swapped = mapOf<InputSource, Int>(
        InputSource.Button(KeyEvent.KEYCODE_BUTTON_A) to RetroButton.B,
        InputSource.Button(KeyEvent.KEYCODE_BUTTON_B) to RetroButton.A
    )

    @Test
    fun `a bound key resolves to its retro button's keycode`() {
        assertEquals(KeyEvent.KEYCODE_BUTTON_B, MappedKeys.resolve(swapped, KeyEvent.KEYCODE_BUTTON_A))
    }

    @Test
    fun `no mapping or an empty one keeps the raw keycode`() {
        assertEquals(KeyEvent.KEYCODE_BUTTON_X, MappedKeys.resolve(null, KeyEvent.KEYCODE_BUTTON_X))
        assertEquals(KeyEvent.KEYCODE_BUTTON_X, MappedKeys.resolve(emptyMap(), KeyEvent.KEYCODE_BUTTON_X))
    }

    @Test
    fun `an unbound bindable key reaches nothing and an unbindable key keeps its code`() {
        assertEquals(KeyEvent.KEYCODE_UNKNOWN, MappedKeys.resolve(swapped, KeyEvent.KEYCODE_BUTTON_X))
        assertEquals(KeyEvent.KEYCODE_VOLUME_UP, MappedKeys.resolve(swapped, KeyEvent.KEYCODE_VOLUME_UP))
    }

    @Test
    fun `a six-button C reaches the button the platform labels C, mapped or not`() {
        assertEquals(KeyEvent.KEYCODE_BUTTON_A, MappedKeys.resolve(null, KeyEvent.KEYCODE_BUTTON_C, "genesis"))
        assertEquals(KeyEvent.KEYCODE_BUTTON_A, MappedKeys.resolve(swapped, KeyEvent.KEYCODE_BUTTON_C, "genesis"))
    }

    @Test
    fun `the built-in core mapper resolves through the same function`() {
        listOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_C).forEach { keyCode ->
            assertEquals(
                MappedKeys.resolve(swapped, keyCode, "saturn"),
                ControllerInputMapper.resolveMappedKey(swapped, keyCode, "saturn")
            )
        }
        assertEquals(MappedKeys.keyCodeOf(RetroButton.R2), ControllerInputMapper.retroButtonToAndroidKeyCode(RetroButton.R2))
    }

    @Test
    fun `retro d-pad buttons map to d-pad keycodes and an unknown button to nothing`() {
        assertEquals(KeyEvent.KEYCODE_DPAD_LEFT, MappedKeys.keyCodeOf(RetroButton.LEFT))
        assertEquals(KeyEvent.KEYCODE_UNKNOWN, MappedKeys.keyCodeOf(99))
    }

    @Test
    fun `analog bindings keep only analog directions`() {
        val stick = InputSource.AnalogDirection(MotionEvent.AXIS_X, positive = false)
        val mapping = swapped + (stick to RetroButton.LEFT)

        assertEquals(mapOf(stick to RetroButton.LEFT), MappedKeys.analogBindings(mapping))
    }
}
