package com.nendo.argosy.ui.screens.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.APP_BAR_DRAWER_INDEX
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.data.local.entity.CollectionType
import com.nendo.argosy.data.repository.CustomGridShapeStore
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.preferences.BoxArtBorderStyle
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.download.DownloadManager
import com.nendo.argosy.domain.model.RequiredAction
import com.nendo.argosy.data.remote.ra.RAConsoleIds
import com.nendo.argosy.domain.usecase.achievement.FetchAchievementsUseCase
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.ui.navigation.GameNavigationContext
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.core.event.AchievementUpdateBus
import com.nendo.argosy.ui.screens.common.CollectionModalDelegate
import com.nendo.argosy.ui.screens.common.GradientExtractionDelegate
import com.nendo.argosy.ui.screens.common.GameLaunchDelegate
import com.nendo.argosy.ui.screens.common.GameStart
import com.nendo.argosy.ui.screens.common.LaunchRequest
import com.nendo.argosy.ui.ModalResetSignal
import com.nendo.argosy.hardware.AmbientLedManager
import com.nendo.argosy.ui.common.GridFocusNavigator
import com.nendo.argosy.ui.common.badgeTarget
import com.nendo.argosy.ui.common.groundGameId
import com.nendo.argosy.domain.model.FeatureTileContent
import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.customCover
import com.nendo.argosy.domain.model.stackSource
import com.nendo.argosy.domain.model.MediaTilePlayback
import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.screens.home.games.HomeGamesController
import com.nendo.argosy.ui.components.offersTileAudio
import com.nendo.argosy.ui.components.sharedBackdropActions
import com.nendo.argosy.ui.home.grid.runGridEditorCommand
import com.nendo.argosy.ui.gameoptions.GameDeleteKind
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.ui.gameoptions.buildGameOptions
import com.nendo.argosy.ui.gameoptions.gameOptionsOpeningFocus
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.home.delegates.HomeDockDelegate
import com.nendo.argosy.ui.screens.home.delegates.HomeDownloadDelegate
import com.nendo.argosy.ui.screens.home.delegates.HomeGameMenuDelegate
import com.nendo.argosy.ui.screens.home.carousel.CarouselFocusRow
import com.nendo.argosy.ui.screens.home.delegates.HomeInputActions
import com.nendo.argosy.ui.screens.home.delegates.HomeInputHandler
import com.nendo.argosy.ui.screens.home.delegates.HomeLibraryDelegate
import com.nendo.argosy.ui.screens.home.delegates.HomeMediaDelegate
import com.nendo.argosy.ui.screens.home.delegates.HomeNavigationDelegate
import com.nendo.argosy.domain.model.MediaPlayTarget
import com.nendo.argosy.ui.screens.home.delegates.HomeSyncDelegate
import com.nendo.argosy.ui.screens.home.delegates.HomeTilePickerDelegate
import com.nendo.argosy.ui.screens.home.delegates.HomeVideoPreviewDelegate
import com.nendo.argosy.ui.screens.home.delegates.PlatformChangeResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import com.nendo.argosy.ui.common.toRunningGamesUi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import com.nendo.argosy.ui.startup.HomeBootLog
import javax.inject.Inject

/**
 * The widgets tab's rows in this surface's words. The list itself is written once in
 * [com.nendo.argosy.ui.common.featureTilePickerEntries].
 */
private val HOME_FEATURE_TILE_PICKER_STRINGS = com.nendo.argosy.ui.common.FeatureTilePickerStrings(
    randomTitle = R.string.tile_picker_feature_random_title,
    randomSubtitle = R.string.tile_picker_feature_random_subtitle,
    continueTitle = R.string.tile_picker_feature_continue_title,
    continueSubtitle = R.string.tile_picker_feature_continue_subtitle,
    raTitle = R.string.tile_picker_feature_ra_title,
    raSubtitle = R.string.tile_picker_feature_ra_subtitle,
    libraryLinkTitle = R.string.tile_picker_feature_library_link_title,
    libraryLinkSubtitle = R.string.tile_picker_feature_library_link_subtitle
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val savedStateHandle: SavedStateHandle,
    private val gameRepository: GameRepository,
    private val displayAffinityHelper: com.nendo.argosy.util.DisplayAffinityHelper,
    private val appShortcutActions: com.nendo.argosy.ui.screens.common.AppShortcutActions,
    private val preferencesRepository: UserPreferencesRepository,
    private val notificationManager: NotificationManager,
    private val gameNavigationContext: GameNavigationContext,
    private val downloadManager: DownloadManager,
    private val soundManager: SoundFeedbackManager,
    private val gameLaunchDelegate: GameLaunchDelegate,
    private val collectionModalDelegate: CollectionModalDelegate,
    private val fetchAchievementsUseCase: FetchAchievementsUseCase,
    private val achievementUpdateBus: AchievementUpdateBus,
    private val modalResetSignal: ModalResetSignal,
    private val gradientExtractionDelegate: GradientExtractionDelegate,
    private val ambientLedManager: AmbientLedManager,
    val libraryDelegate: HomeLibraryDelegate,
    val navigationDelegate: HomeNavigationDelegate,
    val downloadDelegate: HomeDownloadDelegate,
    val syncDelegate: HomeSyncDelegate,
    private val inputTourDelegate: com.nendo.argosy.ui.inputtour.InputTourDelegate,
    val videoPreviewDelegate: HomeVideoPreviewDelegate,
    val gameMenuDelegate: HomeGameMenuDelegate,
    val mediaDelegate: HomeMediaDelegate,
    val tilePickerDelegate: HomeTilePickerDelegate,
    private val dockDelegate: HomeDockDelegate,
    private val columnsDelegate: com.nendo.argosy.ui.screens.home.delegates.HomeColumnsDelegate,
    private val steamLauncherLinkController: com.nendo.argosy.data.steam.SteamLauncherLinkController,
    private val appsRepository: com.nendo.argosy.data.repository.AppsRepository,
    private val homeTileRepository: com.nendo.argosy.data.repository.HomeTileRepository,
    private val customGridShapeStore: CustomGridShapeStore,
    private val homeLayoutWriter: com.nendo.argosy.data.repository.HomeLayoutWriter,
    private val homeEditorRequest: com.nendo.argosy.ui.home.grid.HomeEditorRequest,
    private val homeGridPageRepository: com.nendo.argosy.data.repository.HomeGridPageRepository,
    private val raTileContentRepository: com.nendo.argosy.data.repository.RaTileContentRepository,
    private val pageChooserEntrySource: com.nendo.argosy.ui.home.grid.PageChooserEntrySource,
    private val collectionRepository: com.nendo.argosy.data.repository.CollectionRepository,
    private val advanceCollectionFocusUseCase:
        com.nendo.argosy.domain.usecase.collection.AdvanceCollectionFocusUseCase,
    private val prepareCollectionQueueUseCase:
        com.nendo.argosy.domain.usecase.collection.PrepareCollectionQueueUseCase,
    private val homeTilePromptQueue: com.nendo.argosy.data.repository.HomeTilePromptQueue,
    private val syncPreferencesRepository: com.nendo.argosy.data.preferences.SyncPreferencesRepository,
    private val displayPreferencesRepository: com.nendo.argosy.data.preferences.DisplayPreferencesRepository,
    private val appPreferencesRepository: com.nendo.argosy.data.preferences.AppPreferencesRepository,
    private val controlsPreferencesRepository: com.nendo.argosy.data.preferences.ControlsPreferencesRepository,
    private val jellyfinPreferencesRepository: com.nendo.argosy.data.preferences.JellyfinPreferencesRepository,
    private val socialRepository: com.nendo.argosy.data.social.SocialRepository,
    private val romMRepository: com.nendo.argosy.data.remote.romm.RomMRepository,
    private val siblingChoice: com.nendo.argosy.ui.screens.common.SiblingChoiceDelegate,
    private val showcaseSource: com.nendo.argosy.ui.common.PresentationShowcaseSource,
    private val quickNavigationSource: com.nendo.argosy.data.preferences.QuickNavigationSource,
    private val firstFrameCache: HomeFirstFrameCache,
    private val monthlyRecap: com.nendo.argosy.ui.components.recap.MonthlyRecapController,
    private val gameActions: com.nendo.argosy.ui.screens.common.GameActionsDelegate,
    runningGames: com.nendo.argosy.data.emulator.background.RunningGames,
    val overview: com.nendo.argosy.ui.screens.home.overview.HomeOverviewDelegate,
    val runningGameMenu: com.nendo.argosy.ui.screens.running.RunningGameMenu,
    streamLaunch: com.nendo.argosy.ui.screens.stream.StreamLaunchController.Factory
) : ViewModel(), HomeInputActions {

    val gameConfirm = com.nendo.argosy.ui.common.GameConfirmController(
        gameActions.removal::deleteDownloadConfirm, gameActions::hideConfirm, viewModelScope,
        gameActions.removal::removeOriginalConfirm
    )

    val streamLauncher = streamLaunch.create(viewModelScope)

    val retroDrawer get() = gameMenuDelegate.retroDrawer

    private var launchingGameId: Long? = null
    private var returningGameId: Long? = null

    private val selectDoubleTap = com.nendo.argosy.ui.screens.home.delegates.SelectDoubleTap(
        scope = viewModelScope,
        windowMs = com.nendo.argosy.ui.theme.generated.InputTokens.Debounce.selectDoubleTapMs,
        clock = android.os.SystemClock::uptimeMillis
    )

    override fun pressSelect(onSingle: () -> Unit) {
        selectDoubleTap.press(onSingle = onSingle, onDouble = { monthlyRecap.openLastMonth() })
    }

    fun onHomeShown() = monthlyRecap.onHomeShown()

    fun onHomeHidden() {
        selectDoubleTap.cancel()
        monthlyRecap.onHomeHidden()
    }

    private val focusLeds = com.nendo.argosy.ui.screens.common.FocusLedColors(ambientLedManager, gradientExtractionDelegate)
    private val homeStarted = MutableStateFlow(false)

    val quickNavigationEnabled: StateFlow<Boolean> get() = quickNavigationSource.enabled

    override fun quickNavigation(): Boolean = quickNavigationSource.enabled.value

    val siblingChoiceState = siblingChoice.state

    private val logoAttempts = mutableSetOf<Long>()
    private var gameMenuOpenJob: Job? = null

    private val companionOwner = com.nendo.argosy.ui.dualscreen.SlotOwner.of("home", this)
    private val tileShowcaseOwner = com.nendo.argosy.ui.dualscreen.SlotOwner.of("home.tile", this)
    private var previousTileSlot: com.nendo.argosy.ui.dualscreen.PresentationSlot? = null
    private var isDescribing = false
    private var awaitsFirstSection =
        firstFrameCache.focus == null && !navigationDelegate.hasSavedRow(savedStateHandle)

    private val _uiState = MutableStateFlow(restoreInitialState())
    override val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    /**
     * Separate from [uiState] because download progress advances twice a second: folding it in
     * rebuilt every row and recomposed the whole screen for a game that may not even be on it.
     */
    val downloadIndicators: StateFlow<Map<Long, GameDownloadIndicator>> =
        downloadDelegate.downloadIndicators

    /**
     * Out of [uiState] for the same reason as [downloadIndicators]: it advances twice a second,
     * and folding it in also re-ran the row and focus recalculation on every tick.
     */
    val mediaDownloadProgress: StateFlow<Map<String, com.nendo.argosy.data.repository.MediaTransferProgress>> =
        mediaDelegate.state
            .map { it.downloadProgress }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())


    private val _events = MutableSharedFlow<HomeEvent>()
    val events: SharedFlow<HomeEvent> = _events.asSharedFlow()

    private val sessionStateStore by lazy { com.nendo.argosy.data.preferences.SessionStateStore(context) }

    private val customGrid = com.nendo.argosy.ui.home.grid.CustomGridCoordinator(
        context = context,
        scope = viewModelScope,
        repository = homeTileRepository,
        pageRepository = homeGridPageRepository,
        pageChooserEntries = { chooser -> pageChooserEntriesFor(chooser) },
        onAdvanceFocusGame = { collectionId, current -> advanceCollectionFocus(collectionId, current) },
        onPrepareQueue = { collectionId, active -> prepareCollectionQueueUseCase(collectionId, active) },
        onFirstQueueGame = { collectionId -> firstGameInCollection(collectionId) },
        ownerUserId = { syncPreferencesRepository.getRommUserId() },
        onPageAdded = { count -> persistCustomGridPageCount(count) },
        onPageRemoved = { count -> persistCustomGridPageRemoval(count) },
        pickerEntries = { category, query, libraryId ->
            when (category) {
                com.nendo.argosy.ui.components.TilePickerCategory.GAMES ->
                    libraryDelegate.searchInstalledForTiles(query)
                com.nendo.argosy.ui.components.TilePickerCategory.COLLECTIONS ->
                    libraryDelegate.collectionsForTiles(query)
                com.nendo.argosy.ui.components.TilePickerCategory.APPS ->
                    libraryDelegate.appsForTiles(query)
                com.nendo.argosy.ui.components.TilePickerCategory.MEDIA ->
                    mediaDelegate.searchForTiles(query, libraryId)
                com.nendo.argosy.ui.components.TilePickerCategory.FEATURES ->
                    featureTileEntries()
            }
        },
        mediaCatalog = tilePickerDelegate,
        featureFilterOptions = {
            com.nendo.argosy.ui.components.FeatureFilterOptions(
                platforms = libraryDelegate.platformOptionsForTiles(),
                genres = gameRepository.getDistinctGenres(oneEntryPerGroup = false),
                series = collectionRepository.getNamesWithGamesByType(CollectionType.SERIES),
                developers = gameRepository.getDistinctDevelopers()
            )
        },
        raGamePickerEntries = { query -> libraryDelegate.searchRaCompatibleForTiles(query) },
        onOpenOnScreen = { target, screen -> openTileOnScreen(target, screen) },
        onOpenStack = { source -> openTileStack(source) },
        autoFolderGames = { rule -> resolveAutoFolderGames(rule) },
        onGridConfig = { config -> viewModelScope.launch { homeLayoutWriter.writeCustomGrid(config) } },
        onGameButtons = { gamesLayout.buttonOverrides.open() },
        onNotice = { message ->
            notificationManager.show(
                title = NotificationText.Res(message),
                type = com.nendo.argosy.core.notification.NotificationType.INFO,
                duration = com.nendo.argosy.core.notification.NotificationDuration.SHORT
            )
        },
        read = { _uiState.value.customGrid },
        write = { transform -> _uiState.update { it.copy(customGrid = transform(it.customGrid)) } }
    )

    private val sectionMusic = com.nendo.argosy.ui.home.grid.SectionMusicFollower(
        scope = viewModelScope,
        clock = android.os.SystemClock::uptimeMillis,
        intervalMs = com.nendo.argosy.ui.theme.generated.ComponentDefaults.CustomGrid.sectionMusicPickupMs.toLong(),
        read = { _uiState.value.customGrid },
        setHeard = customGrid::setHeardSection,
        onHeardChanged = { applyPageAudio() }
    )

    private val gridEditorChrome = com.nendo.argosy.ui.home.grid.GridEditorChromePublisher(
        scope = viewModelScope,
        owner = com.nendo.argosy.ui.dualscreen.SlotOwner.of("home.gridEditor", this),
        grid = _uiState.map { state ->
            state.customGrid.takeIf { state.layoutKind == HomeLayoutKind.CUSTOM_GRID }
        },
        focusedContent = _uiState.map { state ->
            state.customGrid.focusedTile
                ?.takeIf { state.customGrid.editor?.level == com.nendo.argosy.ui.components.EditorLevel.TILE }
                ?.let { tile -> state.tileContentFor(tile, context) }
        },
        channels = DualScreenManagerHolder.instanceFlow.map { it?.gridEditorChannel },
        onCommand = { command -> customGrid.runGridEditorCommand(command) }
    )

    private var resolvedTileTargets: Map<Long, HomeTileTargetRef> = _uiState.value.let { state ->
        state.customGrid.tiles
            .filterNot { it.id in state.pendingTileIds }
            .associate { it.id to it.target }
    }

    private var achievementPrefetchJob: Job? = null
    private val achievementPrefetchDebounceMs = 300L
    private val achievementRefetchThresholdMs = 5 * 60 * 1000L
    private var currentBorderStyle: BoxArtBorderStyle = BoxArtBorderStyle.SOLID
    private var lastPlatformRowRule: PlatformRowRule? = null
    val retroBar = com.nendo.argosy.ui.retro.RetroBarFocus()
    val dockReorder: StateFlow<com.nendo.argosy.ui.components.DockReorderSession?> = dockDelegate.reorder

    fun createDockReorderInputHandler(isRtl: Boolean): InputHandler = dockDelegate.createInputHandler(isRtl)

    init {
        modalResetSignal.signal.onEach {
            gameMenuOpenJob?.cancel()
            gameMenuDelegate.resetMenu()
            siblingChoice.reset()
            stopEditingSections()
        }.launchIn(viewModelScope)

        runningGames.state
            .map { snapshot ->
                snapshot.toRunningGamesUi().games.associate { it.gameId to it.order }
            }
            .distinctUntilChanged()
            .onEach { order ->
                _uiState.update { state ->
                    val anchor = if (state.currentRow == HomeRow.Continue) state.focusedGame?.id else null
                    val next = state.copy(runningOrder = order)
                    if (anchor != null) next.keepingFocusOn(anchor) else next
                }
            }
            .launchIn(viewModelScope)

        _uiState
            .map { HomeFocusSnapshot(it.currentRow, it.focusedGameIndex, it.customGrid.page, it.customGrid.cell) }
            .distinctUntilChanged()
            .onEach { firstFrameCache.focus = it }
            .launchIn(viewModelScope)

        combine(_uiState, gameMenuDelegate.state) { state, menu -> showsScreenNumbers(state, menu) }
            .distinctUntilChanged()
            .onEach { show ->
                val manager = DualScreenManagerHolder.instance ?: return@onEach
                if (show) {
                    manager.showScreenNumbers(com.nendo.argosy.hardware.DisplayBadgeSize.SMALL)
                } else {
                    manager.hideScreenNumbers()
                }
            }
            .launchIn(viewModelScope)

        loadData()
        syncDelegate.initializeRomM(
            viewModelScope,
            onSyncComplete = { refreshRecentGames() },
            onFavoritesRefreshed = { libraryDelegate.loadFavorites() }
        )
        observeBackgroundSettings()
        observeDockApps()
        observeGradientChanges()
        observeSyncOverlay()
        observePlatformChanges()
        observeAchievementUpdates()
        libraryDelegate.observePinnedCollections(viewModelScope)
        observeRecentlyPlayedChanges()
        observeFocusedGame()
        observeSiblingPicks()
        observeCollectionModal()
        observeDelegateStates()
        observeHomeTiles()
        observeGridMusic()
        observeEditorRequests()
        observeTilePrompts()
        columnsDelegate.observe(viewModelScope, _uiState) { transform -> _uiState.update(transform) }
        overview.observe(viewModelScope, _uiState)
        customGrid.setLocalVideoSupported(true)
        mediaDelegate.observe(viewModelScope)
        gradientExtractionDelegate.startBackgroundProcessing(viewModelScope)
    }

    private fun observeDelegateStates() {
        viewModelScope.launch {
            libraryDelegate.state.collect { lib ->
                val gradients = gradientExtractionDelegate.gradients.value
                _uiState.update {
                    it.copy(
                        platforms = lib.platforms,
                        platformItems = lib.platformItems.applyRowGradients(gradients),
                        platformItemsFor = lib.platformItemsFor,
                        recentGames = lib.recentGames.applyGradients(gradients),
                        favoriteGames = lib.favoriteGames.applyGradients(gradients),
                        recommendedGames = lib.recommendedGames.applyGradients(gradients),
                        androidGames = lib.androidGames.applyGradients(gradients),
                        steamGames = lib.steamGames.applyGradients(gradients),
                        pinnedCollections = lib.pinnedCollections,
                        pinnedGames = lib.pinnedGames.mapValues { (_, games) ->
                            games.applyGradients(gradients)
                        },
                        pinnedGamesLoading = lib.pinnedGamesLoading,
                        repairedCoverPaths = lib.repairedCoverPaths
                    ).clampedToCompletePlatformRow(lib.platformItemsComplete)
                        .keepingFocusOn(it.focusedGame?.id)
                }
                openOnFirstSection()
            }
        }
        inputTourDelegate.bind(viewModelScope)
        viewModelScope.launch {
            syncDelegate.state.collect { sync ->
                if (sync.inputTourOpen && !_uiState.value.inputTourOpen) {
                    inputTourDelegate.tour.open(com.nendo.argosy.ui.inputtour.tourLibrary(_uiState.value))
                }
                _uiState.update {
                    it.copy(
                        changelogEntry = sync.changelogEntry,
                        inputTourOpen = sync.inputTourOpen,
                        classicOffer = sync.classicOffer
                    )
                }
            }
        }
        viewModelScope.launch {
            _uiState.map { it.inputTourOpen && !it.isLoading }
                .distinctUntilChanged()
                .collect { ready ->
                    if (ready) inputTourDelegate.tour.offerLibrary(com.nendo.argosy.ui.inputtour.tourLibrary(_uiState.value))
                }
        }
        viewModelScope.launch {
            romMRepository.serverState.collect { serverState ->
                _uiState.update { it.copy(serverState = serverState) }
            }
        }
        viewModelScope.launch {
            videoPreviewDelegate.state.collect { vp ->
                publishHomeVideo(vp)
                _uiState.update {
                    it.copy(
                        videoPreviewPhase = vp.phase,
                        videoPreviewClip = vp.clip,
                        muteVideoPreview = vp.muteVideoPreview,
                        videoWallpaperEnabled = vp.videoWallpaperEnabled,
                        videoWallpaperDelayMs = vp.videoWallpaperDelayMs
                    )
                }
            }
        }
        viewModelScope.launch {
            gameMenuDelegate.state.collect { menu ->
                _uiState.update {
                    it.copy(showGameMenu = menu.showGameMenu)
                }
            }
        }
        viewModelScope.launch {
            mediaDelegate.state.collect { media ->
                _uiState.update { state ->
                    val updated = state.copy(
                        nextUpMedia = media.nextUp,
                        continueWatchingMedia = media.continueWatching,
                        favoriteMedia = media.favorites,
                        tileMedia = media.tileItems,
                        mediaLibraries = media.libraries,
                        mediaLibraryItems = media.libraryItems,
                        mediaLibraryItemsFor = media.libraryItemsFor,
                        mediaLibrariesLoaded = media.librariesLoaded,
                        isMediaSignedIn = media.isSignedIn,
                        isMediaLoading = media.isLoading
                    )
                    if (updated.holdsCurrentRow && updated.isPlatformRowLoading) {
                        updated
                    } else if (updated.holdsCurrentRow) {
                        updated.copy(
                            focusedGameIndex = updated.focusedGameIndex
                                .coerceIn(0, (updated.currentItems.size - 1).coerceAtLeast(0))
                        )
                    } else {
                        updated.copy(
                            currentRow = updated.availableRows.firstOrNull() ?: HomeRow.Continue,
                            focusedGameIndex = 0
                        )
                    }
                }
                syncSelectedMediaLibrary()
                openOnFirstSection()
                customGrid.setMediaAvailable(media.isSignedIn)
            }
        }
    }

    /**
     * Names the library the row under the cursor browses, so the delegate reads that one and no
     * other. Called wherever the row can change, including the moment the library listing first
     * arrives, since a row restored from saved state names a library nothing has looked up yet.
     */
    private fun syncSelectedMediaLibrary() {
        mediaDelegate.selectLibrary(_uiState.value.currentMediaLibrary?.libraryId)
    }

    private fun restoreInitialState(): HomeUiState {
        val carriedFocus = firstFrameCache.focus?.takeIf { !navigationDelegate.hasSavedRow(savedStateHandle) }
        val (savedRow, gameIndex) = carriedFocus?.let { it.row to it.gameIndex }
            ?: navigationDelegate.restoreInitialRow(savedStateHandle)
        val preloaded = libraryDelegate.initialLoadComplete
        val effectiveRow = if (preloaded && savedRow == HomeRow.Continue && carriedFocus == null) {
            libraryDelegate.cachedStartRow
        } else {
            savedRow
        }
        val base = HomeUiState(
            currentRow = effectiveRow,
            focusedGameIndex = gameIndex,
            isLoading = !preloaded
        )
        val prefs = preferencesRepository.latest
        if (prefs == null) {
            HomeBootLog.mark("restoreInitialState: no preferences yet")
            return base
        }
        val grid = prefs.display.homeLayout.customGrid
        val seeded = base.withLayoutFrom(prefs).copy(
            customGrid = base.customGrid.copy(
                gridConfig = grid,
                autoFit = grid.autoFit,
                storedPages = grid.pageCount,
                scrollAxis = grid.scrollAxis,
                pageSettings = firstFrameCache.pageSettings ?: base.customGrid.pageSettings,
                sectionSettings = firstFrameCache.sectionSettings ?: base.customGrid.sectionSettings,
                defaultBackdrop = firstFrameCache.defaultBackdrop
            )
        )
        val tiles = firstFrameCache.tiles?.takeIf { it.gridKind == grid.gridKind }
        HomeBootLog.mark(
            "restoreInitialState layout=${prefs.display.homeLayout.selected} tile cache " +
                if (tiles == null) "miss" else "hit (${tiles.tiles.size} tiles, ${tiles.pendingTileIds.size} pending)"
        )
        if (tiles == null) return seeded
        return seeded.copy(
            customGrid = seeded.customGrid.copy(
                tiles = tiles.tiles,
                raTiles = tiles.raTiles,
                libraryStackSizes = tiles.tileStacks.stackGameCounts(),
                page = carriedFocus?.gridPage ?: seeded.customGrid.page,
                cell = carriedFocus?.gridCell ?: seeded.customGrid.cell
            ),
            tileGames = tiles.tileGames,
            tileCollections = tiles.tileCollections,
            tileApps = tiles.tileApps,
            tileLibraryLinks = tiles.tileLibraryLinks,
            tileStacks = tiles.tileStacks,
            tileFolders = tiles.tileFolders,
            tileShowcases = tiles.tileShowcases,
            continueGameId = tiles.continueGameId,
            raTileSummaries = tiles.raTileSummaries,
            pendingTileIds = tiles.pendingTileIds
        )
    }

    private fun HomeUiState.withLayoutFrom(prefs: UserPreferences): HomeUiState = copy(
        homeArtBlur = prefs.display.homeArtBlur,
        backgroundSaturation = prefs.display.backgroundSaturation,
        backgroundOpacity = prefs.display.backgroundOpacity,
        customBackgroundPath = prefs.display.customBackgroundPath,
        homeBackground = prefs.display.homeBackground,
        carouselConfig = prefs.display.homeLayout.carousel,
        gamesConfig = prefs.display.homeLayout.autoGrid,
        boxArt3d = prefs.display.homeLayout.boxArt3d,
        installedOnlyHome = prefs.display.installedOnlyHome,
        newBadgePlacement = prefs.display.newBadgePlacement,
        videoWallpaperStyle = prefs.display.videoWallpaperStyle,
        videoWallpaperDim = prefs.display.videoWallpaperDim,
        columnsConfig = prefs.display.homeLayout.columns,
        sections = prefs.display.homeLayout.sections,
        layoutKind = displayPreferencesRepository.homeLayoutOnScreen(prefs.display.homeLayout).selected
    )

    private fun saveCurrentState() {
        awaitsFirstSection = false
        val state = _uiState.value
        navigationDelegate.saveCurrentState(savedStateHandle, state.currentRow, state.focusedGameIndex)
    }

    private fun openOnFirstSection() {
        if (!awaitsFirstSection) return
        val state = _uiState.value
        if (state.isLoading || state.sections.order.isEmpty()) return
        val first = state.availableRows.firstOrNull() ?: return
        if (first != state.currentRow) enterRow(first)
    }

    private fun enterRow(row: HomeRow, index: Int = 0) {
        _uiState.update { it.copy(currentRow = row, focusedGameIndex = index) }
        syncSelectedMediaLibrary()
        navigationDelegate.loadRow(viewModelScope, row) { loadRowContent(it) }
    }

    private fun flushLibraryState() {
        val lib = libraryDelegate.state.value
        val gradients = gradientExtractionDelegate.gradients.value
        _uiState.update {
            it.copy(
                platforms = lib.platforms,
                platformItems = lib.platformItems.applyRowGradients(gradients),
                platformItemsFor = lib.platformItemsFor,
                recentGames = lib.recentGames.applyGradients(gradients),
                favoriteGames = lib.favoriteGames.applyGradients(gradients),
                recommendedGames = lib.recommendedGames.applyGradients(gradients),
                androidGames = lib.androidGames.applyGradients(gradients),
                steamGames = lib.steamGames.applyGradients(gradients),
                pinnedCollections = lib.pinnedCollections,
                pinnedGames = lib.pinnedGames.mapValues { (_, games) ->
                    games.applyGradients(gradients)
                },
                pinnedGamesLoading = lib.pinnedGamesLoading,
                repairedCoverPaths = lib.repairedCoverPaths
            ).keepingFocusOn(it.focusedGame?.id)
        }
    }

    private fun observeFocusedGame() {
        viewModelScope.launch {
            socialRepository.friendsActivity.collect { activity ->
                _uiState.update { it.copy(friendsActivity = activity) }
            }
        }
        viewModelScope.launch {
            var previousGameId: Long? = null
            var previousGame: HomeGameUi? = null
            var previousFriends: List<com.nendo.argosy.data.social.FriendActivity> = emptyList()
            _uiState.collect { state ->
                val focusedGame = state.focusedGame
                publishTileShowcase(state)
                val friends = state.friendsFor(focusedGame)
                val sameGame = focusedGame?.id == previousGameId
                if (focusedGame == previousGame && friends == previousFriends) return@collect
                previousGame = focusedGame
                previousFriends = friends
                publishCompanionDetail(focusedGame)
                if (sameGame) return@collect
                previousGameId = focusedGame?.id
                focusedGame?.let { backfillLogo(it) }
            }
        }
        viewModelScope.launch {
            _uiState.map { it.focusedMedia }.distinctUntilChanged().collectLatest(::publishMediaDetail)
        }
    }

    suspend fun followFocusLeds() =
        focusLeds.follow(_uiState.map { state -> state.focusedGame?.let { it.id to it.gradientColors } })

    private fun observeSiblingPicks() {
        siblingChoice.pickChanges
            .onEach { change ->
                refreshTileGamesAndFeatures()
                refreshCurrentRowInternal(anchorGameId = change.refocusTarget(_uiState.value.focusedGame?.id))
            }
            .launchIn(viewModelScope)
    }

    private fun publishTileShowcase(state: HomeUiState) {
        if (!isDescribing) return
        val dsm = DualScreenManagerHolder.instance ?: return
        val tile = state.focusedTile
            ?.takeIf { state.layoutKind == com.nendo.argosy.domain.model.HomeLayoutKind.CUSTOM_GRID }
        val slot = tile?.let { tileShowcaseFor(it, state) }
        if (slot == previousTileSlot) return
        previousTileSlot = slot
        if (slot == null) dsm.releaseSlot(tileShowcaseOwner) else dsm.presentSlot(tileShowcaseOwner, slot)
    }

    private fun tileShowcaseFor(
        tile: com.nendo.argosy.domain.model.HomeTile,
        state: HomeUiState
    ): com.nendo.argosy.ui.dualscreen.PresentationSlot? = when (val target = tile.target) {
        is HomeTileTargetRef.Game -> null
        is HomeTileTargetRef.Collection -> if (target.focusGameId != null) {
            null
        } else {
            state.tileShowcases[tile.id]
        }
        is HomeTileTargetRef.VirtualCollection -> state.tileShowcases[tile.id]
        is HomeTileTargetRef.App -> state.tileApps[target.packageName]?.let { name ->
            detail(
                title = name,
                subtitle = context.getString(R.string.home_grid_tile_app_subtitle)
            )
        }
        is HomeTileTargetRef.Media -> null
        is HomeTileTargetRef.LocalMedia -> detail(
            title = target.filePath.substringAfterLast('/').substringBeforeLast('.'),
            subtitle = context.getString(R.string.home_grid_tile_local_media_subtitle),
            artUrl = state.customGrid.tilePlayback[tile.id]
        )
        is HomeTileTargetRef.Feature -> when (target.kind) {
            FeatureTileKind.RANDOM_GAME, FeatureTileKind.CONTINUE -> null
            FeatureTileKind.RA_SUMMARY -> raTileDetail(state.raTileSummaries[tile.id])
            FeatureTileKind.LIBRARY_LINK -> state.tileShowcases[tile.id]
        }
        is HomeTileTargetRef.Folder -> state.tileShowcases[tile.id]
        is HomeTileTargetRef.Image, is HomeTileTargetRef.Sticker -> null
        HomeTileTargetRef.Unresolvable -> null
    }

    private fun detail(
        title: String,
        subtitle: String? = null,
        artUrl: String? = null,
        facts: List<com.nendo.argosy.ui.dualscreen.CompanionFact> = emptyList()
    ) = com.nendo.argosy.ui.dualscreen.PresentationSlot.Detail(
        com.nendo.argosy.ui.dualscreen.CompanionDetail(
            title = title,
            subtitle = subtitle,
            artUrl = artUrl,
            facts = facts
        )
    )

    private fun raTileDetail(
        summary: com.nendo.argosy.domain.model.RaTileContent?
    ): com.nendo.argosy.ui.dualscreen.PresentationSlot? {
        if (summary == null) return detail(
            title = context.getString(R.string.home_grid_tile_feature_ra_label),
            subtitle = context.getString(R.string.home_grid_tile_feature_ra_signed_out)
        )
        return detail(
            title = summary.username,
            subtitle = context.getString(R.string.home_grid_tile_feature_ra_label),
            facts = listOf(
                com.nendo.argosy.ui.dualscreen.CompanionFact(
                    context.getString(R.string.home_grid_tile_ra_points_label),
                    summary.points.toString()
                ),
                com.nendo.argosy.ui.dualscreen.CompanionFact(
                    context.getString(R.string.home_grid_tile_ra_unlocks_label),
                    summary.unlocks.toString()
                )
            )
        )
    }

    private var logoPrefetch: kotlinx.coroutines.Job? = null

    private fun backfillLogo(focused: HomeGameUi) {
        val state = _uiState.value
        val layout = DualScreenManagerHolder.instance?.presentationStyle?.value?.layout
        val isColumns = state.layoutKind == HomeLayoutKind.COLUMNS
        if (!isColumns && layout != com.nendo.argosy.domain.model.PresentationLayout.LOGO) return
        val rowGames = if (isColumns) {
            state.columns.focusedColumn?.items.orEmpty()
        } else {
            state.currentItems
        }.filterIsInstance<HomeRowItem.Game>().map { it.game }
        val onScreen = listOf(focused) + state.tileGames.values + rowGames
        val pending = onScreen.filter { it.logoPath == null && it.id !in logoAttempts }
            .distinctBy { it.id }
        if (pending.isEmpty() || logoPrefetch?.isActive == true) return
        pending.forEach { logoAttempts.add(it.id) }
        logoPrefetch = viewModelScope.launch {
            var fetched = false
            pending.forEach { game ->
                val path = romMRepository.fetchLogo(game.id)
                if (path?.startsWith("/") == true) {
                    fetched = true
                    if (game.id == _uiState.value.focusedGame?.id) refreshLogoHolders()
                }
            }
            if (fetched) refreshLogoHolders()
        }
    }

    private suspend fun refreshLogoHolders() {
        refreshTileGamesAndFeatures()
        refreshCurrentRowInternal()
    }

    private fun publishCompanionDetail(game: HomeGameUi?) {
        if (!isDescribing || (game == null && _uiState.value.focusedMedia != null)) return
        DualScreenManagerHolder.instance?.setCompanionDetail(
            companionOwner,
            game?.toCompanionDetail(_uiState.value.friendsFor(game))
        )
    }

    private suspend fun publishMediaDetail(media: HomeMediaUi?) {
        if (media == null) {
            if (_uiState.value.focusedGame == null) publishCompanionDetail(null)
            return
        }
        if (!isDescribing) return
        val detail = mediaDelegate.companionDetailOf(media)
        if (!isDescribing || _uiState.value.focusedMedia?.itemId != media.itemId) return
        DualScreenManagerHolder.instance?.setCompanionDetail(companionOwner, detail)
    }

    fun republishCompanionDetail() {
        isDescribing = true
        publishCompanionDetail(_uiState.value.focusedGame)
        viewModelScope.launch { publishMediaDetail(_uiState.value.focusedMedia) }
        publishTileShowcase(_uiState.value)
        gridEditorChrome.show()
    }

    fun clearCompanionDetail() {
        isDescribing = false
        previousTileSlot = null
        gridEditorChrome.hide()
        DualScreenManagerHolder.instance?.let {
            it.setCompanionDetail(companionOwner, null)
            it.releaseSlot(tileShowcaseOwner)
        }
    }

    private fun observeAchievementUpdates() {
        viewModelScope.launch {
            achievementUpdateBus.updates.collect { update ->
                libraryDelegate.updateAchievementCounts(update.gameId, update.totalCount, update.earnedCount)
            }
        }
    }

    private fun observeRecentlyPlayedChanges() {
        libraryDelegate.observeRecentlyPlayedChanges(viewModelScope) { validated ->
            _uiState.update { state ->
                val newState = state.copy(recentGames = validated)
                when {
                    state.currentRow != HomeRow.Continue -> newState
                    validated.isEmpty() -> {
                        val newRow = newState.availableRows.firstOrNull() ?: HomeRow.Continue
                        newState.copy(currentRow = newRow, focusedGameIndex = 0)
                    }
                    else -> newState.keepingFocusOn(state.focusedGame?.id)
                }
            }
            refreshTileGamesAndFeatures()
        }
    }

    private fun observeSyncOverlay() {
        viewModelScope.launch {
            gameLaunchDelegate.syncOverlayState.collect { overlayState ->
                _uiState.update { it.copy(syncOverlayState = overlayState) }
            }
        }
        viewModelScope.launch {
            gameLaunchDelegate.discPickerState.collect { pickerState ->
                _uiState.update { it.copy(discPickerState = pickerState) }
            }
        }
        viewModelScope.launch {
            gameLaunchDelegate.memcardPickerState.collect { pickerState ->
                _uiState.update { it.copy(memcardPickerState = pickerState) }
            }
        }
    }

    private fun observeCollectionModal() {
        viewModelScope.launch {
            collectionModalDelegate.state.collect { modalState ->
                _uiState.update {
                    it.copy(
                        showAddToCollectionModal = modalState.isVisible,
                        collectionGameId = if (modalState.gameId != 0L) modalState.gameId else null,
                        collections = modalState.collections,
                        collectionModalFocusIndex = modalState.focusIndex,
                        showCreateCollectionDialog = modalState.showCreateDialog
                    )
                }
            }
        }
    }

    private fun observeBackgroundSettings() {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                currentBorderStyle = prefs.display.boxArtBorderStyle
                gradientExtractionDelegate.updatePreferences(prefs.display.gradientPreset, prefs.display.boxArtBorderStyle)

                val rowBefore = _uiState.value.currentRow
                _uiState.update { before ->
                    before.withLayoutFrom(prefs).keepingFocusOn(before.focusedGame?.id).leavingWithdrawnRow(before)
                }
                val rowAfter = _uiState.value.currentRow
                if (rowAfter != rowBefore) {
                    syncSelectedMediaLibrary()
                    navigationDelegate.loadRow(viewModelScope, rowAfter) { loadRowContent(it) }
                    saveCurrentState()
                }
                val scrollAxis = prefs.display.homeLayout.customGrid.scrollAxis
                val axisChanged = _uiState.value.customGrid.scrollAxis != scrollAxis
                customGrid.applyConfig(prefs.display.homeLayout.customGrid)
                if (axisChanged) applyPageAudio()

                val platformRowRule = prefs.display.homeLayout.platformRowRule
                if (lastPlatformRowRule != null && lastPlatformRowRule != platformRowRule) {
                    libraryDelegate.loadPlatforms()
                    refreshCurrentRowInternal()
                }
                lastPlatformRowRule = platformRowRule

                videoPreviewDelegate.updateFromPreferences(
                    muteVideoPreview = prefs.display.videoWallpaperMuted,
                    videoWallpaperEnabled = prefs.display.videoWallpaperEnabled,
                    videoWallpaperDelaySeconds = prefs.display.videoWallpaperDelaySeconds
                )

                libraryDelegate.extractGradientsForVisibleGames(
                    viewModelScope, _uiState.value.currentItems, _uiState.value.focusedGameIndex
                )
            }
        }
    }

    private fun observeGradientChanges() {
        viewModelScope.launch(Dispatchers.Default) {
            gradientExtractionDelegate.gradients.collect { gradients ->
                _uiState.update { state ->
                    state.copy(
                        recentGames = state.recentGames.applyGradients(gradients),
                        favoriteGames = state.favoriteGames.applyGradients(gradients),
                        recommendedGames = state.recommendedGames.applyGradients(gradients),
                        androidGames = state.androidGames.applyGradients(gradients),
                        steamGames = state.steamGames.applyGradients(gradients),
                        platformItems = state.platformItems.applyRowGradients(gradients),
                        pinnedGames = state.pinnedGames.mapValues { (_, games) ->
                            games.applyGradients(gradients)
                        },
                        tileGames = state.tileGames.mapValues { (_, game) -> game.applyGradient(gradients) }
                    )
                }
            }
        }
        viewModelScope.launch(Dispatchers.Default) {
            gradientExtractionDelegate.mediaGradients.collect { gradients ->
                if (gradients.isEmpty()) return@collect
                _uiState.update { state ->
                    state.copy(
                        nextUpMedia = state.nextUpMedia.applyMediaGradients(gradients),
                        continueWatchingMedia = state.continueWatchingMedia.applyMediaGradients(gradients),
                        favoriteMedia = state.favoriteMedia.applyMediaGradients(gradients),
                        mediaLibraryItems = state.mediaLibraryItems.applyMediaGradients(gradients),
                        tileMedia = state.tileMedia.mapValues { (_, media) ->
                            media.applyMediaGradient(gradients)
                        }
                    )
                }
            }
        }
    }

    private fun observePlatformChanges() {
        libraryDelegate.observePlatformChanges(viewModelScope) { currentPlatforms, newPlatformUis ->
            if (newPlatformUis == currentPlatforms) return@observePlatformChanges
            val result = navigationDelegate.reconcilePlatformChange(_uiState.value, currentPlatforms, newPlatformUis)
            when (result) {
                is PlatformChangeResult.Initial -> {
                    _uiState.update {
                        it.copy(platforms = result.platforms, isLoading = false).movedTo(result.row)
                    }
                    loadPlatformRowIfNeeded(result.row, result.platforms)
                }
                is PlatformChangeResult.DisplayOnly -> {
                    _uiState.update { it.copy(platforms = result.platforms) }
                    val updated = _uiState.value
                    if (updated.isPlatformRowLoading) {
                        loadPlatformRowIfNeeded(updated.currentRow, result.platforms)
                    }
                }
                is PlatformChangeResult.StructuralChange -> {
                    _uiState.update { it.copy(platforms = result.platforms, currentRow = result.row, focusedGameIndex = 0) }
                    loadPlatformRowIfNeeded(result.row, result.platforms)
                }
            }
        }
    }

    private fun loadPlatformRowIfNeeded(row: HomeRow, platforms: List<HomePlatformUi>) {
        if (row !is HomeRow.Platform) return
        val platform = platforms.getOrNull(row.index) ?: return
        viewModelScope.launch { libraryDelegate.loadPlatformGames(platform) }
    }

    private fun loadData() {
        libraryDelegate.loadInitialData(viewModelScope) { startRow ->
            flushLibraryState()
            _uiState.update { state ->
                val row = startRow.takeIf { it in state.availableRows } ?: state.availableRows.firstOrNull() ?: startRow
                state.copy(isLoading = false).movedTo(row)
            }
            openOnFirstSection()
            viewModelScope.launch {
                downloadDelegate.observeDownloadState(viewModelScope) {
                    libraryDelegate.invalidateRecentGamesCache()
                    refreshCurrentRowInternal()
                }
            }
            libraryDelegate.extractGradientsForVisibleGames(
                viewModelScope, _uiState.value.currentItems, 0
            )
        }
    }

    /**
     * A media rail is owned by its own delegate and holds no games, so refreshing the game library
     * has nothing to say about it. Running the game path over one would reset its cursor to the
     * first tile on every return to the foreground and, on an empty rail, throw the user off the row
     * instead of leaving the empty state up.
     *
     * A refresh only ever speaks for the games on a row, so the row itself is asked before the
     * cursor is moved off it: Favorites can hold nothing but titles, and those are not gone just
     * because the game half of the answer came back empty.
     */
    private suspend fun refreshCurrentRowInternal(anchorGameId: Long? = null) {
        columnsDelegate.refresh()
        val state = _uiState.value
        if (state.isMediaRow) {
            flushLibraryState()
            return
        }
        val result = libraryDelegate.refreshCurrentRow(state.currentRow, anchorGameId ?: state.focusedGame?.id)
        flushLibraryState()
        if (_uiState.value.currentRow != state.currentRow) return

        if (result.isEmpty && _uiState.value.currentItems.isEmpty()) {
            val newRow = _uiState.value.availableRows.firstOrNull() ?: HomeRow.Continue
            _uiState.update { it.copy(currentRow = newRow, focusedGameIndex = 0) }
        } else if (anchorGameId != null) {
            _uiState.update { it.keepingFocusOn(anchorGameId) }
        }
    }

    // --- Public API: Navigation ---

    private fun appBarSlotCount(): Int =
        _uiState.value.homeApps.size + 1

    override fun appBarIsDrawn(): Boolean =
        DualScreenManagerHolder.instance?.dockPlacement?.value == com.nendo.argosy.domain.model.DockPlacement.CONTROL

    override fun rowsFollowTriggers(): Boolean =
        DualScreenManagerHolder.instance?.presentationUp?.value == true

    override fun focusAppBar(): Boolean {
        if (!appBarIsDrawn()) return false
        _uiState.update { it.copy(appBarFocused = true, appBarIndex = it.appBarIndex.coerceIn(-1, it.homeApps.size)) }
        return true
    }

    fun cancelAppBarReorder() = dockDelegate.cancelReorder()

    private fun observeDockApps() {
        dockDelegate.observe(viewModelScope) { apps -> _uiState.update { it.withDockApps(apps) } }
    }

    override fun releaseAppBar() {
        cancelAppBarReorder()
        _uiState.update { it.copy(appBarFocused = false, appBarToolsOpen = false) }
    }

    override fun moveAppBarFocus(delta: Int) {
        val slots = appBarSlotCount()
        _uiState.update { it.copy(appBarIndex = appBarFocusMove(it.appBarIndex, delta, slots)) }
    }

    override fun activateAppBarSlot() {
        if (dockDelegate.isReordering()) return
        if (!appBarIsDrawn()) {
            releaseAppBar()
            return
        }
        val state = _uiState.value
        when (val index = state.appBarIndex) {
            APP_BAR_DRAWER_INDEX -> openAppsScreen()
            in state.homeApps.indices -> launchTileApp(state.homeApps[index])
            else -> toggleAppBarTools()
        }
    }

    fun toggleAppBarTools() {
        _uiState.update {
            it.copy(appBarToolsOpen = !it.appBarToolsOpen, appBarToolIndex = 1)
        }
    }

    fun focusAppBarTool(index: Int) {
        _uiState.update { it.copy(appBarToolIndex = index) }
    }

    fun dismissAppBarTools() {
        _uiState.update { it.copy(appBarToolsOpen = false) }
    }

    override fun moveOnOverview(direction: GamesViewDirection): Boolean {
        val target = overview.moved(_uiState.value, direction) ?: return false
        _uiState.update { it.copy(focusedGameIndex = target) }
        saveCurrentState()
        return true
    }

    override fun openOverviewCard(row: HomeRow) {
        overview.openedFrom(_uiState.value, row)
        selectRow(row)
    }

    override fun returnToOverview(): Boolean {
        val index = overview.cardToReturnTo(_uiState.value) ?: return false
        enterRow(HomeRow.Overview, index)
        saveCurrentState()
        return true
    }

    override fun openCardArt(section: com.nendo.argosy.domain.model.HomeSection) {
        viewModelScope.launch { _events.emit(HomeEvent.OpenCardArt(section)) }
    }

    override fun editSections() = overview.startEditing(viewModelScope, _uiState)

    fun stopEditingSections() = overview.stopEditing(_uiState)

    override fun nextRow() {
        overview.leftRow()
        val result = navigationDelegate.nextRow(_uiState.value) ?: run {
            focusAppBar()
            return
        }
        _uiState.update { it.copy(currentRow = result.first, focusedGameIndex = result.second) }
        syncSelectedMediaLibrary()
        navigationDelegate.loadRow(viewModelScope, result.first) { row ->
            loadRowContent(row)
        }
        saveCurrentState()
    }

    fun selectRow(row: HomeRow) {
        val state = _uiState.value
        if (row == state.currentRow || row !in state.availableRows) return
        enterRow(row)
        saveCurrentState()
    }

    override fun previousRow() {
        overview.leftRow()
        val result = navigationDelegate.previousRow(_uiState.value) ?: return
        _uiState.update { it.copy(currentRow = result.first, focusedGameIndex = result.second) }
        syncSelectedMediaLibrary()
        navigationDelegate.loadRow(viewModelScope, result.first) { row ->
            loadRowContent(row)
        }
        saveCurrentState()
    }

    private fun startMedia(media: HomeMediaUi) {
        viewModelScope.launch {
            when (val target = mediaDelegate.resolvePlayTarget(media)) {
                is MediaPlayTarget.Play -> playMedia(target.itemId, startOver = false)
                is MediaPlayTarget.OpenDetail ->
                    _events.emit(HomeEvent.NavigateToMediaDetail(target.itemId))
            }
        }
    }

    private suspend fun loadRowContent(row: HomeRow) {
        when (row) {
            is HomeRow.Platform -> {
                val platform = _uiState.value.platforms.getOrNull(row.index)
                if (platform != null) {
                    libraryDelegate.loadPlatformGames(platform)
                }
            }
            HomeRow.Overview -> overview.refresh()
            HomeRow.Continue -> libraryDelegate.loadRecentGames()
            HomeRow.Favorites -> libraryDelegate.loadFavorites()
            HomeRow.Recommendations -> libraryDelegate.loadRecommendations()
            HomeRow.Android -> { }
            HomeRow.Steam -> { }
            HomeRow.ContinueWatching -> mediaDelegate.refresh(viewModelScope)
            HomeRow.NextUp -> mediaDelegate.refresh(viewModelScope)
            is HomeRow.MediaLibrary -> syncSelectedMediaLibrary()
            is HomeRow.PinnedRegular -> libraryDelegate.loadGamesForPinnedCollection(row.pinId)
            is HomeRow.PinnedVirtual -> libraryDelegate.loadGamesForPinnedCollection(row.pinId)
        }
        flushLibraryState()
        libraryDelegate.extractGradientsForVisibleGames(
            viewModelScope, _uiState.value.currentItems, _uiState.value.focusedGameIndex
        )
    }

    override fun nextGame(): Boolean {
        val state = _uiState.value
        if (state.currentItems.isEmpty()) return false
        if (state.focusedGameIndex >= state.currentItems.size - 1) return false
        _uiState.update {
            if (it.focusedGameIndex >= it.currentItems.size - 1) it
            else it.copy(focusedGameIndex = it.focusedGameIndex + 1)
        }
        saveCurrentState()
        prefetchAchievementsDebounced()
        navigationDelegate.prefetchAdjacentBackgrounds(viewModelScope, _uiState.value.currentItems, _uiState.value.focusedGameIndex)
        libraryDelegate.extractGradientsForVisibleGames(viewModelScope, _uiState.value.currentItems, _uiState.value.focusedGameIndex)
        return true
    }

    override fun previousGame(): Boolean {
        val state = _uiState.value
        if (state.currentItems.isEmpty()) return false
        if (state.focusedGameIndex <= 0) return false
        _uiState.update {
            if (it.focusedGameIndex <= 0) it
            else it.copy(focusedGameIndex = it.focusedGameIndex - 1)
        }
        saveCurrentState()
        prefetchAchievementsDebounced()
        navigationDelegate.prefetchAdjacentBackgrounds(viewModelScope, _uiState.value.currentItems, _uiState.value.focusedGameIndex)
        libraryDelegate.extractGradientsForVisibleGames(viewModelScope, _uiState.value.currentItems, _uiState.value.focusedGameIndex)
        return true
    }

    /**
     * Tiles and the games they point at. The lookup is by id across the whole library rather than
     * from the current section, because a curated page is not a section: the games on it have
     * nothing in common except that someone put them there.
     */
    /**
     * Offers left by finished downloads while the launcher was elsewhere. Drained one at a time and
     * only while the curated grid is the layout in use, since that is the only place a tile means
     * anything.
     */
    private fun observeTilePrompts() {
        viewModelScope.launch {
            homeTilePromptQueue.pending.collect { pending ->
                val gameId = pending.firstOrNull() ?: return@collect
                if (_uiState.value.layoutKind !=
                    com.nendo.argosy.domain.model.HomeLayoutKind.CUSTOM_GRID
                ) return@collect
                val entry = libraryDelegate.tilePickerEntryFor(gameId)
                if (entry == null) {
                    homeTilePromptQueue.resolve(gameId)
                    return@collect
                }
                customGrid.showPendingAdd(entry)
            }
        }
    }

    override fun confirmPendingTileAdd() =
        customGrid.confirmPendingAdd { homeTilePromptQueue.resolve(it) }

    override fun dismissPendingTileAdd() =
        customGrid.dismissPendingAdd { homeTilePromptQueue.resolve(it) }

    override fun movePendingTileAddFocus(delta: Int) = customGrid.movePendingAddFocus(delta)

    /**
     * The rows a page chooser shows, fetched fresh each time because the soundtrack library and the
     * artwork a game has both change while the app is running.
     */
    private suspend fun pageChooserEntriesFor(
        chooser: com.nendo.argosy.ui.components.PageChooserState
    ): List<com.nendo.argosy.ui.components.PageChooserEntry> {
        val grid = _uiState.value.customGrid
        return pageChooserEntrySource.entriesFor(
            chooser = chooser,
            focusedCollection = grid.focusedCollection,
            offersTileAudio = grid.offersTileAudio(chooser),
            sharedBackdropActions = grid.sharedBackdropActions(chooser)
        )
    }

    private suspend fun firstGameInCollection(collectionId: Long): Long? =
        collectionRepository.getGamesInCollection(collectionId).firstOrNull()?.id

    /**
     * Marks the game being left as finished and answers with the next one in the collection.
     *
     * Finishing is the reason the queue moves, so it is recorded through the path that also tells
     * RomM rather than only the local row. A status the user set deliberately to say they are done
     * with a game -- retired, never playing, already 100% -- is left alone.
     */
    private suspend fun advanceCollectionFocus(collectionId: Long, currentGameId: Long): Long? {
        val result = advanceCollectionFocusUseCase(collectionId, currentGameId) ?: return null
        notificationManager.show(
            title = NotificationText.Res(R.string.home_notice_playing_next),
            subtitle = NotificationText.Raw(result.nextTitle),
            type = com.nendo.argosy.core.notification.NotificationType.SUCCESS,
            duration = com.nendo.argosy.core.notification.NotificationDuration.SHORT
        )
        return result.nextGameId
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun observeHomeTiles() {
        viewModelScope.launch {
            val owner = syncPreferencesRepository.getRommUserId()
            val stored = displayPreferencesRepository.preferences
                .map { it.homeLayout.customGrid.gridKind }
                .distinctUntilChanged()
                .flatMapLatest { kind -> homeTileRepository.observeTiles(owner, kind) }
                .onEach { tiles ->
                    if (HomeBootLog.claim("tiles.first")) {
                        HomeBootLog.mark("first tiles emission (${tiles.size} stored)")
                    }
                }
            val mediaSignedIn = jellyfinPreferencesRepository.preferences
                .map { it.isSignedIn }
                .distinctUntilChanged()
            combine(stored, mediaSignedIn) { tiles, signedIn -> shownHomeTiles(tiles, signedIn) }
                .collectLatest { shown -> publishHomeTiles(shown) }
        }
        customGrid.observePageSettings {
            val grid = _uiState.value.customGrid
            firstFrameCache.pageSettings = grid.pageSettings
            firstFrameCache.sectionSettings = grid.sectionSettings
            firstFrameCache.defaultBackdrop = grid.defaultBackdrop
            applyPageAudio()
        }
    }

    private fun observeGridMusic() {
        _uiState
            .map { Triple(it.customGrid.isScrolling, it.customGrid.page, it.customGrid.currentSectionStart) }
            .distinctUntilChanged()
            .onEach {
                applyPageAudio()
                sectionMusic.follow()
            }
            .launchIn(viewModelScope)
    }

    private fun observeEditorRequests() {
        homeEditorRequest.claims(
            showing = homeStarted,
            customGrid = _uiState.map { it.layoutKind == HomeLayoutKind.CUSTOM_GRID }
        )
            .onEach(::enterEditMode)
            .launchIn(viewModelScope)
    }

    /**
     * Whether this Home is composed in a started activity, the one condition under which it takes a
     * pending edit-mode request.
     */
    fun setHomeStarted(started: Boolean) {
        homeStarted.value = started
    }

    private suspend fun publishHomeTiles(shown: List<com.nendo.argosy.domain.model.HomeTile>) {
        val boot = HomeBootLog.claim("publish.first")
        val pending = pendingHomeTileIds(resolvedTileTargets, shown)
        _uiState.update { it.copy(pendingTileIds = pending) }
        customGrid.setTiles(shown)
        mediaDelegate.selectTileItems(
            shown.mapNotNull { (it.target as? HomeTileTargetRef.Media)?.itemId }.distinct()
        )
        if (boot) {
            HomeBootLog.mark("phase 1 written (${shown.size} tiles, ${pending.size} pending)")
        }
        val resolved = withContext(Dispatchers.Default) { resolveTileContent(shown, boot) }
        customGrid.setRaTiles(raTileStatuses(resolved.feature.raSummaries))
        customGrid.setLibraryStacks(resolved.stacks.stackGameCounts())
        val gradients = gradientExtractionDelegate.gradients.value
        _uiState.update {
            it.copy(
                tileGames = resolved.games.mapValues { (_, game) -> game.applyGradient(gradients) },
                tileCollections = resolved.collections,
                tileApps = resolved.apps,
                tileLibraryLinks = resolved.libraryLinks,
                tileStacks = resolved.stacks,
                tileFolders = resolved.folders,
                tileShowcases = resolved.showcases,
                continueGameId = resolved.feature.continueGameId,
                raTileSummaries = resolved.feature.raSummaries,
                pendingTileIds = emptySet()
            )
        }
        resolvedTileTargets = shown.associate { it.id to it.target }
        if (boot) HomeBootLog.mark("phase 2 written")
        rememberPublishedTiles()
        resolveTilePlayback(shown)
        ensureRandomPicks(shown, resolved.games)
        if (resolved.feature.raSummaries.isNotEmpty()) refreshTileGamesAndFeatures()
    }

    private suspend fun resolveTileContent(
        shown: List<com.nendo.argosy.domain.model.HomeTile>,
        boot: Boolean
    ): ResolvedTileContent = coroutineScope {
        val links = libraryLinkResolutions(boot)
        val feature = async { HomeBootLog.timed("resolve features", boot) { featureTileContent(shown, refreshRa = false) } }
        val libraryLinks = async {
            HomeBootLog.timed("resolve library links", boot) { resolveLibraryLinks(shown, links) }
        }
        val stacks = async { HomeBootLog.timed("resolve stacks", boot) { resolveTileStacks(shown, links) } }
        val folders = async { HomeBootLog.timed("resolve folders", boot) { resolveFolders(shown, links) } }
        val collections = async {
            HomeBootLog.timed("resolve collections", boot) {
                libraryDelegate.resolveTileCollections(
                    shown.mapNotNull { (it.target as? HomeTileTargetRef.Collection)?.collectionId }.distinct()
                )
            }
        }
        val apps = async {
            HomeBootLog.timed("resolve apps", boot) {
                libraryDelegate.resolveTileApps(
                    shown.mapNotNull { (it.target as? HomeTileTargetRef.App)?.packageName }.distinct()
                )
            }
        }
        val directGameIds = (shown.mapNotNull { tileGameId(it.target) } + shown.flatMap { pictureGameIds(it.target) })
            .distinct()
        val directGames = async {
            HomeBootLog.timed("resolve placed games", boot) { libraryDelegate.resolveTileGames(directGameIds) }
        }
        val showcases = async {
            val linkUis = libraryLinks.await()
            val collectionUis = collections.await()
            val folderUis = folders.await()
            HomeBootLog.timed("resolve showcases", boot) {
                resolveTileShowcases(shown, linkUis, collectionUis, folderUis)
            }
        }
        val stackPositions = _uiState.value.customGrid.libraryStackPositions
        val features = feature.await()
        val derivedGameIds = (
            listOfNotNull(features.continueGameId) +
                features.raSummaries.values.mapNotNull { it.groundGameId } +
                libraryLinks.await().values.mapNotNull { it.coverGameId } +
                collections.await().values.mapNotNull { it.coverGameId } +
                stacks.await().flatMap { (tileId, ids) ->
                    com.nendo.argosy.ui.components.libraryStackWindow(ids, stackPositions[tileId] ?: 0)
                } +
                folders.await().values.flatMap {
                    it.gameIds.take(com.nendo.argosy.ui.theme.generated.ComponentDefaults.CustomGrid.folderMosaicCount)
                }
            ).distinct() - directGameIds.toSet()
        val derivedGames = HomeBootLog.timed("resolve derived games", boot) {
            libraryDelegate.resolveTileGames(derivedGameIds)
        }
        ResolvedTileContent(
            feature = features,
            libraryLinks = libraryLinks.await(),
            stacks = stacks.await(),
            folders = folders.await(),
            collections = collections.await(),
            apps = apps.await(),
            games = directGames.await() + derivedGames,
            showcases = showcases.await()
        )
    }

    private fun libraryLinkResolutions(boot: Boolean = false) = LibraryLinkResolutions(
        loadSeriesGameIds = { names ->
            collectionRepository.observeGameIdsByTypeAndNames(CollectionType.SERIES, names.toList())
                .first()
                .toSet()
        },
        loadMatches = { filters, seriesGameIds ->
            HomeBootLog.timed("library link match scan", boot) {
                gameRepository.libraryLinkMatches(filters, seriesGameIds)
            }
        },
        summarize = { matches, collapseSiblings ->
            HomeBootLog.timed("library link summary (collapse=$collapseSiblings)", boot) {
                gameRepository.summarizeLibraryLink(matches, collapseSiblings)
            }
        },
        orderStack = { matches ->
            HomeBootLog.timed("library link stack order", boot) { gameRepository.libraryLinkStack(matches) }
        }
    )

    private fun rememberPublishedTiles() {
        val state = _uiState.value
        firstFrameCache.tiles = HomeTilesSnapshot(
            gridKind = state.customGrid.gridConfig.gridKind,
            tiles = state.customGrid.tiles,
            raTiles = state.customGrid.raTiles,
            tileGames = state.tileGames,
            tileCollections = state.tileCollections,
            tileApps = state.tileApps,
            tileLibraryLinks = state.tileLibraryLinks,
            tileStacks = state.tileStacks,
            tileFolders = state.tileFolders,
            tileShowcases = state.tileShowcases,
            continueGameId = state.continueGameId,
            raTileSummaries = state.raTileSummaries,
            pendingTileIds = state.pendingTileIds
        )
    }

    /**
     * What the continue and RetroAchievements tiles show, read fresh each time. Both move while
     * the grid stands still: a session puts another game at the top of recently played and can
     * add unlocks, and neither touches the stored tile list.
     */
    private suspend fun featureTileContent(
        shown: List<com.nendo.argosy.domain.model.HomeTile>,
        refreshRa: Boolean
    ): FeatureTileContent {
        val features = shown.mapNotNull { it.target as? HomeTileTargetRef.Feature }
        return FeatureTileContent(
            continueGameId = if (features.any { it.kind == FeatureTileKind.CONTINUE }) {
                gameRepository.getRecentlyPlayed(1).firstOrNull()?.id
            } else {
                null
            },
            raSummaries = resolveRaTileSummaries(shown) { picks -> raTileContentRepository.loadAll(picks, refreshRa) }
        )
    }

    private fun refreshTileGamesAndFeatures() {
        viewModelScope.launch {
            val feature = featureTileContent(_uiState.value.customGrid.tiles, refreshRa = true)
            val resolved = libraryDelegate.resolveTileGames(
                (
                    _uiState.value.tileGames.keys +
                        listOfNotNull(feature.continueGameId) +
                        feature.raSummaries.values.mapNotNull { it.groundGameId }
                ).distinct()
            )
            val gradients = gradientExtractionDelegate.gradients.value
            customGrid.setRaTiles(raTileStatuses(feature.raSummaries))
            _uiState.update {
                it.copy(
                    tileGames = it.tileGames +
                        resolved.mapValues { (_, game) -> game.applyGradient(gradients) },
                    continueGameId = feature.continueGameId,
                    raTileSummaries = feature.raSummaries
                )
            }
        }
    }

    /**
     * Gives every random tile a game it can show. A tile arrives without one when it was just
     * placed, or its stored pick has since left the library; either way the pick is written back,
     * and the tile flow re-emits with it. A filter nothing matches leaves the tile empty rather than
     * writing anything, so this cannot spin.
     */
    private suspend fun ensureRandomPicks(
        tiles: List<com.nendo.argosy.domain.model.HomeTile>,
        resolved: Map<Long, HomeGameUi>
    ) {
        tiles.forEach { tile ->
            val target = tile.target as? HomeTileTargetRef.Feature ?: return@forEach
            if (target.kind != FeatureTileKind.RANDOM_GAME) return@forEach
            if (target.pickedGameId != null && resolved.containsKey(target.pickedGameId)) return@forEach
            val pick = gameRepository.pickRandomGame(target.filters) ?: return@forEach
            homeTileRepository.updateFeaturePick(tile.id, pick.id)
        }
    }

    private suspend fun resolveLibraryLinks(
        tiles: List<com.nendo.argosy.domain.model.HomeTile>,
        resolutions: LibraryLinkResolutions
    ): Map<Long, LibraryLinkTileUi> {
        val links = tiles.mapNotNull { tile ->
            val target = tile.target as? HomeTileTargetRef.Feature ?: return@mapNotNull null
            if (target.kind != FeatureTileKind.LIBRARY_LINK) return@mapNotNull null
            tile.id to (target.libraryLink ?: com.nendo.argosy.domain.model.LibraryLinkFilters())
        }
        if (links.isEmpty()) return emptyMap()
        val platformNames = libraryDelegate.platformShortNamesByMember()
        return links.associate { (tileId, filters) ->
            val summary = resolutions.summary(filters)
            tileId to LibraryLinkTileUi(
                gameCount = summary.gameCount,
                coverGameId = summary.coverGameId,
                gameIds = summary.gameIds,
                platformNames = filters.platformIds.mapNotNull { platformNames[it] }.distinct().sorted(),
                genres = filters.genres.sorted(),
                series = filters.series.sorted(),
                source = filters.source,
                players = filters.players
            )
        }
    }

    private suspend fun resolveTileStacks(
        tiles: List<com.nendo.argosy.domain.model.HomeTile>,
        resolutions: LibraryLinkResolutions
    ): Map<Long, List<Long>> = tiles.filterNot { it.isInFolder }.mapNotNull { tile ->
        val ids = when (val source = tile.target.stackSource) {
            is com.nendo.argosy.domain.model.TileStackSource.LibraryLink ->
                resolutions.stack(source.filters)
            is com.nendo.argosy.domain.model.TileStackSource.Collection ->
                collectionRepository.getOrderedGameIdsInCollection(source.collectionId)
            null -> return@mapNotNull null
        }
        tile.id to ids
    }.toMap()

    private suspend fun autoFolderGameIds(
        rule: com.nendo.argosy.domain.model.LibraryLinkFilters,
        resolutions: LibraryLinkResolutions
    ): List<Long> = resolutions.summary(rule, collapseSiblings = true).gameIds

    private suspend fun resolveAutoFolderGames(rule: com.nendo.argosy.domain.model.LibraryLinkFilters): List<Long> {
        val ids = autoFolderGameIds(rule, libraryLinkResolutions())
        resolveMissingTileGames(ids)
        return ids
    }

    private suspend fun resolveMissingTileGames(ids: List<Long>) {
        val known = _uiState.value.tileGames.keys
        val missing = ids.filterNot { it in known }
        if (missing.isEmpty()) return
        val resolved = libraryDelegate.resolveTileGames(missing)
        val gradients = gradientExtractionDelegate.gradients.value
        _uiState.update { state ->
            state.copy(tileGames = state.tileGames + resolved.mapValues { (_, game) -> game.applyGradient(gradients) })
        }
    }

    /**
     * Resolves the covers of every card the engaged stack can draw from where it now rests, plus the
     * preload margin either side.
     */
    private fun preloadEngagedStackCovers() {
        val state = _uiState.value
        val tileId = state.customGrid.engagedTileId ?: return
        val ids = state.tileStacks[tileId] ?: return
        val window = com.nendo.argosy.ui.components.libraryStackWindow(
            ids,
            state.customGrid.libraryStackPosition(tileId)
        )
        if (window.all { it in state.tileGames }) return
        viewModelScope.launch { resolveMissingTileGames(window) }
    }

    private suspend fun resolveFolders(
        tiles: List<com.nendo.argosy.domain.model.HomeTile>,
        resolutions: LibraryLinkResolutions
    ): Map<Long, FolderTileUi> = tiles.mapNotNull { tile ->
        val folder = tile.target as? HomeTileTargetRef.Folder ?: return@mapNotNull null
        if (tile.isInFolder) return@mapNotNull null
        val rule = folder.rule
        val ui = if (rule == null) {
            val members = com.nendo.argosy.domain.model.folderMembers(tiles, tile.id)
            FolderTileUi(memberCount = members.size, gameIds = members.mapNotNull { tileGameId(it.target) })
        } else {
            val ids = autoFolderGameIds(rule, resolutions)
            FolderTileUi(memberCount = ids.size, gameIds = ids)
        }
        tile.id to ui
    }.toMap()

    private fun pictureGameIds(target: HomeTileTargetRef): List<Long> {
        val sources = when (target) {
            is HomeTileTargetRef.Image -> listOf(target.source)
            is HomeTileTargetRef.Sticker -> listOf(target.source)
            is HomeTileTargetRef.Folder -> target.appearance.pictureSources
            else -> listOfNotNull(target.customCover)
        }
        return sources.mapNotNull { (it as? com.nendo.argosy.domain.model.TileImageSource.GameArt)?.gameId }
    }

    private fun tileGameId(target: HomeTileTargetRef): Long? = when (target) {
        is HomeTileTargetRef.Game -> target.gameId
        is HomeTileTargetRef.Collection -> target.focusGameId
        is HomeTileTargetRef.Feature -> target.pickedGameId
        else -> null
    }

    private suspend fun resolveTileShowcases(
        tiles: List<com.nendo.argosy.domain.model.HomeTile>,
        links: Map<Long, LibraryLinkTileUi>,
        collections: Map<Long, com.nendo.argosy.ui.components.TileCollectionUi>,
        folders: Map<Long, FolderTileUi>
    ): Map<Long, com.nendo.argosy.ui.dualscreen.PresentationSlot.PlatformShowcase> =
        tiles.mapNotNull { tile ->
            val named = when (val target = tile.target) {
                is HomeTileTargetRef.Folder -> folders[tile.id]?.let { target.name to it.gameIds }
                is HomeTileTargetRef.Collection -> if (target.focusGameId != null) {
                    null
                } else {
                    collections[target.collectionId]?.name?.let { name ->
                        name to collectionRepository.getGameIdsInCollection(target.collectionId)
                    }
                }
                is HomeTileTargetRef.VirtualCollection -> {
                    val type = runCatching {
                        com.nendo.argosy.data.local.entity.CollectionType.valueOf(target.type)
                    }.getOrNull()
                    type?.let { target.name to collectionRepository.virtualGameIds(it, target.name) }
                }
                is HomeTileTargetRef.Feature ->
                    if (target.kind != FeatureTileKind.LIBRARY_LINK) {
                        null
                    } else {
                        links[tile.id]?.let { link ->
                            com.nendo.argosy.ui.common.libraryLinkLabel(
                                link,
                                context,
                                HOME_FEATURE_TILE_STRINGS
                            ) to link.gameIds
                        }
                    }
                else -> null
            } ?: return@mapNotNull null
            val (name, gameIds) = named
            tile.id to showcaseSource.collectionShowcase(name, gameIds)
        }.toMap()

    private fun featureTileEntries(): List<com.nendo.argosy.ui.components.TilePickerEntry> =
        com.nendo.argosy.ui.common.featureTilePickerEntries(
            context = context,
            strings = HOME_FEATURE_TILE_PICKER_STRINGS
        )

    override fun rerollRandomTile() {
        val tile = _uiState.value.customGrid.focusedTile ?: return
        val target = tile.target as? HomeTileTargetRef.Feature ?: return
        if (target.kind != FeatureTileKind.RANDOM_GAME) return
        viewModelScope.launch {
            val pick = gameRepository.pickRandomGame(target.filters, excludeGameId = target.pickedGameId)
                ?: return@launch
            homeTileRepository.updateFeaturePick(tile.id, pick.id)
        }
    }

    /**
     * Works out which tiles have a file on this device to play. A tile with nothing local draws its
     * poster, so the map is the whole answer to whether a tile can preview or be engaged.
     */
    private fun resolveTilePlayback(tiles: List<com.nendo.argosy.domain.model.HomeTile>) {
        viewModelScope.launch {
            val playable = mutableMapOf<Long, String>()
            val resumePoints = mutableMapOf<String, Long>()
            tiles
                .filter { it.target is HomeTileTargetRef.Media || it.target is HomeTileTargetRef.LocalMedia }
                .forEach { tile ->
                    val ready = tilePickerDelegate.playbackFor(tile) as? MediaTilePlayback.Ready
                        ?: return@forEach
                    playable[tile.id] = ready.localPath
                    if (ready.resumeTicks > 0) {
                        resumePoints[ready.localPath] =
                            ready.resumeTicks / com.nendo.argosy.data.remote.jellyfin.TICKS_PER_MILLISECOND
                    }
                }
            customGrid.setTilePlayback(playable)
            customGrid.seedPlaybackPositions(resumePoints)
        }
    }

    /**
     * Grid shape is a property of the display, so the renderer measures it and reports it back
     * here; navigation needs the same columns and rows the user can see or the cursor leaves the
     * page at a different edge than the art does.
     */
    fun setCustomGridShape(resolved: com.nendo.argosy.domain.model.ResolvedGridShape) {
        customGrid.setShape(resolved.shape.columns, resolved.shape.rows)
        customGridShapeStore.report(resolved)
        persistLegacyLaneOrientation(resolved.portrait)
    }

    private fun persistLegacyLaneOrientation(portrait: Boolean) {
        if (!_uiState.value.customGrid.gridConfig.lanesOnShortEdge) return
        viewModelScope.launch {
            val settings = displayPreferencesRepository.preferences.first().homeLayout
            if (!settings.customGrid.lanesOnShortEdge) return@launch
            displayPreferencesRepository.setHomeLayout(
                settings.copy(customGrid = settings.customGrid.orientedTo(portrait))
            )
        }
    }

    fun openHiddenCustomGridTiles() = customGrid.openHiddenTiles()

    override fun moveCustomGridFocus(
        direction: com.nendo.argosy.domain.model.GridDirection2D
    ): Boolean = customGrid.moveFocus(direction)

    override fun turnCustomGridPage(delta: Int): Boolean {
        val turned = customGrid.turnPage(delta)
        if (turned) applyPageAudio()
        return turned
    }

    /**
     * Hands the output to the page in view, so a page carrying its own sound replaces the
     * launcher's music for as long as it is shown.
     */
    private fun applyPageAudio() {
        val grid = _uiState.value.customGrid
        val pageOwns = _uiState.value.layoutKind == HomeLayoutKind.CUSTOM_GRID &&
            grid.heardPageSettings.silencesGlobalAudio
        videoPreviewDelegate.setPageOwnsAudio(pageOwns)
    }

    fun setCustomGridCell(cell: com.nendo.argosy.domain.model.GridCell) = customGrid.setCell(cell)

    fun moveEditingTileTo(cell: com.nendo.argosy.domain.model.GridCell) =
        customGrid.moveEditingTileTo(cell)

    fun resizeEditingTileTo(cell: com.nendo.argosy.domain.model.GridCell) =
        customGrid.resizeEditingTileTo(cell)

    override fun focusedTileGameId(): Long? = customGrid.focusedGameId()

    override fun holdGridCell() {
        if (_uiState.value.customGrid.isEditMode) return
        disengageTile()
        if (_uiState.value.customGrid.focusedTile == null) {
            enterEditMode(com.nendo.argosy.ui.components.EditorLevel.TILE)
        } else {
            customGrid.openMenu(tileLaunchScreens())
        }
    }

    private fun openTileStack(source: com.nendo.argosy.domain.model.TileStackSource) = when (source) {
        is com.nendo.argosy.domain.model.TileStackSource.Collection -> openTileCollection(source.collectionId)
        is com.nendo.argosy.domain.model.TileStackSource.LibraryLink -> openTileLibraryLink(source.filters)
    }

    override fun enterEditMode(level: com.nendo.argosy.ui.components.EditorLevel) {
        disengageTile()
        releaseAppBar()
        customGrid.editor.enter(level)
    }

    override fun exitEditMode() = customGrid.editor.exit()

    override fun editorMove(direction: com.nendo.argosy.domain.model.GridDirection2D) =
        customGrid.editor.move(direction)

    override fun editorConfirm() = customGrid.editor.confirm()

    override fun editorLongConfirm() = customGrid.editor.longConfirm()

    override fun editorBack() = customGrid.editor.back()

    override fun editorToggleStrip() = customGrid.editor.toggleStrip()

    override fun editorStepLevel(delta: Int) = customGrid.editor.stepLevel(delta)

    override fun editorStepWidth(delta: Int) = customGrid.editor.stepWidth(delta)

    override fun editorStepHeight(delta: Int) = customGrid.editor.stepHeight(delta)

    override fun editorCycleLook() = customGrid.editor.cycleLook()

    fun setEditorLevel(level: com.nendo.argosy.ui.components.EditorLevel) = customGrid.editor.setLevel(level)

    fun focusEditorCard(index: Int) = customGrid.editor.focusCard(index)

    fun stepEditorCard(index: Int, delta: Int) {
        customGrid.editor.stepCard(index, delta)
    }

    fun activateEditorCard(index: Int) {
        customGrid.editor.activateCard(index)
    }

    fun slideEditorCard(value: Int) = customGrid.editor.slideTo(value)

    fun focusEditorThumb(index: Int) = customGrid.editor.focusThumb(index)

    fun activateEditorThumb(index: Int) {
        customGrid.editor.activateThumb(index)
    }

    fun confirmEditorDestructive(id: com.nendo.argosy.ui.components.EditorCardId) =
        customGrid.editor.confirmDestructive(id)

    fun editorHoldStarted(id: com.nendo.argosy.ui.components.EditorCardId, atMs: Long) =
        gridEditorChrome.holdStarted(id, atMs)

    fun editorHoldEnded() = gridEditorChrome.holdEnded()

    private fun tileLaunchScreens(): List<com.nendo.argosy.ui.components.AppMenuRow.OpenOnScreen> {
        val state = _uiState.value
        if (state.customGrid.isEditMode) return emptyList()
        val launchable = when (val target = state.customGrid.focusedTile?.target) {
            is HomeTileTargetRef.App -> true
            is HomeTileTargetRef.Game -> state.tileGames[target.gameId]?.isDownloaded == true
            else -> false
        }
        if (!launchable) return emptyList()
        return launchableScreens().takeIf { it.size > 1 }.orEmpty()
    }

    private fun openTileOnScreen(
        target: HomeTileTargetRef,
        screen: com.nendo.argosy.ui.components.AppMenuRow.OpenOnScreen
    ) {
        when (target) {
            is HomeTileTargetRef.App -> launchApp(target.packageName, pinnedScreenKey = screen.screenKey)
            is HomeTileTargetRef.Game -> playGameOnDisplay(target.gameId, screen.displayId)
            else -> Unit
        }
    }

    override fun closeTileMenu() = customGrid.closeMenu()

    override fun moveTileMenuFocus(delta: Int) = customGrid.moveMenuFocus(delta)

    override fun confirmTileMenu() = customGrid.confirmMenu()

    fun removeFocusedTile() = customGrid.removeFocusedTile()

    val isOnAddPage: Boolean
        get() = _uiState.value.customGrid.isOnAddPage

    override fun confirmAddPage() = customGrid.confirmAddPage()

    /**
     * Remembers a page that holds nothing, when the layout is set to keep blank pages. Pages are
     * otherwise implied by the tiles on them, so an empty one has nowhere to live but the config.
     */
    private fun persistCustomGridPageCount(count: Int) {
        val config = _uiState.value.customGrid.gridConfig
        if (!config.persistBlankPages || count <= config.pageCount) return
        viewModelScope.launch {
            val settings = displayPreferencesRepository.preferences.first().homeLayout
            displayPreferencesRepository.setHomeLayout(
                settings.copy(customGrid = settings.customGrid.copy(pageCount = count))
            )
        }
    }

    /**
     * Forgets a remembered blank page. Without this the config keeps claiming the page the delete
     * just removed, and the next preferences emission puts it straight back.
     */
    private fun persistCustomGridPageRemoval(count: Int) {
        val config = _uiState.value.customGrid.gridConfig
        if (config.pageCount <= count) return
        viewModelScope.launch {
            val settings = displayPreferencesRepository.preferences.first().homeLayout
            displayPreferencesRepository.setHomeLayout(
                settings.copy(customGrid = settings.customGrid.copy(pageCount = count))
            )
        }
    }

    /**
     * Opens the picker for the focused cell. Offers installed games only, since a grid you curate
     * is somewhere you reach for something to play rather than something to fetch.
     */
    override fun openTilePicker() = customGrid.openPicker()

    val gridPickers: com.nendo.argosy.ui.home.grid.GridPickerController
        get() = customGrid.pickers

    override fun openFolder(tile: com.nendo.argosy.domain.model.HomeTile) = customGrid.openFolder(tile)

    override fun closeFolder(): Boolean = customGrid.closeFolder()

    override fun moveFolderFocus(direction: com.nendo.argosy.domain.model.GridDirection2D): Boolean =
        customGrid.moveFolderFocus(direction)

    override fun removeFocusedFolderMember(): Boolean = customGrid.removeFocusedFolderMember()

    fun focusFolderMember(index: Int) = customGrid.focusFolderMember(index)

    fun submitFolderName(name: String) = customGrid.submitFolderName(name)

    fun cancelFolderNaming() = customGrid.cancelFolderNaming()

    override fun moveMediaTileSetupFocus(delta: Int) = customGrid.moveMediaSetupFocus(delta)

    override fun moveMediaTileSetupSideways(towardsEnd: Boolean) =
        customGrid.moveMediaSetupSideways(towardsEnd)

    override fun confirmMediaTileSetup() = customGrid.confirmMediaSetup()

    /**
     * The touch entry to the same answer the d-pad gives. A tapped row names its own position, so
     * focus moves there before it is acted on and the two modalities cannot diverge.
     */
    fun confirmMediaTileSetupAt(index: Int) = customGrid.confirmMediaSetup(index)

    override fun backFromMediaTileSetup() {
        customGrid.backFromMediaSetup()
    }

    override fun confirmMediaTileNotice() = customGrid.confirmMediaTileNotice()

    override fun dismissMediaTileNotice() = customGrid.dismissMediaTileNotice()

    override fun moveMediaTileNoticeFocus(delta: Int) = customGrid.moveMediaTileNoticeFocus(delta)

    fun closeTileFileBrowser() = customGrid.closeFileBrowser()

    fun placeLocalVideoTile(path: String) {
        if (path.isBlank()) {
            customGrid.placeLocalVideo(path)
            return
        }
        viewModelScope.launch {
            val check = kotlinx.coroutines.withContext(Dispatchers.IO) {
                com.nendo.argosy.core.media.MediaFileProbe.check(path)
            }
            when (check) {
                com.nendo.argosy.core.media.MediaFileCheck.UNREADABLE ->
                    notificationManager.showError(NotificationText.Res(R.string.home_tile_file_unreadable))
                com.nendo.argosy.core.media.MediaFileCheck.UNSUPPORTED_VIDEO ->
                    notificationManager.showError(NotificationText.Res(R.string.home_tile_file_unsupported_video))
                com.nendo.argosy.core.media.MediaFileCheck.USABLE -> {
                    customGrid.placeLocalVideo(path)
                    noteStillVideo(path)
                }
            }
        }
    }

    private suspend fun noteStillVideo(path: String) {
        if (!com.nendo.argosy.core.media.VideoFileTypes.isVideoContainer(path)) return
        val reduceAnimations = displayPreferencesRepository.preferences.first().reduceAnimations
        val animatorsEnabled = android.animation.ValueAnimator.areAnimatorsEnabled()
        if (!com.nendo.argosy.domain.model.isReducedMotion(reduceAnimations, animatorsEnabled)) return
        notificationManager.show(
            title = NotificationText.Res(R.string.home_tile_file_video_still),
            duration = com.nendo.argosy.core.notification.NotificationDuration.LONG
        )
    }

    /**
     * Activates a tile that is not a game. An app launches through the same intent path the apps
     * screen uses; a collection has no destination of its own on this surface, so it opens the
     * collections screen rather than pretending to filter something.
     */
    override fun launchTileApp(packageName: String) = launchApp(packageName)

    private fun launchApp(packageName: String, pinnedScreenKey: String? = null) {
        val intent = appsRepository.getLaunchIntent(packageName) ?: return
        viewModelScope.launch {
            if (pinnedScreenKey != null) {
                appPreferencesRepository.setAppDisplayTarget(packageName, pinnedScreenKey)
            }
            val prefs = preferencesRepository.preferences.first()
            val options = displayAffinityHelper.getAppLaunchOptions(
                preferredScreenKey = pinnedScreenKey ?: prefs.app.appDisplayTargets[packageName],
                rolesSwapped = sessionStateStore.isRolesSwapped(),
                occupiedDisplayId = DualScreenManagerHolder.instance?.emulatorDisplayId,
                defaultTarget = prefs.display.appsDisplayTarget
            )
            _events.emit(HomeEvent.LaunchIntent(intent, options))
        }
    }

    override fun openDockAppMenu(): Boolean {
        if (dockDelegate.isReordering()) return false
        val state = _uiState.value
        val packageName = state.homeApps.getOrNull(state.appBarIndex) ?: return false
        return openDockAppMenuFor(packageName)
    }

    fun openDockAppMenuFor(packageName: String): Boolean =
        openAppMenuFor(packageName, reorderable = _uiState.value.homeApps.size > 1)

    private fun launchableScreens(): List<com.nendo.argosy.ui.components.AppMenuRow.OpenOnScreen> =
        DualScreenManagerHolder.instance
            ?.focusableDisplays()
            ?.map { screen ->
                com.nendo.argosy.ui.components.AppMenuRow.OpenOnScreen(
                    screen.displayId,
                    screen.number,
                    screen.key
                )
            }
            .orEmpty()

    private fun openAppMenuFor(packageName: String, reorderable: Boolean = false): Boolean {
        val screens = launchableScreens()
        val rows = buildList<com.nendo.argosy.ui.components.AppMenuRow> {
            if (reorderable) {
                add(
                    com.nendo.argosy.ui.components.AppMenuRow.Action(
                        com.nendo.argosy.ui.components.AppContextMenuItem.REORDER
                    )
                )
            }
            if (screens.size > 1) addAll(screens)
            add(
                com.nendo.argosy.ui.components.AppMenuRow.Action(
                    com.nendo.argosy.ui.components.AppContextMenuItem.TOGGLE_SECONDARY_HOME
                )
            )
            add(
                com.nendo.argosy.ui.components.AppMenuRow.Action(
                    com.nendo.argosy.ui.components.AppContextMenuItem.UNINSTALL
                )
            )
        }
        _uiState.update {
            it.copy(
                appBarMenu = AppBarLaunchMenu(
                    packageName = packageName,
                    label = appsRepository.getAppLabel(packageName) ?: packageName,
                    rows = rows
                )
            )
        }
        viewModelScope.launch {
            val pinned = appShortcutActions.isPinned(packageName)
            _uiState.update { state ->
                state.appBarMenu
                    ?.takeIf { it.packageName == packageName }
                    ?.let { state.copy(appBarMenu = it.copy(isPinned = pinned)) }
                    ?: state
            }
        }
        return true
    }

    override fun moveAppBarAppMenu(delta: Int) {
        val menu = _uiState.value.appBarMenu ?: return
        val next = (menu.focusIndex + delta).mod(menu.rows.size)
        _uiState.update { it.copy(appBarMenu = menu.copy(focusIndex = next)) }
    }

    override fun confirmAppBarAppMenu() {
        val menu = _uiState.value.appBarMenu ?: return
        val row = menu.rows.getOrNull(menu.focusIndex) ?: return
        val packageName = menu.packageName
        dismissAppBarAppMenu()
        when (row) {
            is com.nendo.argosy.ui.components.AppMenuRow.OpenOnScreen ->
                launchApp(packageName, pinnedScreenKey = row.screenKey)
            is com.nendo.argosy.ui.components.AppMenuRow.Action -> when (row.item) {
                com.nendo.argosy.ui.components.AppContextMenuItem.REORDER -> startDockReorder(packageName)
                com.nendo.argosy.ui.components.AppContextMenuItem.TOGGLE_SECONDARY_HOME ->
                    viewModelScope.launch { appShortcutActions.togglePinned(packageName) }
                com.nendo.argosy.ui.components.AppContextMenuItem.UNINSTALL -> requestUninstall(packageName)
                else -> Unit
            }
        }
    }

    private fun startDockReorder(packageName: String) {
        val index = _uiState.value.homeApps.indexOf(packageName)
        if (index < 0) return
        _uiState.update { it.copy(appBarFocused = true, appBarIndex = index) }
        dockDelegate.startReorder(packageName)
    }

    override fun dismissAppBarAppMenu() {
        if (_uiState.value.appBarMenu == null) return
        _uiState.update { it.copy(appBarMenu = null) }
    }

    override fun openAppsScreen() {
        _uiState.update { it.copy(appBarToolsOpen = false) }
        viewModelScope.launch { _events.emit(HomeEvent.NavigateToApps) }
    }

    override fun openTileCollection(collectionId: Long) {
        viewModelScope.launch { _events.emit(HomeEvent.NavigateToCollections(collectionId)) }
    }

    override fun openTileLibraryLink(filters: com.nendo.argosy.domain.model.LibraryLinkFilters) {
        viewModelScope.launch {
            _events.emit(HomeEvent.NavigateToLibrary(tileFilters = filters))
        }
    }

    /**
     * Plays a pinned title. The tile holds the show, so which episode starts is worked out here the
     * same way a row's tile works it out -- resume where one was left, otherwise whatever the server
     * says comes next -- and a show nothing playable can be found in opens its detail screen instead
     * of doing nothing. A tile whose title has not been synced yet has nothing to resolve, so the
     * press opens what the grid can offer rather than failing silently.
     */
    override fun playTileMedia(itemId: String) {
        val media = _uiState.value.tileMedia[itemId]
        if (media == null) {
            viewModelScope.launch { _events.emit(HomeEvent.NavigateToMediaDetail(itemId)) }
            return
        }
        startMedia(media)
    }

    override fun engageFocusedTile(): Boolean {
        val engaged = customGrid.engageFocusedTile()
        if (!engaged) return false
        if (_uiState.value.customGrid.engagedLibraryStack) {
            preloadEngagedStackCovers()
        } else {
            videoPreviewDelegate.holdForTileAudio()
        }
        return true
    }

    override fun disengageTile(): Boolean {
        val wasStack = _uiState.value.customGrid.engagedLibraryStack
        flushPlaybackPositions()
        val released = customGrid.disengageTile()
        if (released && !wasStack) videoPreviewDelegate.releaseTileAudio()
        return released
    }

    override fun stepLibraryStack(delta: Int): Boolean {
        val moved = customGrid.stepLibraryStack(delta)
        if (moved) preloadEngagedStackCovers()
        return moved
    }

    override fun jumpLibraryStack(delta: Int): Boolean {
        val moved = customGrid.jumpLibraryStack(delta)
        if (moved) preloadEngagedStackCovers()
        return moved
    }

    /**
     * Brings a tapped card of the engaged stack to the top. False when nothing moved, which is a
     * tap on the card already there.
     */
    fun moveLibraryStackTo(index: Int): Boolean {
        val moved = customGrid.moveLibraryStackTo(index)
        if (moved) preloadEngagedStackCovers()
        return moved
    }

    override fun toggleEngagedPlayback() = customGrid.toggleEngagedPlayback()

    override fun seekEngagedTile(forward: Boolean) = customGrid.seekEngagedTile(forward)

    override fun openGameAchievements(target: com.nendo.argosy.ui.common.RaAchievementTarget) {
        viewModelScope.launch {
            _events.emit(HomeEvent.OpenGameAchievements(target.gameId, target.achievementRaId))
        }
    }

    /**
     * A tap on the [index]th badge of the RetroAchievements tile [tileId]: opens that badge's game on
     * its achievement list, focused on that badge. Does nothing in edit mode.
     */
    fun openRaTileBadge(tileId: Long, index: Int) {
        val state = _uiState.value
        if (state.customGrid.isEditMode) return
        val target = state.raTileSummaries[tileId]?.badgeTarget(index) ?: return
        openGameAchievements(target)
    }

    override fun openRaSignIn() {
        viewModelScope.launch {
            _events.emit(
                HomeEvent.NavigateToSettings(
                    com.nendo.argosy.ui.screens.settings.SettingsSection.RETRO_ACHIEVEMENTS.name
                )
            )
        }
    }

    private val livePlaybackPositions = mutableMapOf<String, Long>()

    /**
     * Held outside the grid state while a tile plays. The engaged tile tracks its own position for
     * display; publishing every poll rewrote `playbackPositions` twice a second, which handed the
     * grid a new map and recomposed every tile to change a value only a future start reads.
     */
    fun rememberTilePlaybackPosition(filePath: String, positionMs: Long) {
        livePlaybackPositions[filePath] = positionMs
    }

    private fun flushPlaybackPositions() {
        if (livePlaybackPositions.isEmpty()) return
        livePlaybackPositions.forEach { (path, position) ->
            customGrid.rememberPlaybackPosition(path, position)
        }
        livePlaybackPositions.clear()
    }

    private fun reachedPositionFor(filePath: String?): Long? =
        filePath?.let { livePlaybackPositions[it] }

    /**
     * Hands the engaged tile to the fullscreen player and lets go of it here, so one file is never
     * open on two surfaces at once. A tile pointing at a loose file has no library item behind it
     * to open, so it stays where it is and keeps playing.
     */
    override fun openEngagedFullscreen() {
        val grid = _uiState.value.customGrid
        val engaged = grid.engagedTile ?: return
        val target = engaged.target
        if (target !is HomeTileTargetRef.Media) return
        val playingPath = grid.tilePlayback[engaged.id]
        val reached = reachedPositionFor(playingPath)
            ?: playingPath?.let { grid.playbackPositions[it] }
            ?: 0L
        disengageTile()
        viewModelScope.launch {
            mediaDelegate.handOffPosition(target.itemId, reached)
            playTileMedia(target.itemId)
        }
    }

    fun commitTileEdit() = customGrid.commitEdit()

    fun toggleTileEditMode() = customGrid.toggleEditMode()

    override fun advanceFocusGame() = customGrid.advanceFocusGame()

    val gamesLayout by lazy { HomeGamesController(
            _uiState,
            viewModelScope,
            preferencesRepository,
            displayPreferencesRepository,
            controlsPreferencesRepository,
            ::focusMoved
        ) }
    override fun moveGames(direction: GamesViewDirection) = gamesLayout.navigator.move(direction)
    override fun confirmGames() = gamesLayout.navigator.confirm()
    override fun backGames() = gamesLayout.navigator.back()
    override fun jumpGamesGroup(delta: Int) = gamesLayout.jumpGroup(delta)

    fun setFocusIndex(index: Int) {
        if (!navigationDelegate.setFocusIndex(_uiState.value, index)) return
        _uiState.update { it.copy(focusedGameIndex = index) }
        focusMoved(index)
    }

    private fun focusMoved(index: Int) {
        saveCurrentState()
        prefetchAchievementsDebounced()
        navigationDelegate.prefetchAdjacentBackgrounds(viewModelScope, _uiState.value.currentItems, index)
        libraryDelegate.extractGradientsForVisibleGames(viewModelScope, _uiState.value.currentItems, index)
    }

    // --- Public API: Game Interaction ---

    /**
     * Puts focus on the item at [index] for a tap. True when that item already held it, which makes
     * the tap a Confirm.
     */
    fun focusForTap(index: Int): Boolean {
        val state = _uiState.value
        if (index < 0 || index >= state.currentItems.size) return false
        val held = !state.appBarFocused && index == state.focusedGameIndex &&
            state.carouselRow == CarouselFocusRow.COVERS
        if (held) return true
        releaseAppBar()
        setCarouselRow(CarouselFocusRow.COVERS)
        setFocusIndex(index)
        return false
    }

    override fun setCarouselRow(row: CarouselFocusRow) {
        _uiState.update { if (it.carouselRow == row) it else it.copy(carouselRow = row) }
    }

    /**
     * Touch's equivalent of holding confirm: the menu of the game, film or show at [index].
     */
    fun handleItemLongPress(index: Int) {
        val state = _uiState.value
        if (index < 0 || index >= state.currentItems.size) return
        releaseAppBar()
        val item = state.currentItems[index]
        if (item is HomeRowItem.Media) {
            if (index != state.focusedGameIndex) {
                _uiState.update { it.copy(focusedGameIndex = index) }
                saveCurrentState()
            }
            mediaDelegate.openMenu(item.media)
            return
        }
        if (item !is HomeRowItem.Game) return

        if (index != state.focusedGameIndex) {
            _uiState.update { it.copy(focusedGameIndex = index) }
            saveCurrentState()
        }
        toggleGameMenu()
    }

    /**
     * What pressing a game does, wherever it is pressed: play it when it is here, otherwise get it
     * here. One decision for the rail, the game menu and every tile, so a tile pointing at a game
     * that is not downloaded fetches it the way the rail would rather than failing to launch.
     */
    override fun activateGame(game: HomeGameUi) = activate(game, exactRow = false)

    override fun activateExactGame(game: HomeGameUi) = activate(game, exactRow = true)

    fun activateFocusedGame(game: HomeGameUi) =
        activate(game, exactRow = activatesExactGame(_uiState.value.layoutKind))

    fun downloadFocusedGame(game: HomeGameUi) =
        activate(game, exactRow = activatesExactGame(_uiState.value.layoutKind), allowStream = false)

    private fun activatesExactGame(kind: HomeLayoutKind): Boolean = when (kind) {
        HomeLayoutKind.CUSTOM_GRID -> true
        HomeLayoutKind.CAROUSEL, HomeLayoutKind.AUTO_GRID, HomeLayoutKind.COLUMNS, HomeLayoutKind.RETRO -> false
    }

    override fun moveColumn(delta: Int): Boolean = columnsDelegate.move(delta).also { moved ->
        if (moved) prefetchAchievementsDebounced()
    }

    override fun stepColumnGame(delta: Int): Boolean = columnsDelegate.step(delta).also { moved ->
        if (moved) prefetchAchievementsDebounced()
    }

    override fun jumpColumnRun(direction: Int): Boolean = columnsDelegate.jumpRun(direction).also { moved ->
        if (moved) prefetchAchievementsDebounced()
    }

    override fun resetColumnsFocus(): Boolean = columnsDelegate.reset()

    fun setColumnSlotCount(slots: Int) = columnsDelegate.setSlotCount(slots)

    private fun activate(game: HomeGameUi, exactRow: Boolean, allowStream: Boolean = true) {
        val indicator = downloadIndicators.value[game.id] ?: GameDownloadIndicator.NONE
        val leads = allowStream &&
            streamLauncher.leadsWithStream(game.platformSlug, game.isRommGame, game.isOnDevice(indicator))
        when (homeGameActivation(game, indicator, exactRow, leads)) {
            HomeGameActivation.INSTALL -> installApk(game.id)
            HomeGameActivation.LAUNCH -> launchGame(game.id)
            HomeGameActivation.RESUME_DOWNLOAD -> resumeDownload(game.id)
            HomeGameActivation.IN_PROGRESS -> downloadDelegate.pressWhileDownloading(game.id, indicator.isExtracting)
            HomeGameActivation.STEAM_LINK_LAUNCHER -> linkSteamLauncher(game.id)
            HomeGameActivation.STREAM -> streamLauncher.open(game.id)
            HomeGameActivation.DOWNLOAD_EXACT -> downloadDelegate.queueDownload(viewModelScope, game.id)
            HomeGameActivation.DOWNLOAD_WITH_CHOICE -> queueDownload(game.id)
        }
    }

    override fun launchGame(gameId: Long, channelName: String?) {
        videoPreviewDelegate.deactivateVideoPreview()
        saveCurrentState()
        launchingGameId = gameId
        gameLaunchDelegate.launchGame(
            scope = viewModelScope,
            request = LaunchRequest(
                start = GameStart(gameId, onFailure = { showLaunchFailed() }),
                channelName = channelName
            ),
            allowVariantPrompt = false
        )
    }

    private fun playGameOnDisplay(gameId: Long, displayId: Int) {
        videoPreviewDelegate.deactivateVideoPreview()
        saveCurrentState()
        viewModelScope.launch { gameLaunchDelegate.rememberScreen(gameId, displayId) }
        launchingGameId = gameId
        gameLaunchDelegate.launchGame(
            scope = viewModelScope,
            request = LaunchRequest(
                GameStart(gameId = gameId, overrideDisplayId = displayId, onFailure = { showLaunchFailed() })
            ),
            allowVariantPrompt = false
        )
    }

    private fun showLaunchFailed() {
        launchingGameId = null
        notificationManager.showError(NotificationText.Res(R.string.notif_gamelaunch_launch_failed))
    }

    /**
     * Called when Home's activity stops. True when a game launched from Home is what covered it,
     * which arms the return moment for the next resume.
     */
    fun onHomeStopped(): Boolean {
        returningGameId = launchingGameId
        launchingGameId = null
        return returningGameId != null
    }

    fun toggleFavorite(gameId: Long) {
        gameMenuDelegate.toggleFavorite(viewModelScope, gameId) { refreshCurrentRowInternal() }
    }

    fun hideGame(gameId: Long) {
        gameConfirm.requestHide(gameId) {
            gameMenuDelegate.hideGame(viewModelScope, gameId) { refreshCurrentRowInternal() }
        }
    }

    fun removeFromHome(gameId: Long) {
        gameMenuDelegate.removeFromHome(viewModelScope, gameId) { refreshCurrentRowInternal() }
    }

    fun removeFromLibrary(gameId: Long) {
        gameMenuDelegate.removeFromLibrary(viewModelScope, gameId) {
            libraryDelegate.invalidateRecentGamesCache()
            refreshCurrentRowInternal()
        }
    }

    fun refreshGameData(gameId: Long) {
        gameMenuDelegate.refreshData(viewModelScope, gameId) { refreshCurrentRowInternal() }
    }

    fun removeOriginal(gameId: Long) {
        gameConfirm.requestRemoveOriginal(gameId) {
            viewModelScope.launch {
                if (gameActions.removal.removeOriginal(gameId)) {
                    libraryDelegate.invalidateRecentGamesCache()
                    refreshCurrentRowInternal()
                }
            }
        }
    }

    fun deleteLocalFile(gameId: Long) {
        gameConfirm.requestDelete(gameId) { withSoundtrack ->
            downloadDelegate.deleteLocalFile(viewModelScope, gameId, withSoundtrack) {
                libraryDelegate.invalidateRecentGamesCache()
                refreshCurrentRowInternal()
            }
        }
    }

    private fun deleteFromMenu(game: HomeGameUi) {
        when (game.deleteOption?.kind) {
            GameDeleteKind.UNINSTALL -> uninstallApp(game)
            GameDeleteKind.UNLINK_LAUNCHER -> viewModelScope.launch {
                steamLauncherLinkController.unlinkLauncher(game.id).join()
                refreshCurrentRowInternal()
            }
            GameDeleteKind.DELETE_DOWNLOAD, GameDeleteKind.DELETE_GAME -> deleteLocalFile(game.id)
            null -> Unit
        }
    }

    private fun uninstallApp(game: HomeGameUi) {
        val packageName = game.packageName ?: return
        requestUninstall(packageName)
    }

    private fun requestUninstall(packageName: String) {
        viewModelScope.launch { _events.emit(HomeEvent.LaunchIntent(appShortcutActions.uninstallIntent(packageName))) }
    }

    override fun queueDownload(gameId: Long) {
        siblingChoice.requestDownload(viewModelScope, gameId) { chosenGameId ->
            downloadDelegate.queueDownload(viewModelScope, chosenGameId)
        }
    }

    override fun linkSteamLauncher(gameId: Long) {
        steamLauncherLinkController.requestLink(gameId)
    }

    override fun installApk(gameId: Long) {
        downloadDelegate.installApk(viewModelScope, gameId)
    }

    // --- Public API: Game Menu ---

    override fun toggleGameMenu() {
        if (gameMenuDelegate.state.value.showGameMenu) {
            closeGameMenu()
            return
        }
        if (gameMenuOpenJob?.isActive == true) return
        val focused = _uiState.value.focusedGame ?: return
        val gameId = focused.id
        val indicator = downloadIndicators.value[gameId] ?: GameDownloadIndicator.NONE
        gameMenuOpenJob = viewModelScope.launch {
            val playRows = com.nendo.argosy.ui.screens.common.gamePlayRows(
                gameId = gameId,
                platformSlug = focused.platformSlug,
                canStream = focused.isRommGame && !focused.isDownloaded && !focused.needsInstall,
                indicator = indicator,
                streamLauncher = streamLauncher,
                siblingChoice = siblingChoice
            )
            val running = runningGameMenu.markFor(gameId)
            val moveTargets = runningGameMenu.moveTargets(running)
            if (_uiState.value.focusedGame?.id != gameId) return@launch
            _uiState.update {
                it.copy(
                    gameMenuDisplays = playRows.screens,
                    gameMenuHasSiblingGroup = playRows.hasSiblingGroup,
                    gameMenuStream = playRows.stream,
                    gameMenuRunning = running,
                    gameMenuMoveTargets = moveTargets
                )
            }
            val context = homeGameOptionsContext(
                _uiState.value,
                focused,
                indicator.isPaused,
                preferencesRepository.gameButtons.actionFor(
                    com.nendo.argosy.data.model.GameButtons.A_PRESS,
                    com.nendo.argosy.data.model.GameButtonView.HOME
                )
            )
            gameMenuDelegate.openGameMenu(gameOptionsOpeningFocus(buildGameOptions(context), context))
        }
    }

    fun closeGameMenu() {
        if (!gameMenuDelegate.state.value.showGameMenu) return
        gameMenuOpenJob?.cancel()
        _uiState.update {
            it.copy(
                gameMenuDisplays = emptyList(),
                gameMenuRunning = null,
                gameMenuMoveTargets = emptyList(),
                gameMenuStream = null
            )
        }
        gameMenuDelegate.closeGameMenu()
    }

    fun openActiveVariant(gameId: Long) {
        siblingChoice.openActiveVariant(viewModelScope, gameId) { }
    }

    fun moveSiblingChoiceFocus(delta: Int) = siblingChoice.moveFocus(delta)

    fun setSiblingChoiceFocus(index: Int) = siblingChoice.setFocus(index)

    fun confirmSiblingChoice() = siblingChoice.confirm(viewModelScope)

    fun dismissSiblingChoice() = siblingChoice.dismiss()

    fun runGameOption(row: GameOptionRow, onGameSelect: (Long) -> Unit): InputResult {
        val state = _uiState.value
        val game = state.focusedGame ?: return InputResult.HANDLED
        return homeGameOptionHandlers(state, game, gameOptionActions(onGameSelect)).run(row)
    }

    private fun gameOptionActions(onGameSelect: (Long) -> Unit) = HomeGameOptionActions(
        closeMenu = { closeGameMenu() },
        play = { game -> activateFocusedGame(game) },
        download = { game -> downloadFocusedGame(game) },
        stream = { gameId -> streamLauncher.open(gameId) },
        playOnDisplay = { gameId, displayId -> playGameOnDisplay(gameId, displayId) },
        moveRunningGame = { running, target, title ->
            runningGameMenu.moveTo(viewModelScope, running, target, title)
        },
        closeRunningGame = { running, title -> runningGameMenu.requestClose(running, title) },
        openDetails = { gameId, siblingIds ->
            gameNavigationContext.setContext(siblingIds)
            onGameSelect(gameId)
        },
        toggleFavorite = { gameId -> toggleFavorite(gameId) },
        addToCollection = { gameId -> showAddToCollectionModal(gameId) },
        openActiveVariant = { gameId -> openActiveVariant(gameId) },
        refreshData = { game -> refreshGameData(game.id) },
        resyncPlatform = { platformId, platformName -> syncPlatform(platformId, platformName) },
        delete = { game -> deleteFromMenu(game) },
        removeOriginal = { gameId -> removeOriginal(gameId) },
        removeFromHome = { gameId -> removeFromHome(gameId) },
        removeFromLibrary = { gameId -> removeFromLibrary(gameId) },
        hide = { gameId -> hideGame(gameId) },
        editHome = { enterEditMode(com.nendo.argosy.ui.components.EditorLevel.TILE) },
        homeSettings = { gamesLayout.openSettings() }
    )

    fun syncPlatform(platformId: Long, platformName: String) {
        syncDelegate.resyncPlatform(viewModelScope, platformId, platformName) {
            refreshCurrentRowInternal()
        }
    }

    /**
     * Starts one media item. The tile a user confirms wears a series, but what plays is the episode
     * the rail named: the one the server says comes next, or the one that was left part watched. The
     * id handed on here is always that episode's and never the series'.
     */
    private fun playMedia(itemId: String, startOver: Boolean) {
        videoPreviewDelegate.deactivateVideoPreview()
        saveCurrentState()
        viewModelScope.launch { _events.emit(HomeEvent.PlayMedia(itemId, startOver)) }
    }

    override fun confirmFocusedMedia() {
        val media = _uiState.value.focusedMedia ?: return
        startMedia(media)
    }

    override fun openMediaMenu() {
        _uiState.value.focusedMedia?.let(mediaDelegate::openMenu)
    }

    override fun openFocusedMediaDetail() {
        val media = _uiState.value.focusedMedia ?: return
        viewModelScope.launch { _events.emit(HomeEvent.NavigateToMediaDetail(media.detailItemId)) }
    }

    /**
     * What confirm does on a media row with nothing in it. A library row's contents come from the
     * library sync rather than from a rail fetch, so an empty one asks for that instead.
     */
    override fun refreshMediaRails() {
        if (_uiState.value.isMediaLibraryRow) {
            mediaDelegate.refreshLibraries(viewModelScope)
        } else {
            mediaDelegate.refresh(viewModelScope)
        }
    }

    fun startMediaOver(itemId: String) = playMedia(itemId, startOver = true)

    // --- Public API: Collection Modal ---

    fun showAddToCollectionModal(gameId: Long) = collectionModalDelegate.show(viewModelScope, gameId)
    override fun dismissAddToCollectionModal() = collectionModalDelegate.dismiss()
    override fun moveCollectionFocusUp() = collectionModalDelegate.moveFocusUp()
    override fun moveCollectionFocusDown() = collectionModalDelegate.moveFocusDown()
    override fun confirmCollectionSelection() { collectionModalDelegate.confirmSelection(viewModelScope) }
    fun toggleGameInCollection(collectionId: Long) = collectionModalDelegate.toggleCollection(viewModelScope, collectionId)
    fun showCreateCollectionFromModal() = collectionModalDelegate.showCreateDialog()
    fun hideCreateCollectionDialog() = collectionModalDelegate.hideCreateDialog()
    fun createCollectionFromModal(name: String) = collectionModalDelegate.createAndAdd(viewModelScope, name)

    // --- Public API: Disc Picker ---

    fun selectDisc(discPath: String) = gameLaunchDelegate.selectDisc(viewModelScope, discPath)
    fun dismissDiscPicker() {
        launchingGameId = null
        gameLaunchDelegate.dismissDiscPicker()
    }
    val menuWrapMode get() = preferencesRepository.menuWrapMode

    fun setDiscPickerFocusIndex(index: Int) { _uiState.update { it.copy(discPickerFocusIndex = index) } }

    fun selectMemcard(cardPath: String) = gameLaunchDelegate.selectMemcard(viewModelScope, cardPath)
    fun dismissMemcardPicker() {
        launchingGameId = null
        gameLaunchDelegate.dismissMemcardPicker()
    }
    fun setMemcardPickerFocusIndex(index: Int) { _uiState.update { it.copy(memcardPickerFocusIndex = index) } }

    // --- Public API: Sync & Changelog ---

    override fun syncFromRomm() = syncDelegate.syncFromRomm(viewModelScope) { refreshRecentGames() }
    fun dismissChangelog() = syncDelegate.dismissChangelog(viewModelScope)
    fun focusClassicOffer(focus: com.nendo.argosy.ui.screens.home.delegates.ClassicOfferFocus) =
        syncDelegate.focusClassicOffer(focus)
    fun answerClassicOffer(accepted: Boolean) = syncDelegate.answerClassicOffer(viewModelScope, accepted)
    fun focusChangelogButton(button: com.nendo.argosy.ui.components.ChangelogButton) =
        _uiState.update { it.copy(changelogFocus = button) }
    fun handleChangelogAction(action: RequiredAction): RequiredAction = syncDelegate.handleChangelogAction(viewModelScope, action)
    val inputTour: com.nendo.argosy.ui.inputtour.InputTourController get() = inputTourDelegate.tour

    // --- Public API: Video Preview ---

    fun videoClipFor(game: HomeGameUi): com.nendo.argosy.ui.components.GameVideoClip? =
        com.nendo.argosy.ui.components.gameVideoClip(
            romMRepository.buildResourceUrlPublic(game.videoNormalizedPath),
            game.youtubeVideoId
        )
    fun startVideoPreviewLoading(gameId: Long, clip: com.nendo.argosy.ui.components.GameVideoClip) =
        videoPreviewDelegate.startVideoPreviewLoading(gameId, clip)
    fun activateVideoPreview(videoId: String, blocked: Boolean, isResumed: Boolean) =
        videoPreviewDelegate.activateVideoPreview(videoId, blocked, isResumed)
    fun beginVideoTakeover(videoId: String) = videoPreviewDelegate.beginTakeover(videoId)
    fun showVideoTakeoverInfo(videoId: String) = videoPreviewDelegate.showTakeoverInfo(videoId)
    fun finishVideoTakeoverRestore() = videoPreviewDelegate.finishTakeoverRestore()
    override fun restoreVideoTakeover(): Boolean = videoPreviewDelegate.restoreTakeover()
    fun cancelVideoPreviewLoading() = videoPreviewDelegate.cancelVideoPreviewLoading()
    fun deactivateVideoPreview() = videoPreviewDelegate.deactivateVideoPreview()

    private fun publishHomeVideo(preview: com.nendo.argosy.ui.screens.home.delegates.VideoPreviewState) {
        val gameId = preview.gameId?.takeIf { _uiState.value.layoutKind == HomeLayoutKind.COLUMNS }
        DualScreenManagerHolder.instance?.setHomeVideoGameId(gameId)
    }

    // --- Public API: Library ---

    fun refreshRecentGames() { viewModelScope.launch { libraryDelegate.loadRecentGames() } }
    fun refreshFavorites() { viewModelScope.launch { libraryDelegate.loadFavorites() } }
    fun refreshPlatforms() { viewModelScope.launch { libraryDelegate.loadPlatforms() } }
    fun regenerateRecommendations() = libraryDelegate.regenerateRecommendations(viewModelScope)
    fun extractGradientForGame(gameId: Long, bitmap: android.graphics.Bitmap) {
        val isFocused = _uiState.value.focusedGame?.id == gameId
        libraryDelegate.extractGradientForGame(viewModelScope, gameId, bitmap, isFocused)
    }

    fun extractGradientForMedia(itemId: String, bitmap: android.graphics.Bitmap) {
        val isFocused = _uiState.value.focusedMedia?.itemId == itemId
        gradientExtractionDelegate.extractForMedia(viewModelScope, itemId, bitmap, prioritize = isFocused)
    }
    fun repairCoverImage(gameId: Long, failedPath: String) = libraryDelegate.repairCoverImage(viewModelScope, gameId, failedPath)
    fun showLaunchError(message: String) = notificationManager.showError(NotificationText.Raw(message))

    // --- Public API: Lifecycle ---

    fun onResume() {
        val returnedGameId = returningGameId
        returningGameId = null
        libraryDelegate.invalidateRecentGamesCache()
        refreshTileGamesAndFeatures()
        mediaDelegate.refresh(viewModelScope)
        viewModelScope.launch { refreshCurrentRowInternal(anchorGameId = returnedGameId) }
        syncDelegate.refreshFavoritesIfConnected(viewModelScope) {
            libraryDelegate.loadFavorites()
        }
        syncDelegate.pullPlaySessionsIfDue()
        viewModelScope.launch {
            libraryDelegate.refreshRecommendationsIfNeeded()
            syncDelegate.checkForChangelog()
        }
    }

    // --- Public API: Input Handler ---

    fun createInputHandler(
        isDefaultView: Boolean,
        onGameSelect: (Long) -> Unit,
        onNavigateToDefault: () -> Unit,
        onDrawerToggle: () -> Unit,
        dockIsRtl: Boolean = false
    ): HomeInputHandler = HomeInputHandler(
        actions = this,
        isDefaultView = isDefaultView,
        onGameSelect = onGameSelect,
        onNavigateToDefault = onNavigateToDefault,
        onDrawerToggle = onDrawerToggle,
        dockIsRtl = dockIsRtl,
        gameButtons = { preferencesRepository.gameButtons },
        wrapMode = { preferencesRepository.menuWrapMode }
    )

    // --- HomeInputActions Implementation ---

    override fun toggleFavoriteGame(gameId: Long) = toggleFavorite(gameId)

    override fun openAddToCollection(gameId: Long) = showAddToCollectionModal(gameId)

    override fun openViewSettings() = when (_uiState.value.layoutKind) {
        HomeLayoutKind.CUSTOM_GRID -> enterEditMode(com.nendo.argosy.ui.components.EditorLevel.ALL)
        HomeLayoutKind.AUTO_GRID,
        HomeLayoutKind.CAROUSEL,
        HomeLayoutKind.COLUMNS,
        HomeLayoutKind.RETRO -> gamesLayout.openSettings()
    }

    override fun openGameSearch() {
        viewModelScope.launch { _events.emit(HomeEvent.OpenSearch) }
    }

    override fun resumeDownload(gameId: Long) = downloadDelegate.resumeDownload(gameId)

    override fun navigateToLibrary(platformId: Long?, sourceFilter: String?) {
        viewModelScope.launch {
            _events.emit(HomeEvent.NavigateToLibrary(platformId, sourceFilter))
        }
    }

    override fun setNavigationContext(gameIds: List<Long>) {
        gameNavigationContext.setContext(gameIds)
    }

    override fun scrollToFirst(): Boolean {
        val state = _uiState.value
        if (!navigationDelegate.scrollToFirstItem(state.focusedGameIndex)) return false
        _uiState.update { it.copy(focusedGameIndex = 0) }
        return true
    }

    override fun returnToFirstRow(): Boolean {
        val first = navigationDelegate.firstRowToReturnTo(_uiState.value) ?: return false
        enterRow(first)
        saveCurrentState()
        return true
    }

    // --- Private Helpers ---

    private fun prefetchAchievementsDebounced() {
        achievementPrefetchJob?.cancel()
        achievementPrefetchJob = viewModelScope.launch {
            delay(achievementPrefetchDebounceMs)
            prefetchAchievementsForFocusedGame()
        }
    }

    private fun prefetchAchievementsForFocusedGame() {
        val game = _uiState.value.focusedGame ?: return
        viewModelScope.launch {
            val entity = gameRepository.getById(game.id) ?: return@launch
            val fetchedAt = entity.achievementsFetchedAt
            if (fetchedAt != null && System.currentTimeMillis() - fetchedAt < achievementRefetchThresholdMs) return@launch
            val rommId = entity.rommId
            val raId = entity.effectiveRaId
            if (rommId == null && raId == null && !RAConsoleIds.isSupported(entity.platformSlug)) return@launch
            val counts = fetchAchievementsUseCase(gameId = game.id, rommId = rommId, raId = raId) ?: return@launch
            libraryDelegate.updateAchievementCounts(game.id, counts.total, counts.earned)
        }
    }
}

private data class ResolvedTileContent(
    val feature: FeatureTileContent,
    val libraryLinks: Map<Long, LibraryLinkTileUi>,
    val stacks: Map<Long, List<Long>>,
    val folders: Map<Long, FolderTileUi>,
    val collections: Map<Long, com.nendo.argosy.ui.components.TileCollectionUi>,
    val apps: Map<String, String>,
    val games: Map<Long, HomeGameUi>,
    val showcases: Map<Long, com.nendo.argosy.ui.dualscreen.PresentationSlot.PlatformShowcase>
)

private fun HomeUiState.clampedToCompletePlatformRow(complete: Boolean): HomeUiState {
    if (!complete || currentRow !is HomeRow.Platform || isPlatformRowLoading) return this
    val lastIndex = (currentItems.size - 1).coerceAtLeast(0)
    return if (focusedGameIndex > lastIndex) copy(focusedGameIndex = lastIndex) else this
}

private fun HomeGameUi.applyGradient(gradients: Map<Long, Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>>): HomeGameUi =
    gradients[id]?.takeIf { it != gradientColors }?.let { copy(gradientColors = it) } ?: this

private fun List<HomeGameUi>.applyGradients(gradients: Map<Long, Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>>): List<HomeGameUi> =
    map { it.applyGradient(gradients) }

/**
 * The app bar slot [delta] steps from [current], over the drawer at -1 through `slots - 1`,
 * wrapping at both ends.
 */
internal fun appBarFocusMove(current: Int, delta: Int, slots: Int): Int =
    (current + 1 + delta).mod(slots + 1) - 1

private fun HomeMediaUi.applyMediaGradient(gradients: Map<String, Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>>): HomeMediaUi =
    gradients[itemId]?.takeIf { it != gradientColors }?.let { copy(gradientColors = it) } ?: this

private fun List<HomeMediaUi>.applyMediaGradients(gradients: Map<String, Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>>): List<HomeMediaUi> =
    map { it.applyMediaGradient(gradients) }

private fun List<HomeRowItem>.applyRowGradients(gradients: Map<Long, Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>>): List<HomeRowItem> =
    map { item ->
        when (item) {
            is HomeRowItem.Game -> {
                val game = item.game.applyGradient(gradients)
                if (game === item.game) item else HomeRowItem.Game(game)
            }
            else -> item
        }
    }
