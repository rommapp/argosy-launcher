package com.nendo.argosy.ui.screens.common

import android.content.Intent
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.GameLauncher
import com.nendo.argosy.data.emulator.LaunchProgressTracker
import com.nendo.argosy.data.emulator.LaunchResult
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.emulator.VariantOption
import com.nendo.argosy.data.emulator.VariantResolver
import com.nendo.argosy.data.emulator.background.RunningApp
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import com.nendo.argosy.data.preferences.BuiltinEmulatorSettings
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.RetroAchievementsRepository
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.domain.model.UnifiedSaveEntry
import com.nendo.argosy.domain.usecase.game.LaunchGameUseCase
import com.nendo.argosy.domain.usecase.game.LaunchWithSyncUseCase
import com.nendo.argosy.domain.usecase.save.GetUnifiedSavesUseCase
import com.nendo.argosy.libretro.LaunchMode
import com.nendo.argosy.libretro.slot.SlotRegistry
import com.nendo.argosy.util.NetworkUtils
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.Instant

class GameLaunchVersionTest {

    private val game: GameEntity = mockk(relaxed = true) {
        every { id } returns GAME
        every { title } returns "Emerald"
    }
    private val intent: Intent = mockk(relaxed = true) { every { component } returns null }
    private val gameRepository: GameRepository = mockk(relaxed = true) { coEvery { getById(GAME) } returns game }
    private val variantResolver: VariantResolver = mockk()
    private val gameLauncher: GameLauncher = mockk(relaxed = true) {
        coEvery { memcardQuestion(any()) } returns null
    }
    private val launchGameUseCase: LaunchGameUseCase = mockk()
    private val launchWithSync: LaunchWithSyncUseCase = mockk {
        every { invokeWithProgress(any(), any(), any()) } returns emptyFlow()
    }
    private val playSessionTracker: PlaySessionTracker = mockk(relaxed = true) {
        every { activeSession } returns MutableStateFlow(null)
        every { sessionEnding } returns MutableStateFlow(false)
        every { pendingSessionConflict } returns MutableStateFlow(null)
    }
    private val sessionEndCoordinator: SessionEndCoordinator = mockk(relaxed = true) {
        every { syncOverlayState } returns MutableStateFlow(null)
        every { sessionEndRunning } returns MutableStateFlow(false)
    }
    private val background: BackgroundGameLaunch = mockk {
        coEvery { findLive(any(), any(), any()) } returns null
        coEvery { keepsAlive(any()) } returns false
        coEvery { makeRoomForBuiltIn(any(), any()) } returns true
        coEvery { closeSlotHolding(any(), any()) } returns true
    }
    private val recap: PreLaunchRecapStep = mockk { coEvery { run(any(), any(), any()) } returns true }
    private val activeSaves: ActiveSaveRepository = mockk {
        coEvery { getActiveRow(any()) } returns null
        coEvery { clearActive(any()) } returns Unit
    }
    private val saveVersionKeys = SaveVersionKeys(
        mockk(),
        mockk { coEvery { getById(FRENCH) } returns mockk<GameFileEntity> { every { rommFileId } returns FRENCH_VERSION.romFileId } }
    )
    private val unifiedSaves: GetUnifiedSavesUseCase = mockk()
    private val builtinPreferences: BuiltinEmulatorPreferencesRepository = mockk {
        every { getBuiltinEmulatorSettings() } returns flowOf(BuiltinEmulatorSettings())
    }
    private val achievements: RetroAchievementsRepository = mockk { coEvery { isLoggedIn() } returns true }
    private var failedCalls = 0

    @Before
    fun setUp() {
        mockkObject(NetworkUtils)
        every { NetworkUtils.isOnline(any()) } returns false
        remembered(null)
        downloaded(main = true, french = true)
        useCaseReturns(LaunchResult.Success(intent))
    }

    @After
    fun tearDown() = unmockkObject(NetworkUtils)

    private fun remembered(fileId: Long?) {
        val file = fileId?.let { mockk<GameFileEntity> { every { id } returns it } }
        coEvery { variantResolver.resolveVariant(any()) } returns file
    }

    private fun downloaded(main: Boolean, french: Boolean) {
        coEvery { gameLauncher.versionOptions(any()) } returns listOf(
            VariantOption(null, "Emerald (USA).gba", "game", main, isMultiDisc = false, fileSizeBytes = 1),
            VariantOption(FRENCH, "Emerald (France).gba", "translation", french, isMultiDisc = false, fileSizeBytes = 1)
        )
    }

    private fun useCaseReturns(result: LaunchResult) {
        coEvery {
            launchGameUseCase(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns result
    }

    private fun TestScope.tracker() = LaunchProgressTracker(backgroundScope)

    private val resolver = mockk<EmulatorResolver>(relaxed = true) {
        coEvery { getEmulatorPackageForGame(any(), any(), any()) } returns EmulatorRegistry.BUILTIN_PACKAGE
        every { resolveEmulatorId(any()) } returns EmulatorRegistry.BUILTIN_ID
    }

    private fun delegate(tracker: LaunchProgressTracker) = GameLaunchDelegate(
        slotRegistry = SlotRegistry(),
        application = mockk(relaxed = true),
        gameRepository = gameRepository,
        emulatorResolver = resolver,
        syncPreferencesRepository = mockk(relaxed = true) {
            every { preferences } returns flowOf(SyncPreferences(saveSyncEnabled = true, secureSaves = true))
        },
        builtinEmulatorPreferencesRepository = builtinPreferences,
        launchGameUseCase = launchGameUseCase,
        launchSaveStep = LaunchSaveStep(
            resolver, mockk(relaxed = true), mockk(relaxed = true), launchWithSync, mockk(relaxed = true)
        ),
        runningSessionEnd = RunningSessionEnd(sessionEndCoordinator, playSessionTracker, tracker, background, gameLauncher),
        playSessionTracker = playSessionTracker,
        gameLauncher = gameLauncher,
        hapticManager = mockk(relaxed = true),
        notificationManager = mockk(relaxed = true),
        sessionEndCoordinator = sessionEndCoordinator,
        activeSaveRepository = activeSaves,
        launchVersions = LaunchVersions(variantResolver, gameLauncher, gameRepository, saveVersionKeys),
        emulatorSaveConfigRepository = mockk(relaxed = true),
        retroAchievementsRepository = achievements,
        getUnifiedSavesUseCase = unifiedSaves,
        launchProgressTracker = tracker,
        launchHandoff = mockk(relaxed = true),
        connectedControllerTracker = mockk(relaxed = true),
        preLaunchRecapStep = recap,
        backgroundGameLaunch = background,
        permissionWatch = mockk { coEvery { clearForLaunch() } returns true },
        romMRepository = mockk(relaxed = true),
        gameScreenMemory = mockk(relaxed = true),
        launchLedColors = mockk(relaxed = true)
    )

    private fun TestScope.launch(
        delegate: GameLaunchDelegate,
        request: LaunchRequest = LaunchRequest(GameStart(GAME)),
        allowVariantPrompt: Boolean = true
    ) {
        delegate.launchGame(
            this, request, allowVariantPrompt = allowVariantPrompt, callbacks = LaunchCallbacks(onFailed = { failedCalls++ })
        )
        runCurrent()
    }

    private fun syncedTimes(times: Int) = verify(exactly = times) { launchWithSync.invokeWithProgress(any(), any(), any()) }

    private fun launchedTimes(times: Int, variantFileId: Long?, picked: Boolean) = coVerify(exactly = times) {
        launchGameUseCase(GAME, any(), any(), any(), variantFileId, picked, false, any(), any(), any(), any())
    }

    private fun nothingLaunched() = coVerify(exactly = 0) {
        launchGameUseCase(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
    }

    @Test
    fun `the version question comes before any save work and dismissing it does none`() = runTest {
        val tracker = tracker()
        val delegate = delegate(tracker)

        launch(delegate)

        assertEquals(listOf(null, FRENCH), delegate.variantPickerState.value?.variants?.map { it.fileId })
        assertNull(tracker.current)

        delegate.dismissVariantPicker()
        runCurrent()

        assertEquals(1, failedCalls)
        syncedTimes(0)
        nothingLaunched()
        coVerify(exactly = 0) { background.closeSlotHolding(any(), any()) }
        coVerify(exactly = 0) { recap.run(any(), any(), any()) }
        assertNotNull(tracker.begin(GAME, "Emerald"))
    }

    @Test
    fun `picking the main version syncs it once, then starts it as the picked one`() = runTest {
        val delegate = delegate(tracker())
        launch(delegate)

        delegate.selectVariant(this, null)
        runCurrent()

        assertNull(delegate.variantPickerState.value)
        coVerifyOrder {
            background.closeSlotHolding(GAME, null)
            launchWithSync.invokeWithProgress(SaveVersionKeys.mainOf(GAME), null, false)
            launchGameUseCase(GAME, any(), any(), any(), null, true, false, any(), any(), any(), any())
        }
        syncedTimes(1)
        coVerify(exactly = 1) { recap.run(any(), any(), any()) }
    }

    @Test
    fun `picking another version clears its emulator and syncs that version`() = runTest {
        val delegate = delegate(tracker())
        launch(delegate)

        delegate.selectVariant(this, FRENCH)
        runCurrent()

        syncedTimes(1)
        launchedTimes(1, FRENCH, picked = true)
        coVerifyOrder {
            background.findLive(GAME, FRENCH, EmulatorRegistry.BUILTIN_PACKAGE)
            background.closeSlotHolding(GAME, FRENCH)
            background.makeRoomForBuiltIn(any(), any())
            launchWithSync.invokeWithProgress(FRENCH_VERSION, null, false)
        }
    }

    @Test
    fun `a new game on another version forgets that version's active save and not the main one's`() = runTest {
        delegate(tracker()).launchFresh(
            this, LaunchRequest(GameStart(GAME), launchMode = LaunchMode.NEW_CASUAL, version = LaunchVersion.Picked(FRENCH))
        )
        runCurrent()

        coVerify(exactly = 1) { activeSaves.clearActive(FRENCH_VERSION) }
        coVerify(exactly = 0) { activeSaves.clearActive(SaveVersionKeys.mainOf(GAME)) }
        syncedTimes(0)
        launchedTimes(1, FRENCH, picked = false)
    }

    @Test
    fun `picking a version that is still running brings it back and makes it the active one`() = runTest {
        val running = mockk<RunningApp>(relaxed = true)
        coEvery { background.findLive(GAME, FRENCH, any()) } returns running
        coEvery { background.resume(any(), any(), running, any()) } returns BackgroundGameLaunch.Resume.RESUMED
        val delegate = delegate(tracker())
        launch(delegate)

        delegate.selectVariant(this, FRENCH)
        runCurrent()

        coVerify(exactly = 1) { background.resume(any(), game, running, any()) }
        coVerify(exactly = 1) { gameRepository.setLastPlayedVersion(GAME, FRENCH) }
        nothingLaunched()
    }

    @Test
    fun `a pick that fails to start reports the launch as failed once and frees the ticket`() = runTest {
        coEvery { background.closeSlotHolding(any(), any()) } returns false
        val tracker = tracker()
        val delegate = delegate(tracker)
        launch(delegate)

        delegate.selectVariant(this, null)
        runCurrent()

        assertEquals(1, failedCalls)
        syncedTimes(0)
        assertNull(tracker.current)
    }

    @Test
    fun `with one version downloaded nothing is asked and the main version starts`() = runTest {
        for ((main, french) in listOf(true to false, false to true)) {
            clearMocks(launchWithSync, launchGameUseCase, answers = false)
            downloaded(main, french)
            val delegate = delegate(tracker())

            launch(delegate)

            assertNull(delegate.variantPickerState.value)
            syncedTimes(1)
            launchedTimes(1, null, picked = false)
        }
    }

    @Test
    fun `a launch cancelled while the versions are read shows no question`() = runTest {
        val tracker = tracker()
        val options = gameLauncher.versionOptions(game)
        coEvery { gameLauncher.versionOptions(any()) } answers { options.also { tracker.cancel() } }
        val delegate = delegate(tracker)

        launch(delegate)

        assertNull(delegate.variantPickerState.value)
        assertEquals(1, failedCalls)
        syncedTimes(0)
        nothingLaunched()
    }

    @Test
    fun `a remembered version starts without a question, and the channel asked for is its own`() = runTest {
        remembered(FRENCH)
        val delegate = delegate(tracker())

        launch(delegate, LaunchRequest(GameStart(GAME), channelName = "Slot 2"))

        assertNull(delegate.variantPickerState.value)
        syncedTimes(1)
        verify(exactly = 1) { launchWithSync.invokeWithProgress(FRENCH_VERSION, "Slot 2", false) }
        launchedTimes(1, FRENCH, picked = false)
    }

    @Test
    fun `a memory card answer goes on with the version the question came from`() = runTest {
        useCaseReturns(LaunchResult.SelectMemcard(GAME, "aethersx2", "PlayStation 2", emptyList()))
        val delegate = delegate(tracker())
        launch(delegate, LaunchRequest(GameStart(GAME), version = LaunchVersion.Picked(FRENCH)))
        clearMocks(launchGameUseCase, answers = false)

        delegate.selectMemcard(this, "/cards/a.ps2")
        runCurrent()

        launchedTimes(1, FRENCH, picked = false)
    }

    @Test
    fun `an unknown memory card is asked about before any save is loaded, then the save loads`() = runTest {
        useCaseReturns(LaunchResult.Cancelled)
        coEvery { gameLauncher.memcardQuestion(any()) } returnsMany listOf(
            LaunchResult.SelectMemcard(GAME, "aethersx2", "PlayStation 2", emptyList()),
            null
        )
        val delegate = delegate(tracker())

        launch(delegate, LaunchRequest(GameStart(GAME), version = LaunchVersion.Picked(FRENCH)))
        assertNotNull(delegate.memcardPickerState.value)
        syncedTimes(0)

        delegate.selectMemcard(this, "/cards/a.ps2")
        runCurrent()
        syncedTimes(1)
    }

    private fun activeSaveIsHardcore(version: SaveVersion) {
        val row = mockk<SaveCacheEntity> {
            every { channelName } returns null
            every { cachedAt } returns Instant.EPOCH
        }
        val save = mockk<UnifiedSaveEntry> { every { isHardcore } returns true }
        coEvery { activeSaves.getActiveRow(version) } returns row
        coEvery { unifiedSaves.resolveActive(version, any(), any(), any()) } returns save
    }

    private fun openedHardcore(times: Int) =
        verify(exactly = times) { intent.putExtra(LaunchMode.EXTRA_LAUNCH_MODE, "RESUME_HARDCORE") }

    @Test
    fun `the main version's hardcore save makes only the main version hardcore`() = runTest {
        activeSaveIsHardcore(SaveVersionKeys.mainOf(GAME))
        remembered(FRENCH)

        launch(delegate(tracker()), allowVariantPrompt = false)

        launchedTimes(1, FRENCH, picked = false)
        openedHardcore(0)

        remembered(null)
        launch(delegate(tracker()), allowVariantPrompt = false)

        openedHardcore(1)
    }

    @Test
    fun `another version's own hardcore save makes it resume hardcore`() = runTest {
        activeSaveIsHardcore(FRENCH_VERSION)
        remembered(null)
        launch(delegate(tracker()), allowVariantPrompt = false)
        openedHardcore(0)

        remembered(FRENCH)
        launch(delegate(tracker()), allowVariantPrompt = false)
        openedHardcore(1)
    }

    @Test
    fun `another version is hardcore when the player's setting or choice says so`() = runTest {
        remembered(FRENCH)
        every { game.achievementCount } returns 5

        launch(delegate(tracker()), LaunchRequest(GameStart(GAME), launchMode = LaunchMode.RESUME_HARDCORE))
        openedHardcore(1)

        every { builtinPreferences.getBuiltinEmulatorSettings() } returns
            flowOf(BuiltinEmulatorSettings(defaultToHardcore = "hardcore"))
        launch(delegate(tracker()))
        openedHardcore(2)
    }

    private companion object {
        const val GAME = 7L
        const val FRENCH = 40L
        val FRENCH_VERSION = SaveVersion(GAME, 62L)
    }
}
