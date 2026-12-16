package com.nendo.argosy.hardware

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.model.AutoTuningGame
import com.nendo.argosy.hardware.autotune.TuningSampler
import com.nendo.argosy.hardware.autotune.TuningSnapshot
import com.nendo.argosy.data.streaming.StreamSessionManager
import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.data.model.ProfileScope
import com.nendo.argosy.data.model.ProfileTier
import com.nendo.argosy.data.model.ResolvedProfile
import com.nendo.argosy.data.preferences.PerformancePreferencesRepository
import com.nendo.argosy.data.preferences.TuningRestorePoint
import com.nendo.argosy.data.repository.PerformanceProfileRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant

class PerformanceProfileSessionTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val quiet = PerformanceProfile(
        id = "quiet",
        name = "Quiet",
        board = "kalama",
        deviceModel = "Retroid Pocket 6",
        cpuMaxKhz = listOf(1_459_200, 2_054_400, 2_342_400),
        gpuMaxHz = 401_000_000,
        performanceMode = "STANDARD",
        fanMode = 1
    )
    private val before = TuningRestorePoint("HIGH", 0, 25_000, 120)

    private class FakeSampler : TuningSampler {
        override fun sample(layer: String?): TuningSnapshot? = null
        override fun resolveLayer(windowMatches: (String) -> Boolean): String? = null
    }

    private class FakeDevice(
        var live: TuningRestorePoint,
        var restores: Boolean = true,
        override val canTune: Boolean = true,
        override val steps: ClockSteps? = null
    ) : TuningDevice {
        val writes = mutableListOf<String>()
        override val board = "kalama"
        override val deviceModel = "Retroid Pocket 6"
        override val fingerprint = "retroid/kalama:14|5.15"
        override val stock = ClockLimits(listOf(2_016_000, 2_803_200, 3_187_200), 680_000_000)
        override fun applyLimits(limits: ClockLimits): Boolean {
            writes += "limits ${limits.cpuMaxKhz} ${limits.gpuMaxHz}"
            return true
        }
        override fun usable(profile: PerformanceProfile) = true
        override fun snapshot() = live
        override suspend fun applyProfile(profile: PerformanceProfile): Boolean {
            writes += "profile ${profile.id}"
            return true
        }
        override suspend fun restore(point: TuningRestorePoint): Boolean {
            writes += "restore $point"
            return restores
        }
        override fun clearLimits(): Boolean {
            writes += "stock limits"
            return true
        }
    }

    private class Fixture(
        val sessions: MutableStateFlow<ActiveSession?>,
        val preferences: PerformancePreferencesRepository,
        val device: FakeDevice,
        val session: PerformanceProfileSession,
        val scopes: MutableList<ProfileScope>,
        val profiles: PerformanceProfileRepository
    )

    private suspend fun TestScope.fixture(
        resolved: ResolvedProfile? = ResolvedProfile(ProfileTier.GAME, "quiet", quiet),
        tuning: Boolean = true,
        restorePoint: TuningRestorePoint? = null,
        device: FakeDevice = FakeDevice(before),
        initial: ActiveSession? = null,
        autoState: AutoTuningGame? = null,
        sampler: TuningSampler = FakeSampler()
    ): Fixture {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val file = File(folder.newFolder(), "perf.preferences_pb")
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(dispatcher)) { file }
        val preferences = PerformancePreferencesRepository(store)
        preferences.setPerformanceTuning(tuning)
        preferences.setTuningRestorePoint(restorePoint)
        val scopes = mutableListOf<ProfileScope>()
        val scopeSlot = slot<ProfileScope>()
        val profiles = mockk<PerformanceProfileRepository> {
            coEvery { resolve(capture(scopeSlot), any()) } answers { scopes += scopeSlot.captured; resolved }
            coEvery { getProfile(any()) } answers { quiet.takeIf { it.id == firstArg<String>() } }
            every { this@mockk.profiles } returns flowOf(listOf(quiet))
            var stored = autoState
            coEvery { getAutoTuning(any()) } answers { stored }
            coEvery { saveAutoTuning(any()) } answers { stored = firstArg() }
        }
        val sessions = MutableStateFlow(initial)
        val session = PerformanceProfileSession(
            sessions,
            { s ->
                val emulator = if (s.coreName == null && s.emulatorPackage == "org.duckstation.duckstation") {
                    "duckstation"
                } else {
                    null
                }
                SaveTargets(ProfileScope(s.gameId, "psx", s.coreName, emulator), "Dino City", s.coreName, emulator, "PlayStation")
            },
            profiles,
            preferences,
            device,
            dispatcher,
            samplerFor = { sampler },
            autoDispatcher = dispatcher,
            clock = { testScheduler.currentTime },
            newId = { "user:new" }
        )
        session.start(backgroundScope)
        runCurrent()
        return Fixture(sessions, preferences, device, session, scopes, profiles)
    }

    private fun game(start: Long = 1, pkg: String = "org.duckstation.duckstation", core: String? = null) =
        ActiveSession(gameId = 7, startTime = Instant.ofEpochSecond(start), emulatorPackage = pkg, coreName = core)

    private val kalamaSteps = ClockSteps(
        cpuGroups = listOf(
            CpuGroupSteps(listOf(0, 1, 2), listOf(1_036_800, 1_459_200, 2_016_000)),
            CpuGroupSteps(listOf(3, 4, 5, 6), listOf(1_420_800, 2_054_400, 2_803_200)),
            CpuGroupSteps(listOf(7), listOf(1_536_000, 2_342_400, 3_187_200))
        ),
        gpuHz = listOf(220_000_000, 401_000_000, 680_000_000)
    )

    private class SteadySampler : TuningSampler {
        override fun resolveLayer(windowMatches: (String) -> Boolean) = "SurfaceView[game](BLAST)#1"
        override fun sample(layer: String?) = TuningSnapshot(
            cpuJiffies = emptyMap(),
            gpuBusyPercent = 50,
            cpuCurKhz = listOf(1_459_200, 2_054_400, 2_342_400),
            gpuHz = 401_000_000,
            presentTimesNs = List(61) { it * 16_666_667L },
            refreshPeriodNs = 8_333_333
        )
    }

    private fun autoFixtureDevice() = FakeDevice(before, steps = kalamaSteps)

    @Test
    fun `Auto starts under the active profile as its ceiling and off puts the profile's limits back`() = runTest {
        val f = fixture(device = autoFixtureDevice(), sampler = SteadySampler())
        f.sessions.value = game()
        runCurrent()

        assertEquals(true, f.session.setAuto(true))
        runCurrent()
        assertEquals("limits [1459200, 2054400, 2342400] 401000000", f.device.writes.last())
        assertEquals(true, f.profiles.getAutoTuning(7)?.enabled)
        advanceTimeBy(15_000)
        assertEquals("limits [1459200, 2054400, 2342400] 220000000", f.device.writes.last())

        assertEquals(true, f.session.setAuto(false))
        runCurrent()
        assertEquals("limits [1459200, 2054400, 2342400] 401000000", f.device.writes.last())
        val stored = f.profiles.getAutoTuning(7)
        assertEquals(false, stored?.enabled)
        assertEquals(60, stored?.targetFps)
    }

    @Test
    fun `Auto holds its clocks while the game is paused behind a menu and resumes after`() = runTest {
        val f = fixture(device = autoFixtureDevice(), sampler = SteadySampler())
        f.sessions.value = game()
        runCurrent()
        f.session.setAuto(true)
        runCurrent()
        val atStart = f.device.writes.last()

        f.session.reportMenuPause(7, true)
        advanceTimeBy(15_000)
        assertEquals(atStart, f.device.writes.last())

        f.session.reportMenuPause(7, false)
        advanceTimeBy(15_000)
        assertEquals("limits [1459200, 2054400, 2342400] 220000000", f.device.writes.last())
    }

    @Test
    fun `a 60 fps game drops a remembered 120 target to 60 and offers nothing above it`() = runTest {
        val remembered = AutoTuningGame(7, true, 120, "kalama", "retroid/kalama:14|5.15", null, null)
        val f = fixture(device = autoFixtureDevice(), sampler = SteadySampler(), autoState = remembered)
        f.sessions.value = game()
        runCurrent()

        f.session.reportContentFps(7, 60)
        runCurrent()

        val panel = f.session.panel.first()?.auto
        assertEquals(60, panel?.targetFps)
        assertEquals(listOf(30, 40, 45, 60), panel?.targets)
        assertEquals(60, f.profiles.getAutoTuning(7)?.targetFps)
    }

    @Test
    fun `a game with black frame insertion reports no bound and keeps every target`() = runTest {
        val f = fixture(device = autoFixtureDevice(), sampler = SteadySampler())
        f.sessions.value = game()
        runCurrent()

        f.session.reportContentFps(7, null)
        runCurrent()

        assertEquals(AutoPanel.TARGETS_FPS, f.session.panel.first()?.auto?.targets)
    }

    @Test
    fun `a frame rate reported just before the session starts still caps it`() = runTest {
        val f = fixture(device = autoFixtureDevice(), sampler = SteadySampler())
        f.session.reportContentFps(7, 30)
        runCurrent()
        f.sessions.value = game()
        runCurrent()

        val panel = f.session.panel.first()?.auto
        assertEquals(listOf(30), panel?.targets)
        assertEquals(30, panel?.targetFps)
    }

    @Test
    fun `another game's frame rate leaves the running game alone`() = runTest {
        val f = fixture(device = autoFixtureDevice(), sampler = SteadySampler())
        f.sessions.value = game()
        runCurrent()

        f.session.reportContentFps(99, 30)
        runCurrent()

        assertEquals(AutoPanel.TARGETS_FPS, f.session.panel.first()?.auto?.targets)
    }

    @Test
    fun `an ended session forgets its frame rate, so an external emulator keeps every target`() = runTest {
        val f = fixture(device = autoFixtureDevice(), sampler = SteadySampler())
        f.sessions.value = game()
        runCurrent()
        f.session.reportContentFps(7, 30)
        runCurrent()
        f.sessions.value = null
        runCurrent()
        f.sessions.value = game(start = 999)
        runCurrent()

        assertEquals(AutoPanel.TARGETS_FPS, f.session.panel.first()?.auto?.targets)
    }

    @Test
    fun `a game remembered with Auto on resumes it, and memory from another ceiling is dropped`() = runTest {
        val remembered = AutoTuningGame(7, true, 45, "kalama", "retroid/kalama:14|5.15", "other:1:2", "0,50,3;-;-;-|0;-;-;-")
        val f = fixture(device = autoFixtureDevice(), sampler = SteadySampler(), autoState = remembered)
        f.sessions.value = game()
        runCurrent()

        val panel = f.session.panel.first()?.auto
        assertEquals(true, panel?.enabled)
        assertEquals(45, panel?.targetFps)
        assertNull(f.profiles.getAutoTuning(7)?.memory)
    }

    @Test
    fun `saving with Auto on keeps the ceiling and the target, not the clocks Auto is holding`() = runTest {
        val f = fixture(device = autoFixtureDevice(), sampler = SteadySampler())
        val saved = slot<PerformanceProfile>()
        coEvery { f.profiles.saveProfile(capture(saved)) } answers { }
        f.sessions.value = game()
        runCurrent()
        f.session.setAuto(true)
        runCurrent()
        advanceTimeBy(15_000)
        assertEquals(220_000_000, f.session.live.value?.gpuMaxHz)

        f.session.saveAsNew("Auto 60")

        assertEquals(quiet.cpuMaxKhz, saved.captured.cpuMaxKhz)
        assertEquals(quiet.gpuMaxHz, saved.captured.gpuMaxHz)
        assertEquals(60, saved.captured.autoTargetFps)
    }

    @Test
    fun `a session applies its profile and its end puts the device back`() = runTest {
        val f = fixture()

        f.sessions.value = game()
        runCurrent()
        assertEquals(listOf("profile quiet"), f.device.writes)
        assertEquals(before, f.preferences.getTuningRestorePoint())
        assertEquals("quiet", f.session.active.value?.profileId)

        f.device.live = TuningRestorePoint("STANDARD", 1, 25_000, 120)
        f.sessions.value = null
        runCurrent()
        assertEquals(listOf("profile quiet", "restore $before"), f.device.writes)
        assertNull(f.preferences.getTuningRestorePoint())
        assertNull(f.session.active.value)
    }

    @Test
    fun `the scope carries the core for cores and the emulator for standalone emulators`() = runTest {
        val f = fixture()

        f.sessions.value = game(core = "swanstation", pkg = "com.nendo.argosy.builtin")
        runCurrent()
        f.sessions.value = null
        runCurrent()
        f.sessions.value = game(start = 2)
        runCurrent()

        assertEquals(
            listOf(
                ProfileScope(7, "psx", "swanstation", null),
                ProfileScope(7, "psx", null, "duckstation")
            ),
            f.scopes
        )
    }

    @Test
    fun `nothing is written while tuning is off or nothing is assigned`() = runTest {
        val off = fixture(tuning = false)
        off.sessions.value = game()
        runCurrent()

        val unassigned = fixture(resolved = null)
        unassigned.sessions.value = game()
        runCurrent()
        unassigned.sessions.value = null
        runCurrent()

        assertEquals(emptyList<String>(), off.device.writes + unassigned.device.writes)
        assertNull(unassigned.preferences.getTuningRestorePoint())
    }

    @Test
    fun `stock clears the limits and leaves the base alone`() = runTest {
        val f = fixture(resolved = ResolvedProfile(ProfileTier.PLATFORM, PerformanceProfile.STOCK_ID, null))

        f.sessions.value = game()
        runCurrent()

        assertEquals(listOf("stock limits"), f.device.writes)
        assertEquals(before, f.preferences.getTuningRestorePoint())
    }

    @Test
    fun `a restore point left by a dead process is restored at startup`() = runTest {
        val f = fixture(restorePoint = before)

        assertEquals(listOf("restore $before"), f.device.writes)
        assertNull(f.preferences.getTuningRestorePoint())
    }

    @Test
    fun `a session resumed by a new process keeps the original restore point`() = runTest {
        val tuned = TuningRestorePoint("STANDARD", 1, 25_000, 120)
        val f = fixture(restorePoint = before, device = FakeDevice(tuned), initial = game())

        assertEquals(listOf("profile quiet"), f.device.writes)
        assertEquals(before, f.preferences.getTuningRestorePoint())
    }

    @Test
    fun `a failed restore keeps the restore point for the next try`() = runTest {
        val f = fixture(device = FakeDevice(before, restores = false))

        f.sessions.value = game()
        runCurrent()
        f.sessions.value = null
        runCurrent()

        assertEquals(before, f.preferences.getTuningRestorePoint())
    }

    @Test
    fun `stream sessions and updates within one session apply nothing more`() = runTest {
        val f = fixture()

        f.sessions.value = game(pkg = StreamSessionManager.STREAM_PACKAGE)
        runCurrent()
        f.sessions.value = null
        runCurrent()
        f.sessions.value = game(start = 3)
        runCurrent()
        f.sessions.value = game(start = 3).copy(channelName = "main")
        runCurrent()

        assertEquals(listOf("profile quiet"), f.device.writes)
    }

    @Test
    fun `a live edit keeps the active profile, records a restore point and ends with the session`() = runTest {
        val f = fixture()
        f.sessions.value = game()
        runCurrent()
        val edited = ClockLimits(listOf(1_459_200, 2_054_400, 2_092_800), 401_000_000)

        assertEquals(true, f.session.setLimits(edited))
        assertEquals(edited, f.session.live.value)
        assertEquals("quiet", f.session.active.value?.profileId)

        f.sessions.value = null
        runCurrent()
        assertNull(f.session.live.value)
        assertEquals("restore $before", f.device.writes.last())
    }

    @Test
    fun `saving live edits as new captures the base and assigning keys the running session`() = runTest {
        val f = fixture(resolved = null)
        val saved = slot<PerformanceProfile>()
        coEvery { f.profiles.saveProfile(capture(saved)) } returns Unit
        coEvery { f.profiles.assign(any(), any(), any()) } returns Unit
        f.sessions.value = game(core = "swanstation", pkg = "com.nendo.argosy.builtin")
        runCurrent()
        val edited = ClockLimits(listOf(1_459_200, 2_054_400, 2_092_800), 401_000_000)
        f.session.setLimits(edited)

        assertEquals(true, f.session.saveAsNew("Quiet DinoCity"))
        assertEquals(true, f.session.assignActive(ProfileTier.CORE))

        assertEquals(
            PerformanceProfile(
                "user:new", "Quiet DinoCity", "kalama", "Retroid Pocket 6", edited.cpuMaxKhz, edited.gpuMaxHz,
                performanceMode = "HIGH", fanMode = 0, fanDuty = 25_000, refreshRateHz = 120
            ),
            saved.captured
        )
        io.mockk.coVerify { f.profiles.assign(ProfileTier.CORE, "swanstation", "user:new") }
        assertEquals(ResolvedProfile(ProfileTier.CORE, "user:new", saved.captured), f.session.active.value)
        assertEquals(false, f.session.assignActive(ProfileTier.EMULATOR))
    }

    @Test
    fun `a pick made while an assignment saves keeps the new pick`() = runTest {
        val f = fixture()
        f.sessions.value = game()
        runCurrent()
        assertEquals("quiet", f.session.active.value?.profileId)
        val saving = CompletableDeferred<Unit>()
        coEvery { f.profiles.assign(any(), any(), any()) } coAnswers { saving.await() }

        val assigning = async { f.session.assignActive(ProfileTier.PLATFORM) }
        runCurrent()
        assertEquals(true, f.session.pick(PerformanceProfile.STOCK_ID))
        saving.complete(Unit)

        assertEquals(true, assigning.await())
        assertEquals(ResolvedProfile(null, PerformanceProfile.STOCK_ID, null), f.session.active.value)
    }

    @Test
    fun `a pick made while an update saves keeps the new pick`() = runTest {
        val f = fixture()
        f.sessions.value = game()
        runCurrent()
        assertEquals("quiet", f.session.active.value?.profileId)
        val saving = CompletableDeferred<Unit>()
        coEvery { f.profiles.saveProfile(any()) } coAnswers { saving.await() }

        val updating = async { f.session.updateActive() }
        runCurrent()
        assertEquals(true, f.session.pick(PerformanceProfile.STOCK_ID))
        saving.complete(Unit)

        assertEquals(true, updating.await())
        assertEquals(ResolvedProfile(null, PerformanceProfile.STOCK_ID, null), f.session.active.value)
    }

    @Test
    fun `a session that ends while a new profile saves leaves nothing active`() = runTest {
        val f = fixture()
        f.sessions.value = game()
        runCurrent()
        val saving = CompletableDeferred<Unit>()
        coEvery { f.profiles.saveProfile(any()) } coAnswers { saving.await() }

        val saved = async { f.session.saveAsNew("Late") }
        runCurrent()
        f.sessions.value = null
        runCurrent()
        assertEquals(null, f.session.active.value)
        saving.complete(Unit)

        assertEquals(true, saved.await())
        assertEquals(null, f.session.active.value)
    }

    @Test
    fun `a device that cannot tune saves nothing as new`() = runTest {
        val f = fixture(resolved = null, device = FakeDevice(before, canTune = false))
        coEvery { f.profiles.saveProfile(any()) } returns Unit
        f.sessions.value = game()
        runCurrent()
        val activeBefore = f.session.active.value

        assertEquals(false, f.session.saveAsNew("x"))

        io.mockk.coVerify(exactly = 0) { f.profiles.saveProfile(any()) }
        assertEquals(activeBefore, f.session.active.value)
    }

    @Test
    fun `switching tuning off mid-session puts the device back at once`() = runTest {
        val f = fixture()
        f.sessions.value = game()
        runCurrent()

        f.preferences.setPerformanceTuning(false)
        runCurrent()

        assertEquals(listOf("profile quiet", "restore $before"), f.device.writes)
        assertNull(f.preferences.getTuningRestorePoint())
        assertNull(f.session.active.value)
    }

    @Test
    fun `a picked profile applies by hand and stock reads back as stock limits`() = runTest {
        val f = fixture(resolved = null)

        assertEquals(true, f.session.pick("quiet"))
        assertEquals(ResolvedProfile(null, "quiet", quiet), f.session.active.value)
        assertEquals(before, f.preferences.getTuningRestorePoint())

        assertEquals(true, f.session.pick(PerformanceProfile.STOCK_ID))
        assertEquals(f.device.stock, f.session.live.value)
        assertNull(f.session.panel.first())
        assertEquals(listOf("profile quiet", "stock limits"), f.device.writes)
    }

    @Test
    fun `a restore point with nothing captured still marks the profile applied`() = runTest {
        val empty = TuningRestorePoint(null, null, null, null)
        val f = fixture(device = FakeDevice(empty))

        f.sessions.value = game()
        runCurrent()

        assertEquals(empty, f.preferences.getTuningRestorePoint())
    }
}
