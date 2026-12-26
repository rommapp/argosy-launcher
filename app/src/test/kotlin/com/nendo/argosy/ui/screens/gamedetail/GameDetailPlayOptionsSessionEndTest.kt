package com.nendo.argosy.ui.screens.gamedetail

import androidx.lifecycle.ViewModelStore
import com.nendo.argosy.DualScreenManager
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.hardware.DisplayBadgeSize
import com.nendo.argosy.libretro.LaunchMode
import com.nendo.argosy.ui.screens.gamedetail.delegates.MoreOptionsState
import com.nendo.argosy.ui.screens.gamedetail.modals.PlayOptionAction
import com.nendo.argosy.util.AttachedScreen
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

class GameDetailPlayOptionsSessionEndTest {

    private val dispatcher = StandardTestDispatcher()
    private val gameLaunchDelegate =
        mockk<com.nendo.argosy.ui.screens.common.GameLaunchDelegate>(relaxed = true)
    private val playOptionsDelegate =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.PlayOptionsDelegate>(relaxed = true)
    private val activeSaveRepository =
        mockk<com.nendo.argosy.data.repository.ActiveSaveRepository>(relaxed = true)
    private val preferences = mockk<com.nendo.argosy.data.preferences.UserPreferencesRepository>(relaxed = true)
    private val controlsPreferences =
        mockk<com.nendo.argosy.data.preferences.ControlsPreferencesRepository>(relaxed = true)
    private val syncPreferences = mockk<com.nendo.argosy.data.preferences.SyncPreferencesRepository>(relaxed = true)
    private val builtinPreferences =
        mockk<com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository>(relaxed = true)
    private val saveChannelDelegate =
        mockk<com.nendo.argosy.ui.common.savechannel.SaveChannelDelegate>(relaxed = true)
    private val saveManagement =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.SaveManagementDelegate>(relaxed = true)
    private val playSessionTracker = mockk<com.nendo.argosy.data.emulator.PlaySessionTracker>(relaxed = true)
    private val collectionModalDelegate =
        mockk<com.nendo.argosy.ui.screens.common.CollectionModalDelegate>(relaxed = true)
    private val pickerModalDelegate =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.PickerModalDelegate>(relaxed = true)
    private val downloadDelegate =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.DownloadDelegate>(relaxed = true)
    private val screenshotDelegate =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.ScreenshotDelegate>(relaxed = true)
    private val ratingsStatus =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.RatingsStatusDelegate>(relaxed = true)
    private val moreOptionsDelegate =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.MoreOptionsDelegate>(relaxed = true)
    private val perGameSettingsDelegate =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.PerGameSettingsDelegate>(relaxed = true)
    private val achievementDelegate =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.AchievementDelegate>(relaxed = true)
    private val socialRepository = mockk<com.nendo.argosy.data.social.SocialRepository>(relaxed = true)
    private val gradientExtractionDelegate =
        mockk<com.nendo.argosy.ui.screens.common.GradientExtractionDelegate>(relaxed = true)
    private val appsRepository = mockk<com.nendo.argosy.data.repository.AppsRepository>(relaxed = true)
    private val siblingChoice = mockk<com.nendo.argosy.ui.screens.common.SiblingChoiceDelegate>(relaxed = true)
    private val gameRepository = mockk<com.nendo.argosy.data.repository.GameRepository>(relaxed = true)
    private val variantResolver = mockk<com.nendo.argosy.data.emulator.VariantResolver>(relaxed = true)
    private val moreOptionsState = MutableStateFlow(MoreOptionsState())
    private val dualScreenManager = mockk<DualScreenManager>(relaxed = true)
    private val viewModels = ViewModelStore()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { gameLaunchDelegate.syncOverlayState } returns MutableStateFlow(null)
        every { gameLaunchDelegate.sessionEndRunning } returns MutableStateFlow(false)
        every { gameLaunchDelegate.discPickerState } returns MutableStateFlow(null)
        every { gameLaunchDelegate.memcardPickerState } returns MutableStateFlow(null)
        every { gameLaunchDelegate.variantPickerState } returns MutableStateFlow(null)
        every { gameLaunchDelegate.isSessionEndBusy } returns false
        every { preferences.userPreferences } returns flowOf(UserPreferences())
        every { controlsPreferences.preferences } returns flowOf(com.nendo.argosy.data.preferences.ControlsPreferences())
        every { syncPreferences.preferences } returns flowOf(com.nendo.argosy.data.preferences.SyncPreferences())
        every { builtinPreferences.isBuiltinLibretroEnabled() } returns flowOf(true)
        every { saveManagement.saveChannelDelegate } returns saveChannelDelegate
        every { saveChannelDelegate.state } returns MutableStateFlow(
            com.nendo.argosy.ui.common.savechannel.SaveChannelState()
        )
        every { saveChannelDelegate.saveStatusEvents } returns MutableSharedFlow()
        every { playSessionTracker.activeSession } returns MutableStateFlow(null)
        every { collectionModalDelegate.state } returns MutableStateFlow(
            com.nendo.argosy.ui.screens.common.CollectionModalDelegate.State()
        )
        every { pickerModalDelegate.state } returns MutableStateFlow(
            com.nendo.argosy.ui.screens.gamedetail.delegates.PickerModalState()
        )
        every { pickerModalDelegate.selection } returns MutableStateFlow(null)
        every { downloadDelegate.state } returns MutableStateFlow(
            com.nendo.argosy.ui.screens.gamedetail.delegates.DownloadUiState()
        )
        every { downloadDelegate.launchEvents } returns MutableSharedFlow()
        every { screenshotDelegate.state } returns MutableStateFlow(
            com.nendo.argosy.ui.screens.gamedetail.delegates.ScreenshotState()
        )
        every { ratingsStatus.state } returns MutableStateFlow(
            com.nendo.argosy.ui.screens.gamedetail.delegates.RatingsStatusState()
        )
        every { playOptionsDelegate.state } returns MutableStateFlow(
            com.nendo.argosy.ui.screens.gamedetail.delegates.PlayOptionsState()
        )
        every { moreOptionsDelegate.state } returns moreOptionsState
        every { perGameSettingsDelegate.state } returns MutableStateFlow(
            com.nendo.argosy.ui.screens.gamedetail.delegates.PerGameSettingsState()
        )
        every { achievementDelegate.achievements } returns MutableStateFlow(emptyList())
        every { socialRepository.privateGames.marks } returns
            MutableStateFlow(com.nendo.argosy.data.social.PrivateGameMarks())
        every { socialRepository.connectionState } returns MutableStateFlow(
            mockk<com.nendo.argosy.data.social.SocialConnectionState>()
        )
        every { socialRepository.friendsActivity } returns MutableStateFlow(emptyMap())
        every { socialRepository.reviewSummaries } returns MutableStateFlow(emptyMap())
        every { socialRepository.gameReviews } returns MutableStateFlow(emptyMap())
        every { socialRepository.friendsPlayTime } returns com.nendo.argosy.data.social.FriendsPlayTime { false }
        every { socialRepository.reviewWriteEvents } returns MutableSharedFlow()
        every { gradientExtractionDelegate.gradients } returns MutableStateFlow(emptyMap())
        every { appsRepository.packageChanges } returns emptyFlow()
        every { siblingChoice.state } returns MutableStateFlow(null)
        coEvery { gameRepository.getById(any()) } returns mockk(relaxed = true)
        coEvery { variantResolver.resolveVariant(any()) } returns null
    }

    @After
    fun tearDown() {
        viewModels.clear()
        DualScreenManagerHolder.instance = null
        Dispatchers.resetMain()
    }

    @Test
    fun `screen number badges follow the more options menu open then closed`() = runTest(dispatcher) {
        attachTwoScreens()
        val viewModel = viewModel()
        advanceUntilIdle()

        openMoreOptions(viewModel)
        moreOptionsState.value = MoreOptionsState(showMoreOptions = false)
        advanceUntilIdle()

        verifyOrder {
            dualScreenManager.showScreenNumbers(DisplayBadgeSize.SMALL, any())
            dualScreenManager.hideScreenNumbers()
        }
    }

    @Test
    fun `clearing the view model with more options open hides the screen number badges`() =
        runTest(dispatcher) {
            attachTwoScreens()
            val viewModel = viewModel()
            advanceUntilIdle()
            openMoreOptions(viewModel)
            verify(exactly = 0) { dualScreenManager.hideScreenNumbers() }

            viewModels.put("detail", viewModel)
            viewModels.clear()

            verify(exactly = 1) { dualScreenManager.hideScreenNumbers() }
        }

    @Test
    fun `initial closed more options state shows and hides no screen number badges`() =
        runTest(dispatcher) {
            attachTwoScreens()
            viewModel()
            advanceUntilIdle()

            verify(exactly = 0) { dualScreenManager.showScreenNumbers(any(), any()) }
            verify(exactly = 0) { dualScreenManager.hideScreenNumbers() }
        }

    private fun attachTwoScreens() {
        every { dualScreenManager.focusableDisplays() } returns listOf(
            AttachedScreen("builtin", 0, 1, 1920, 1080, true),
            AttachedScreen("external", 2, 2, 1920, 1080, false)
        )
        DualScreenManagerHolder.instance = dualScreenManager
    }

    private fun TestScope.openMoreOptions(viewModel: GameDetailViewModel) {
        viewModel.toggleMoreOptions()
        moreOptionsState.value = MoreOptionsState(showMoreOptions = true)
        advanceUntilIdle()
        verify(exactly = 1) { dualScreenManager.showScreenNumbers(DisplayBadgeSize.SMALL, any()) }
    }

    @Test
    fun `play options stay closed while a session end runs`() = runTest(dispatcher) {
        every { gameLaunchDelegate.isSessionEndBusy } returns true
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.showPlayOptions()
        advanceUntilIdle()

        verify(exactly = 0) { playOptionsDelegate.showPlayOptions(any(), any(), any()) }
    }

    @Test
    fun `play options open when no session end runs`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.showPlayOptions()
        advanceUntilIdle()

        verify(exactly = 1) { playOptionsDelegate.showPlayOptions(any(), any(), any()) }
    }

    @Test
    fun `new game from an open play options modal keeps the active save while a session end runs`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            advanceUntilIdle()
            every { gameLaunchDelegate.isSessionEndBusy } returns true

            viewModel.handlePlayOption(PlayOptionAction.NewCasual)
            advanceUntilIdle()

            coVerify(exactly = 0) { activeSaveRepository.clearActive(any()) }
            verify(exactly = 0) {
                gameLaunchDelegate.launchFresh(any(), any(), any())
            }
        }

    @Test
    fun `a disc question from a launch opens the disc picker, and its answer goes back to that launch`() =
        runTest(dispatcher) {
            val discs = listOf(com.nendo.argosy.data.emulator.DiscOption("disc1.chd", "/roms/disc1.chd", 1))
            val question = MutableStateFlow<com.nendo.argosy.ui.screens.common.DiscPickerState?>(null)
            val selection = MutableStateFlow<com.nendo.argosy.ui.screens.gamedetail.delegates.PickerSelection?>(null)
            every { gameLaunchDelegate.discPickerState } returns question
            every { pickerModalDelegate.selection } returns selection
            val viewModel = viewModel()
            advanceUntilIdle()
            verify(exactly = 0) { pickerModalDelegate.showDiscPicker(any()) }

            question.value = com.nendo.argosy.ui.screens.common.DiscPickerState(
                gameId = 1L,
                discs = discs,
                request = com.nendo.argosy.ui.screens.common.LaunchRequest(
                    com.nendo.argosy.ui.screens.common.GameStart(1L)
                )
            )
            advanceUntilIdle()
            verify(exactly = 1) { pickerModalDelegate.showDiscPicker(discs) }

            selection.value =
                com.nendo.argosy.ui.screens.gamedetail.delegates.PickerSelection.Disc("/roms/disc1.chd")
            advanceUntilIdle()
            verify(exactly = 1) { gameLaunchDelegate.selectDisc(any(), "/roms/disc1.chd") }

            viewModel.dismissDiscPicker()
            verify(exactly = 1) { gameLaunchDelegate.dismissDiscPicker() }
        }

    @Test
    fun `new game clears the active save and launches when no session end runs`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            advanceUntilIdle()

            viewModel.handlePlayOption(PlayOptionAction.NewCasual)
            advanceUntilIdle()

            coVerify(exactly = 1) { activeSaveRepository.clearActive(any()) }
            verify(exactly = 1) {
                gameLaunchDelegate.launchFresh(
                    any(), match { it.launchMode == LaunchMode.NEW_CASUAL }, any()
                )
            }
        }

    @Test
    fun `new game on a remembered version keeps the main version's active save`() = runTest(dispatcher) {
        coEvery { variantResolver.resolveVariant(any()) } returns mockk(relaxed = true)
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.handlePlayOption(PlayOptionAction.NewCasual)
        viewModel.handlePlayOption(PlayOptionAction.NewHardcore)
        advanceUntilIdle()

        coVerify(exactly = 0) { activeSaveRepository.clearActive(any()) }
        verify(exactly = 1) {
            gameLaunchDelegate.launchFresh(any(), match { it.launchMode == LaunchMode.NEW_CASUAL }, any())
        }
        verify(exactly = 1) {
            gameLaunchDelegate.launchFresh(any(), match { it.launchMode == LaunchMode.NEW_HARDCORE }, any())
        }
    }

    @Test
    fun `a version picked from the list takes the normal launch, the main one included`() = runTest(dispatcher) {
        val selection = MutableStateFlow<com.nendo.argosy.ui.screens.gamedetail.delegates.PickerSelection?>(null)
        every { pickerModalDelegate.selection } returns selection
        viewModel()
        advanceUntilIdle()

        for (picked in listOf(null, 40L)) {
            selection.value = com.nendo.argosy.ui.screens.gamedetail.delegates.PickerSelection.Variant(picked)
            advanceUntilIdle()

            val version = com.nendo.argosy.ui.screens.common.LaunchVersion.Picked(picked)
            verify(exactly = 1) {
                gameLaunchDelegate.launchGame(any(), match { it.version == version }, false, false, any())
            }
        }
        verify(exactly = 0) { gameLaunchDelegate.launchFresh(any(), any(), any()) }
    }

    @Test
    fun `the version list marks the version the resolver names`() = runTest(dispatcher) {
        val french = mockk<com.nendo.argosy.data.local.entity.GameFileEntity> { every { id } returns 40L }
        coEvery { variantResolver.resolveVariant(any()) } returns french
        coEvery { variantResolver.getVariantOptions(any()) } returns emptyList()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.showVariantPickerFromMenu()
        advanceUntilIdle()

        verify(exactly = 1) { pickerModalDelegate.showVariantPicker(emptyList(), 40L) }
    }

    private fun viewModel() = GameDetailViewModel(
        context = mockk(relaxed = true),
        gameDiscDao = mockk(relaxed = true),
        gameFileDao = mockk(relaxed = true),
        platformRepository = mockk(relaxed = true),
        emulatorConfigDao = mockk(relaxed = true),
        emulatorDetector = mockk(relaxed = true),
        emulatorResolver = mockk(relaxed = true),
        retroArchSideloadCores = mockk(relaxed = true),
        stateSupportResolver = mockk(relaxed = true),
        prefetchGameSaveDataUseCase = mockk(relaxed = true),
        builtinCoreResolver = mockk(relaxed = true),
        notificationManager = mockk(relaxed = true),
        gameRepository = gameRepository,
        playStatsRepository = mockk {
            coEvery { historyOfGame(any()) } returns com.nendo.argosy.data.model.GamePlayHistory()
        },
        activeSaveRepository = activeSaveRepository,
        gameNavigationContext = mockk(relaxed = true),
        configureEmulatorUseCase = mockk(relaxed = true),
        romMRepository = mockk(relaxed = true),
        providerArtSource = mockk(relaxed = true),
        soundManager = mockk(relaxed = true),
        gameActions = mockk(relaxed = true),
        gameLaunchDelegate = gameLaunchDelegate,
        playSessionTracker = playSessionTracker,
        collectionModalDelegate = collectionModalDelegate,
        imageCacheManager = mockk(relaxed = true),
        preferencesRepository = preferences,
        controlsPreferencesRepository = controlsPreferences,
        syncPreferencesRepository = syncPreferences,
        builtinEmulatorPreferencesRepository = builtinPreferences,
        gameUpdateBus = com.nendo.argosy.core.event.GameUpdateBus(),
        repairImageCacheUseCase = mockk(relaxed = true),
        modalResetSignal = com.nendo.argosy.ui.ModalResetSignal(),
        titleIdDownloadObserver = mockk(relaxed = true),
        gameDocumentLoader = mockk(relaxed = true),
        documentHighlightStore = mockk(relaxed = true),
        pickerModalDelegate = pickerModalDelegate,
        achievementDelegate = achievementDelegate,
        downloadDelegate = downloadDelegate,
        saveManagement = saveManagement,
        screenshotDelegate = screenshotDelegate,
        ratingsStatus = ratingsStatus,
        artworkDelegate = mockk(relaxed = true),
        playOptionsDelegate = playOptionsDelegate,
        moreOptionsDelegate = moreOptionsDelegate,
        perGameSettingsDelegate = perGameSettingsDelegate,
        speedrunSplitsDelegate = mockk(relaxed = true),
        metadataMatchDelegate = mockk(relaxed = true),
        steamBackupsDelegate = mockk(relaxed = true),
        socialRepository = socialRepository,
        steamLauncherLinkController = mockk(relaxed = true),
        variantScanner = mockk(relaxed = true),
        variantResolver = variantResolver,
        downloadManager = mockk(relaxed = true),
        downloadFileStatusRepository = mockk(relaxed = true),
        getRelatedGamesUseCase = mockk(relaxed = true),
        gradientExtractionDelegate = gradientExtractionDelegate,
        gameThemeAudio = mockk(relaxed = true),
        siblingChoice = siblingChoice,
        steamInstallReports = mockk(relaxed = true),
        appsRepository = appsRepository,
        runningGames = mockk {
            every { state } returns MutableStateFlow(com.nendo.argosy.data.emulator.background.RunningGamesSnapshot())
        },
        runningGameMenu = mockk(relaxed = true),
        gameMusic = mockk(relaxed = true),
        streamLaunch = com.nendo.argosy.ui.screens.stream.noStreamLaunch(),
        achievementCommentsFactory = com.nendo.argosy.ui.common.achievements.AchievementCommentsController.Factory(
            mockk(relaxed = true),
            mockk(relaxed = true)
        )
    )
}
