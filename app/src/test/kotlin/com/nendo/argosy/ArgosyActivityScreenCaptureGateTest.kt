package com.nendo.argosy

import com.nendo.argosy.data.preferences.DisplayPreferences
import com.nendo.argosy.data.preferences.UserPreferences
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArgosyActivityScreenCaptureGateTest {

    @Test
    fun `returns true only when ambient LED and screen colors are both enabled`() {
        assertTrue(
            shouldInitializeScreenCapture(
                UserPreferences(display = DisplayPreferences(ambientLedEnabled = true, ambientLedScreenEnabled = true))
            )
        )

        assertFalse(
            shouldInitializeScreenCapture(
                UserPreferences(display = DisplayPreferences(ambientLedEnabled = true, ambientLedScreenEnabled = false))
            )
        )

        assertFalse(
            shouldInitializeScreenCapture(
                UserPreferences(display = DisplayPreferences(ambientLedEnabled = false, ambientLedScreenEnabled = true))
            )
        )

        assertFalse(
            shouldInitializeScreenCapture(
                UserPreferences(display = DisplayPreferences(ambientLedEnabled = false, ambientLedScreenEnabled = false))
            )
        )
    }
}
