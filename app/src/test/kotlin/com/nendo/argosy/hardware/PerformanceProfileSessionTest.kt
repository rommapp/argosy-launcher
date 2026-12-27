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
import com.nendo.argosy.data.repository.FakePerformanceProfileDao
import com.nendo.argosy.data.repository.PerformanceProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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
        val profiles = PerformanceProfileRepository(FakePerformanceProfileDao()) { 1_000L }
        profiles.saveProfile(quiet)
        autoState?.let { profiles.saveAutoTuning(it) }
        resolved?.let { profiles.assign(it.tier!!, ProfileScope(7, "psx", null, null).keyOf(it.tier!!)!!, it.profileId) }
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
        return Fixture(sessions, preferences, device, session, profiles)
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
        assertEquals(60, f.session.active.value?.profile?.autoTargetFps)
        advanceTimeBy(15_000)
        assertEquals("limits [1459200, 2054400, 2342400] 220000000", f.device.writes.last())

        assertEquals(true, f.session.setAuto(false))
        runCurrent()
        assertEquals("limits [1459200, 2054400, 2342400] 401000000", f.device.writes.last())
        assertNull(f.session.active.value?.profile?.autoTargetFps)
        assertEquals(60, f.profiles.getAutoTuning(7)?.targetFps)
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
        f.sessions.value = game()
        runCurrent()
        f.session.setAuto(true)
        runCurrent()
        advanceTimeBy(15_000)
        assertEquals(220_000_000, f.session.live.value?.gpuMaxHz)

        f.session.saveAsNew("Auto 60")

        val saved = f.profiles.getProfile("user:new")
        assertEquals(quiet.cpuMaxKhz, saved?.cpuMaxKhz)
        assertEquals(quiet.gpuMaxHz, saved?.gpuMaxHz)
        assertEquals(60, saved?.autoTargetFps)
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
        assertEquals(ProfileScope(7, "psx", "swanstation", null), f.session.saveTargets.value?.scope)

        f.sessions.value = game(start = 2)
        runCurrent()
        assertEquals(ProfileScope(7, "psx", null, "duckstation"), f.session.saveTargets.value?.scope)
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
    fun `a live edit saves the game's own settings, leaves the preset alone and ends with the session`() = runTest {
        val f = fixture()
        f.sessions.value = game()
        runCurrent()
        val edited = ClockLimits(listOf(1_459_200, 2_054_400, 2_092_800), 401_000_000)

        assertEquals(true, f.session.setLimits(edited))
        assertEquals(edited, f.session.live.value)
        assertEquals(edited, f.session.active.value?.profile?.limits)
        assertEquals(quiet, f.profiles.getProfile("quiet"))

        f.sessions.value = null
        runCurrent()
        assertNull(f.session.live.value)
        assertEquals("restore $before", f.device.writes.last())

        f.sessions.value = game(start = 2)
        runCurrent()
        assertEquals(edited, f.session.live.value)
    }

    private val low = ClockLimits(listOf(1_036_800, 1_420_800, 1_536_000), 220_000_000)

    private fun other(start: Long) =
        ActiveSession(gameId = 8, startTime = Instant.ofEpochSecond(start), emulatorPackage = "org.duckstation.duckstation")

    @Test
    fun `a game remembers This Game or All Games and gets its own settings back`() = runTest {
        val f = fixture(resolved = ResolvedProfile(ProfileTier.DEFAULT, "quiet", quiet))
        f.sessions.value = game()
        runCurrent()
        assertEquals(ProfileTier.DEFAULT, f.session.active.value?.tier)

        f.session.setThisGame(true)
        f.session.setLimits(low)
        f.session.setThisGame(false)
        assertEquals(quiet.limits, f.session.live.value)

        f.sessions.value = null
        runCurrent()
        f.sessions.value = game(start = 2)
        runCurrent()
        assertEquals(quiet.limits, f.session.live.value)

        f.session.setThisGame(true)
        assertEquals(low, f.session.live.value)
        f.sessions.value = null
        runCurrent()
        f.sessions.value = game(start = 3)
        runCurrent()
        assertEquals(low, f.session.live.value)
    }

    @Test
    fun `a game without its own settings drops the last game's, even with no gap between them`() = runTest {
        val f = fixture()
        f.sessions.value = game()
        runCurrent()
        f.sessions.value = other(start = 2)
        runCurrent()

        assertEquals(listOf("profile quiet", "restore $before"), f.device.writes)
        assertNull(f.session.active.value)
    }

    @Test
    fun `a change under All Games reaches the next game and not one with its own settings`() = runTest {
        val f = fixture()
        f.sessions.value = other(start = 1)
        runCurrent()
        f.session.setLimits(low)
        f.sessions.value = game(start = 2)
        runCurrent()
        assertEquals(quiet.limits, f.session.live.value)

        f.sessions.value = other(start = 3)
        runCurrent()
        assertEquals(low, f.session.live.value)
        assertEquals(listOf(quiet), f.profiles.profiles.first())
    }

    @Test
    fun `a preset used by one game comes back when it returns to This Game`() = runTest {
        val f = fixture()
        f.sessions.value = game()
        runCurrent()
        f.session.setThisGame(false)
        assertNull(f.session.active.value)

        f.session.setThisGame(true)
        assertEquals("quiet", f.session.active.value?.profileId)
    }

    @Test
    fun `a fan change is kept for This Game and becomes the device's own under All Games`() = runTest {
        val f = fixture()
        f.sessions.value = game()
        runCurrent()
        val fast = TuningRestorePoint("HIGH", 4, 30_000, 120)
        f.device.live = fast
        f.session.saveDeviceSettings()
        assertEquals(4, f.session.active.value?.profile?.fanMode)
        assertEquals(before, f.preferences.getTuningRestorePoint())

        f.session.setThisGame(false)
        f.session.saveDeviceSettings()
        assertEquals(fast, f.preferences.getTuningRestorePoint())
    }
    @Test
    fun `saving as a named profile captures the device's settings and uses it for the scope`() = runTest {
        val f = fixture()
        f.sessions.value = game()
        runCurrent()
        f.session.setLimits(low)

        assertEquals(true, f.session.saveAsNew("Quiet DinoCity"))

        val saved = PerformanceProfile(
            "user:new", "Quiet DinoCity", "kalama", "Retroid Pocket 6", low.cpuMaxKhz, low.gpuMaxHz,
            performanceMode = "HIGH", fanMode = 0, fanDuty = 25_000, refreshRateHz = 120
        )
        assertEquals(ResolvedProfile(ProfileTier.GAME, "user:new", saved), f.session.active.value)
        assertEquals("user:new", f.profiles.getAssignment(ProfileTier.GAME, "7"))
    }

    @Test
    fun `a device that cannot tune saves nothing as new`() = runTest {
        val f = fixture(resolved = null, device = FakeDevice(before, canTune = false))
        f.sessions.value = game()
        runCurrent()

        assertEquals(false, f.session.saveAsNew("x"))
        assertNull(f.profiles.getProfile("user:new"))
        assertNull(f.session.active.value)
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
        assertEquals(ResolvedProfile(ProfileTier.DEFAULT, "quiet", quiet), f.session.active.value)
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
