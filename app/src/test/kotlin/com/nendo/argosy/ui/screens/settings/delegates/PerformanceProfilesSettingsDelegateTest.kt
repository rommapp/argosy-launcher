package com.nendo.argosy.ui.screens.settings.delegates

import android.content.Context
import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.data.preferences.PerformancePreferencesRepository
import com.nendo.argosy.data.repository.PerformanceProfileRepository
import com.nendo.argosy.hardware.ClockLimits
import com.nendo.argosy.hardware.ClockSteps
import com.nendo.argosy.hardware.CpuGroupSteps
import com.nendo.argosy.hardware.DeviceTuning
import com.nendo.argosy.hardware.PerformanceProfileSession
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceProfilesSettingsDelegateTest {

    private val steps = ClockSteps(
        cpuGroups = listOf(
            CpuGroupSteps(listOf(0, 1, 2), listOf(300_000, 1_459_200, 2_016_000)),
            CpuGroupSteps(listOf(7), listOf(500_000, 3_187_200))
        ),
        gpuHz = listOf(220_000_000, 401_000_000, 680_000_000)
    )

    private val quiet = PerformanceProfile(
        id = "quiet",
        name = "Quiet",
        board = "kalama",
        deviceModel = "Retroid Pocket 6",
        cpuMaxKhz = listOf(1_459_200, 3_187_200),
        gpuMaxHz = 401_000_000
    )

    private val repository = mockk<PerformanceProfileRepository>(relaxed = true) {
        coEvery { getProfile("quiet") } returns quiet
    }
    private val preferences = mockk<PerformancePreferencesRepository>(relaxed = true)
    private val session = mockk<PerformanceProfileSession>(relaxed = true) {
        coEvery { preview(any()) } returns true
        coEvery { previewLimits(any()) } returns true
    }
    private val device = mockk<DeviceTuning>(relaxed = true) {
        every { canTune } returns true
        every { usable(any()) } returns true
        every { steps } returns this@PerformanceProfilesSettingsDelegateTest.steps
    }

    private fun delegate(
        platforms: List<com.nendo.argosy.data.local.entity.PlatformEntity> = emptyList()
    ) = PerformanceProfilesSettingsDelegate(
        mockk<Context>(relaxed = true),
        repository,
        preferences,
        session,
        device,
        mockk<com.nendo.argosy.data.repository.PlatformRepository> {
            every { observePlatformsWithGames() } returns kotlinx.coroutines.flow.flowOf(platforms)
        }
    )

    private fun platform(id: Long, slug: String, name: String) = com.nendo.argosy.data.local.entity.PlatformEntity(
        id = id,
        slug = slug,
        name = name,
        shortName = name,
        romExtensions = ""
    )

    private suspend fun TestScope.drain() {
        backgroundScope.coroutineContext.job.children.toList().joinAll()
    }

    @Test
    fun `a profile from other hardware does not open and applies nothing`() = runTest {
        every { device.usable(quiet) } returns false
        val d = delegate()

        assertFalse(d.openEditor("quiet"))

        assertNull(d.state.value.editor)
        coVerify(exactly = 0) { session.preview(any()) }
    }

    @Test
    fun `a device without usable steps does not open the editor`() = runTest {
        every { device.steps } returns steps.copy(gpuHz = emptyList())
        val d = delegate()

        assertFalse(d.openEditor("quiet"))

        coVerify(exactly = 0) { session.preview(any()) }
    }

    @Test
    fun `opening a usable profile picks it and loads its limits`() = runTest {
        val d = delegate()

        assertTrue(d.openEditor("quiet"))

        coVerify(exactly = 1) { session.preview("quiet") }
        assertEquals(listOf(1, 1, 1), d.state.value.editor?.limits?.map { it.index })
    }

    @Test
    fun `stepping past the end of the steps writes nothing`() = runTest {
        val d = delegate()
        d.openEditor("quiet")

        assertFalse(d.stepLimit(backgroundScope, row = 1, delta = 1))
        drain()

        coVerify(exactly = 0) { session.previewLimits(any()) }
        assertEquals(listOf(1, 1, 1), d.state.value.editor?.limits?.map { it.index })
    }

    @Test
    fun `a step writes the new limits live`() = runTest {
        val d = delegate()
        d.openEditor("quiet")

        assertTrue(d.stepLimit(backgroundScope, row = 0, delta = -1))
        drain()

        coVerify(exactly = 1) { session.previewLimits(ClockLimits(listOf(300_000, 3_187_200), 401_000_000)) }
    }

    @Test
    fun `saving persists the edited limits and picks the profile again`() = runTest {
        val d = delegate()
        d.openEditor("quiet")
        d.stepLimit(backgroundScope, row = 0, delta = -1)

        d.saveEditor(backgroundScope)
        drain()

        coVerify(exactly = 1) { repository.saveProfile(quiet.copy(cpuMaxKhz = listOf(300_000, 3_187_200))) }
        coVerify(exactly = 2) { session.preview("quiet") }
        val editor = d.state.value.editor
        assertEquals(false, editor?.saving)
        assertEquals(false, editor?.dirty)
    }

    @Test
    fun `an edit made while saving skips the re-pick and a second save is ignored`() = runTest {
        val gate = CompletableDeferred<Unit>()
        coEvery { repository.saveProfile(any()) } coAnswers { gate.await() }
        val d = delegate()
        d.openEditor("quiet")
        d.stepLimit(backgroundScope, row = 0, delta = -1)

        d.saveEditor(backgroundScope)
        d.saveEditor(backgroundScope)
        d.stepLimit(backgroundScope, row = 2, delta = -1)
        gate.complete(Unit)
        drain()

        coVerify(exactly = 1) { repository.saveProfile(any()) }
        coVerify(exactly = 1) { session.preview("quiet") }
        val editor = d.state.value.editor
        assertEquals(false, editor?.saving)
        assertEquals(listOf(0, 1, 1), editor?.savedIndices)
        assertEquals(true, editor?.dirty)
    }

    @Test
    fun `discarding picks the saved profile again and closes the prompt`() = runTest {
        val d = delegate()
        d.openEditor("quiet")
        d.stepLimit(backgroundScope, row = 0, delta = -1)
        d.requestDiscard()

        d.discardEdits()

        coVerify(exactly = 2) { session.preview("quiet") }
        assertEquals(false, d.state.value.editor?.showDiscardPrompt)
    }

    @Test
    fun `closing the editor restores the device when no game is running`() = runTest {
        val d = delegate()
        d.openEditor("quiet")

        d.closeEditor(backgroundScope)
        drain()

        assertNull(d.state.value.editor)
        coVerify(exactly = 1) { session.endPreview() }
    }

    @Test
    fun `availability follows whether the device can tune`() = runTest {
        every { device.canTune } returns false
        val d = delegate()

        d.start(backgroundScope)
        drain()

        assertFalse(d.state.value.available)
        verify { device.canTune }
        verify(exactly = 0) { preferences.performanceTuning }
    }

    @Test
    fun `a device that can tune shows the section and its profiles`() = runTest {
        every { preferences.performanceTuning } returns flowOf(true)
        every { repository.profiles } returns flowOf(listOf(quiet))
        every { repository.observeAssignment(any(), any()) } returns flowOf(null)
        val d = delegate()

        d.start(backgroundScope)
        drain()

        val state = d.state.value
        assertTrue(state.available)
        assertTrue(state.tuningEnabled)
        assertEquals(listOf("quiet"), state.profiles.map { it.id })
    }

    @Test
    fun `platforms sharing a slug list once, since a platform profile is keyed by slug`() = runTest {
        every { preferences.performanceTuning } returns flowOf(true)
        every { repository.profiles } returns flowOf(emptyList())
        every { repository.observeAssignment(any(), any()) } returns flowOf(null)
        every { repository.observeTier(any()) } returns flowOf(emptyMap())
        val d = delegate(
            listOf(platform(1, "nes", "NES"), platform(2, "nes", "Famicom"), platform(3, "snes", "SNES"))
        )

        d.start(backgroundScope)
        drain()

        assertEquals(listOf("nes", "snes"), d.state.value.platforms.map { it.slug })
    }
}
