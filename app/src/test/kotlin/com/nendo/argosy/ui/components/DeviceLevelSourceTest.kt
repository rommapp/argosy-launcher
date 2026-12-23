package com.nendo.argosy.ui.components

import com.nendo.argosy.hardware.BrightnessController
import com.nendo.argosy.hardware.DeviceScreens
import com.nendo.argosy.hardware.DisplayBrightness
import com.nendo.argosy.hardware.DisplayVolume
import com.nendo.argosy.hardware.VolumeController
import com.nendo.argosy.ui.components.DeviceLevelTarget.PRIMARY_BRIGHTNESS
import com.nendo.argosy.ui.components.DeviceLevelTarget.PRIMARY_VOLUME
import com.nendo.argosy.ui.components.DeviceLevelTarget.SECONDARY_BRIGHTNESS
import com.nendo.argosy.ui.components.DeviceLevelTarget.SECONDARY_VOLUME
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceLevelSourceTest {

    private var now = START_MS
    private var storedBrightness: Float? = 0.4f
    private var storedVolume = 3f / VOLUME_STEPS
    private var storedSecondBrightness: Float? = 0.6f
    private var storedSecondVolume: Float? = 0.5f

    private val brightness = mockk<BrightnessController> {
        every { screens() } returns DeviceScreens(primary = 1, secondary = 2)
        every { getBrightness() } answers { DisplayBrightness(primary = storedBrightness, secondary = null) }
        every { secondaryBrightness() } answers { storedSecondBrightness }
        every { setPrimaryBrightness(any()) } returns true
        every { setSecondaryBrightness(any()) } returns true
    }

    private val volume = mockk<VolumeController> {
        every { maxVolume } returns VOLUME_STEPS
        every { getVolume() } answers { DisplayVolume(primary = storedVolume, secondary = null) }
        every { secondaryVolume() } answers { storedSecondVolume }
        every { setPrimaryVolume(any()) } returns true
        every { setSecondaryVolume(any()) } returns true
    }

    private fun TestScope.source(): DeviceLevelSource =
        DeviceLevelSource(brightness, volume, backgroundScope, StandardTestDispatcher(testScheduler)) { now }

    private fun TestScope.readSource(targets: Collection<DeviceLevelTarget> = DeviceLevelTarget.entries): DeviceLevelSource {
        val source = source()
        source.refresh(targets)
        runCurrent()
        return source
    }

    private fun DeviceLevelSource.level(target: DeviceLevelTarget): Float? = levels.value[target]

    @Test
    fun `a stale read inside the brightness echo window keeps the level just set`() = runTest {
        val source = readSource()

        source.set(PRIMARY_BRIGHTNESS, 0.9f)
        runCurrent()
        now += 500
        source.refresh(DeviceLevelTarget.PRIMARY)
        runCurrent()

        assertEquals(0.9f, source.level(PRIMARY_BRIGHTNESS)!!, 0f)
    }

    @Test
    fun `a read after the brightness echo window takes the device level`() = runTest {
        val source = readSource()

        source.set(PRIMARY_BRIGHTNESS, 0.9f)
        runCurrent()
        now += 800
        source.refresh(DeviceLevelTarget.PRIMARY)
        runCurrent()

        assertEquals(0.4f, source.level(PRIMARY_BRIGHTNESS)!!, 0f)
    }

    @Test
    fun `the volume echo window is shorter than the brightness one`() = runTest {
        val source = readSource()

        source.set(PRIMARY_VOLUME, 9f / VOLUME_STEPS)
        source.set(PRIMARY_BRIGHTNESS, 0.9f)
        runCurrent()
        now += 300
        source.refresh(DeviceLevelTarget.PRIMARY)
        runCurrent()

        assertEquals(3f / VOLUME_STEPS, source.level(PRIMARY_VOLUME)!!, 0f)
        assertEquals(0.9f, source.level(PRIMARY_BRIGHTNESS)!!, 0f)
    }

    @Test
    fun `a second-screen read inside its echo window keeps the level just set`() = runTest {
        val source = readSource()

        source.set(SECONDARY_BRIGHTNESS, 0.2f)
        source.set(SECONDARY_VOLUME, 10f / VolumeController.SECONDARY_VOLUME_MAX)
        runCurrent()
        now += 500
        source.refresh(DeviceLevelTarget.entries)
        runCurrent()

        assertEquals(0.2f, source.level(SECONDARY_BRIGHTNESS)!!, 0f)
        assertEquals(10f / VolumeController.SECONDARY_VOLUME_MAX, source.level(SECONDARY_VOLUME)!!, 0f)
    }

    @Test
    fun `writes leave the caller and collapse to the latest value`() = runTest {
        val source = readSource()

        source.set(PRIMARY_BRIGHTNESS, 0.1f)
        source.set(PRIMARY_BRIGHTNESS, 0.2f)
        source.set(PRIMARY_BRIGHTNESS, 0.3f)

        verify(exactly = 0) { brightness.setPrimaryBrightness(any()) }
        assertEquals(0.3f, source.level(PRIMARY_BRIGHTNESS)!!, 0f)

        runCurrent()

        verify(exactly = 0) { brightness.setPrimaryBrightness(0.2f) }
        verify { brightness.setPrimaryBrightness(0.3f) }
    }

    @Test
    fun `a failed write shows the level the device kept`() = runTest {
        every { brightness.setSecondaryBrightness(any()) } returns false
        val source = readSource()

        source.set(SECONDARY_BRIGHTNESS, 0.9f)
        runCurrent()

        assertEquals(0.6f, source.level(SECONDARY_BRIGHTNESS)!!, 0f)
    }

    @Test
    fun `a failed second-screen write that cannot be read back hides the level`() = runTest {
        every { volume.setSecondaryVolume(any()) } returns false
        val source = readSource()
        storedSecondVolume = null

        source.set(SECONDARY_VOLUME, 0.2f)
        runCurrent()

        assertNull(source.level(SECONDARY_VOLUME))
    }

    @Test
    fun `an unreadable primary brightness keeps the last known level`() = runTest {
        val source = readSource()
        storedBrightness = null
        now += 10_000

        source.refresh(DeviceLevelTarget.PRIMARY)
        runCurrent()

        assertEquals(0.4f, source.level(PRIMARY_BRIGHTNESS)!!, 0f)
    }

    @Test
    fun `an unreadable second-screen level is dropped on refresh`() = runTest {
        val source = readSource()
        storedSecondBrightness = null

        source.refresh(DeviceLevelTarget.entries)
        runCurrent()

        assertNull(source.level(SECONDARY_BRIGHTNESS))
    }

    @Test
    fun `a primary refresh never touches the second screen`() = runTest {
        val source = readSource(DeviceLevelTarget.PRIMARY)

        verify(exactly = 0) { brightness.secondaryBrightness() }
        verify(exactly = 0) { volume.secondaryVolume() }
        assertNull(source.level(SECONDARY_BRIGHTNESS))
        assertNull(source.level(SECONDARY_VOLUME))
    }

    @Test
    fun `a refresh takes the screen numbers and a level change keeps them`() = runTest {
        val source = readSource()

        source.set(PRIMARY_BRIGHTNESS, 0.9f)

        assertEquals(DeviceScreens(primary = 1, secondary = 2), source.levels.value.screens)
    }

    @Test
    fun `refresh reads on the device dispatcher, not the caller`() = runTest {
        val source = source()

        source.refresh(DeviceLevelTarget.PRIMARY)

        verify(exactly = 0) { brightness.getBrightness() }
        verify(exactly = 0) { volume.getVolume() }

        runCurrent()

        assertEquals(0.4f, source.level(PRIMARY_BRIGHTNESS)!!, 0f)
    }

    @Test
    fun `a second-screen level never read is never written`() = runTest {
        val source = readSource(DeviceLevelTarget.PRIMARY)

        source.set(SECONDARY_VOLUME, 0.5f)
        source.set(SECONDARY_BRIGHTNESS, 0.5f)
        runCurrent()

        verify(exactly = 0) { volume.setSecondaryVolume(any()) }
        verify(exactly = 0) { brightness.setSecondaryBrightness(any()) }
        assertNull(source.level(SECONDARY_VOLUME))
    }

    @Test
    fun `the second-screen volume reads and writes through the shared source`() = runTest {
        val source = readSource()

        assertEquals(0.5f, source.level(SECONDARY_VOLUME)!!, 0f)

        source.set(SECONDARY_VOLUME, 0.41f)
        runCurrent()

        val expected = 6f / VolumeController.SECONDARY_VOLUME_MAX
        assertEquals(expected, source.level(SECONDARY_VOLUME)!!, 0f)
        verify { volume.setSecondaryVolume(expected) }
    }

    @Test
    fun `the primary volume lands on a whole device step`() = runTest {
        val source = readSource()

        source.set(PRIMARY_VOLUME, 0.5f)
        runCurrent()

        assertEquals(8f / VOLUME_STEPS, source.level(PRIMARY_VOLUME)!!, 0f)
        verify { volume.setPrimaryVolume(8f / VOLUME_STEPS) }
    }

    @Test
    fun `a volume step moves one device step and stops at the edge`() = runTest {
        val source = readSource()

        assertTrue(source.step(PRIMARY_VOLUME, 1))
        assertEquals(4f / VOLUME_STEPS, source.level(PRIMARY_VOLUME)!!, 0f)

        source.set(PRIMARY_VOLUME, 1f)
        assertFalse(source.step(PRIMARY_VOLUME, 1))
        assertEquals(1f, source.level(PRIMARY_VOLUME)!!, 0f)
    }

    @Test
    fun `a brightness step moves a twentieth and stops at the edge`() = runTest {
        val source = readSource()

        assertTrue(source.step(PRIMARY_BRIGHTNESS, -1))
        assertEquals(0.35f, source.level(PRIMARY_BRIGHTNESS)!!, 1e-6f)

        source.set(PRIMARY_BRIGHTNESS, 0f)
        assertFalse(source.step(PRIMARY_BRIGHTNESS, -1))
    }

    @Test
    fun `a level never read does not step`() = runTest {
        val source = source()

        assertFalse(source.step(PRIMARY_BRIGHTNESS, 1))
        assertFalse(source.step(SECONDARY_VOLUME, 1))
    }

    @Test
    fun `a level is clamped when stored and dropped when cleared`() {
        val levels = DeviceLevels().withLevel(PRIMARY_VOLUME, 1.6f)

        assertEquals(1f, levels[PRIMARY_VOLUME]!!, 0f)
        assertNull(levels.withLevel(PRIMARY_VOLUME, null)[PRIMARY_VOLUME])
    }

    private companion object {
        const val START_MS = 10_000L
        const val VOLUME_STEPS = 15
    }
}
