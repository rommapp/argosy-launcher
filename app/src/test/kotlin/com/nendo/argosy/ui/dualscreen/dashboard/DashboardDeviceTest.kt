package com.nendo.argosy.ui.dualscreen.dashboard

import com.nendo.argosy.hardware.DeviceScreens
import com.nendo.argosy.ui.components.DeviceLevelTarget
import com.nendo.argosy.ui.components.DeviceLevels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardDeviceTest {

    private val twoScreens = DeviceScreens(primary = 1, secondary = 2)

    private val everything = DeviceLevels()
        .withLevel(DeviceLevelTarget.PRIMARY_BRIGHTNESS, 0.7f)
        .withLevel(DeviceLevelTarget.PRIMARY_VOLUME, 0.6f)
        .withLevel(DeviceLevelTarget.SECONDARY_BRIGHTNESS, 0.45f)
        .withLevel(DeviceLevelTarget.SECONDARY_VOLUME, 0.3f)

    @Test
    fun `a two-screen device with every level draws a card per screen`() {
        val cards = deviceCards(twoScreens, everything)

        assertEquals(
            listOf(
                DeviceCard(1, DeviceLevelTarget.PRIMARY_BRIGHTNESS, DeviceLevelTarget.PRIMARY_VOLUME),
                DeviceCard(2, DeviceLevelTarget.SECONDARY_BRIGHTNESS, DeviceLevelTarget.SECONDARY_VOLUME)
            ),
            cards
        )
    }

    @Test
    fun `a level that cannot be read draws no slider`() {
        val noSecondVolume = everything.withLevel(DeviceLevelTarget.SECONDARY_VOLUME, null)
        val noSecondBrightness = everything.withLevel(DeviceLevelTarget.SECONDARY_BRIGHTNESS, null)

        assertEquals(
            DeviceCard(2, DeviceLevelTarget.SECONDARY_BRIGHTNESS, null),
            deviceCards(twoScreens, noSecondVolume)[1]
        )
        assertEquals(
            DeviceCard(2, null, DeviceLevelTarget.SECONDARY_VOLUME),
            deviceCards(twoScreens, noSecondBrightness)[1]
        )
    }

    @Test
    fun `a second screen with neither level draws no card`() {
        val levels = everything
            .withLevel(DeviceLevelTarget.SECONDARY_BRIGHTNESS, null)
            .withLevel(DeviceLevelTarget.SECONDARY_VOLUME, null)

        assertEquals(listOf(1), deviceCards(twoScreens, levels).map { it.screenNumber })
    }

    @Test
    fun `second-screen levels without a second screen draw no card`() {
        assertEquals(listOf(1), deviceCards(DeviceScreens(primary = 1), everything).map { it.screenNumber })
    }

    @Test
    fun `nothing read yet draws nothing`() {
        assertTrue(deviceCards(twoScreens, DeviceLevels()).isEmpty())
    }

    @Test
    fun `only a second screen asks for second-screen levels`() {
        assertEquals(DeviceLevelTarget.PRIMARY, DeviceScreens(primary = 1).levelTargets)
        assertEquals(DeviceLevelTarget.entries.toList(), twoScreens.levelTargets)
    }
}
