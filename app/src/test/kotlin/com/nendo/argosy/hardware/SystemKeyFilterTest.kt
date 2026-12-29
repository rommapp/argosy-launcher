package com.nendo.argosy.hardware

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemKeyFilterTest {

    private var backFiltering = true
    private var backHoldScheduled: Runnable? = null
    private var backTaps = 0
    private var backHolds = 0
    private val hotkeyHolds = mutableListOf<Runnable>()
    private val performed = mutableListOf<SystemHotkeyAction>()

    private val filter = SystemKeyFilter(
        backGate = BackHoldGate(
            filtering = { backFiltering },
            scheduleHold = { backHoldScheduled = it },
            cancelHold = { if (backHoldScheduled === it) backHoldScheduled = null },
            onTap = { backTaps++ },
            onHold = { backHolds++ }
        ),
        newHotkeys = {
            SystemHotkeyDetector(
                config = {
                    SystemHotkeyConfig.resolve(
                        enabled = true,
                        customHome = null,
                        customBack = null,
                        swapAB = false,
                        swapStartSelect = false,
                        customScreenshot = listOf(KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1)
                    )
                },
                foreignAppInFront = { true },
                scheduleHold = { task, _ -> hotkeyHolds += task },
                cancelHold = { task -> hotkeyHolds.remove(task) },
                perform = { performed += it }
            )
        },
        playerOf = { deviceId ->
            when (deviceId) {
                leftHalf, rightHalf -> "pair"
                sideKeys -> null
                else -> "pad $deviceId"
            }
        }
    )

    private val sideKeys get() = 1

    private val pad = 7
    private val otherPad = 8
    private val leftHalf get() = 11
    private val rightHalf get() = 12

    private fun press(deviceId: Int, keyCode: Int) = filter.onKey(keyCode, KeyEvent.ACTION_DOWN, 0, deviceId)

    private fun release(deviceId: Int, keyCode: Int) = filter.onKey(keyCode, KeyEvent.ACTION_UP, 0, deviceId)

    @Test
    fun `a combo made from both halves of a pair fires`() {
        press(leftHalf, KeyEvent.KEYCODE_BUTTON_L1)
        press(rightHalf, KeyEvent.KEYCODE_BUTTON_R1)

        assertEquals(listOf(SystemHotkeyAction.SCREENSHOT), performed)
    }

    @Test
    fun `keys held by two players never add up to a combo`() {
        press(pad, KeyEvent.KEYCODE_BUTTON_L1)
        press(otherPad, KeyEvent.KEYCODE_BUTTON_R1)
        press(pad, KeyEvent.KEYCODE_BUTTON_SELECT)
        press(otherPad, KeyEvent.KEYCODE_BUTTON_B)
        press(otherPad, KeyEvent.KEYCODE_BUTTON_START)

        assertTrue(performed.isEmpty())
        assertTrue(hotkeyHolds.isEmpty())
    }

    @Test
    fun `a volume key completes the combo of whoever holds the rest`() {
        press(pad, KeyEvent.KEYCODE_BUTTON_L1)
        press(sideKeys, KeyEvent.KEYCODE_BUTTON_R1)

        assertEquals(listOf(SystemHotkeyAction.SCREENSHOT), performed)
    }

    @Test
    fun `a volume key held first counts for the next player who presses, and only for them`() {
        press(sideKeys, KeyEvent.KEYCODE_BUTTON_L1)
        press(pad, KeyEvent.KEYCODE_BUTTON_SELECT)
        press(otherPad, KeyEvent.KEYCODE_BUTTON_START)
        assertTrue(hotkeyHolds.isEmpty())

        press(pad, KeyEvent.KEYCODE_BUTTON_R1)
        assertEquals(listOf(SystemHotkeyAction.SCREENSHOT), performed)
    }

    @Test
    fun `volume keys alone fire a combo once while two players hold other keys`() {
        press(pad, KeyEvent.KEYCODE_BUTTON_SELECT)
        press(sideKeys, KeyEvent.KEYCODE_BUTTON_L1)
        press(sideKeys, KeyEvent.KEYCODE_BUTTON_R1)

        assertEquals(listOf(SystemHotkeyAction.SCREENSHOT), performed)
    }

    @Test
    fun `each player still fires a combo while another holds one of its keys`() {
        press(pad, KeyEvent.KEYCODE_BUTTON_L1)
        press(otherPad, KeyEvent.KEYCODE_BUTTON_L1)
        press(otherPad, KeyEvent.KEYCODE_BUTTON_R1)

        assertEquals(listOf(SystemHotkeyAction.SCREENSHOT), performed)
    }

    @Test
    fun `no combo fires while a seat screen is open`() {
        filter.onSeatScreen(open = true)

        press(leftHalf, KeyEvent.KEYCODE_BUTTON_L1)
        press(rightHalf, KeyEvent.KEYCODE_BUTTON_R1)
        press(pad, KeyEvent.KEYCODE_BUTTON_SELECT)
        press(pad, KeyEvent.KEYCODE_BUTTON_B)
        press(otherPad, KeyEvent.KEYCODE_BUTTON_SELECT)
        press(otherPad, KeyEvent.KEYCODE_BUTTON_START)
        press(otherPad, KeyEvent.KEYCODE_BUTTON_MODE)

        assertTrue(performed.isEmpty())
        assertTrue(hotkeyHolds.isEmpty())
    }

    @Test
    fun `combos work again after the seat screen and nothing stays held`() {
        press(pad, KeyEvent.KEYCODE_BUTTON_SELECT)
        press(pad, KeyEvent.KEYCODE_BUTTON_START)
        assertEquals(1, hotkeyHolds.size)

        filter.onSeatScreen(open = true)
        assertTrue(hotkeyHolds.isEmpty())
        press(pad, KeyEvent.KEYCODE_BUTTON_L1)
        filter.onSeatScreen(open = false)

        press(pad, KeyEvent.KEYCODE_BUTTON_R1)
        assertTrue(performed.isEmpty())
        release(pad, KeyEvent.KEYCODE_BUTTON_L1)
        release(pad, KeyEvent.KEYCODE_BUTTON_R1)

        press(pad, KeyEvent.KEYCODE_BUTTON_L1)
        press(pad, KeyEvent.KEYCODE_BUTTON_R1)
        assertEquals(listOf(SystemHotkeyAction.SCREENSHOT), performed)
    }

    private fun down(keyCode: Int, repeatCount: Int = 0) =
        filter.onKey(keyCode, KeyEvent.ACTION_DOWN, repeatCount, pad)

    private fun up(keyCode: Int) = filter.onKey(keyCode, KeyEvent.ACTION_UP, 0, pad)

    @Test
    fun `a back tap still replays through the back gate`() {
        assertTrue(down(KeyEvent.KEYCODE_BACK))
        assertTrue(up(KeyEvent.KEYCODE_BACK))

        assertEquals(1, backTaps)
        assertEquals(0, backHolds)
        assertTrue(performed.isEmpty())
    }

    @Test
    fun `a held back still opens the panel and sends no tap`() {
        down(KeyEvent.KEYCODE_BACK)
        backHoldScheduled?.run()
        assertTrue(down(KeyEvent.KEYCODE_BACK, repeatCount = 1))
        assertTrue(up(KeyEvent.KEYCODE_BACK))

        assertEquals(1, backHolds)
        assertEquals(0, backTaps)
    }

    @Test
    fun `back outside a filtered session passes even with hotkeys on`() {
        backFiltering = false

        assertFalse(down(KeyEvent.KEYCODE_BACK))
        assertFalse(up(KeyEvent.KEYCODE_BACK))
        assertEquals(0, backTaps + backHolds)
        assertTrue(performed.isEmpty())
    }

    @Test
    fun `controller buttons reach the hotkey detector and leave the back gate alone`() {
        assertFalse(down(KeyEvent.KEYCODE_BUTTON_SELECT))
        assertTrue(down(KeyEvent.KEYCODE_BUTTON_B))

        assertEquals(listOf(SystemHotkeyAction.BACK), performed)
        assertEquals(0, backTaps + backHolds)
        assertEquals(null, backHoldScheduled)
    }

    @Test
    fun `other actions pass untouched`() {
        assertFalse(filter.onKey(KeyEvent.KEYCODE_BUTTON_MODE, KeyEvent.ACTION_MULTIPLE, 0, pad))
        assertTrue(performed.isEmpty())
    }
}
