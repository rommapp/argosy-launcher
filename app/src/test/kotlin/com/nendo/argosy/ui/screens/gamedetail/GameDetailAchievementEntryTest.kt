package com.nendo.argosy.ui.screens.gamedetail

import com.nendo.argosy.core.game.AchievementUi
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.ui.detail.DetailZone
import com.nendo.argosy.ui.screens.gamedetail.delegates.MoreOptionsState
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

private const val LOCKED_FIRST = 11L
private const val UNLOCKED_SECOND = 12L
private const val LOCKED_THIRD = 13L
private const val UNLOCKED_FOURTH = 14L

class GameDetailAchievementEntryTest {

    private val stored = listOf(
        achievement(LOCKED_FIRST, unlocked = false),
        achievement(UNLOCKED_SECOND, unlocked = true),
        achievement(LOCKED_THIRD, unlocked = false),
        achievement(UNLOCKED_FOURTH, unlocked = true)
    )

    @Test
    fun `the entry focus lands on the row the section draws the achievement in`() {
        val pending = GameDetailUiState(achievementEntryFocusRaId = LOCKED_THIRD)

        val focused = pending.withAchievementEntryFocus(stored)

        assertEquals(3, focused.requestedFocus.achievementRow)
        assertNull(focused.achievementEntryFocusRaId)
    }

    @Test
    fun `an unlocked achievement is found among the unlocked rows`() {
        val pending = GameDetailUiState(achievementEntryFocusRaId = UNLOCKED_FOURTH)

        assertEquals(1, pending.withAchievementEntryFocus(stored).requestedFocus.achievementRow)
    }

    @Test
    fun `an achievement the section does not hold focuses the first row`() {
        val pending = GameDetailUiState(achievementEntryFocusRaId = 99L)

        val focused = pending.withAchievementEntryFocus(stored)

        assertEquals(0, focused.requestedFocus.achievementRow)
        assertNull(focused.achievementEntryFocusRaId)
    }

    @Test
    fun `the entry focus lists every achievement`() {
        val pending = GameDetailUiState(
            achievementFilter = AchievementFilter.LOCKED,
            achievementEntryFocusRaId = UNLOCKED_FOURTH
        )

        assertEquals(AchievementFilter.ALL, pending.withAchievementEntryFocus(stored).achievementFilter)
    }

    @Test
    fun `the request waits while no achievements are known`() {
        val pending = GameDetailUiState(achievementEntryFocusRaId = LOCKED_THIRD)

        assertEquals(pending, pending.withAchievementEntryFocus(emptyList()))
    }

    @Test
    fun `no request leaves the focus alone`() {
        val browsing = GameDetailUiState(
            requestedFocus = DetailFocus(DetailSection.ACHIEVEMENTS, DetailZone.SECTION, 5)
        )

        assertEquals(browsing, browsing.withAchievementEntryFocus(stored))
    }

    private val dispatcher = StandardTestDispatcher()
    private val achievements = MutableStateFlow<List<AchievementUi>>(emptyList())
    private val harness = GameDetailViewModelHarness(achievements)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        harness.stub()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `arriving from a tile opens the section on the achievement once it loads, with comments closed`() =
        runTest(dispatcher) {
            val viewModel = harness.viewModel()
            advanceUntilIdle()

            viewModel.openAchievementsOnEntry(LOCKED_THIRD)
            advanceUntilIdle()
            assertEquals(DetailSection.ACHIEVEMENTS, viewModel.uiState.value.requestedFocus.section)
            assertEquals(LOCKED_THIRD, viewModel.uiState.value.achievementEntryFocusRaId)

            achievements.value = stored
            advanceUntilIdle()

            assertEquals(3, viewModel.uiState.value.requestedFocus.achievementRow)
            assertNull(viewModel.uiState.value.achievementEntryFocusRaId)
            assertNull(viewModel.achievementComments.state.value)
        }

    @Test
    fun `arriving with achievements already loaded focuses the row at once, with comments closed`() =
        runTest(dispatcher) {
            achievements.value = stored
            val viewModel = harness.viewModel()
            advanceUntilIdle()

            viewModel.openAchievementsOnEntry(UNLOCKED_SECOND)

            assertEquals(DetailSection.ACHIEVEMENTS, viewModel.uiState.value.requestedFocus.section)
            assertEquals(0, viewModel.uiState.value.requestedFocus.achievementRow)
            assertNull(viewModel.achievementComments.state.value)
        }

    @Test
    fun `the first row request opens the section on the first row`() = runTest(dispatcher) {
        achievements.value = stored
        val viewModel = harness.viewModel()
        advanceUntilIdle()

        viewModel.openAchievementsOnEntry(com.nendo.argosy.ui.navigation.Screen.GameDetail.ACHIEVEMENTS_FIRST_ROW)

        assertEquals(DetailSection.ACHIEVEMENTS, viewModel.uiState.value.requestedFocus.section)
        assertEquals(0, viewModel.uiState.value.requestedFocus.achievementRow)
    }

    @Test
    fun `returning to the screen does not reopen a section the user left`() = runTest(dispatcher) {
        achievements.value = stored
        val viewModel = harness.viewModel()
        advanceUntilIdle()

        viewModel.openAchievementsOnEntry(LOCKED_THIRD)
        viewModel.focusDetailRail(DetailSection.OVERVIEW)
        viewModel.openAchievementsOnEntry(LOCKED_THIRD)

        assertEquals(DetailSection.OVERVIEW, viewModel.uiState.value.requestedFocus.section)
        assertNull(viewModel.uiState.value.achievementEntryFocusRaId)
    }

    @Test
    fun `leaving the section before achievements load drops the pending focus`() = runTest(dispatcher) {
        val viewModel = harness.viewModel()
        advanceUntilIdle()

        viewModel.openAchievementsOnEntry(LOCKED_THIRD)
        viewModel.focusDetailRail(DetailSection.OVERVIEW)
        achievements.value = stored
        advanceUntilIdle()

        assertEquals(DetailSection.OVERVIEW, viewModel.uiState.value.requestedFocus.section)
        assertNull(viewModel.uiState.value.achievementEntryFocusRaId)
    }

    private fun achievement(raId: Long, unlocked: Boolean) = AchievementUi(
        raId = raId,
        title = "Achievement $raId",
        description = null,
        points = 5,
        type = null,
        badgeUrl = null,
        isUnlocked = unlocked
    )
}

internal class GameDetailViewModelHarness(private val achievements: MutableStateFlow<List<AchievementUi>>) {
    val gameRepository = mockk<com.nendo.argosy.data.repository.GameRepository>(relaxed = true)
    val emulatorResolver = mockk<com.nendo.argosy.data.emulator.EmulatorResolver>(relaxed = true)
    val gameLaunchDelegate =
        mockk<com.nendo.argosy.ui.screens.common.GameLaunchDelegate>(relaxed = true)
    private val playOptionsDelegate =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.PlayOptionsDelegate>(relaxed = true)
    private val preferences = mockk<com.nendo.argosy.data.preferences.UserPreferencesRepository>(relaxed = true)
    private val controlsPreferences =
        mockk<com.nendo.argosy.data.preferences.ControlsPreferencesRepository>(relaxed = true)
    private val syncPreferences = mockk<com.nendo.argosy.data.preferences.SyncPreferencesRepository>(relaxed = true)
    private val builtinPreferences =
        mockk<com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository>(relaxed = true)
    val saveChannelDelegate = com.nendo.argosy.ui.common.savechannel.SaveChannelDelegate(
        holder = com.nendo.argosy.ui.common.savechannel.SaveChannelStateHolder(),
        savesDelegate = mockk(relaxed = true),
        statesDelegate = mockk(relaxed = true),
        snapshotDelegate = mockk(relaxed = true),
        versionDelegate = mockk(relaxed = true),
        saveSyncRepository = mockk(relaxed = true),
        activeSaveRepository = mockk(relaxed = true) { io.mockk.coEvery { getActiveChannel(any()) } returns "slot" },
        soundManager = mockk(relaxed = true)
    )
    val modalResetSignal = com.nendo.argosy.ui.ModalResetSignal()
    private val saveManagement =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.SaveManagementDelegate>(relaxed = true)
    private val playSessionTracker = mockk<com.nendo.argosy.data.emulator.PlaySessionTracker>(relaxed = true)
    val collectionModalDelegate =
        mockk<com.nendo.argosy.ui.screens.common.CollectionModalDelegate>(relaxed = true)
    val pickerModalDelegate =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.PickerModalDelegate>(relaxed = true)
    val downloadDelegate =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.DownloadDelegate>(relaxed = true)
    private val screenshotDelegate =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.ScreenshotDelegate>(relaxed = true)
    val ratingsStatus =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.RatingsStatusDelegate>(relaxed = true)
    val moreOptionsDelegate =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.MoreOptionsDelegate>(relaxed = true)
    private val perGameSettingsDelegate =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.PerGameSettingsDelegate>(relaxed = true)
    private val achievementDelegate =
        mockk<com.nendo.argosy.ui.screens.gamedetail.delegates.AchievementDelegate>(relaxed = true)
    private val socialRepository = mockk<com.nendo.argosy.data.social.SocialRepository>(relaxed = true)
    private val gradientExtractionDelegate =
        mockk<com.nendo.argosy.ui.screens.common.GradientExtractionDelegate>(relaxed = true)
    private val appsRepository = mockk<com.nendo.argosy.data.repository.AppsRepository>(relaxed = true)
    val siblingChoice = mockk<com.nendo.argosy.ui.screens.common.SiblingChoiceDelegate>(relaxed = true)

    fun stub() {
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
        every { moreOptionsDelegate.state } returns MutableStateFlow(MoreOptionsState())
        every { perGameSettingsDelegate.state } returns MutableStateFlow(
            com.nendo.argosy.ui.screens.gamedetail.delegates.PerGameSettingsState()
        )
        every { achievementDelegate.achievements } returns achievements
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
    }

    fun viewModel() = GameDetailViewModel(
        context = mockk(relaxed = true),
        gameDiscDao = mockk(relaxed = true),
        gameFileDao = mockk(relaxed = true),
        platformRepository = mockk(relaxed = true),
        emulatorConfigDao = mockk(relaxed = true),
        emulatorDetector = mockk(relaxed = true) {
            every { installedEmulators } returns MutableStateFlow(emptyList())
        },
        emulatorResolver = emulatorResolver,
        retroArchSideloadCores = mockk(relaxed = true),
        stateSupportResolver = mockk(relaxed = true),
        prefetchGameSaveDataUseCase = mockk(relaxed = true),
        builtinCoreResolver = mockk(relaxed = true),
        notificationManager = mockk(relaxed = true),
        gameRepository = gameRepository,
        playStatsRepository = mockk {
            coEvery { historyOfGame(any()) } returns com.nendo.argosy.data.model.GamePlayHistory()
        },
        activeSaveRepository = mockk(relaxed = true),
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
        modalResetSignal = modalResetSignal,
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
        variantResolver = mockk(relaxed = true) { coEvery { resolveVariant(any()) } returns null },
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
    ).apply { ioDispatcher = Dispatchers.Main }
}
