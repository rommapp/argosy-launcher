package com.nendo.argosy.ui.input

import android.view.KeyEvent
import com.nendo.argosy.core.input.pads.PadKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JoyConStickKeysTest {

    private val sent = mutableListOf<Triple<PadKey, Int, Int>>()

    private var connected = true

    private fun TestScope.keys() = JoyConStickKeys(backgroundScope, { connected }) { key: PadKey, action: Int, repeatCount: Int ->
        sent += Triple(key, action, repeatCount)
    }

    private fun down(deviceId: Int, keyCode: Int, repeatCount: Int = 0) =
        Triple(PadKey(deviceId, keyCode), KeyEvent.ACTION_DOWN, repeatCount)

    private fun up(deviceId: Int, keyCode: Int) = Triple(PadKey(deviceId, keyCode), KeyEvent.ACTION_UP, 0)

    @Test
    fun `a pushed stick presses a direction once and its return releases it`() = runTest {
        val keys = keys()

        keys.onStick(1, 0f, -0.9f)
        keys.onStick(1, 0f, -1f)
        keys.onStick(1, 0f, 0f)

        assertEquals(listOf(down(1, KeyEvent.KEYCODE_DPAD_UP), up(1, KeyEvent.KEYCODE_DPAD_UP)), sent)
    }

    @Test
    fun `a direction held by a half that disconnects is released and stops`() = runTest {
        val keys = keys()
        keys.onStick(1, 0f, 1f)
        advanceTimeBy(JoyConStickKeys.REPEAT_DELAY_MS + 1)
        runCurrent()

        connected = false
        advanceTimeBy(5_000)
        runCurrent()

        val down = KeyEvent.KEYCODE_DPAD_DOWN
        assertEquals(listOf(down(1, down), down(1, down, 1), up(1, down)), sent)
    }

    @Test
    fun `a held direction repeats until it is released`() = runTest {
        val keys = keys()

        keys.onStick(1, 1f, 0f)
        advanceTimeBy(JoyConStickKeys.REPEAT_DELAY_MS + JoyConStickKeys.REPEAT_INTERVAL_MS + 1)
        runCurrent()
        keys.onStick(1, 0f, 0f)
        advanceTimeBy(1_000)
        runCurrent()

        val right = KeyEvent.KEYCODE_DPAD_RIGHT
        assertEquals(listOf(down(1, right), down(1, right, 1), down(1, right, 2), up(1, right)), sent)
    }

    @Test
    fun `two players' sticks don't release each other`() = runTest {
        val keys = keys()

        keys.onStick(1, -1f, 0f)
        keys.onStick(2, 0f, 1f)
        keys.onStick(2, 0f, 0f)

        assertEquals(
            listOf(
                down(1, KeyEvent.KEYCODE_DPAD_LEFT),
                down(2, KeyEvent.KEYCODE_DPAD_DOWN),
                up(2, KeyEvent.KEYCODE_DPAD_DOWN)
            ),
            sent
        )
    }

    @Test
    fun `a direction held as the menu closed counts as new the next time`() = runTest {
        val keys = keys()

        keys.onStick(1, 0f, 1f)
        keys.clear()
        advanceTimeBy(1_000)
        runCurrent()
        keys.onStick(1, 0f, 1f)

        assertEquals(listOf(down(1, KeyEvent.KEYCODE_DPAD_DOWN), down(1, KeyEvent.KEYCODE_DPAD_DOWN)), sent)
    }
}
