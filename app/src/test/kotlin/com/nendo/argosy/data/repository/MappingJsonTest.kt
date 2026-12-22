package com.nendo.argosy.data.repository

import android.view.KeyEvent
import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class MappingJsonTest {

    @Test
    fun `buttons and analog directions round-trip`() {
        val mapping = mapOf(
            InputSource.Button(KeyEvent.KEYCODE_BUTTON_A) to RetroButton.B,
            InputSource.AnalogDirection(MotionEvent.AXIS_RTRIGGER, positive = true) to RetroButton.R2
        )

        assertEquals(mapping, MappingJson.decode(MappingJson.encode(mapping).toString()))
    }

    @Test
    fun `the legacy array form reads as buttons`() {
        val legacy = """[{"androidKeyCode":96,"retroButton":0}]"""

        assertEquals(mapOf(InputSource.Button(96) to RetroButton.B), MappingJson.decode(legacy))
    }

    @Test
    fun `an entry of an unknown type is skipped`() {
        val json = """{"version":2,"mappings":[{"type":"gyro","retroButton":1},{"type":"button","keyCode":97,"retroButton":8}]}"""

        assertEquals(mapOf(InputSource.Button(97) to RetroButton.A), MappingJson.decode(json))
    }
}
