package com.nendo.argosy.ui.screens.library

import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.core.notification.showSuccess
import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.data.emulator.EmulatorDetector
import com.nendo.argosy.data.local.entity.CollectionType
import com.nendo.argosy.data.local.entity.GameListItem
import com.nendo.argosy.data.local.entity.MediaLibraryEntity
import com.nendo.argosy.data.local.entity.getDisplayName
import com.nendo.argosy.data.model.ActiveSort
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.PlatformSystem
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.data.model.SortPartition
import com.nendo.argosy.data.model.SourceFilter
import com.nendo.argosy.data.preferences.LibraryLayout
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.remote.playstore.PlayStoreService
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.remote.romm.RomMResult
import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.data.repository.CollectionRepository
import com.nendo.argosy.data.repository.CustomGridShapeStore
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.MediaRepository
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.data.repository.SaveListStatusRepository
import com.nendo.argosy.data.social.FriendActivity
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.data.update.ApkInstallManager
import com.nendo.argosy.domain.model.LibraryLinkFilters
import com.nendo.argosy.domain.model.SaveListState
import com.nendo.argosy.domain.usecase.cache.RepairImageCacheUseCase
import com.nendo.argosy.domain.usecase.download.DownloadResult
import com.nendo.argosy.ui.ModalResetSignal
import com.nendo.argosy.ui.common.GridDirection
import com.nendo.argosy.ui.common.GridFocusNavigator
import com.nendo.argosy.ui.common.toLibraryGameUi
import com.nendo.argosy.ui.common.toNotificationText
import com.nendo.argosy.ui.components.ListReorder
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.ui.gameoptions.GameOptionsController
import com.nendo.argosy.ui.gameoptions.buildGameOptions
import com.nendo.argosy.ui.gameoptions.gameOptionsOpeningFocus
import com.nendo.argosy.ui.gamebuttons.GameButtonOverridesController
import com.nendo.argosy.ui.gamesview.GAMES_VIEW_MIN_JUMP_LABELS
import com.nendo.argosy.ui.gamesview.GamesViewCellBounds
import com.nendo.argosy.ui.gamesview.GamesViewDetails
import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.gamesview.GamesViewFocus
import com.nendo.argosy.ui.gamesview.GamesViewNavHost
import com.nendo.argosy.ui.gamesview.GamesViewNavigator
import com.nendo.argosy.ui.gamesview.GamesViewRegion
import com.nendo.argosy.ui.gamesview.GamesViewSettings
import com.nendo.argosy.ui.gamesview.GamesViewSettingsController
import com.nendo.argosy.ui.input.GamePress
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.ui.input.gamePressAction
import com.nendo.argosy.ui.navigation.GameNavigationContext
import com.nendo.argosy.ui.screens.common.CollectionModalDelegate
import com.nendo.argosy.ui.screens.common.GameActionsDelegate
import com.nendo.argosy.ui.screens.common.GameGradientRequest
import com.nendo.argosy.ui.screens.common.GameLaunchDelegate
import com.nendo.argosy.ui.screens.common.GameStart
import com.nendo.argosy.ui.screens.common.GradientExtractionDelegate
import com.nendo.argosy.ui.screens.common.PendingSiblingFocus
import com.nendo.argosy.ui.screens.common.RefreshAndroidResult
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeGameActivation
import com.nendo.argosy.ui.screens.home.gameActivation
import com.nendo.argosy.ui.screens.home.toHomePlatformUi
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.heldWhile
import com.nendo.argosy.ui.util.settlingNulls
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "LibraryVM"
private const val COMPANION_EMPTY_FOCUS_SETTLE_MS = 150L
private const val DETAILS_SETTLE_MS = 120L

private fun PlatformSystem.toPlatformRef() = PlatformRef(platform.id, platform.getDisplayName(), memberIds.toSet())

@HiltViewModel
class LibraryViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val platformRepository: PlatformRepository,
    private val gameRepository: GameRepository,
    private val mediaRepository: MediaRepository,
    private val collectionRepository: CollectionRepository,
    private val gameNavigationContext: GameNavigationContext,
    private val notificationManager: NotificationManager,
    private val preferencesRepository: UserPreferencesRepository,
    private val homeTileRepository: com.nendo.argosy.data.repository.HomeTileRepository,
    private val customGridShapeStore: CustomGridShapeStore,
    private val syncPreferencesRepository: com.nendo.argosy.data.preferences.SyncPreferencesRepository,
    private val displayPreferencesRepository: com.nendo.argosy.data.preferences.DisplayPreferencesRepository,
    private val appPreferencesRepository: com.nendo.argosy.data.preferences.AppPreferencesRepository,
    private val controlsPreferencesRepository: com.nendo.argosy.data.preferences.ControlsPreferencesRepository,
    private val soundManager: SoundFeedbackManager,
    private val gameActions: GameActionsDelegate,
    private val gameLaunchDelegate: GameLaunchDelegate,
    private val collectionModalDelegate: CollectionModalDelegate,
    private val romMRepository: RomMRepository,
    private val playStoreService: PlayStoreService,
    private val imageCacheManager: ImageCacheManager,
    private val apkInstallManager: ApkInstallManager,
    private val platformSyncQueue: com.nendo.argosy.data.sync.PlatformSyncQueue,
    private val repairImageCacheUseCase: RepairImageCacheUseCase,
    private val modalResetSignal: ModalResetSignal,
    private val gradientExtractionDelegate: GradientExtractionDelegate,
    downloadIndicatorSource: com.nendo.argosy.ui.screens.common.DownloadIndicatorSource,
    private val emulatorDetector: EmulatorDetector,
    private val steamLauncherLinkController: com.nendo.argosy.data.steam.SteamLauncherLinkController,
    private val downloadFileStatusRepository: com.nendo.argosy.data.repository.DownloadFileStatusRepository,
    private val siblingChoice: com.nendo.argosy.ui.screens.common.SiblingChoiceDelegate,
    private val socialRepository: SocialRepository,
    private val saveListStatusRepository: SaveListStatusRepository,
    private val libraryDefaultPlatformMigration: com.nendo.argosy.data.repository.LibraryDefaultPlatformMigration,
    showcaseSource: com.nendo.argosy.ui.common.PresentationShowcaseSource,
    private val reorderPlatforms: com.nendo.argosy.domain.usecase.platform.ReorderPlatformsUseCase,
    private val quickNavigation: com.nendo.argosy.data.preferences.QuickNavigationSource,
    private val launchProgressTracker: com.nendo.argosy.data.emulator.LaunchProgressTracker,
    val runningGameMenu: com.nendo.argosy.ui.screens.running.RunningGameMenu,
    streamLaunch: com.nendo.argosy.ui.screens.stream.StreamLaunchController.Factory,
    private val filterMemory: LibraryFilterMemory,
    private val focusLeds: com.nendo.argosy.ui.screens.common.FocusLedColors
) : ViewModel() {

    val siblingChoiceState = siblingChoice.state

    val gameConfirm = com.nendo.argosy.ui.common.GameConfirmController(
        gameActions::deleteDownloadConfirm, gameActions::hideConfirm, viewModelScope,
        gameActions::removeOriginalConfirm
    )

    val streamLauncher = streamLaunch.create(viewModelScope)

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    val serverState: StateFlow<ServerState> get() = romMRepository.serverState

    val downloadIndicators: StateFlow<Map<Long, com.nendo.argosy.ui.screens.home.GameDownloadIndicator>> =
        downloadIndicatorSource.indicators

    private val _events = MutableSharedFlow<LibraryEvent>()
    val events: SharedFlow<LibraryEvent> = _events.asSharedFlow()

    private var gamesJob: Job? = null
    private var quickMenuOpenJob: Job? = null
    val gameOptions = GameOptionsController()
    val viewSettings = GamesViewSettingsController()
    val buttonOverrides = GameButtonOverridesController(
        GameButtonView.LIBRARY,
        viewModelScope,
        preferencesRepository,
        controlsPreferencesRepository
    )
    private var pendingInitialPlatformId: Long? = null
    private var pendingInitialSourceFilter: SourceFilter? = null
    private var pendingInitialTileFilters: LibraryLinkFilters? = null
    private var explicitSourceRequested = false
    private var explicitTileFiltersRequested = false
    private var explicitDestinationRequested = false
    private var cachedPlatformDisplayNames: Map<Long, String> = emptyMap()
    internal var listDispatcher: CoroutineDispatcher = Dispatchers.Default
    private var cachedPlatformSystems: List<PlatformSystem> = emptyList()
    private var cachedMediaLibraries: List<MediaLibraryEntity> = emptyList()
    private var pendingSiblingFocus: PendingSiblingFocus? = null

    private val presentation = LibraryPresentationPublisher(
        context = context,
        owner = this,
        gameRepository = gameRepository,
        mediaRepository = mediaRepository,
        showcaseSource = showcaseSource,
        systems = { cachedPlatformSystems }
    )

    private val gamesNavHost = object : GamesViewNavHost {
        override var focus: GamesViewFocus
            get() = _uiState.value.gamesFocus
            set(value) {
                _uiState.update { it.copy(gamesFocus = value, isTouchMode = false) }
            }
        override val jumpLabels: List<String> get() = _uiState.value.sectionLabels
        override val currentJumpLabel: String get() = _uiState.value.currentSectionLabel
        override val hasSwitcher: Boolean get() = true
        override fun moveGames(direction: GamesViewDirection): Boolean = moveFocus(direction.toFocusMove())
        override fun jumpTo(label: String) = jumpToSection(label)
    }

    val gamesNavigator = GamesViewNavigator(gamesNavHost)

    private val pendingCoverRepairs = mutableSetOf<Long>()

    fun repairCoverImage(gameId: Long, failedPath: String) {
        if (pendingCoverRepairs.contains(gameId)) return
        pendingCoverRepairs.add(gameId)

        viewModelScope.launch {
            val repairedUrl = repairImageCacheUseCase.repairCover(gameId, failedPath)
            if (repairedUrl != null) {
                _uiState.update { state ->
                    state.copy(
                        repairedCoverPaths = state.repairedCoverPaths + (gameId to repairedUrl)
                    )
                }
            }
            pendingCoverRepairs.remove(gameId)
        }
    }

    init {
        modalResetSignal.signal.onEach {
            resetMenus()
        }.launchIn(viewModelScope)

        loadPlatforms()
        observeMediaLibraries()
        loadFilterOptions()
        applyLibraryDefaults()
        observeGridDensity()
        observeListDecorations()
        observeSyncOverlay()
        observeCollectionModal()
        observeGradientChanges()
        observeHiddenCount()
        observeFocusForCompanion()
        observeFocusedDetails()
    }

    private fun applyLibraryDefaults() {
        viewModelScope.launch {
            libraryDefaultPlatformMigration.run()
            val prefs = displayPreferencesRepository.preferences.first()
            val option = SortOption.entries.firstOrNull { it.name == prefs.libraryDefaultSort }
                ?: SortOption.TITLE
            val remembered = filterMemory.filters
            val source = remembered?.source
                ?: SourceFilter.entries.firstOrNull { it.name == prefs.libraryDefaultSource }
                ?: SourceFilter.ALL
            val defaultPlatformId = prefs.libraryDefaultPlatformId
                ?.takeIf { !explicitDestinationRequested }
                ?.let { platformRepository.getById(it) }
                ?.id
            val landsOnGames = explicitDestinationRequested ||
                source != SourceFilter.ALL ||
                defaultPlatformId != null
            _uiState.update {
                it.copy(
                    view = if (landsOnGames) LibraryView.GAMES else it.view,
                    activeFilters = when {
                        explicitTileFiltersRequested -> it.activeFilters
                        remembered != null -> remembered.copy(
                            source = if (explicitSourceRequested) it.activeFilters.source else remembered.source
                        )
                        else -> it.activeFilters.copy(
                            sort = ActiveSort(
                                option = option,
                                descending = prefs.libraryDefaultSortDescending
                                    ?: option.defaultDescending
                            ),
                            source = if (explicitSourceRequested) {
                                it.activeFilters.source
                            } else {
                                source
                            },
                            regions = prefs.libraryDefaultRegions,
                            players = prefs.libraryDefaultPlayers
                        )
                    }
                )
            }
            if (defaultPlatformId != null) openOnPlatform(defaultPlatformId)
            loadGames()
            rememberFilterChoices()
        }
    }

    private fun rememberFilterChoices() {
        viewModelScope.launch {
            _uiState.map { it.activeFilters }.distinctUntilChanged().collect { filters ->
                if (!explicitSourceRequested && !explicitTileFiltersRequested) filterMemory.filters = filters
            }
        }
    }

    private fun observeHiddenCount() {
        viewModelScope.launch {
            gameRepository.observeHiddenList().collect { games ->
                _uiState.update { it.copy(hiddenGameCount = games.size) }
                refreshPlatformCells()
            }
        }
    }

    private fun observeMediaLibraries() {
        viewModelScope.launch {
            combine(
                mediaRepository.isSignedIn,
                mediaRepository.observeLibraries()
            ) { signedIn, libraries ->
                if (signedIn) libraries else emptyList<MediaLibraryEntity>()
            }
                .collect { libraries ->
                    cachedMediaLibraries = libraries
                    refreshPlatformCells()
                }
        }
    }

    private suspend fun refreshPlatformCells() {
        presentation.invalidateStats()
        val counts = gameRepository.countsByPlatform()
        val mediaCounts: Map<String, Int> = if (cachedMediaLibraries.isEmpty()) {
            emptyMap()
        } else {
            mediaRepository.countsByLibrary()
        }
        val systems = cachedPlatformSystems
        val systemCounts = systems.map { system -> system.memberIds.sumOf { counts[it] ?: 0 } }
        val fans = landingFans(systems)
        val cells = listOf(allGamesCell(systemCounts.sum(), fans.allGames)) +
            systems.mapIndexed { index, system ->
                system.platform.toLibraryCellUi(systemCounts[index], fans.bySystem.getOrNull(index).orEmpty())
            } +
            cachedMediaLibraries.mapNotNull { library ->
                mediaCounts[library.libraryId]?.let { library.toLibraryCellUi(it) }
            }
        _uiState.update { state ->
            if (state.isReorderingPlatforms) return@update state
            state.copy(
                platformCells = cells,
                platformGridFocusedIndex = state.platformGridFocusedIndex
                    .coerceAtMost((cells.size - 1).coerceAtLeast(0))
            )
        }
    }

    private class LandingFans(val allGames: List<String>, val bySystem: List<List<String>>)

    private suspend fun landingFans(systems: List<PlatformSystem>): LandingFans = withContext(listDispatcher) {
        val games = gameRepository.observeAllList().firstOrNull().orEmpty()
        val limit = ComponentDefaults.LibraryLanding.fanCoverCount
        LandingFans(
            allGames = fanCoverPaths(games, limit),
            bySystem = systems.map { system ->
                val memberIds = system.memberIds.toSet()
                fanCoverPaths(games.filter { it.platformId in memberIds }, limit)
            }
        )
    }

    private suspend fun fanCoverPaths(games: List<GameListItem>, limit: Int): List<String> =
        landingFanGameIds(games, limit).mapNotNull { imageCacheManager.artFor(it)?.coverPath }

    private fun resetMenus() {
        _uiState.update {
            it.copy(
                showFilterMenu = false,
                showQuickMenu = false,
                showAddToCollectionModal = false,
                showCreateCollectionDialog = false,
                showSetSwitcher = false,
                gamesFocus = GamesViewFocus()
            )
        }
        quickMenuOpenJob?.cancel()
        gameOptions.close()
        viewSettings.close()
        buttonOverrides.close()
        siblingChoice.reset()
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
            gameLaunchDelegate.variantPickerState.collect { pickerState ->
                _uiState.update { it.copy(variantPickerState = pickerState) }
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

    private fun observeGradientChanges() {
        viewModelScope.launch {
            withContext(listDispatcher) {
                gradientExtractionDelegate.gradients.collect { gradients ->
                    _uiState.update { state ->
                        state.copy(
                            games = state.games.map { game ->
                                gradients[game.id]
                                    ?.takeIf { it != game.gradientColors }
                                    ?.let { game.copy(gradientColors = it) }
                                    ?: game
                            }
                        )
                    }
                }
            }
        }
    }

    fun selectDisc(discPath: String) {
        gameLaunchDelegate.selectDisc(viewModelScope, discPath)
    }

    fun dismissDiscPicker() {
        gameLaunchDelegate.dismissDiscPicker()
    }

    val menuWrapMode get() = preferencesRepository.menuWrapMode

    fun setDiscPickerFocusIndex(index: Int) {
        _uiState.update { it.copy(discPickerFocusIndex = index) }
    }

    fun selectVariant(variantFileId: Long?) {
        gameLaunchDelegate.selectVariant(viewModelScope, variantFileId)
    }

    fun dismissVariantPicker() {
        gameLaunchDelegate.dismissVariantPicker()
    }

    fun setVariantPickerFocusIndex(index: Int) {
        _uiState.update { it.copy(variantPickerFocusIndex = index) }
    }

    fun selectMemcard(cardPath: String) {
        gameLaunchDelegate.selectMemcard(viewModelScope, cardPath)
    }

    fun dismissMemcardPicker() {
        gameLaunchDelegate.dismissMemcardPicker()
    }

    fun setMemcardPickerFocusIndex(index: Int) {
        _uiState.update { it.copy(memcardPickerFocusIndex = index) }
    }

    @Volatile
    private var sortPartition: SortPartition = SortPartition.NONE

    private fun observeGridDensity() {
        viewModelScope.launch {
            preferencesRepository.userPreferences.collectLatest { prefs ->
                gradientExtractionDelegate.updatePreferences(prefs.display.gradientPreset, prefs.display.boxArtBorderStyle)
                val partition = SortPartition(
                    installedFirst = prefs.display.sortInstalledFirst,
                    favoritesFirst = prefs.display.sortFavoritesFirst
                )
                val partitionChanged = partition != sortPartition
                sortPartition = partition
                if (partitionChanged) loadGames()
                if (prefs.display.libraryLayout == LibraryLayout.LIST) masonryCells = emptyList()
                val leftList = _uiState.value.isListLayout && prefs.display.libraryLayout == LibraryLayout.GRID
                _uiState.update {
                    it.copy(
                        gridDensity = prefs.display.gridDensity,
                        libraryLayout = prefs.display.libraryLayout,
                        boxArt3d = prefs.display.libraryBoxArt3d,
                        showTitles = prefs.display.libraryShowTitles,
                        showDetailsPane = prefs.display.libraryDetailsPane,
                        recentSearches = prefs.app.libraryRecentSearches,
                        isCustomGridHome = prefs.display.homeLayout.selected ==
                            com.nendo.argosy.domain.model.HomeLayoutKind.CUSTOM_GRID
                    )
                }
                if (leftList) extractGradientsForVisibleGames(_uiState.value.focusedIndex)
            }
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun observeListDecorations() {
        displayPreferencesRepository.preferences
            .map { it.libraryLayout == LibraryLayout.LIST || it.libraryDetailsPane }
            .distinctUntilChanged()
            .flatMapLatest { showsSaveState ->
                if (showsSaveState) {
                    combine(
                        saveListStatusRepository.observeWorstByGame(),
                        socialRepository.friendsActivity
                    ) { saves, friends -> saves to friends }
                } else {
                    flowOf(emptyMap<Long, SaveListState>() to emptyMap<Int, List<FriendActivity>>())
                }
            }
            .onEach { (saves, friends) ->
                _uiState.update { it.copy(saveStates = saves, friendsActivity = friends) }
            }
            .launchIn(viewModelScope)
    }

    private fun observeFocusForCompanion() {
        viewModelScope.launch {
            _uiState
                .map { if (it.view == LibraryView.PLATFORM_GRID) null else it.focusedGame?.id }
                .settlingNulls(COMPANION_EMPTY_FOCUS_SETTLE_MS)
                .collectLatest { presentation.publishGame(it, _uiState.value.friendsActivity) }
        }

        _uiState
            .map { it.landingCursorCell }
            .distinctUntilChanged()
            .onEach { cell -> presentation.publishPlatformShowcase(cell) }
            .launchIn(viewModelScope)
    }

    private fun observeFocusedDetails() {
        viewModelScope.launch {
            _uiState
                .map { state ->
                    state.focusedGame?.id?.takeIf { state.view == LibraryView.GAMES && state.showDetailsPane }
                }
                .distinctUntilChanged()
                .collectLatest { gameId ->
                    if (gameId == null) {
                        _uiState.update { it.copy(focusedDetails = null) }
                        return@collectLatest
                    }
                    delay(DETAILS_SETTLE_MS)
                    val entity = gameRepository.getById(gameId) ?: return@collectLatest
                    val details = GamesViewDetails(
                        gameId = gameId,
                        description = entity.description,
                        developer = entity.developer,
                        players = entity.players,
                        playCount = entity.playCount,
                        sizeBytes = entity.fileSizeBytes
                    )
                    _uiState.update { it.copy(focusedDetails = details) }
                }
        }
    }

    private fun followSiblingPick(fromGameId: Long, shownGameId: Long) {
        if (fromGameId == shownGameId) return
        val state = _uiState.value
        val gameIds = state.games.map { it.id }
        if (state.focusedGame?.id != fromGameId && fromGameId in gameIds) return
        pendingSiblingFocus = PendingSiblingFocus(fromGameId, shownGameId, state.focusedIndex)
        val index = settleSiblingFocus(gameIds) ?: return
        _uiState.update { it.copy(focusedIndex = index, sectionJumpTrigger = it.sectionJumpTrigger + 1) }
        updateCurrentSectionFromFocus()
        extractGradientsForVisibleGames(index)
    }

    private fun settleSiblingFocus(gameIds: List<Long>): Int? {
        val pending = pendingSiblingFocus ?: return null
        val state = _uiState.value
        if (!pending.isHeldBy(state.focusedIndex, state.focusedGame?.id)) {
            pendingSiblingFocus = null
            return null
        }
        val (index, remaining) = pending.resolve(gameIds)
        pendingSiblingFocus = remaining
        return index
    }

    private val LibraryUiState.landingCursorCell: LibraryCellUi?
        get() = if (view == LibraryView.PLATFORM_GRID) platformCells.getOrNull(platformGridFocusedIndex) else null

    /**
     * Re-states the focused game or landing cell to the presentation screen, for a return from a
     * screen that replaced it.
     */
    fun republishCompanionDetail() {
        presentation.start()
        val state = _uiState.value
        if (state.view == LibraryView.PLATFORM_GRID) {
            viewModelScope.launch { presentation.publishPlatformShowcase(state.landingCursorCell) }
        } else {
            viewModelScope.launch { presentation.publishGame(state.focusedGame?.id, state.friendsActivity) }
        }
    }

    fun clearCompanionDetail() = presentation.stop()

    private fun extractGradientsForVisibleGames(focusedIndex: Int) {
        val games = _uiState.value.games
        if (games.isEmpty() || _uiState.value.isListLayout) return
        val cols = _uiState.value.columnsCount
        val buffer = cols * 3
        val requests = games.map { GameGradientRequest(it.id, it.coverPath) }
        gradientExtractionDelegate.extractForVisibleGames(viewModelScope, requests, focusedIndex, buffer)
    }

    private fun loadPlatforms() {
        viewModelScope.launch {
            platformRepository.observePlatformSystemsWithGames().collect { systems ->
                Log.d(TAG, "loadPlatforms: received ${systems.size} platforms")
                cachedPlatformDisplayNames = systems.flatMap { system ->
                    system.memberIds.map { it to system.platform.getDisplayName() }
                }.toMap()
                cachedPlatformSystems = systems
                val platformUis = systems.map { it.platform.toHomePlatformUi(emulatorDetector) }

                val pendingPlatformIndex = pendingInitialPlatformId?.let { platformId ->
                    platformIndexOf(platformId).takeIf { it >= 0 }
                }

                _uiState.update { state ->
                    val currentPlatformId = state.platforms.getOrNull(state.currentPlatformIndex)?.id

                    val newPlatformIndex = when {
                        pendingPlatformIndex != null -> pendingPlatformIndex
                        state.currentPlatformIndex < 0 -> state.currentPlatformIndex
                        state.platforms.isEmpty() -> 0
                        else -> {
                            currentPlatformId?.let { id ->
                                platformUis.indexOfFirst { it.id == id }
                            }?.takeIf { it >= 0 } ?: 0
                        }
                    }

                    val platformStillExists = currentPlatformId != null &&
                        platformUis.any { it.id == currentPlatformId }
                    val newGameIndex = if (platformStillExists) state.focusedIndex else 0

                    state.copy(
                        platforms = platformUis,
                        currentPlatformIndex = newPlatformIndex,
                        focusedIndex = newGameIndex,
                        isLoading = false,
                        filterOptions = state.filterOptions.copy(
                            platforms = systems.map { it.toPlatformRef() }.sortedBy { it.label }
                        )
                    )
                }

                if (pendingPlatformIndex != null) pendingInitialPlatformId = null

                pendingInitialSourceFilter?.let { sourceFilter ->
                    _uiState.update { it.copy(activeFilters = it.activeFilters.copy(source = sourceFilter)) }
                    pendingInitialSourceFilter = null
                }

                pendingInitialTileFilters?.let { tileFilters ->
                    if (applyTileFilters(tileFilters)) pendingInitialTileFilters = null
                }

                refreshPlatformCells()
                loadGames()
            }
        }
    }

    suspend fun followFocusLeds() =
        focusLeds.follow(_uiState.map { state -> state.focusedGame?.let { it.id to it.gradientColors } })

    fun onResume() {
        republishCompanionDetail()

        if (romMRepository.isConnected()) {
            viewModelScope.launch {
                romMRepository.refreshFavoritesIfNeeded()
            }
        }
    }

    private fun loadFilterOptions() {
        viewModelScope.launch {
            val genres = gameRepository.getDistinctGenres(oneEntryPerGroup = true)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .sorted()

            val regions = gameRepository.getDistinctRegions()

            val series = collectionRepository.getNamesWithGamesByType(CollectionType.SERIES)

            _uiState.update { state ->
                state.copy(
                    filterOptions = state.filterOptions.copy(
                        genres = genres,
                        regions = regions,
                        series = series
                    )
                )
            }
        }
    }

    private fun loadGames() {
        val state = _uiState.value
        val platformIndex = state.currentPlatformIndex
        val filters = state.activeFilters

        gamesJob?.cancel()
        gamesJob = viewModelScope.launch {
            val baseFlow = if (filters.source == SourceFilter.HIDDEN) {
                if (platformIndex >= 0) {
                    val platformId = state.platforms[platformIndex].id
                    gameRepository.observeHiddenByPlatformList(platformId)
                } else {
                    gameRepository.observeHiddenList()
                }
            } else if (platformIndex >= 0) {
                val platformId = state.platforms[platformIndex].id
                when (filters.source) {
                    SourceFilter.PLAYABLE -> gameRepository.observePlayableByPlatformList(platformId)
                    SourceFilter.FAVORITES -> gameRepository.observeFavoritesByPlatformList(platformId)
                    else -> gameRepository.observeByPlatformList(platformId)
                }
            } else {
                when (filters.source) {
                    SourceFilter.ALL -> gameRepository.observeAllList()
                    SourceFilter.PLAYABLE -> gameRepository.observePlayableList()
                    SourceFilter.FAVORITES -> gameRepository.observeFavoritesList()
                    SourceFilter.HIDDEN -> gameRepository.observeHiddenList()
                }
            }

            val source = combine(
                baseFlow,
                observeLibraryFilterIds(filters, gameRepository, collectionRepository)
            ) { games, ids -> games to ids }
                .distinctUntilChanged()
                .flowOn(listDispatcher)

            source
                .catch { e ->
                    Log.e(TAG, "Error loading games, retrying: ${e.message}")
                    delay(100)
                    emitAll(source)
                }
                .heldWhile(launchProgressTracker.launchLive)
                .collectLatest { (games, ids) ->
                    val platformDisplayNames = cachedPlatformDisplayNames
                    val listing = withContext(listDispatcher) {
                        buildLibraryListing(games, filters, ids, sortPartition) { it.toUi(platformDisplayNames) }
                    }
                    val sectionLabels = listing.sectionLabels
                    val gamesList = listing.games

                    val siblingFocusIndex = settleSiblingFocus(gamesList.map { it.id })
                    _uiState.update { uiState ->
                        val shouldResetFocus = uiState.games.isEmpty()
                        val newFocusedIndex = siblingFocusIndex
                            ?: if (shouldResetFocus) 0 else uiState.focusedIndex.coerceAtMost((gamesList.size - 1).coerceAtLeast(0))
                        val currentSectionLabel = listing.sectionLabelForGameIndex(newFocusedIndex)
                        uiState.copy(
                            games = gamesList,
                            focusedIndex = newFocusedIndex,
                            gridItems = listing.gridItems,
                            sectionLabels = sectionLabels,
                            currentSectionLabel = currentSectionLabel,
                            gamesFocus = uiState.gamesFocus.settledOn(sectionLabels),
                            sectionJumpTrigger = if (siblingFocusIndex != null) {
                                uiState.sectionJumpTrigger + 1
                            } else {
                                uiState.sectionJumpTrigger
                            }
                        )
                    }
                    extractGradientsForVisibleGames(_uiState.value.focusedIndex)
                }
        }
    }

    private fun GamesViewFocus.settledOn(labels: List<String>): GamesViewFocus = when {
        region != GamesViewRegion.JUMP_LIST -> this
        labels.size < GAMES_VIEW_MIN_JUMP_LABELS -> GamesViewFocus()
        else -> copy(jumpIndex = jumpIndex.coerceIn(0, labels.lastIndex))
    }

    private fun updateCurrentSectionFromFocus() {
        val state = _uiState.value
        val gameIndex = state.focusedIndex
        var offset = 0
        for (item in state.gridItems) {
            if (item is LibraryGridItem.Game && item.gameIndex == gameIndex) {
                val label = findSectionLabelForGridItem(state.gridItems, offset)
                if (label != state.currentSectionLabel) {
                    _uiState.update { it.copy(currentSectionLabel = label) }
                }
                return
            }
            offset++
        }
    }

    private fun findSectionLabelForGridItem(gridItems: List<LibraryGridItem>, gridIndex: Int): String {
        for (i in gridIndex downTo 0) {
            val item = gridItems[i]
            if (item is LibraryGridItem.Header) return item.sidebarLabel
        }
        return ""
    }

    val quickNavigationEnabled: StateFlow<Boolean> get() = quickNavigation.enabled

    fun jumpToAdjacentSection(direction: Int) {
        val state = _uiState.value
        val labels = state.sectionLabels
        if (labels.isEmpty()) return
        val currentIndex = labels.indexOf(state.currentSectionLabel)
        val target = if (currentIndex < 0) 0 else (currentIndex + direction).mod(labels.size)
        jumpToSection(labels[target])
    }

    /**
     * Moves the cursor to the first game of [sectionLabel]. The focus region stays where it is,
     * so a step along the jump list keeps focus on the list.
     */
    fun jumpToSection(sectionLabel: String) {
        resetStickyColumn()
        val state = _uiState.value
        val headerIndex = state.gridItems.indexOfFirst {
            it is LibraryGridItem.Header && it.sidebarLabel == sectionLabel
        }
        val firstGameInSection = if (headerIndex >= 0) {
            state.gridItems.getOrNull(headerIndex + 1) as? LibraryGridItem.Game
        } else {
            null
        }
        val target = firstGameInSection ?: state.gridItems
            .asSequence()
            .withIndex()
            .filter { (_, item) -> item is LibraryGridItem.Game }
            .firstOrNull { (index, _) ->
                findSectionLabelForGridItem(state.gridItems, index) == sectionLabel
            }
            ?.value as? LibraryGridItem.Game
            ?: return

        _uiState.update {
            it.copy(
                focusedIndex = target.gameIndex,
                currentSectionLabel = sectionLabel,
                isTouchMode = false,
                sectionJumpTrigger = it.sectionJumpTrigger + 1
            )
        }
        extractGradientsForVisibleGames(target.gameIndex)
    }

    fun tapJumpLabel(sectionLabel: String) {
        jumpToSection(sectionLabel)
        gamesNavigator.focusGames()
    }

    fun gameIndexToGridIndex(gameIndex: Int): Int {
        val gridItems = _uiState.value.gridItems
        for ((gridIdx, item) in gridItems.withIndex()) {
            if (item is LibraryGridItem.Game && item.gameIndex == gameIndex) return gridIdx
        }
        return 0
    }

    fun nextPlatform() {
        val state = _uiState.value
        if (state.platforms.isEmpty()) return

        val nextIndex = when {
            state.currentPlatformIndex < 0 -> 0
            state.currentPlatformIndex >= state.platforms.size - 1 -> -1
            else -> state.currentPlatformIndex + 1
        }
        showSet(nextIndex)
    }

    fun previousPlatform() {
        val state = _uiState.value
        if (state.platforms.isEmpty()) return

        val prevIndex = when {
            state.currentPlatformIndex < 0 -> state.platforms.size - 1
            state.currentPlatformIndex == 0 -> -1
            else -> state.currentPlatformIndex - 1
        }
        showSet(prevIndex)
    }

    private fun showSet(platformIndex: Int) {
        resetStickyColumn()
        _uiState.update {
            it.copy(
                currentPlatformIndex = platformIndex,
                focusedIndex = 0,
                gamesFocus = it.gamesFocus.takeIf { focus -> focus.region == GamesViewRegion.SWITCHER }
                    ?: GamesViewFocus()
            )
        }
        loadGames()
    }

    fun openSetSwitcher() {
        if (_uiState.value.platforms.isEmpty()) return
        _uiState.update {
            it.copy(showSetSwitcher = true, setSwitcherFocusIndex = it.currentPlatformIndex + 1)
        }
        soundManager.play(SoundType.OPEN_MODAL)
    }

    fun closeSetSwitcher() {
        if (!_uiState.value.showSetSwitcher) return
        _uiState.update { it.copy(showSetSwitcher = false) }
        soundManager.play(SoundType.CLOSE_MODAL)
    }

    fun moveSetSwitcherFocus(delta: Int) {
        _uiState.update { state ->
            state.copy(setSwitcherFocusIndex = (state.setSwitcherFocusIndex + delta).mod(state.platforms.size + 1))
        }
    }

    /**
     * Shows the set at [switcherIndex] of the switcher list, where 0 is All Games and the
     * platforms follow in order.
     */
    fun selectSet(switcherIndex: Int) {
        val state = _uiState.value
        if (switcherIndex !in 0..state.platforms.size) return
        _uiState.update { it.copy(showSetSwitcher = false) }
        if (switcherIndex - 1 != state.currentPlatformIndex) showSet(switcherIndex - 1)
    }

    fun openViewSettings() {
        viewSettings.open()
        soundManager.play(SoundType.OPEN_MODAL)
    }

    fun closeViewSettings() {
        if (!viewSettings.isOpen) return
        viewSettings.close()
        soundManager.play(SoundType.CLOSE_MODAL)
    }

    fun applyViewSettings(settings: GamesViewSettings) {
        val current = _uiState.value.viewSettings
        viewModelScope.launch {
            if (settings.layout != current.layout) {
                displayPreferencesRepository.setLibraryLayout(if (settings.isList) LibraryLayout.LIST else LibraryLayout.GRID)
            }
            if (settings.density != current.density) {
                displayPreferencesRepository.setGridDensity(settings.density.toGridDensity())
            }
            if (settings.showTitles != current.showTitles) {
                displayPreferencesRepository.setLibraryShowTitles(settings.showTitles)
            }
            if (settings.showPane != current.showPane) {
                displayPreferencesRepository.setLibraryDetailsPane(settings.showPane)
            }
        }
    }

    fun syncCurrentPlatform() {
        val platform = _uiState.value.currentPlatform ?: return
        platformSyncQueue.enqueuePlatform(platform.id, platform.name) {
            viewModelScope.launch { loadGames() }
        }
    }

    private fun platformIndexOf(platformId: Long): Int =
        cachedPlatformSystems.indexOfFirst { platformId in it.memberIds }

    private fun openOnPlatform(platformId: Long) {
        val index = platformIndexOf(platformId)
        if (index < 0) {
            pendingInitialPlatformId = platformId
            return
        }
        _uiState.update { it.copy(currentPlatformIndex = index, canReturnToPlatformGrid = true) }
    }

    fun setInitialPlatform(platformId: Long) {
        explicitDestinationRequested = true
        _uiState.update { it.copy(view = LibraryView.GAMES, canReturnToPlatformGrid = false) }
        val state = _uiState.value
        if (state.platforms.isEmpty()) {
            pendingInitialPlatformId = platformId
            return
        }
        val index = platformIndexOf(platformId)
        if (index >= 0 && index != state.currentPlatformIndex) {
            _uiState.update { it.copy(currentPlatformIndex = index) }
            loadGames()
        }
    }

    /**
     * Opens the library on a home tile's stored filters. Waits for the platform list when it has
     * not loaded yet, and leaves the set on All Games: the filter carries the narrowing.
     */
    fun setInitialTileFilters(filters: LibraryLinkFilters) {
        explicitDestinationRequested = true
        explicitTileFiltersRequested = true
        explicitSourceRequested = true
        _uiState.update { it.copy(view = LibraryView.GAMES, canReturnToPlatformGrid = false) }
        if (!applyTileFilters(filters)) {
            pendingInitialTileFilters = filters
            return
        }
        loadGames()
    }

    private fun applyTileFilters(filters: LibraryLinkFilters): Boolean {
        if (filters.platformIds.isNotEmpty() && cachedPlatformDisplayNames.isEmpty()) return false
        val platforms = filters.platformIds
            .mapNotNull { id -> cachedPlatformSystems.firstOrNull { id in it.memberIds }?.toPlatformRef() }
            .toSet()
        _uiState.update {
            it.copy(
                activeFilters = it.activeFilters.copy(
                    source = filters.source,
                    platforms = platforms,
                    genres = filters.genres,
                    regions = emptySet(),
                    series = filters.series,
                    players = filters.players,
                    sort = filters.sort
                )
            )
        }
        return true
    }

    fun setInitialSourceFilter(source: SourceFilter) {
        explicitSourceRequested = true
        explicitDestinationRequested = true
        _uiState.update { it.copy(view = LibraryView.GAMES, canReturnToPlatformGrid = false) }
        val state = _uiState.value
        if (state.platforms.isEmpty()) {
            pendingInitialSourceFilter = source
            return
        }
        if (state.activeFilters.source != source) {
            _uiState.update { it.copy(activeFilters = it.activeFilters.copy(source = source)) }
            loadGames()
        }
    }

    /**
     * Moves the cursor on the platform landing, wrapping top to bottom. Left from the first
     * column reports no move, which the app reads as "open the drawer".
     */
    fun movePlatformGridFocus(direction: FocusMove): Boolean {
        val state = _uiState.value
        val total = state.platformCells.size
        if (total == 0) return false

        val cols = state.platformGridColumns
        val current = state.platformGridFocusedIndex
        val column = current % cols

        val target = when (direction) {
            FocusMove.LEFT -> if (column > 0) current - 1 else return false
            FocusMove.RIGHT -> if (column < cols - 1 && current + 1 < total) current + 1 else current
            FocusMove.UP, FocusMove.DOWN -> {
                val rows = (total + cols - 1) / cols
                val delta = if (direction == FocusMove.DOWN) 1 else -1
                val nextRow = (current / cols + delta).mod(rows)
                (nextRow * cols + column).coerceAtMost(total - 1)
            }
        }

        if (target == current) return true
        _uiState.update { it.copy(platformGridFocusedIndex = target) }
        return true
    }

    fun liftPlatformCell(): Boolean {
        var lifted = false
        _uiState.update { state ->
            if (state.isReorderingPlatforms || state.focusedPlatformCell == null) return@update state
            val first = state.platformCells.indexOfFirst { it.isPlatform }
            val platformCells = state.platformCells.filter { it.isPlatform }
            val reorder = ListReorder.lift(platformCells, state.platformGridFocusedIndex - first)
                ?: return@update state
            lifted = true
            state.copy(platformReorder = reorder)
        }
        return lifted
    }

    fun liftPlatformCellAt(cellIndex: Int): Boolean {
        val state = _uiState.value
        if (state.isReorderingPlatforms || state.platformCells.getOrNull(cellIndex)?.isPlatform != true) return false
        _uiState.update { it.copy(platformGridFocusedIndex = cellIndex) }
        return liftPlatformCell()
    }

    fun moveHeldPlatformCell(direction: FocusMove): Boolean {
        val state = _uiState.value
        val cols = state.platformGridColumns
        val delta = when (direction) {
            FocusMove.LEFT -> -1
            FocusMove.RIGHT -> 1
            FocusMove.UP -> -cols
            FocusMove.DOWN -> cols
        }
        return placeHeldPlatformCell(state.platformGridFocusedIndex + delta)
    }

    fun placeHeldPlatformCell(cellIndex: Int): Boolean {
        var moved = false
        _uiState.update { state ->
            val reorder = state.platformReorder ?: return@update state
            val first = state.platformCells.indexOfFirst { it.isPlatform }
            val platformCells = state.platformCells.filter { it.isPlatform }
            val step = reorder.moveTo(platformCells, cellIndex - first)
            if (!step.moved) return@update state
            moved = true
            state.withPlatformCells(first, platformCells.size, step.items).copy(
                platformReorder = step.reorder,
                platformGridFocusedIndex = first + step.reorder.heldIndex
            )
        }
        return moved
    }

    fun dropPlatformCell() {
        var committed: List<LibraryCellUi>? = null
        _uiState.update { state ->
            val reorder = state.platformReorder ?: return@update state
            committed = reorder.changedOrder(state.platformCells.filter { it.isPlatform })
            state.copy(platformReorder = null)
        }
        val platformIds = committed?.mapNotNull { (it.target as? LibraryCellTarget.Platform)?.platformId }
        viewModelScope.launch {
            if (platformIds == null || !reorderPlatforms(platformIds)) refreshPlatformCells()
        }
    }

    fun cancelPlatformCellLift() {
        _uiState.update { state ->
            val reorder = state.platformReorder ?: return@update state
            val first = state.platformCells.indexOfFirst { it.isPlatform }
            state.withPlatformCells(first, reorder.backup.size, reorder.backup).copy(
                platformReorder = null,
                platformGridFocusedIndex = first + reorder.originIndex
            )
        }
        viewModelScope.launch { refreshPlatformCells() }
    }

    private fun LibraryUiState.withPlatformCells(
        first: Int,
        count: Int,
        replacement: List<LibraryCellUi>
    ): LibraryUiState = copy(
        platformCells = platformCells.take(first) + replacement + platformCells.drop(first + count)
    )

    /**
     * Opens what the landing cell under [index] stands for. A platform or All Games swaps this
     * screen to its games; a media library leaves for its own screen with the cursor parked on
     * the cell.
     */
    fun openLandingCell(index: Int, onMediaLibrarySelect: (String) -> Unit) {
        val state = _uiState.value
        val cell = state.platformCells.getOrNull(index) ?: return

        val target = cell.target
        if (target is LibraryCellTarget.Media) {
            _uiState.update { it.copy(platformGridFocusedIndex = index) }
            onMediaLibrarySelect(target.libraryId)
            return
        }

        val platformIndex = (target as? LibraryCellTarget.Platform)
            ?.let { platform -> state.platforms.indexOfFirst { it.id == platform.platformId } }
            ?.takeIf { it >= 0 }
            ?: -1

        resetStickyColumn()
        _uiState.update {
            it.copy(
                view = LibraryView.GAMES,
                canReturnToPlatformGrid = true,
                platformGridFocusedIndex = index,
                currentPlatformIndex = platformIndex,
                focusedIndex = 0,
                gamesFocus = GamesViewFocus()
            )
        }
        loadGames()
    }

    fun returnToPlatformGrid() {
        _uiState.update { it.copy(view = LibraryView.PLATFORM_GRID, gamesFocus = GamesViewFocus()) }
        viewModelScope.launch { refreshPlatformCells() }
    }

    private val gridNav = GridFocusNavigator()

    fun resetStickyColumn() { gridNav.resetStickyColumn() }

    @Volatile private var masonryCells: List<GamesViewCellBounds> = emptyList()

    fun setMasonryCells(cells: List<GamesViewCellBounds>) { masonryCells = cells }

    fun updateGridColumns(columns: Int) {
        if (_uiState.value.gridColumns != columns) _uiState.update { it.copy(gridColumns = columns) }
    }

    fun updateLandingColumns(columns: Int) {
        if (_uiState.value.landingColumns != columns) _uiState.update { it.copy(landingColumns = columns) }
    }

    fun moveFocus(direction: FocusMove): Boolean {
        val state = _uiState.value
        if (state.games.isEmpty()) return false

        val gridDirection = when (direction) {
            FocusMove.UP -> GridDirection.UP
            FocusMove.DOWN -> GridDirection.DOWN
            FocusMove.LEFT -> GridDirection.LEFT
            FocusMove.RIGHT -> GridDirection.RIGHT
        }
        val newIndex = if (masonryCells.isNotEmpty() && !state.isListLayout) {
            navigateMasonry(gridDirection, state.focusedIndex, state.columnsCount, state.games.size)
        } else {
            val rows = GridFocusNavigator.buildGridRows(
                state.gridItems, state.columnsCount,
                isHeader = { it is LibraryGridItem.Header },
                gameIndex = { (it as LibraryGridItem.Game).gameIndex }
            )
            gridNav.navigate(gridDirection, state.focusedIndex, rows)
        } ?: return false

        _uiState.update { it.copy(focusedIndex = newIndex, isTouchMode = false) }
        updateCurrentSectionFromFocus()
        extractGradientsForVisibleGames(newIndex)
        return true
    }

    private fun navigateMasonry(
        direction: GridDirection,
        currentIndex: Int,
        columns: Int,
        gamesCount: Int
    ): Int? = com.nendo.argosy.ui.gamesview.gamesViewMasonryMove(
        cells = masonryCells,
        currentIndex = currentIndex,
        direction = when (direction) {
            GridDirection.UP -> GamesViewDirection.UP
            GridDirection.DOWN -> GamesViewDirection.DOWN
            GridDirection.LEFT -> GamesViewDirection.LEFT
            GridDirection.RIGHT -> GamesViewDirection.RIGHT
        },
        columns = columns,
        gamesCount = gamesCount
    )

    fun toggleFilterMenu() {
        val wasShowing = _uiState.value.showFilterMenu
        _uiState.update { state ->
            val newShowFilter = !state.showFilterMenu
            val panel = if (newShowFilter) state.filterPanel.opened() else state.filterPanel
            state.copy(
                showFilterMenu = newShowFilter,
                filterCategoryIndex = panel.categoryIndex,
                filterOptionIndex = panel.optionIndex,
                filterInOptions = panel.inOptions,
                filterOnClearAll = panel.onClearAll
            )
        }
        soundManager.play(if (wasShowing) SoundType.CLOSE_MODAL else SoundType.OPEN_MODAL)
    }

    fun closeFilterMenu() {
        if (!_uiState.value.showFilterMenu) return
        rememberSearchQuery()
        toggleFilterMenu()
    }

    private fun rememberSearchQuery() {
        val state = _uiState.value
        if (state.currentFilterCategory == FilterCategory.SEARCH && state.activeFilters.searchQuery.isNotEmpty()) {
            applySearchQuery(state.activeFilters.searchQuery)
        }
    }

    private fun applyFilterPanel(panel: FilterPanelState) {
        _uiState.update {
            it.copy(
                filterCategoryIndex = panel.categoryIndex,
                filterOptionIndex = panel.optionIndex,
                filterInOptions = panel.inOptions,
                filterOnClearAll = panel.onClearAll
            )
        }
    }

    /**
     * Routes one press to the open filter drawer. False when the press moved nothing.
     */
    fun pressFilterPanel(press: FilterPanelPress): Boolean {
        val panel = _uiState.value.filterPanel
        return when (val outcome = panel.pressed(press)) {
            is FilterPanelOutcome.Moved -> {
                if (panel.inOptions && !outcome.panel.inOptions) rememberSearchQuery()
                applyFilterPanel(outcome.panel)
                outcome.panel != panel
            }
            FilterPanelOutcome.Confirm -> {
                confirmFilterSelection()
                true
            }
            FilterPanelOutcome.ClearAll -> {
                clearAllFilters()
                true
            }
            FilterPanelOutcome.Close -> {
                closeFilterMenu()
                true
            }
        }
    }

    fun setFilterCategory(category: FilterCategory) =
        applyFilterPanel(_uiState.value.filterPanel.withCategory(category).copy(inOptions = false))

    fun selectFilterOption(stopIndex: Int) {
        applyFilterPanel(_uiState.value.filterPanel.copy(optionIndex = stopIndex, inOptions = true))
        confirmFilterSelection()
    }

    fun openFilterSearchKeyboard() {
        _uiState.update { it.copy(filterOptionIndex = 0, filterInOptions = true) }
        viewModelScope.launch { _events.emit(LibraryEvent.OpenSearchKeyboard) }
    }

    fun confirmFilterSelection() {
        val panel = _uiState.value.filterPanel
        if (panel.isFilterSearchFieldFocused) {
            openFilterSearchKeyboard()
            return
        }
        val newFilters = panel.confirmedFilters() ?: return
        _uiState.update { it.copy(activeFilters = newFilters) }
        loadGames()
    }

    fun clearCurrentCategoryFilters() {
        val newFilters = _uiState.value.filterPanel.clearedCategoryFilters()
        _uiState.update { it.copy(activeFilters = newFilters) }
        loadGames()
    }

    fun clearAllFilters() {
        _uiState.update { it.copy(activeFilters = ActiveFilters(), filterOnClearAll = false) }
        loadGames()
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(activeFilters = it.activeFilters.copy(searchQuery = query)) }
        loadGames()
    }

    fun applySearchQuery(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            appPreferencesRepository.addLibraryRecentSearch(query)
        }
        _uiState.update { it.copy(activeFilters = it.activeFilters.copy(searchQuery = query)) }
        loadGames()
    }

    fun addGameToHomeGrid(gameId: Long) {
        viewModelScope.launch {
            val config = displayPreferencesRepository.preferences.first().homeLayout.customGrid
            homeTileRepository.append(
                ownerUserId = syncPreferencesRepository.getRommUserId(),
                target = com.nendo.argosy.domain.model.HomeTileTargetRef.Game(gameId),
                layout = customGridShapeStore.layoutFor(config)
            )
            notificationManager.showSuccess(
                NotificationText.Res(R.string.library_notice_added_to_home_grid)
            )
        }
    }

    fun closeQuickMenu() {
        if (!_uiState.value.showQuickMenu) return
        quickMenuOpenJob?.cancel()
        gameOptions.close()
        _uiState.update { it.copy(showQuickMenu = false) }
        soundManager.play(SoundType.CLOSE_MODAL)
    }

    fun toggleQuickMenu() {
        if (_uiState.value.showQuickMenu) {
            closeQuickMenu()
            return
        }
        if (quickMenuOpenJob?.isActive == true) return
        val focused = _uiState.value.focusedGame ?: return
        val gameId = focused.id
        val confirmAction = gameButtonAction(GamePress.CONFIRM)
        val stream = focused
            .takeIf { it.isRommGame && !it.isDownloaded && !it.needsInstall }
            ?.let { game ->
                val partial = downloadIndicators.value[game.id]?.isShown == true
                streamLauncher.offerFor(game.id, game.platformSlug, isOnDevice = partial)
            }
        quickMenuOpenJob = viewModelScope.launch {
            val hasChoice = siblingChoice.hasChoice(gameId)
            val running = runningGameMenu.markFor(gameId)
            val moveTargets = runningGameMenu.moveTargets(running)
            if (_uiState.value.focusedGame?.id != gameId) return@launch
            val opened = _uiState.updateAndGet {
                it.copy(
                    showQuickMenu = true,
                    quickMenuHasSiblingGroup = hasChoice,
                    quickMenuRunning = running,
                    quickMenuMoveTargets = moveTargets,
                    quickMenuStream = stream,
                    quickMenuScreens = com.nendo.argosy.ui.screens.common.playableScreens(),
                    quickMenuConfirmAction = confirmAction,
                    quickMenuDownloadPaused = downloadIndicators.value[gameId]?.isPaused == true
                )
            }
            val context = libraryGameOptionsContext(opened, focused, serverState.value)
            gameOptions.open(gameOptionsOpeningFocus(buildGameOptions(context), context))
            soundManager.play(SoundType.OPEN_MODAL)
        }
    }

    fun gameButtonAction(press: GamePress): GameButtonAction =
        gamePressAction(preferencesRepository.gameButtons, GameButtonView.LIBRARY, press)

    fun armsGameHold(event: com.nendo.argosy.ui.input.GamepadEvent): Boolean =
        com.nendo.argosy.ui.input.armsFaceHold(preferencesRepository.gameButtons, GameButtonView.LIBRARY, event)

    /**
     * Runs what [press] does to the focused game, read from the player's game buttons.
     */
    fun pressGame(press: GamePress, onGameSelect: (Long) -> Unit): InputResult {
        val game = _uiState.value.focusedGame ?: return InputResult.handled(SoundType.BOUNDARY)
        return when (gameButtonAction(press)) {
            GameButtonAction.PLAY -> InputResult.HANDLED.also { startGame(game) }
            GameButtonAction.DETAILS -> InputResult.HANDLED.also { openDetails(game.id, onGameSelect) }
            GameButtonAction.OPTIONS -> InputResult.HANDLED.also { toggleQuickMenu() }
            GameButtonAction.FAVORITE -> InputResult.HANDLED.also { toggleFavorite(game.id) }
            GameButtonAction.ADD_TO_COLLECTION ->
                InputResult.handled(SoundType.OPEN_MODAL).also { showAddToCollectionModal(game.id) }
            GameButtonAction.FILTER -> InputResult.HANDLED.also {
                gamesNavigator.focusGames()
                toggleFilterMenu()
            }
            GameButtonAction.VIEW_SETTINGS -> InputResult.handled(SoundType.OPEN_MODAL).also { openViewSettings() }
            GameButtonAction.NOTHING -> InputResult.handled(SoundType.BOUNDARY)
        }
    }

    private fun startGame(game: LibraryGameUi) {
        val activation = gameActivation(
            needsInstall = game.needsInstall,
            isDownloaded = game.isDownloaded,
            isSteamGame = game.source == GameSource.STEAM,
            indicator = downloadIndicators.value[game.id] ?: GameDownloadIndicator.NONE
        )
        when (activation) {
            HomeGameActivation.INSTALL -> installApk(game.id)
            HomeGameActivation.LAUNCH -> launchGame(game.id)
            HomeGameActivation.RESUME_DOWNLOAD -> gameActions.resumeDownload(game.id)
            HomeGameActivation.IN_PROGRESS -> Unit
            HomeGameActivation.STEAM_LINK_LAUNCHER -> linkSteamLauncher(game.id)
            HomeGameActivation.STREAM -> streamLauncher.open(game.id)
            HomeGameActivation.DOWNLOAD_EXACT, HomeGameActivation.DOWNLOAD_WITH_CHOICE -> downloadGame(game.id)
        }
    }

    private fun openDetails(gameId: Long, onGameSelect: (Long) -> Unit) {
        gameNavigationContext.setContext(_uiState.value.games.map { it.id })
        onGameSelect(gameId)
    }

    fun requestCloseRunningGame() {
        val state = _uiState.value
        runningGameMenu.requestClose(state.quickMenuRunning, state.focusedGame?.title)
    }

    fun moveRunningGame(target: com.nendo.argosy.ui.screens.running.RunningMoveTarget) {
        val state = _uiState.value
        val running = state.quickMenuRunning ?: return
        val title = state.focusedGame?.title ?: return
        runningGameMenu.moveTo(viewModelScope, running, target, title)
    }

    fun runGameOption(row: GameOptionRow, onGameSelect: (Long) -> Unit): InputResult {
        val state = _uiState.value
        val game = state.focusedGame ?: return InputResult.HANDLED
        if (!row.isEnabled) return InputResult.handled(SoundType.SILENT)
        when (row.id) {
            GameOptionId.MOVE_TO_DISPLAY -> {
                state.quickMenuMoveTargets.getOrNull(row.slot)?.let { moveRunningGame(it) }
                closeQuickMenu()
            }
            GameOptionId.RESUME, GameOptionId.PLAY, GameOptionId.DOWNLOAD -> {
                startGame(game)
                closeQuickMenu()
            }
            GameOptionId.STREAM -> {
                closeQuickMenu()
                streamLauncher.open(game.id)
            }
            GameOptionId.PLAY_ON_DISPLAY -> {
                state.quickMenuScreens.getOrNull(row.slot)?.let { launchGameOnScreen(game.id, it.displayId) }
                closeQuickMenu()
            }
            GameOptionId.FAVORITE -> {
                val sound = if (game.isFavorite) SoundType.UNFAVORITE else SoundType.FAVORITE
                toggleFavorite(game.id)
                return InputResult.handled(sound)
            }
            GameOptionId.DETAILS -> {
                openDetails(game.id, onGameSelect)
                closeQuickMenu()
            }
            GameOptionId.ADD_TO_COLLECTION -> {
                closeQuickMenu()
                showAddToCollectionModal(game.id)
            }
            GameOptionId.ADD_TO_HOME_GRID -> {
                closeQuickMenu()
                addGameToHomeGrid(game.id)
            }
            GameOptionId.ACTIVE_VARIANT -> openActiveVariant(game.id)
            GameOptionId.REFRESH_DATA ->
                if (game.isAndroidApp) refreshAndroidGameData(game.id) else refreshGameData(game.id)
            GameOptionId.RESYNC_PLATFORM -> {
                syncCurrentPlatform()
                closeQuickMenu()
            }
            GameOptionId.DELETE -> {
                if (com.nendo.argosy.ui.gameoptions.deleteUninstallsApp(game.isAndroidApp, game.isDownloaded, game.needsInstall)) {
                    uninstallAndroidApp(game.id)
                } else {
                    deleteLocalFile(game.id)
                }
                closeQuickMenu()
            }
            GameOptionId.REMOVE_ORIGINAL -> {
                removeOriginal(game.id)
                closeQuickMenu()
            }
            GameOptionId.REMOVE_FROM_LIBRARY -> {
                closeQuickMenu()
                removeFromLibrary(game.id)
            }
            GameOptionId.HIDE -> {
                hideGame(game.id)
                closeQuickMenu()
            }
            GameOptionId.SHOW -> {
                unhideGame(game.id)
                closeQuickMenu()
            }
            GameOptionId.CLOSE_GAME -> {
                requestCloseRunningGame()
                closeQuickMenu()
            }
            GameOptionId.FILTER -> {
                closeQuickMenu()
                toggleFilterMenu()
            }
            GameOptionId.LIBRARY_SETTINGS -> {
                closeQuickMenu()
                openViewSettings()
            }
            else -> Unit
        }
        return InputResult.HANDLED
    }

    fun removeFromLibrary(gameId: Long) {
        viewModelScope.launch {
            if (gameActions.removeFromLibrary(gameId)) {
                notificationManager.showSuccess(
                    NotificationText.Res(R.string.library_notice_removed_from_library)
                )
                loadGames()
            } else {
                notificationManager.showError(
                    NotificationText.Res(R.string.library_notice_remove_failed)
                )
            }
        }
    }

    fun openActiveVariant(gameId: Long) {
        closeQuickMenu()
        siblingChoice.openActiveVariant(viewModelScope, gameId) { shownGameId ->
            followSiblingPick(gameId, shownGameId)
        }
    }

    fun moveSiblingChoiceFocus(delta: Int) = siblingChoice.moveFocus(delta)

    fun setSiblingChoiceFocus(index: Int) = siblingChoice.setFocus(index)

    fun confirmSiblingChoice() = siblingChoice.confirm(viewModelScope)

    fun dismissSiblingChoice() = siblingChoice.dismiss()

    fun hideGame(gameId: Long) {
        gameConfirm.requestHide(gameId) {
            viewModelScope.launch { gameActions.hideGame(gameId) }
        }
    }

    fun unhideGame(gameId: Long) {
        viewModelScope.launch {
            gameActions.unhideGame(gameId)
        }
    }

    fun refreshGameData(gameId: Long) {
        viewModelScope.launch {
            when (val result = gameActions.refreshGameData(gameId)) {
                is RomMResult.Success -> {
                    notificationManager.showSuccess(
                        NotificationText.Res(R.string.library_notice_game_data_refreshed)
                    )
                    loadGames()
                }
                is RomMResult.Error -> {
                    notificationManager.showError(NotificationText.Raw(result.message))
                }
            }
            closeQuickMenu()
        }
    }

    fun removeOriginal(gameId: Long) {
        gameConfirm.requestRemoveOriginal(gameId) {
            viewModelScope.launch {
                if (gameActions.removeOriginal(gameId)) loadGames()
            }
        }
    }

    fun deleteLocalFile(gameId: Long) {
        gameConfirm.requestDelete(gameId) { withSoundtrack ->
            viewModelScope.launch {
                val notice = when (gameActions.deleteLocalFile(gameId, withSoundtrack)) {
                    com.nendo.argosy.ui.screens.common.GameDeletion.LEFT_LIBRARY -> R.string.library_notice_game_deleted
                    com.nendo.argosy.ui.screens.common.GameDeletion.FILES_DELETED -> R.string.library_notice_download_deleted
                }
                notificationManager.showSuccess(NotificationText.Res(notice))
            }
        }
    }

    fun refreshAndroidGameData(gameId: Long) {
        viewModelScope.launch {
            when (val result = gameActions.refreshAndroidGameData(gameId)) {
                is RefreshAndroidResult.Success -> {
                    notificationManager.showSuccess(
                        NotificationText.Res(R.string.library_notice_android_data_refreshed)
                    )
                    loadGames()
                }
                is RefreshAndroidResult.Error -> {
                    notificationManager.showError(NotificationText.Raw(result.message))
                }
            }
            closeQuickMenu()
        }
    }

    fun uninstallAndroidApp(gameId: Long) {
        viewModelScope.launch {
            val game = gameRepository.getById(gameId) ?: return@launch
            val packageName = game.packageName ?: return@launch

            val intent = Intent(Intent.ACTION_DELETE).apply {
                data = Uri.parse("package:$packageName")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            _events.emit(LibraryEvent.LaunchIntent(intent))
        }
    }

    fun launchGame(gameId: Long, channelName: String? = null, displayId: Int? = null) {
        gameLaunchDelegate.launchGame(
            scope = viewModelScope,
            gameId = gameId,
            channelName = channelName,
            start = GameStart(gameId, overrideDisplayId = displayId, onFailure = {
                notificationManager.showError(NotificationText.Res(R.string.notif_gamelaunch_launch_failed))
            })
        )
    }

    private fun launchGameOnScreen(gameId: Long, displayId: Int) {
        viewModelScope.launch { gameLaunchDelegate.rememberScreen(gameId, displayId) }
        launchGame(gameId, displayId = displayId)
    }

    fun downloadGame(gameId: Long) {
        siblingChoice.requestDownload(viewModelScope, gameId) { chosenGameId ->
            followSiblingPick(gameId, chosenGameId)
            queueDownload(chosenGameId)
        }
    }

    private fun queueDownload(gameId: Long) {
        viewModelScope.launch {
            when (val result = gameActions.queueDownload(gameId)) {
                is DownloadResult.Queued -> { }
                is DownloadResult.AlreadyDownloaded -> {
                    notificationManager.showSuccess(
                        NotificationText.Res(R.string.library_notice_already_downloaded)
                    )
                }
                is DownloadResult.MultiDiscQueued -> {
                    notificationManager.showSuccess(
                        NotificationText.Plural(
                            R.plurals.library_notice_downloading_discs,
                            result.discCount,
                            listOf(result.discCount)
                        )
                    )
                }
                is DownloadResult.Error -> notificationManager.showError(result.reason.toNotificationText())
                is DownloadResult.ExtractionFailed -> {
                    notificationManager.showError(
                        NotificationText.Res(R.string.library_notice_extraction_failed)
                    )
                }
            }
        }
    }

    fun linkSteamLauncher(gameId: Long) {
        steamLauncherLinkController.requestLink(gameId)
    }

    fun installApk(gameId: Long) {
        viewModelScope.launch {
            val success = apkInstallManager.installApkForGame(gameId)
            if (!success) {
                notificationManager.showError(
                    NotificationText.Res(R.string.library_notice_apk_install_failed)
                )
            }
        }
    }

    fun toggleFavorite(gameId: Long) {
        viewModelScope.launch {
            gameActions.toggleFavorite(gameId)
            loadGames()
        }
    }

    fun showAddToCollectionModal(gameId: Long) {
        collectionModalDelegate.show(viewModelScope, gameId)
    }

    fun dismissAddToCollectionModal() {
        collectionModalDelegate.dismiss()
    }

    fun moveCollectionFocusUp() {
        collectionModalDelegate.moveFocusUp()
    }

    fun moveCollectionFocusDown() {
        collectionModalDelegate.moveFocusDown()
    }

    fun confirmCollectionSelection() {
        collectionModalDelegate.confirmSelection(viewModelScope)
    }

    fun toggleGameInCollection(collectionId: Long) {
        collectionModalDelegate.toggleCollection(viewModelScope, collectionId)
    }

    fun showCreateCollectionFromModal() {
        collectionModalDelegate.showCreateDialog()
    }

    fun hideCreateCollectionDialog() {
        collectionModalDelegate.hideCreateDialog()
    }

    fun createCollectionFromModal(name: String) {
        collectionModalDelegate.createAndAdd(viewModelScope, name)
    }

    private suspend fun GameListItem.toUi(platformDisplayNames: Map<Long, String> = emptyMap()): LibraryGameUi =
        toLibraryGameUi(
            downloadStatus = downloadFileStatusRepository,
            art = imageCacheManager.artFor(id),
            platformDisplayName = platformDisplayNames[platformId],
            gradientColors = gradientExtractionDelegate.getGradient(id)
        )

    fun enterTouchMode() {
        _uiState.update { it.copy(isTouchMode = true, hasSelectedGame = false, gamesFocus = GamesViewFocus()) }
    }

    fun exitTouchMode() {
        _uiState.update { it.copy(isTouchMode = false) }
    }

    fun handleItemTap(index: Int, onGameSelect: (Long) -> Unit) {
        val state = _uiState.value
        if (index < 0 || index >= state.games.size) return

        if (!state.hasSelectedGame || index != state.focusedIndex) {
            resetStickyColumn()
            _uiState.update {
                it.copy(
                    focusedIndex = index,
                    hasSelectedGame = true,
                    isTouchMode = true,
                    gamesFocus = GamesViewFocus()
                )
            }
            soundManager.play(SoundType.NAVIGATE)
            return
        }

        pressGame(GamePress.TOUCH_TAP, onGameSelect)
    }

    fun handleItemLongPress(index: Int) {
        val state = _uiState.value
        if (index < 0 || index >= state.games.size) return

        if (index != state.focusedIndex) {
            resetStickyColumn()
            _uiState.update { it.copy(focusedIndex = index, hasSelectedGame = true, isTouchMode = true) }
        }
        gamesNavigator.focusGames()
        toggleQuickMenu()
    }

    fun createInputHandler(
        isDefaultView: Boolean,
        onGameSelect: (Long) -> Unit,
        onMediaLibrarySelect: (String) -> Unit,
        onNavigateToDefault: () -> Unit,
        onDrawerToggle: () -> Unit
    ): InputHandler = LibraryInputHandler(
        viewModel = this,
        isDefaultView = isDefaultView,
        onGameSelect = onGameSelect,
        onMediaLibrarySelect = onMediaLibrarySelect,
        onNavigateToDefault = onNavigateToDefault,
        onDrawerToggle = onDrawerToggle
    )
}

private fun GamesViewDirection.toFocusMove(): FocusMove = when (this) {
    GamesViewDirection.UP -> FocusMove.UP
    GamesViewDirection.DOWN -> FocusMove.DOWN
    GamesViewDirection.LEFT -> FocusMove.LEFT
    GamesViewDirection.RIGHT -> FocusMove.RIGHT
}
