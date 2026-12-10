package com.nendo.argosy.ui.dualscreen.dashboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardDeviceTest {

    private val everything = DeviceLevels(primaryScreen = 1, secondaryScreen = 2)
        .withLevel(DeviceTarget.PRIMARY_BRIGHTNESS, 0.7f)
        .withLevel(DeviceTarget.PRIMARY_VOLUME, 0.6f)
        .withLevel(DeviceTarget.SECONDARY_BRIGHTNESS, 0.45f)
        .withLevel(DeviceTarget.SECONDARY_VOLUME, 0.3f)

    @Test
    fun `a two-screen device with every level draws a card per screen`() {
        val cards = deviceCards(everything)

        assertEquals(
            listOf(
                DeviceCard(1, DeviceTarget.PRIMARY_BRIGHTNESS, DeviceTarget.PRIMARY_VOLUME),
                DeviceCard(2, DeviceTarget.SECONDARY_BRIGHTNESS, DeviceTarget.SECONDARY_VOLUME)
            ),
            cards
        )
    }

    @Test
    fun `a level that cannot be read draws no slider`() {
        val noSecondVolume = everything.withLevel(DeviceTarget.SECONDARY_VOLUME, null)
        val noSecondBrightness = everything.withLevel(DeviceTarget.SECONDARY_BRIGHTNESS, null)

        assertEquals(DeviceCard(2, DeviceTarget.SECONDARY_BRIGHTNESS, null), deviceCards(noSecondVolume)[1])
        assertEquals(DeviceCard(2, null, DeviceTarget.SECONDARY_VOLUME), deviceCards(noSecondBrightness)[1])
    }

    @Test
    fun `a second screen with neither level draws no card`() {
        val levels = everything
            .withLevel(DeviceTarget.SECONDARY_BRIGHTNESS, null)
            .withLevel(DeviceTarget.SECONDARY_VOLUME, null)

        assertEquals(listOf(1), deviceCards(levels).map { it.screenNumber })
    }

    @Test
    fun `second-screen levels without a second screen draw no card`() {
        val levels = everything.copy(secondaryScreen = null)

        assertEquals(listOf(1), deviceCards(levels).map { it.screenNumber })
    }

    @Test
    fun `nothing read yet draws nothing`() {
        assertTrue(deviceCards(DeviceLevels()).isEmpty())
    }

    @Test
    fun `a level is clamped when stored and dropped when cleared`() {
        val levels = DeviceLevels().withLevel(DeviceTarget.PRIMARY_VOLUME, 1.6f)

        assertEquals(1f, levels.values.getValue(DeviceTarget.PRIMARY_VOLUME), 0f)
        assertNull(levels.withLevel(DeviceTarget.PRIMARY_VOLUME, null).values[DeviceTarget.PRIMARY_VOLUME])
    }

    @Test
    fun `a level shows as a whole percent`() {
        assertEquals(0, levelPercent(0f))
        assertEquals(45, levelPercent(0.45f))
        assertEquals(100, levelPercent(1.2f))
    }
}
