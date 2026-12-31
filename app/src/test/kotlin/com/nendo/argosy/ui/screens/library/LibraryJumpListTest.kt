package com.nendo.argosy.ui.screens.library

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.local.entity.GameListItem
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.SourceFilter
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.model.GameButtons
import com.nendo.argosy.data.preferences.LibraryLayout
import com.nendo.argosy.data.preferences.DisplayPreferences
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.ui.gamesview.GamesViewRegion
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.gameoptions.GameOptionGroup
import com.nendo.argosy.ui.gameoptions.GameOptionIcon
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.ui.gameoptions.GameOptionText
import com.nendo.argosy.ui.gameoptions.everyRowOf
import com.nendo.argosy.ui.screens.stream.noStreamLaunch
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LibraryJumpListTest {

    private val dispatcher = StandardTestDispatcher()
    private val gameRepository = mockk<com.nendo.argosy.data.repository.GameRepository>(relaxed = true)
    private val mediaRepository = mockk<com.nendo.argosy.data.repository.MediaRepository>(relaxed = true)
    private val platformRepository = mockk<com.nendo.argosy.data.repository.PlatformRepository>(relaxed = true)
    private val preferences = mockk<com.nendo.argosy.data.preferences.UserPreferencesRepository>(relaxed = true)
    private val gameActions = mockk<com.nendo.argosy.ui.screens.common.GameActionsDelegate>(relaxed = true)
    private val siblingChoice = mockk<com.nendo.argosy.ui.screens.common.SiblingChoiceDelegate>(relaxed = true)
    private val gameLaunchDelegate =
        mockk<com.nendo.argosy.ui.screens.common.GameLaunchDelegate>(relaxed = true)
    private val collectionModalDelegate =
        mockk<com.nendo.argosy.ui.screens.common.CollectionModalDelegate>(relaxed = true)
    private val gradientExtractionDelegate =
        mockk<com.nendo.argosy.ui.screens.common.GradientExtractionDelegate>(relaxed = true)
    private val quickNavigation = MutableStateFlow(true)
    private val downloadIndicators = MutableStateFlow<Map<Long, GameDownloadIndicator>>(emptyMap())
    private val streamLauncher = noStreamLaunch().create(mockk())
    private val openedDetails = mutableListOf<Long>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { gameLaunchDelegate.syncOverlayState } returns MutableStateFlow(null)
        every { gameLaunchDelegate.discPickerState } returns MutableStateFlow(null)
        every { gameLaunchDelegate.variantPickerState } returns MutableStateFlow(null)
        every { gameLaunchDelegate.memcardPickerState } returns MutableStateFlow(null)
        every { collectionModalDelegate.state } returns MutableStateFlow(
            com.nendo.argosy.ui.screens.common.CollectionModalDelegate.State()
        )
        every { gradientExtractionDelegate.gradients } returns MutableStateFlow(emptyMap())
        every { gradientExtractionDelegate.getGradient(any()) } returns null
        every { gameRepository.observeHiddenList() } returns flowOf(emptyList())
        every { gameRepository.observeAllList() } returns flowOf(
            listOf(game(1, "alpha"), game(2, "apple"), game(3, "banana"), game(4, "cherry"))
        )
        every { mediaRepository.isSignedIn } returns flowOf(false)
        every { mediaRepository.observeLibraries() } returns flowOf(emptyList())
        every { platformRepository.observePlatformSystemsWithGames() } returns MutableStateFlow(emptyList())
        every { preferences.gameButtons } returns GameButtons()
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.loaded(layout: LibraryLayout): Pair<LibraryViewModel, InputHandler> {
        every { preferences.userPreferences } returns flowOf(UserPreferences(display = DisplayPreferences(libraryLayout = layout)))
        val viewModel = viewModel()
        viewModel.setInitialSourceFilter(SourceFilter.ALL)
        advanceUntilIdle()
        val handler = viewModel.createInputHandler(
            isDefaultView = true,
            onGameSelect = { openedDetails += it },
            onMediaLibrarySelect = {},
            onNavigateToDefault = {},
            onDrawerToggle = {}
        )
        return viewModel to handler
    }

    @Test
    fun `left from the first column of a grid row enters the jump list at the current section`() = runTest(dispatcher) {
        val (viewModel, handler) = loaded(LibraryLayout.GRID)
        handler.onRight()

        assertTrue(handler.onLeft().handled)
        assertFalse(viewModel.uiState.value.isJumpListFocused)
        assertTrue(handler.onLeft().handled)

        val state = viewModel.uiState.value
        assertTrue(state.isJumpListFocused)
        assertEquals(state.currentSectionLabel, state.sectionLabels.getOrNull(state.gamesFocus.jumpIndex))
        assertEquals(0, state.focusedIndex)
    }

    @Test
    fun `left in list layout enters the jump list`() = runTest(dispatcher) {
        val (viewModel, handler) = loaded(LibraryLayout.LIST)

        assertTrue(handler.onLeft().handled)

        assertEquals(0, viewModel.uiState.value.gamesFocus.jumpIndex)
        assertTrue(viewModel.uiState.value.isJumpListFocused)
    }

    @Test
    fun `up and down on the jump list jump the games at once and stop at the ends`() = runTest(dispatcher) {
        val (viewModel, handler) = loaded(LibraryLayout.LIST)
        handler.onLeft()

        val down = handler.onDown()
        assertEquals(SoundType.SECTION_CHANGE, down.soundOverride)
        assertEquals("banana", viewModel.uiState.value.focusedGame?.sortTitle)
        assertTrue(viewModel.uiState.value.isJumpListFocused)

        handler.onUp()
        assertTrue(handler.onUp().handled)
        assertEquals("alpha", viewModel.uiState.value.focusedGame?.sortTitle)
        assertEquals(0, viewModel.uiState.value.gamesFocus.jumpIndex)
    }

    @Test
    fun `confirm, right and back each return to the games where the list left them`() = runTest(dispatcher) {
        val (viewModel, handler) = loaded(LibraryLayout.LIST)

        handler.onLeft()
        handler.onDown()
        assertTrue(handler.onConfirm().handled)
        assertFalse(viewModel.uiState.value.isJumpListFocused)
        assertEquals("banana", viewModel.uiState.value.focusedGame?.sortTitle)

        handler.onLeft()
        assertTrue(handler.onRight().handled)
        assertFalse(viewModel.uiState.value.isJumpListFocused)

        handler.onLeft()
        assertTrue(handler.onBack().handled)
        assertFalse(viewModel.uiState.value.isJumpListFocused)
        assertTrue(openedDetails.isEmpty())
    }

    @Test
    fun `left past the jump list is left to the app`() = runTest(dispatcher) {
        val (_, handler) = loaded(LibraryLayout.LIST)
        handler.onLeft()

        assertFalse(handler.onLeft().handled)
    }

    @Test
    fun `the header's Filter opens the drawer, and Search opens it on the search`() = runTest(dispatcher) {
        val (viewModel, handler) = loaded(LibraryLayout.LIST)
        handler.onUp()
        handler.onRight()
        assertEquals(GamesViewRegion.SEARCH_BUTTON, viewModel.uiState.value.gamesFocus.region)
        handler.onConfirm()
        assertTrue(viewModel.uiState.value.showFilterMenu)
        assertEquals(FilterCategory.SEARCH, viewModel.uiState.value.currentFilterCategory)
        viewModel.closeFilterMenu()
        assertFalse(viewModel.uiState.value.isPlatformGrid)

        handler.onUp()
        handler.onRight()
        handler.onRight()
        handler.onConfirm()
        assertTrue(viewModel.uiState.value.showFilterMenu)
        assertEquals(FilterCategory.SORT, viewModel.uiState.value.currentFilterCategory)
    }

    @Test
    fun `up from the top row reaches the switcher and the view button`() = runTest(dispatcher) {
        val (viewModel, handler) = loaded(LibraryLayout.LIST)

        assertTrue(handler.onUp().handled)
        assertEquals(GamesViewRegion.SWITCHER, viewModel.uiState.value.gamesFocus.region)

        repeat(3) { handler.onRight() }
        assertEquals(GamesViewRegion.VIEW_BUTTON, viewModel.uiState.value.gamesFocus.region)
        assertTrue(handler.onConfirm().handled)
        assertTrue(viewModel.viewSettings.isOpen)

        viewModel.closeViewSettings()
        assertTrue(handler.onDown().handled)
        assertEquals(GamesViewRegion.GAMES, viewModel.uiState.value.gamesFocus.region)
    }

    @Test
    fun `bumpers are left to the app on the game list and held on the jump list`() = runTest(dispatcher) {
        val (_, handler) = loaded(LibraryLayout.LIST)

        assertFalse(handler.onPrevSection().handled)
        assertFalse(handler.onNextSection().handled)

        handler.onLeft()
        assertTrue(handler.onPrevSection().handled)
        assertTrue(handler.onNextSection().handled)
    }

    @Test
    fun `with quick navigation on the triggers do not jump between sections`() = runTest(dispatcher) {
        val (viewModel, handler) = loaded(LibraryLayout.LIST)

        assertTrue(handler.onNextTrigger().handled)

        assertEquals(0, viewModel.uiState.value.focusedIndex)
        assertFalse(viewModel.uiState.value.isJumpListFocused)
    }

    @Test
    fun `with quick navigation off the triggers jump to the next section`() = runTest(dispatcher) {
        quickNavigation.value = false
        val (viewModel, handler) = loaded(LibraryLayout.LIST)

        assertTrue(handler.onNextTrigger().handled)
        advanceUntilIdle()

        assertEquals("banana", viewModel.uiState.value.focusedGame?.sortTitle)
    }

    @Test
    fun `the right stick jumps sections and wraps both ways`() = runTest(dispatcher) {
        val (viewModel, handler) = loaded(LibraryLayout.LIST)

        val up = handler.onRightStickUp()
        advanceUntilIdle()
        assertTrue(up.handled)
        assertEquals(SoundType.SECTION_CHANGE, up.soundOverride)
        assertEquals("cherry", viewModel.uiState.value.focusedGame?.sortTitle)

        assertTrue(handler.onRightStickDown().handled)
        advanceUntilIdle()
        assertEquals("alpha", viewModel.uiState.value.focusedGame?.sortTitle)
    }

    @Test
    fun `the right stick is held without jumping while the jump list has focus`() = runTest(dispatcher) {
        val (viewModel, handler) = loaded(LibraryLayout.LIST)
        handler.onLeft()

        val result = handler.onRightStickDown()
        advanceUntilIdle()

        assertTrue(result.handled)
        assertNull(result.soundOverride)
        assertEquals(0, viewModel.uiState.value.focusedIndex)
    }

    @Test
    fun `with quick navigation off the bumpers stay in the library`() = runTest(dispatcher) {
        quickNavigation.value = false
        val (_, handler) = loaded(LibraryLayout.LIST)

        assertTrue(handler.onPrevSection().handled)
        assertTrue(handler.onNextSection().handled)
    }

    @Test
    fun `by default Y opens the focused game's details and X favourites it`() = runTest(dispatcher) {
        val (_, handler) = loaded(LibraryLayout.LIST)

        assertTrue(handler.onSecondaryAction().handled)
        assertEquals(listOf(1L), openedDetails)
        coVerify(exactly = 0) { gameActions.toggleFavorite(any()) }

        assertTrue(handler.onContextMenu().handled)
        advanceUntilIdle()
        coVerify(exactly = 1) { gameActions.toggleFavorite(1L) }
    }

    @Test
    fun `a library override changes the library's buttons`() = runTest(dispatcher) {
        every { preferences.gameButtons } returns checkNotNull(
            GameButtons().withOverride(GameButtonView.LIBRARY, GameButtons.Y_PRESS, GameButtonAction.FILTER)
        )
        val (viewModel, handler) = loaded(LibraryLayout.LIST)

        assertTrue(handler.onSecondaryAction().handled)
        assertTrue(viewModel.uiState.value.showFilterMenu)
        assertTrue(openedDetails.isEmpty())
    }

    @Test
    fun `confirm opens details when the setting says so, and holding it plays`() = runTest(dispatcher) {
        every { preferences.gameButtons } returns checkNotNull(
            GameButtons().withGlobal(GameButtons.A_PRESS, GameButtonAction.DETAILS)
                ?.withGlobal(GameButtons.A_HOLD, GameButtonAction.PLAY)
        )
        val (_, handler) = loaded(LibraryLayout.LIST)

        assertTrue(handler.onConfirm().handled)
        assertEquals(listOf(1L), openedDetails)

        assertTrue(handler.onLongConfirm().handled)
        verify(exactly = 1) { siblingChoice.requestDownload(any(), 1L, any()) }
        assertEquals(listOf(1L), openedDetails)
    }

    @Test
    fun `confirm plays when the setting says so, and holding it opens details`() = runTest(dispatcher) {
        val (_, handler) = loaded(LibraryLayout.LIST)

        assertTrue(handler.onConfirm().handled)
        verify(exactly = 1) { siblingChoice.requestDownload(any(), 1L, any()) }
        assertTrue(openedDetails.isEmpty())

        assertTrue(handler.onLongConfirm().handled)
        assertEquals(listOf(1L), openedDetails)
    }

    @Test
    fun `playing a game whose download is paused resumes it`() = runTest(dispatcher) {
        downloadIndicators.value = mapOf(1L to GameDownloadIndicator(isPaused = true))
        val (_, handler) = loaded(LibraryLayout.LIST)

        assertTrue(handler.onConfirm().handled)

        verify(exactly = 1) { gameActions.downloads.resumeDownload(1L) }
        verify(exactly = 0) { siblingChoice.requestDownload(any(), any(), any()) }
    }

    @Test
    fun `playing a game that is downloading does not queue it again`() = runTest(dispatcher) {
        downloadIndicators.value = mapOf(1L to GameDownloadIndicator(isDownloading = true))
        val (_, handler) = loaded(LibraryLayout.LIST)

        val downloads = gameActions.downloads

        assertTrue(handler.onConfirm().handled)

        verify(exactly = 1) { downloads.pressWhileDownloading(1L, isExtracting = false) }
        verify(exactly = 0) { downloads.resumeDownload(any()) }
        verify(exactly = 0) { siblingChoice.requestDownload(any(), any(), any()) }
    }

    @Test
    fun `A opens the filter in the library alone when only the library asks for it`() = runTest(dispatcher) {
        val buttons = checkNotNull(
            GameButtons().withOverride(GameButtonView.LIBRARY, GameButtons.A_PRESS, GameButtonAction.FILTER)
        )
        every { preferences.gameButtons } returns buttons
        val (viewModel, handler) = loaded(LibraryLayout.LIST)

        assertTrue(handler.onConfirm().handled)

        assertTrue(viewModel.uiState.value.showFilterMenu)
        verify(exactly = 0) { siblingChoice.requestDownload(any(), any(), any()) }
        assertEquals(GameButtonAction.PLAY, buttons.actionFor(GameButtons.A_PRESS, GameButtonView.HOME))
        assertEquals(GameButtonAction.PLAY, buttons.actionFor(GameButtons.A_PRESS, GameButtonView.COLLECTIONS))
    }

    @Test
    fun `library handles every row its menu can show`() = runTest(dispatcher) {
        val (viewModel, _) = loaded(LibraryLayout.LIST)
        val state = viewModel.uiState.value.copy(isCustomGridHome = true)
        val game = requireNotNull(state.focusedGame)
            .copy(isDownloaded = true, canRemoveOriginal = true, canRemoveFromLibrary = true)
        val online = com.nendo.argosy.data.remote.romm.ServerState.ONLINE

        val shown = everyRowOf(libraryGameOptionsContext(state, game, online))

        assertEquals(emptySet<GameOptionId>(), shown - viewModel.gameOptionHandlers(state, game) { }.handledIds)
    }

    @Test
    fun `where streaming comes first, playing streams and the download row still downloads`() = runTest(dispatcher) {
        every { streamLauncher.leadsWithStream(any(), any(), isOnDevice = false) } returns true
        val (viewModel, handler) = loaded(LibraryLayout.LIST)

        assertTrue(handler.onConfirm().handled)
        verify(exactly = 1) { streamLauncher.open(1L) }
        verify(exactly = 0) { siblingChoice.requestDownload(any(), any(), any()) }

        val download = GameOptionRow(
            id = GameOptionId.DOWNLOAD,
            group = GameOptionGroup.PLAY,
            label = GameOptionText(),
            icon = GameOptionIcon.DOWNLOAD
        )
        viewModel.runGameOption(download, onGameSelect = {})
        verify(exactly = 1) { siblingChoice.requestDownload(any(), 1L, any()) }
        verify(exactly = 1) { streamLauncher.open(any()) }
    }

    private fun game(id: Long, title: String) = GameListItem(
        id = id,
        platformId = 7,
        platformSlug = "snes",
        title = title,
        sortTitle = title,
        localPath = null,
        source = GameSource.ROMM_REMOTE,
        isFavorite = false,
        isHidden = false,
        isMultiDisc = false,
        rommId = id,
        steamAppId = null,
        packageName = null,
        steamLauncher = null,
        playCount = 0,
        playTimeMinutes = 0,
        lastPlayed = null,
        genre = null,
        players = null,
        rating = null,
        userRating = 0,
        userDifficulty = 0,
        releaseYear = null,
        addedAt = Instant.EPOCH,
        achievementCount = 0,
        earnedAchievementCount = 0,
        completion = 0,
        status = null,
        developer = null,
        igdbId = null,
        timeToBeatMainSec = null
    )

    private fun viewModel() = LibraryViewModel(
        context = mockk(relaxed = true),
        platformRepository = platformRepository,
        gameRepository = gameRepository,
        mediaRepository = mediaRepository,
        collectionRepository = mockk(relaxed = true),
        gameNavigationContext = mockk(relaxed = true),
        notificationManager = mockk(relaxed = true),
        preferencesRepository = preferences,
        homeTileRepository = mockk(relaxed = true),
        customGridShapeStore = mockk(relaxed = true),
        syncPreferencesRepository = mockk(relaxed = true),
        controlsPreferencesRepository = mockk(relaxed = true),
        displayPreferencesRepository = mockk<com.nendo.argosy.data.preferences.DisplayPreferencesRepository>(relaxed = true).also { display ->
            every { display.preferences } answers { preferences.userPreferences.map { it.display } }
        },
        appPreferencesRepository = mockk(relaxed = true),
        soundManager = mockk(relaxed = true),
        gameActions = gameActions,
        gameLaunchDelegate = gameLaunchDelegate,
        collectionModalDelegate = collectionModalDelegate,
        romMRepository = mockk(relaxed = true),
        playStoreService = mockk(relaxed = true),
        imageCacheManager = mockk(relaxed = true),
        platformSyncQueue = mockk(relaxed = true),
        repairImageCacheUseCase = mockk(relaxed = true),
        modalResetSignal = com.nendo.argosy.ui.ModalResetSignal(),
        gradientExtractionDelegate = gradientExtractionDelegate,
        downloadIndicatorSource = mockk { every { indicators } returns downloadIndicators },
        emulatorDetector = mockk(relaxed = true),
        steamLauncherLinkController = mockk(relaxed = true),
        downloadFileStatusRepository = mockk(relaxed = true),
        siblingChoice = siblingChoice,
        socialRepository = mockk(relaxed = true),
        saveListStatusRepository = mockk(relaxed = true),
        libraryDefaultPlatformMigration = mockk(relaxed = true),
        showcaseSource = mockk(relaxed = true),
        reorderPlatforms = mockk(relaxed = true),
        quickNavigation = mockk { every { enabled } returns quickNavigation },
        launchProgressTracker = mockk { io.mockk.every { launchLive } returns MutableStateFlow(false) },
        runningGameMenu = mockk(relaxed = true),
        streamLaunch = mockk { every { create(any()) } returns streamLauncher },
        filterMemory = LibraryFilterMemory(),
        focusLeds = mockk(relaxed = true)
    ).also { it.listDispatcher = dispatcher }
}
