package com.nendo.argosy.ui.screens.common

import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.nendo.argosy.DualScreenManager
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.data.emulator.ExternalSessionStart
import com.nendo.argosy.data.emulator.LaunchOrigin
import com.nendo.argosy.data.emulator.LaunchProgressTracker
import com.nendo.argosy.data.emulator.LaunchResult
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.emulator.SaveConflictEvent
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.domain.model.LaunchProgress
import com.nendo.argosy.domain.model.LaunchStep
import com.nendo.argosy.domain.model.SyncProgress
import com.nendo.argosy.domain.usecase.game.LaunchGameUseCase
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

class GameLaunchDelegateTest {

    private val holdMs = ComponentDefaults.LaunchOverlay.veilMs.toLong()
    private val gameId = 7L
    private val intent: Intent = mockk(relaxed = true)
    private val options: Bundle = mockk()
    private val game: GameEntity = mockk(relaxed = true)
    private val gameRepository: GameRepository = mockk(relaxed = true)
    private val launchGameUseCase: LaunchGameUseCase = mockk()
    private val playSessionTracker: PlaySessionTracker = mockk(relaxed = true)
    private val emulatorResolver: com.nendo.argosy.data.emulator.EmulatorResolver = mockk(relaxed = true)
    private val preLaunchRecapStep: PreLaunchRecapStep = mockk()
    private val resolver: EmulatorLaunchTargetResolver = mockk()
    private val manager: DualScreenManager = mockk()
    private val syncOverlayState = MutableStateFlow<SyncOverlayState?>(null)
    private val sessionEndRunning = MutableStateFlow(false)
    private val trackerSessionEnding = MutableStateFlow(false)
    private val sessionConflict = MutableStateFlow<SaveConflictEvent?>(null)
    private val sessionEndCoordinator: SessionEndCoordinator = mockk(relaxed = true)
    private val gameLauncher: com.nendo.argosy.data.emulator.GameLauncher = mockk(relaxed = true) {
        coEvery { memcardQuestion(any()) } returns null
    }
    private val permissionWatch: com.nendo.argosy.data.permissions.PermissionWatch = mockk {
        coEvery { clearForLaunch() } returns true
    }
    private val connectedControllerTracker: com.nendo.argosy.core.input.ConnectedControllerTracker = mockk(relaxed = true) {
        every { activeDevice() } returns null
    }

    @Before
    fun setUp() {
        every { intent.component } returns null
        every { game.id } returns gameId
        every { game.title } returns "Game"
        coEvery { gameRepository.getById(gameId) } returns game
        every { playSessionTracker.activeSession } returns MutableStateFlow(null)
        every { playSessionTracker.sessionEnding } returns trackerSessionEnding
        every { playSessionTracker.pendingSessionConflict } returns sessionConflict
        coEvery { emulatorResolver.getEmulatorPackageForGame(any(), any(), any()) } returns null
        coEvery { preLaunchRecapStep.run(any(), any(), any()) } returns true
        coEvery { resolver.launchOptionsFor(gameId, any(), any()) } returns options
        every { manager.startGame(any()) } returns Result.success(Unit)
        DualScreenManagerHolder.instance = manager
        every { sessionEndCoordinator.syncOverlayState } returns syncOverlayState
        every { sessionEndCoordinator.sessionEndRunning } returns sessionEndRunning
    }

    @After
    fun tearDown() {
        DualScreenManagerHolder.instance = null
        com.nendo.argosy.data.emulator.CustomEmulatorOverlays.clear()
    }

    private fun TestScope.tracker() = spyk(LaunchProgressTracker(backgroundScope))

    private fun TestScope.router() = GameStartRouter(mockk<Context>(relaxed = true), resolver, playSessionTracker, backgroundScope)

    private fun useCaseReturns(result: LaunchResult) {
        coEvery {
            launchGameUseCase(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns result
    }

    private fun backgroundGameLaunch(): BackgroundGameLaunch = mockk {
        coEvery { findLive(any(), any(), any()) } returns null
        coEvery { keepsAlive(any()) } returns false
        coEvery { clearForLaunch(any(), any()) } returns BackgroundGameLaunch.Clear.NOT_RUNNING
        coEvery { makeRoomForBuiltIn(any(), any()) } returns true
        coEvery { closeSlotHolding(any(), any()) } returns true
    }

    private fun delegate(
        tracker: LaunchProgressTracker,
        router: GameStartRouter,
        background: BackgroundGameLaunch = backgroundGameLaunch(),
        preferences: com.nendo.argosy.data.preferences.SyncPreferencesRepository = mockk(relaxed = true),
        builtinPreferences: com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository = mockk(relaxed = true),
        variants: com.nendo.argosy.data.emulator.VariantResolver = mockk { coEvery { resolveVariant(any()) } returns null },
        fileAccess: com.nendo.argosy.data.storage.FileAccessLayer = mockk(relaxed = true),
        treeGrants: List<com.nendo.argosy.data.emulator.GrantedTree>? = null,
        platformRoots: List<java.io.File> = emptyList()
    ) = GameLaunchDelegate(
        slotRegistry = com.nendo.argosy.libretro.slot.SlotRegistry(),
        application = mockk(relaxed = true),
        gameRepository = gameRepository,
        emulatorResolver = emulatorResolver,
        syncPreferencesRepository = preferences,
        builtinEmulatorPreferencesRepository = builtinPreferences,
        launchGameUseCase = launchGameUseCase,
        launchSaveStep = LaunchSaveStep(
            emulatorResolver = emulatorResolver,
            emulatorSetupCheck = com.nendo.argosy.data.emulator.EmulatorSetupCheck(
                fileAccess,
                mockk { coEvery { treesHeldBy(any()) } returns treeGrants },
                mockk { coEvery { romRootsForPlatform(any(), any()) } returns platformRoots }
            ),
            saveFolderMismatchCheck = mockk { coEvery { find(any(), any(), any()) } returns null },
            launchWithSyncUseCase = mockk(relaxed = true),
            resolveLaunchSaveConflict = mockk(relaxed = true)
        ),
        runningSessionEnd = RunningSessionEnd(sessionEndCoordinator, playSessionTracker, tracker, background, gameLauncher),
        playSessionTracker = playSessionTracker,
        gameLauncher = gameLauncher,
        hapticManager = mockk(relaxed = true),
        notificationManager = mockk(relaxed = true),
        sessionEndCoordinator = sessionEndCoordinator,
        activeSaveRepository = mockk(relaxed = true),
        launchVersions = LaunchVersions(variants, gameLauncher, gameRepository, SaveVersionKeys(mockk(), mockk { coEvery { getById(any()) } returns null })),
        emulatorSaveConfigRepository = mockk(relaxed = true),
        retroAchievementsRepository = mockk(relaxed = true),
        getUnifiedSavesUseCase = mockk(relaxed = true),
        launchProgressTracker = tracker,
        launchHandoff = LaunchHandoff(
            tracker, mockk(relaxed = true), router, playSessionTracker, mockk(relaxed = true),
            com.nendo.argosy.ui.components.launch.LaunchHeroOrigins(), holdMs, { null }
        ),
        connectedControllerTracker = connectedControllerTracker,
        preLaunchRecapStep = preLaunchRecapStep,
        backgroundGameLaunch = background,
        permissionWatch = permissionWatch,
        romMRepository = mockk(relaxed = true),
        gameScreenMemory = mockk(relaxed = true),
        launchLedColors = mockk(relaxed = true)
    )

    @Test
    fun `a fresh built-in start closes the slot already running the game before launching`() = runTest {
        useCaseReturns(LaunchResult.Success(intent))
        coEvery { emulatorResolver.getEmulatorPackageForGame(any(), any(), any()) } returns
            com.nendo.argosy.data.emulator.EmulatorRegistry.BUILTIN_PACKAGE
        val background = backgroundGameLaunch()

        launchFresh(delegate(tracker(), router(), background))
        runCurrent()

        coVerifyOrder {
            background.closeSlotHolding(gameId, any())
            launchGameUseCase(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `a fresh built-in start is refused while the running copy will not close`() = runTest {
        useCaseReturns(LaunchResult.Success(intent))
        coEvery { emulatorResolver.getEmulatorPackageForGame(any(), any(), any()) } returns
            com.nendo.argosy.data.emulator.EmulatorRegistry.BUILTIN_PACKAGE
        val background = backgroundGameLaunch()
        coEvery { background.closeSlotHolding(any(), any()) } returns false
        var refused = false

        launchFresh(delegate(tracker(), router(), background), onLaunchFailed = { refused = true })
        runCurrent()

        assertTrue(refused)
        coVerify(exactly = 0) {
            launchGameUseCase(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `a resume that starts the built-in game fresh closes the slot already running it first`() = runTest {
        coEvery { emulatorResolver.getEmulatorPackageForGame(any(), any(), any()) } returns
            com.nendo.argosy.data.emulator.EmulatorRegistry.BUILTIN_PACKAGE
        val background = backgroundGameLaunch()
        coEvery { background.closeSlotHolding(any(), any()) } returns false
        var refused = false

        launchGame(delegate(tracker(), router(), background), onLaunchFailed = { refused = true })
        runCurrent()

        assertTrue(refused)
        coVerify { background.closeSlotHolding(gameId, any()) }
    }

    @Test
    fun `resume hardcore never resumes a casual copy left running`() = runTest {
        coEvery { emulatorResolver.getEmulatorPackageForGame(any(), any(), any()) } returns
            com.nendo.argosy.data.emulator.EmulatorRegistry.BUILTIN_PACKAGE
        val background = backgroundGameLaunch()
        val casualCopy = com.nendo.argosy.data.emulator.background.RunningApp(
            taskId = 7, packageName = com.nendo.argosy.data.emulator.EmulatorRegistry.BUILTIN_PACKAGE,
            displayId = 0, rssKb = null, game = null, runStartedAtMillis = null, hardcore = false, slotIndex = 1
        )
        coEvery { background.findLive(gameId, any(), any()) } returns casualCopy
        coEvery { background.closeSlotHolding(any(), any()) } returns false

        delegate(tracker(), router(), background).launchGame(
            this,
            LaunchRequest(GameStart(gameId), launchMode = com.nendo.argosy.libretro.LaunchMode.RESUME_HARDCORE)
        )
        runCurrent()

        coVerify(exactly = 0) { background.resume(any(), any(), any(), any()) }
        coVerify { background.closeSlotHolding(gameId, any()) }
    }

    @Test
    fun `a hardcore built-in launch goes to a free game slot`() = runTest {
        every { intent.component } returns mockk<android.content.ComponentName> {
            every { className } returns com.nendo.argosy.libretro.LibretroActivity::class.java.name
        }
        every { intent.getStringExtra(com.nendo.argosy.libretro.LibretroActivity.EXTRA_PLATFORM_SLUG) } returns "snes"
        useCaseReturns(LaunchResult.Success(intent))
        coEvery { emulatorResolver.getEmulatorPackageForGame(any(), any(), any()) } returns
            com.nendo.argosy.data.emulator.EmulatorRegistry.BUILTIN_PACKAGE

        launchFresh(
            delegate(tracker(), router()),
            launchMode = com.nendo.argosy.libretro.LaunchMode.NEW_HARDCORE
        )
        runCurrent()

        verify { intent.putExtra(com.nendo.argosy.libretro.LaunchMode.EXTRA_LAUNCH_MODE, "NEW_HARDCORE") }
        verify(exactly = 1) {
            intent.setClass(any(), com.nendo.argosy.libretro.slot.GameSlots.activities.first())
        }
    }

    private fun TestScope.launchFresh(
        delegate: GameLaunchDelegate,
        launchMode: com.nendo.argosy.libretro.LaunchMode? = null,
        onFailure: (Throwable) -> Unit = {},
        onProblem: (LaunchResult) -> Boolean = { false },
        onLaunchFailed: () -> Unit = {}
    ) = delegate.launchFresh(
        this,
        LaunchRequest(GameStart(gameId, onFailure = onFailure), launchMode = launchMode),
        callbacks = LaunchCallbacks(onProblem, onLaunchFailed)
    )

    private fun syncOff(): com.nendo.argosy.data.preferences.SyncPreferencesRepository = mockk(relaxed = true) {
        every { preferences } returns kotlinx.coroutines.flow.flowOf(
            com.nendo.argosy.data.preferences.SyncPreferences(saveSyncEnabled = false, secureSaves = false)
        )
    }

    private val discs = listOf(
        com.nendo.argosy.data.emulator.DiscOption("disc1.chd", "/roms/disc1.chd", 1),
        com.nendo.argosy.data.emulator.DiscOption("disc2.chd", "/roms/disc2.chd", 2)
    )

    @Test
    fun `both launches publish the disc question and the picked disc starts with savesPrepared`() = runTest {
        val launches = listOf<TestScope.(GameLaunchDelegate) -> Unit>({ launchGame(it) }, { launchFresh(it) })
        for (launch in launches) {
            useCaseReturns(LaunchResult.SelectDisc(gameId, discs))
            val delegate = delegate(tracker(), router(), preferences = syncOff())

            launch(delegate)
            runCurrent()
            assertEquals(discs, delegate.discPickerState.value?.discs)

            useCaseReturns(LaunchResult.Success(intent))
            delegate.selectDisc(this, "/roms/disc2.chd")
            runCurrent()

            assertNull(delegate.discPickerState.value)
        }
        coVerify(exactly = 2) {
            launchGameUseCase(
                gameId = gameId,
                selectedDiscPath = "/roms/disc2.chd",
                allowVariantPrompt = false,
                savesPrepared = true,
                sessionAtWindow = true
            )
        }
    }

    @Test
    fun `a new hardcore game keeps its mode through the disc question`() = runTest {
        useCaseReturns(LaunchResult.SelectDisc(gameId, discs))
        val delegate = delegate(tracker(), router())
        launchFresh(delegate, launchMode = com.nendo.argosy.libretro.LaunchMode.NEW_HARDCORE)
        runCurrent()

        useCaseReturns(LaunchResult.Success(intent))
        delegate.selectDisc(this, "/roms/disc1.chd")
        runCurrent()

        verify(exactly = 1) { intent.putExtra(com.nendo.argosy.libretro.LaunchMode.EXTRA_LAUNCH_MODE, "NEW_HARDCORE") }
    }

    @Test
    fun `dismissing the disc question reports the launch as failed once`() = runTest {
        useCaseReturns(LaunchResult.SelectDisc(gameId, discs))
        val delegate = delegate(tracker(), router())
        var failedCalls = 0
        launchFresh(delegate, onLaunchFailed = { failedCalls++ })
        runCurrent()

        delegate.dismissDiscPicker()
        delegate.dismissDiscPicker()

        assertNull(delegate.discPickerState.value)
        assertEquals(1, failedCalls)
    }

    @Test
    fun `a problem the screen answers ends either launch once and one it declines does too`() = runTest {
        val refusal = LaunchResult.MissingDiscs(listOf(2))
        useCaseReturns(refusal)
        for (answered in listOf(true, false)) {
            val seen = mutableListOf<LaunchResult>()
            var failedCalls = 0
            val onProblem = { result: LaunchResult -> seen += result; answered }

            launchFresh(delegate(tracker(), router()), onProblem = onProblem, onLaunchFailed = { failedCalls++ })
            runCurrent()
            delegate(tracker(), router(), preferences = syncOff()).launchGame(
                this, LaunchRequest(GameStart(gameId)), callbacks = LaunchCallbacks(onProblem) { failedCalls++ }
            )
            runCurrent()

            assertEquals(listOf<LaunchResult>(refusal, refusal), seen)
            assertEquals(2, failedCalls)
        }
    }

    @Test
    fun `a successful launch publishes launching, requests the window once after the veil, and frees the tracker`() = runTest {
        useCaseReturns(LaunchResult.Success(intent))
        val tracker = tracker()
        val router = router()

        launchFresh(delegate(tracker, router))
        runCurrent()

        assertEquals(LaunchStep.Launching, tracker.progress.value?.step)
        verify(exactly = 0) { manager.startGame(any()) }

        advanceTimeBy(holdMs)
        runCurrent()

        verify(exactly = 1) { manager.startGame(GameLaunchRequest(intent, options)) }
        verify(exactly = 1) { tracker.finish(any(), true) }
        verify(exactly = 0) { tracker.finish(any(), false) }
        assertNotNull(tracker.begin(gameId, "Game"))
    }

    @Test
    fun `a launch over a stream session ends it without stopping a package for it`() = runTest {
        useCaseReturns(LaunchResult.Success(intent))
        every { playSessionTracker.activeSession } returns MutableStateFlow(
            com.nendo.argosy.data.emulator.ActiveSession(
                gameId = 9L,
                startTime = Instant.EPOCH,
                emulatorPackage = com.nendo.argosy.data.streaming.StreamSessionManager.STREAM_PACKAGE
            )
        )
        coEvery { playSessionTracker.endSession(any(), any()) } returns com.nendo.argosy.data.emulator.SessionEndResult.Skipped
        val tracker = tracker()

        launchFresh(delegate(tracker, router()))
        runCurrent()

        coVerify(exactly = 1) { playSessionTracker.endSession(any(), any()) }
        coVerify(exactly = 0) {
            gameLauncher.forceStopEmulator(com.nendo.argosy.data.streaming.StreamSessionManager.STREAM_PACKAGE)
        }
    }

    @Test
    fun `an external launch defers its session to the handoff, which starts it once the window is requested`() = runTest {
        val session = ExternalSessionStart(gameId, "org.citra.emu", null, null, LaunchOrigin.INTERNAL)
        useCaseReturns(LaunchResult.Success(intent, session = session))
        val tracker = tracker()
        val router = router()

        launchFresh(delegate(tracker, router))
        runCurrent()

        coVerify(exactly = 1) {
            launchGameUseCase(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), true)
        }
        verify(exactly = 0) { playSessionTracker.startSession(any(), any(), any(), any(), any(), any(), any(), any()) }

        advanceTimeBy(holdMs)
        runCurrent()

        verifyOrder {
            manager.startGame(GameLaunchRequest(intent, options))
            playSessionTracker.startSession(gameId, "org.citra.emu", null, false, true, false, null, LaunchOrigin.INTERNAL)
        }
        verify(exactly = 1) { playSessionTracker.startSession(any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a launch whose window fails to open clears at once and finishes its ticket once`() = runTest {
        val refusal = SecurityException("denied")
        every { manager.startGame(any()) } returns Result.failure(refusal)
        useCaseReturns(LaunchResult.Success(intent))
        val tracker = tracker()
        val router = router()
        var failure: Throwable? = null

        launchFresh(delegate(tracker, router), onFailure = { failure = it })
        advanceTimeBy(holdMs)
        runCurrent()

        assertSame(refusal, failure)
        assertNull(tracker.progress.value)
        assertNull(tracker.current)
        verify(exactly = 1) { tracker.finish(any(), any()) }
        assertNotNull(tracker.begin(gameId, "Game"))
    }

    @Test
    fun `a picked memory card continues under its own ticket, placed before launching is published`() = runTest {
        val tracker = tracker()
        val router = router()
        var stepWhenPlaced: LaunchStep? = LaunchStep.Launching
        coEvery { resolver.launchOptionsFor(gameId, any(), any()) } answers {
            stepWhenPlaced = tracker.progress.value?.step
            options
        }
        coEvery {
            launchGameUseCase(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returnsMany listOf(
            LaunchResult.SelectMemcard(gameId, "duckstation", "PlayStation", emptyList()),
            LaunchResult.Success(intent)
        )
        val delegate = delegate(tracker, router)

        launchFresh(delegate)
        runCurrent()
        assertNotNull(delegate.memcardPickerState.value)

        delegate.selectMemcard(this, "/cards/card1.mcd")
        runCurrent()

        assertNull(stepWhenPlaced)
        assertEquals(LaunchStep.Launching, tracker.progress.value?.step)
        coVerify(exactly = 2) { tracker.begin(gameId, "Game") }
        verify(exactly = 0) { manager.startGame(any()) }

        advanceTimeBy(holdMs)
        runCurrent()

        verify(exactly = 1) { manager.startGame(GameLaunchRequest(intent, options)) }
        verify(exactly = 1) { tracker.finish(any(), true) }
        assertNotNull(tracker.begin(gameId, "Game"))
    }

    @Test
    fun `a launch the use case refuses finishes its ticket once as not launched`() = runTest {
        useCaseReturns(LaunchResult.NoRomFile(null))
        val tracker = tracker()
        val router = router()
        var failedCalls = 0

        launchFresh(delegate(tracker, router), onLaunchFailed = { failedCalls++ })
        advanceTimeBy(holdMs)
        runCurrent()

        assertEquals(1, failedCalls)
        assertNull(tracker.progress.value)
        assertNull(tracker.current)
        verify(exactly = 1) { tracker.finish(any(), false) }
        verify(exactly = 0) { tracker.finish(any(), true) }
        verify(exactly = 0) { manager.startGame(any()) }
    }

    private fun TestScope.launchGame(delegate: GameLaunchDelegate, onLaunchFailed: () -> Unit = {}) =
        delegate.launchGame(
            this, LaunchRequest(GameStart(gameId)), callbacks = LaunchCallbacks(onFailed = onLaunchFailed)
        )

    private fun TestScope.recordSteps(tracker: LaunchProgressTracker): List<LaunchProgress?> {
        val values = mutableListOf<LaunchProgress?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { tracker.progress.toList(values) }
        return values
    }

    private val sessionEndWaitStep = LaunchStep.Save(SyncProgress.PreLaunch.CheckingSave(null))

    private val conflict = SaveConflictEvent(SaveVersionKeys.mainOf(gameId), "mgba", null, Instant.EPOCH, Instant.EPOCH)

    @Test
    fun `a launch pressed while a session end runs shows the save step and continues when it ends`() = runTest {
        coEvery { preLaunchRecapStep.run(any(), any(), any()) } returns false
        sessionEndRunning.value = true
        val tracker = tracker()
        var failedCalls = 0

        launchGame(delegate(tracker, router()), onLaunchFailed = { failedCalls++ })
        runCurrent()

        assertEquals(sessionEndWaitStep, tracker.progress.value?.step)
        coVerify(exactly = 0) { preLaunchRecapStep.run(any(), any(), any()) }

        sessionEndRunning.value = false
        runCurrent()

        coVerify(exactly = 1) { preLaunchRecapStep.run(any(), gameId, "Game") }
        assertEquals(1, failedCalls)
    }

    @Test
    fun `a session-end conflict holds the waiting launch until it is answered`() = runTest {
        coEvery { preLaunchRecapStep.run(any(), any(), any()) } returns false
        sessionEndRunning.value = true
        val tracker = tracker()

        launchGame(delegate(tracker, router()))
        runCurrent()
        sessionConflict.value = conflict
        sessionEndRunning.value = false
        runCurrent()

        coVerify(exactly = 0) { preLaunchRecapStep.run(any(), any(), any()) }
        assertEquals(sessionEndWaitStep, tracker.progress.value?.step)

        sessionConflict.value = null
        runCurrent()

        coVerify(exactly = 1) { preLaunchRecapStep.run(any(), gameId, "Game") }
    }

    @Test
    fun `a launch pressed while the tracker ends the session waits for it`() = runTest {
        coEvery { preLaunchRecapStep.run(any(), any(), any()) } returns false
        trackerSessionEnding.value = true
        val tracker = tracker()

        launchGame(delegate(tracker, router()))
        runCurrent()

        assertEquals(sessionEndWaitStep, tracker.progress.value?.step)
        coVerify(exactly = 0) { preLaunchRecapStep.run(any(), any(), any()) }

        trackerSessionEnding.value = false
        runCurrent()

        coVerify(exactly = 1) { preLaunchRecapStep.run(any(), gameId, "Game") }
    }

    @Test
    fun `a conflict from the tracker's session end holds the launch until it is answered`() = runTest {
        coEvery { preLaunchRecapStep.run(any(), any(), any()) } returns false
        trackerSessionEnding.value = true
        val tracker = tracker()

        launchGame(delegate(tracker, router()))
        runCurrent()
        sessionConflict.value = conflict
        trackerSessionEnding.value = false
        runCurrent()

        coVerify(exactly = 0) { preLaunchRecapStep.run(any(), any(), any()) }
        assertEquals(sessionEndWaitStep, tracker.progress.value?.step)

        sessionConflict.value = null
        runCurrent()

        coVerify(exactly = 1) { preLaunchRecapStep.run(any(), gameId, "Game") }
    }

    @Test
    fun `a launch pressed with a session-end conflict unanswered waits for the answer`() = runTest {
        coEvery { preLaunchRecapStep.run(any(), any(), any()) } returns false
        sessionConflict.value = conflict
        val tracker = tracker()

        launchGame(delegate(tracker, router()))
        runCurrent()

        coVerify(exactly = 0) { preLaunchRecapStep.run(any(), any(), any()) }
        assertEquals(sessionEndWaitStep, tracker.progress.value?.step)

        sessionConflict.value = null
        runCurrent()

        coVerify(exactly = 1) { preLaunchRecapStep.run(any(), gameId, "Game") }
    }

    @Test
    fun `cancel while a session-end conflict is unanswered stops the waiting launch`() = runTest {
        sessionEndRunning.value = true
        val tracker = tracker()
        var failedCalls = 0

        launchGame(delegate(tracker, router()), onLaunchFailed = { failedCalls++ })
        runCurrent()
        sessionConflict.value = conflict
        sessionEndRunning.value = false
        runCurrent()
        assertTrue(tracker.cancel())
        runCurrent()

        assertEquals(1, failedCalls)
        coVerify(exactly = 0) { preLaunchRecapStep.run(any(), any(), any()) }
        assertNull(tracker.progress.value)
    }

    @Test
    fun `the session-end wait step names the save channel the launch plays`() = runTest {
        coEvery { preLaunchRecapStep.run(any(), any(), any()) } returns false
        sessionEndRunning.value = true
        val tracker = tracker()

        delegate(tracker, router()).launchGame(this, LaunchRequest(GameStart(gameId), channelName = "Slot 2"))
        runCurrent()

        assertEquals(LaunchStep.Save(SyncProgress.PreLaunch.CheckingSave("Slot 2")), tracker.progress.value?.step)

        sessionEndRunning.value = false
        runCurrent()
    }

    @Test
    fun `a launch with no session end running publishes no wait step`() = runTest {
        coEvery { preLaunchRecapStep.run(any(), any(), any()) } returns false
        val tracker = tracker()
        val steps = recordSteps(tracker)

        launchGame(delegate(tracker, router()))
        runCurrent()

        assertTrue(steps.none { it?.step == sessionEndWaitStep })
        coVerify(exactly = 1) { preLaunchRecapStep.run(any(), gameId, "Game") }
    }

    @Test
    fun `cancel during the session-end wait stops the launch before the recap`() = runTest {
        sessionEndRunning.value = true
        val tracker = tracker()
        var failedCalls = 0

        launchGame(delegate(tracker, router()), onLaunchFailed = { failedCalls++ })
        runCurrent()
        assertTrue(tracker.cancel())
        runCurrent()

        assertEquals(1, failedCalls)
        coVerify(exactly = 0) { preLaunchRecapStep.run(any(), any(), any()) }
        assertNull(tracker.progress.value)
        assertTrue(sessionEndRunning.value)
        assertNotNull(tracker.begin(gameId, "Game"))
    }

    @Test
    fun `a running session end makes the delegate busy, which GameDetail Play refuses on`() = runTest {
        val delegate = delegate(tracker(), router())
        assertFalse(delegate.isSessionEndBusy)
        assertFalse(delegate.sessionEndRunning.first())

        sessionEndRunning.value = true

        assertTrue(delegate.isSessionEndBusy)
        assertTrue(delegate.sessionEndRunning.first())
        assertFalse(delegate.isSyncing)
    }

    @Test
    fun `a session end the tracker started makes the delegate busy`() = runTest {
        val delegate = delegate(tracker(), router())

        trackerSessionEnding.value = true

        assertTrue(delegate.isSessionEndBusy)
        assertTrue(delegate.sessionEndRunning.first())
        assertFalse(delegate.isSyncing)
    }

    @Test
    fun `a blocked prompt makes the delegate busy with no session end running`() = runTest {
        val delegate = delegate(tracker(), router())

        syncOverlayState.value = SyncOverlayState("Game", SyncProgress.BlockedReason.PermissionRequired())

        assertTrue(delegate.isSessionEndBusy)
        assertFalse(delegate.sessionEndRunning.first())
    }

    @Test
    fun `a blocked prompt still refuses the launch`() = runTest {
        syncOverlayState.value = SyncOverlayState("Game", SyncProgress.BlockedReason.PermissionRequired())
        val tracker = tracker()
        var failedCalls = 0

        launchGame(delegate(tracker, router()), onLaunchFailed = { failedCalls++ })
        runCurrent()

        assertEquals(1, failedCalls)
        coVerify(exactly = 0) { tracker.begin(any(), any()) }
        coVerify(exactly = 0) { preLaunchRecapStep.run(any(), any(), any()) }
    }

    private val superZsnesPackage = "com.zsnes.superzsnes"
    private val snesFolder = "/storage/emulated/0/Games/snes"

    private fun stubSuperZsnesGame() {
        com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions.publish()
        useCaseReturns(LaunchResult.Success(intent))
        every { game.isServerBacked } returns true
        every { game.localPath } returns "$snesFolder/Zelda (USA).sfc"
        coEvery { emulatorResolver.getEmulatorPackageForGame(any(), any(), any()) } returns superZsnesPackage
        every { emulatorResolver.resolveEmulatorId(superZsnesPackage) } returns
            com.nendo.argosy.data.emulator.EmulatorRegistry.SUPER_ZSNES_ID
    }

    private fun folderHolding(vararg names: Pair<String, Boolean>) = mockk<com.nendo.argosy.data.storage.FileAccessLayer> {
        every { listFiles(snesFolder) } returns names.map { (name, directory) ->
            com.nendo.argosy.data.storage.FileInfo("$snesFolder/$name", name, directory, !directory, 0, 0)
        }
    }

    private fun TestScope.superZsnesDelegate(
        tracker: LaunchProgressTracker,
        saveSyncEnabled: Boolean = true,
        fileAccess: com.nendo.argosy.data.storage.FileAccessLayer = folderHolding("Zelda (USA).sfc" to false),
        treeGrants: List<com.nendo.argosy.data.emulator.GrantedTree>? = null,
        platformRoots: List<java.io.File> = emptyList()
    ) = delegate(
        tracker,
        router(),
        preferences = mockk(relaxed = true) {
            every { preferences } returns kotlinx.coroutines.flow.flowOf(
                com.nendo.argosy.data.preferences.SyncPreferences(
                    saveSyncEnabled = saveSyncEnabled,
                    secureSaves = false
                )
            )
        },
        fileAccess = fileAccess,
        treeGrants = treeGrants,
        platformRoots = platformRoots
    )

    @Test
    fun `with root, a granted platform folder holding the game launches super zsnes without asking`() = runTest {
        stubSuperZsnesGame()
        every { game.localPath } returns "$snesFolder/Super Mario World/Super Mario World (USA).sfc"
        val tracker = tracker()
        val steps = recordSteps(tracker)
        val fileAccess = folderHolding()

        launchGame(
            superZsnesDelegate(
                tracker,
                fileAccess = fileAccess,
                treeGrants = listOf(
                    com.nendo.argosy.data.emulator.GrantedTree("primary:Games/snes", "primary", "Games/snes")
                )
            )
        )
        tracker.progress.first { it?.step == LaunchStep.Launching }

        assertTrue(steps.none { it?.step is LaunchStep.EmulatorSetup })
        verify(exactly = 0) { fileAccess.listFiles(any()) }
    }

    @Test
    fun `with root and no granted folder holding the game, super zsnes asks for the platform folder`() = runTest {
        stubSuperZsnesGame()
        every { game.localPath } returns "$snesFolder/Super Mario World/Super Mario World (USA).sfc"
        val tracker = tracker()

        launchGame(
            superZsnesDelegate(
                tracker,
                fileAccess = folderHolding("Mario (USA).data.szsnes" to true),
                treeGrants = listOf(
                    com.nendo.argosy.data.emulator.GrantedTree("primary:Games/nes", "primary", "Games/nes")
                ),
                platformRoots = listOf(java.io.File(snesFolder))
            )
        )
        val asked = tracker.progress.first { it?.step is LaunchStep.EmulatorSetup }?.step as LaunchStep.EmulatorSetup

        assertEquals(snesFolder, asked.folder)

        tracker.answer(com.nendo.argosy.domain.model.LaunchPromptOption.START_GAME)
        tracker.progress.first { it?.step == LaunchStep.Launching }
    }

    @Test
    fun `super zsnes without its game folder picked asks before syncing and play now launches`() = runTest {
        stubSuperZsnesGame()
        val tracker = tracker()
        val steps = recordSteps(tracker)

        launchGame(superZsnesDelegate(tracker))
        val asked = tracker.progress.first { it?.step is LaunchStep.EmulatorSetup }?.step as LaunchStep.EmulatorSetup

        assertEquals(com.nendo.argosy.domain.model.EmulatorSetupQuestion.PICK_GAME_FOLDER, asked.kind)
        assertEquals(snesFolder, asked.folder)
        assertEquals(listOf(com.nendo.argosy.domain.model.LaunchPromptOption.START_GAME), asked.options)
        assertTrue(steps.none { it?.step is LaunchStep.Save })
        coVerify(exactly = 0) {
            launchGameUseCase(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }

        tracker.answer(com.nendo.argosy.domain.model.LaunchPromptOption.START_GAME)
        tracker.progress.first { it?.step == LaunchStep.Launching }

        coVerify(exactly = 1) {
            launchGameUseCase(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
        assertTrue(steps.any { it?.step is LaunchStep.Save })
    }

    @Test
    fun `cancelling the super zsnes setup question stops the launch before any save step`() = runTest {
        stubSuperZsnesGame()
        val tracker = tracker()
        val steps = recordSteps(tracker)
        var failedCalls = 0

        launchGame(superZsnesDelegate(tracker), onLaunchFailed = { failedCalls++ })
        tracker.progress.first { it?.step is LaunchStep.EmulatorSetup }
        assertTrue(tracker.cancel())
        runCurrent()

        assertEquals(1, failedCalls)
        assertTrue(steps.none { it?.step is LaunchStep.Save })
        coVerify(exactly = 0) {
            launchGameUseCase(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
        verify(exactly = 0) { tracker.finish(any(), true) }
    }

    @Test
    fun `super zsnes with a game data folder beside its games launches without asking`() = runTest {
        stubSuperZsnesGame()
        val tracker = tracker()
        val steps = recordSteps(tracker)

        launchGame(
            superZsnesDelegate(
                tracker,
                fileAccess = folderHolding("Zelda (USA).sfc" to false, "Mario (USA).data.szsnes" to true)
            )
        )
        tracker.progress.first { it?.step == LaunchStep.Launching }

        assertTrue(steps.none { it?.step is LaunchStep.EmulatorSetup })
        coVerify(exactly = 1) {
            launchGameUseCase(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `super zsnes with save sync off launches without checking its folder`() = runTest {
        stubSuperZsnesGame()
        val tracker = tracker()
        val steps = recordSteps(tracker)
        val fileAccess = folderHolding("Zelda (USA).sfc" to false)

        launchGame(superZsnesDelegate(tracker, saveSyncEnabled = false, fileAccess = fileAccess))
        tracker.progress.first { it?.step == LaunchStep.Launching }

        assertTrue(steps.none { it?.step is LaunchStep.EmulatorSetup })
        verify(exactly = 0) { fileAccess.listFiles(any()) }
        coVerify(exactly = 1) {
            launchGameUseCase(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `a session end that raises a blocked prompt refuses the launch waiting on it`() = runTest {
        sessionEndRunning.value = true
        val tracker = tracker()
        var failedCalls = 0

        launchGame(delegate(tracker, router()), onLaunchFailed = { failedCalls++ })
        runCurrent()
        syncOverlayState.value = SyncOverlayState("Game", SyncProgress.BlockedReason.AccessDenied())
        sessionEndRunning.value = false
        runCurrent()

        assertEquals(1, failedCalls)
        coVerify(exactly = 0) { preLaunchRecapStep.run(any(), any(), any()) }
        assertNull(tracker.progress.value)
        verify(exactly = 1) { tracker.finish(any(), false) }
    }
}
