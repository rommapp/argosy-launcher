package com.nendo.argosy.hardware

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SecondaryVolumeTest {

    @Test
    fun `a stored level reads back from the shell reply`() {
        assertEquals(0, VolumeController.secondaryVolumeLevel("0"))
        assertEquals(9, VolumeController.secondaryVolumeLevel("9\n"))
        assertEquals(15, VolumeController.secondaryVolumeLevel("\n 15 \n"))
    }

    @Test
    fun `a missing key or a reply that is no level reads as absent`() {
        assertNull(VolumeController.secondaryVolumeLevel(null))
        assertNull(VolumeController.secondaryVolumeLevel(""))
        assertNull(VolumeController.secondaryVolumeLevel("null"))
        assertNull(VolumeController.secondaryVolumeLevel("16"))
        assertNull(VolumeController.secondaryVolumeLevel("-1"))
    }

    @Test
    fun `a fraction maps onto the sixteen levels and is clamped`() {
        assertEquals(0, VolumeController.secondaryVolumeStep(0f))
        assertEquals(8, VolumeController.secondaryVolumeStep(0.5f))
        assertEquals(15, VolumeController.secondaryVolumeStep(1f))
        assertEquals(15, VolumeController.secondaryVolumeStep(1.4f))
        assertEquals(0, VolumeController.secondaryVolumeStep(-0.2f))
    }
}
