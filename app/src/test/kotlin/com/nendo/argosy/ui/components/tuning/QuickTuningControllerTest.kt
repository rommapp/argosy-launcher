package com.nendo.argosy.ui.components.tuning

import com.nendo.argosy.data.model.ProfileScope
import com.nendo.argosy.hardware.ClockLimits
import com.nendo.argosy.hardware.PerformanceTuningControls
import com.nendo.argosy.hardware.SaveTargets
import com.nendo.argosy.ui.components.QuickSettingsItem
import com.nendo.argosy.ui.components.QuickTuningSource
import com.nendo.argosy.ui.components.QuickTuningUi
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickTuningControllerTest {

    private val running = SaveTargets(ProfileScope(7, "psx", null, null), "Dino City", null, null, "PlayStation")
    private val targets = MutableStateFlow<SaveTargets?>(null)
    private val controls = mockk<PerformanceTuningControls> {
        every { saveTargets } returns targets
        coEvery { updateActive() } returns true
        coEvery { saveAsNew(any()) } returns true
    }

    private fun tuning(canUpdate: Boolean, profileName: String? = "Quiet") = QuickTuningUi(
        profileId = "quiet",
        profileName = profileName,
        source = QuickTuningSource.PICKED,
        edited = true,
        cpuLimits = emptyList(),
        gpuLimit = ClockLimitRow(emptyList(), steps = listOf(401_000_000), index = 0),
        choices = emptyList(),
        canUpdate = canUpdate
    )

    private fun TestScope.controller() = QuickTuningController(controls, {}, backgroundScope)

    @Test
    fun `the vendor mode row gives way to the tuning limits`() {
        val untuned = com.nendo.argosy.ui.components.QuickSettingsState(deviceSettingsSupported = true)
        val tuned = untuned.copy(tuning = tuning(canUpdate = true))

        assertTrue(QuickSettingsItem.Performance.visibleWhen(untuned))
        assertFalse(QuickSettingsItem.Performance.visibleWhen(tuned))
        assertTrue(QuickSettingsItem.GpuLimit.visibleWhen(tuned))
    }

    @Test
    fun `save on a saved profile offers update or save as new`() = runTest {
        val c = controller()

        c.openSave(tuning(canUpdate = true))

        assertEquals(QuickTuningSheet.SaveChoice, c.sheet.value)
    }

    @Test
    fun `save on stock or a picked edit goes straight to naming`() = runTest {
        val c = controller()

        c.openSave(tuning(canUpdate = false))

        assertEquals("Quiet", (c.sheet.value as QuickTuningSheet.Naming).text)
    }

    @Test
    fun `naming inside a session starts from the game title`() = runTest {
        targets.value = running
        val c = controller()

        c.openSave(tuning(canUpdate = false))

        assertEquals("Dino City", (c.sheet.value as QuickTuningSheet.Naming).text)
    }

    @Test
    fun `a failed update dismisses the sheet`() = runTest {
        coEvery { controls.updateActive() } returns false
        targets.value = running
        val c = controller()
        c.openSave(tuning(canUpdate = true))

        c.update()
        runCurrent()

        assertNull(c.sheet.value)
    }

    @Test
    fun `a failed save as new dismisses the sheet`() = runTest {
        coEvery { controls.saveAsNew(any()) } returns false
        targets.value = running
        val c = controller()
        c.openSave(tuning(canUpdate = false))

        c.submitName()
        runCurrent()

        assertNull(c.sheet.value)
    }

    @Test
    fun `a save inside a session moves on to assign`() = runTest {
        targets.value = running
        val c = controller()
        c.openSave(tuning(canUpdate = true))

        c.update()
        runCurrent()

        assertEquals(QuickTuningSheet.Assign, c.sheet.value)
    }

    @Test
    fun `a save outside a session closes the sheet`() = runTest {
        val c = controller()
        c.openSave(tuning(canUpdate = false))

        c.submitName()
        runCurrent()

        assertNull(c.sheet.value)
        coVerify(exactly = 1) { controls.saveAsNew("Quiet") }
    }

    private val limited = tuning(canUpdate = true).copy(
        cpuLimits = listOf(ClockLimitRow(listOf(0, 1, 2), steps = listOf(300_000, 1_459_200), index = 1)),
        gpuLimit = ClockLimitRow(emptyList(), steps = listOf(220_000_000, 401_000_000), index = 0)
    )

    @Test
    fun `the gpu limit sits after every cpu group and a missing group has no row`() {
        assertEquals(0, limited.limitRowOf(QuickSettingsItem.CpuLimits[0]))
        assertEquals(1, limited.limitRowOf(QuickSettingsItem.GpuLimit))
        assertNull(limited.limitRowOf(QuickSettingsItem.CpuLimits[1]))
        assertNull(limited.limitRowOf(QuickSettingsItem.Profile))
        assertEquals(limited.gpuLimit, limited.limitAt(QuickSettingsItem.GpuLimit))
    }

    @Test
    fun `a limit step writes the stepped limits live`() = runTest {
        coEvery { controls.setLimits(any()) } returns true
        val c = controller()

        assertTrue(c.stepLimit(limited, row = 1, delta = 1))
        runCurrent()

        coVerify(exactly = 1) { controls.setLimits(ClockLimits(listOf(1_459_200), 401_000_000)) }
    }

    @Test
    fun `a limit step past the end writes nothing`() = runTest {
        coEvery { controls.setLimits(any()) } returns true
        val c = controller()

        assertFalse(c.stepLimit(limited, row = 0, delta = 1))
        runCurrent()

        coVerify(exactly = 0) { controls.setLimits(any()) }
    }

    @Test
    fun `a drag that lands on the current step writes nothing and one that moves writes once`() = runTest {
        coEvery { controls.setLimits(any()) } returns true
        val c = controller()

        c.setLimitFraction(limited, row = 0, fraction = 0.9f)
        runCurrent()
        coVerify(exactly = 0) { controls.setLimits(any()) }

        c.setLimitFraction(limited, row = 0, fraction = 0.1f)
        runCurrent()
        coVerify(exactly = 1) { controls.setLimits(ClockLimits(listOf(300_000), 220_000_000)) }
    }

    @Test
    fun `a blank name is refused and the sheet stays open`() = runTest {
        val c = controller()
        c.openSave(tuning(canUpdate = false, profileName = null))
        c.setName("   ")

        c.submitName()
        runCurrent()

        assertEquals("   ", (c.sheet.value as QuickTuningSheet.Naming).text)
        coVerify(exactly = 0) { controls.saveAsNew(any()) }
    }
}
