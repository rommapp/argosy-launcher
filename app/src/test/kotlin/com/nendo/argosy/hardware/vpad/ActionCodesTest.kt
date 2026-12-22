package com.nendo.argosy.hardware.vpad

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionCodesTest {

    @Test
    fun `every seat and keycode round-trips`() {
        (1..VirtualPadLayout.PAD_COUNT).forEach { seat ->
            ActionCodes.KEYCODES.forEach { keyCode ->
                val code = ActionCodes.encode(seat, keyCode)!!
                assertEquals(seat to keyCode, ActionCodes.decode(code))
            }
        }
    }

    @Test
    fun `codes are distinct and stay inside the declared block`() {
        val codes = (1..VirtualPadLayout.PAD_COUNT).flatMap { seat ->
            ActionCodes.KEYCODES.map { ActionCodes.encode(seat, it)!! }
        }

        assertEquals(codes.size, codes.toSet().size)
        assertTrue(ActionCodes.ALL.containsAll(codes))
        assertTrue(ActionCodes.ALL.max() <= KEY_MAX)
        assertTrue(ActionCodes.ALL.none { it in VirtualPadLayout.PASSTHROUGH_CODES.values })
        assertTrue(ActionCodes.KEYCODES.size <= ActionCodes.SLOTS_PER_SEAT)
    }

    @Test
    fun `an unseated pad, an unknown key and a code outside the block encode or decode to nothing`() {
        assertNull(ActionCodes.encode(0, KeyEvent.KEYCODE_BUTTON_A))
        assertNull(ActionCodes.encode(1, KeyEvent.KEYCODE_VOLUME_UP))
        assertNull(ActionCodes.decode(ActionCodes.BASE - 1))
        assertNull(ActionCodes.decode(ActionCodes.BASE + ActionCodes.ALL.size))
        assertNull(ActionCodes.decode(ActionCodes.BASE + ActionCodes.SLOTS_PER_SEAT - 1))
        assertNull(ActionCodes.decode(172))
    }

    @Test
    fun `existing codes stay fixed`() {
        assertEquals(0x2a0, ActionCodes.encode(1, KeyEvent.KEYCODE_BUTTON_A))
        assertEquals(0x2a0 + 2 * 20 + 11, ActionCodes.encode(3, KeyEvent.KEYCODE_BUTTON_START))
        assertEquals(0x2a0 + 3 * 20 + 18, ActionCodes.encode(4, KeyEvent.KEYCODE_DPAD_RIGHT))
    }

    private companion object {
        const val KEY_MAX = 0x2ff
    }
}
