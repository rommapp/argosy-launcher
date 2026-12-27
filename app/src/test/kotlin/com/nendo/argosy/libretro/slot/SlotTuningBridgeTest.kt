package com.nendo.argosy.libretro.slot

import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.data.model.ProfileScope
import com.nendo.argosy.data.model.ProfileTier
import com.nendo.argosy.data.model.ResolvedProfile
import com.nendo.argosy.data.model.TuningScope
import com.nendo.argosy.hardware.AutoPanel
import com.nendo.argosy.hardware.ClockLimits
import com.nendo.argosy.hardware.ClockSteps
import com.nendo.argosy.hardware.CpuGroupSteps
import com.nendo.argosy.hardware.PerformanceTuningControls
import com.nendo.argosy.hardware.SaveTargets
import com.nendo.argosy.hardware.TuningPanel
import com.nendo.argosy.hardware.autotune.AutoTuningStatus
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SlotTuningBridgeTest {

    private val profile = PerformanceProfile(
        id = "user:1",
        name = "Quiet",
        board = "kalama",
        deviceModel = "AYN Thor",
        cpuMaxKhz = listOf(1_200_000, 1_800_000),
        gpuMaxHz = 500_000_000,
        fanMode = 2,
        autoTargetFps = 60
    )

    private val panel = TuningPanel(
        steps = ClockSteps(listOf(CpuGroupSteps(listOf(0, 1), listOf(600_000, 1_200_000))), listOf(300_000_000, 500_000_000)),
        stock = ClockLimits(listOf(2_000_000, 3_000_000), 700_000_000),
        live = ClockLimits(listOf(1_200_000, 1_800_000), 500_000_000),
        active = ResolvedProfile(ProfileTier.GAME, profile.id, profile),
        profiles = listOf(profile, profile.copy(id = "user:2", name = "Fast", fanMode = null, autoTargetFps = null)),
        auto = AutoPanel(
            enabled = true,
            targetFps = 60,
            status = AutoTuningStatus(holding = true, fps = 59.6, cpuKhz = listOf(1_200_000, null), gpuHz = 400_000_000L, refreshHz = 120),
            contentFps = 60
        ),
        scope = TuningScope(thisGame = true, sharedTier = ProfileTier.PLATFORM, sharedName = "PlayStation")
    )

    @Test
    fun `the main process's panel reaches a game process unchanged`() {
        assertEquals(panel, TuningWire.panel(TuningWire.panel(panel)))
    }

    @Test
    fun `a panel outside Auto and with Stock active survives the trip`() {
        val stockPanel = panel.copy(active = ResolvedProfile(null, PerformanceProfile.STOCK_ID, null), auto = null)
        assertEquals(stockPanel, TuningWire.panel(TuningWire.panel(stockPanel)))
    }

    @Test
    fun `save targets keep their missing tiers`() {
        val targets = SaveTargets(ProfileScope(5231, "gba", "gba_ds", null), "Final Fantasy Tactics Advance", "GBA DS", null, "Game Boy Advance")
        assertEquals(targets, TuningWire.targets(TuningWire.targets(targets)))
    }

    @Test
    fun `each call from a game process runs on the main process's controls`() = runTest {
        val controls: PerformanceTuningControls = mockk {
            coEvery { setAuto(any()) } returns true
            coEvery { setAutoTarget(any()) } returns true
            coEvery { setLimits(any()) } returns true
            coEvery { pick(any()) } returns true
            coEvery { saveAsNew(any()) } returns true
            coEvery { setThisGame(any()) } returns true
            coEvery { saveDeviceSettings() } returns true
        }

        assertTrue(TuningCall(SlotProtocol.TUNING_SET_AUTO, enabled = true).runOn(controls))
        assertTrue(TuningCall(SlotProtocol.TUNING_SET_AUTO_TARGET, fps = 45).runOn(controls))
        assertTrue(TuningCall(SlotProtocol.TUNING_SET_LIMITS, limitsJson = TuningWire.limits(panel.live).toString()).runOn(controls))
        assertTrue(TuningCall(SlotProtocol.TUNING_PICK, profileId = "user:2").runOn(controls))
        assertTrue(TuningCall(SlotProtocol.TUNING_SAVE_AS_NEW, name = "Mine").runOn(controls))
        assertTrue(TuningCall(SlotProtocol.TUNING_SET_THIS_GAME, enabled = true).runOn(controls))
        assertTrue(TuningCall(SlotProtocol.TUNING_SAVE_DEVICE).runOn(controls))

        coVerify { controls.setAuto(true) }
        coVerify { controls.setAutoTarget(45) }
        coVerify { controls.setLimits(panel.live) }
        coVerify { controls.pick("user:2") }
        coVerify { controls.saveAsNew("Mine") }
        coVerify { controls.setThisGame(true) }
        coVerify { controls.saveDeviceSettings() }
    }

    @Test
    fun `an unknown call changes nothing`() = runTest {
        val controls: PerformanceTuningControls = mockk()

        assertFalse(TuningCall("reboot").runOn(controls))
        assertFalse(TuningCall(SlotProtocol.TUNING_PICK).runOn(controls))
    }
}
