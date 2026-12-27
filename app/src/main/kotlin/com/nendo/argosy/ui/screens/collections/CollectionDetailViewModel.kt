package com.nendo.argosy.ui.screens.collections

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.data.repository.CollectionRepository
import com.nendo.argosy.data.local.entity.CollectionEntity
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.domain.usecase.collection.IsPinnedUseCase
import com.nendo.argosy.domain.usecase.collection.PinCollectionUseCase
import com.nendo.argosy.domain.usecase.collection.UnpinCollectionUseCase
import com.nendo.argosy.domain.usecase.download.DownloadGameUseCase
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationDuration
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.gamesview.GamesViewFocus
import com.nendo.argosy.ui.input.GamePress
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.screens.collections.dialogs.CollectionOption
import com.nendo.argosy.ui.screens.collections.dialogs.collectionOptionRows
import com.nendo.argosy.ui.screens.common.DownloadIndicatorSource
import com.nendo.argosy.ui.screens.common.PlayGameRoute
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.library.FilterMemoryScope
import com.nendo.argosy.ui.screens.library.LibraryGameUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CollectionDetailUiState(
    val collection: CollectionEntity? = null,
    val listing: GameSetListing = GameSetListing(),
    val layout: GameSetLayout = GameSetLayout(),
    val filter: GameSetFilterUi = GameSetFilterUi(),
    val gamesFocus: GamesViewFocus = GamesViewFocus(),
    val focusedIndex: Int = 0,
    val scrollTrigger: Int = 0,
    val showOptionsModal: Boolean = false,
    val optionsModalFocusIndex: Int = 0,
    val showEditDialog: Boolean = false,
    val showDeleteDialog: Boolean = false,
    val showRemoveGameDialog: Boolean = false,
    val gameToRemove: LibraryGameUi? = null,
    val isPinned: Boolean = false,
    val overlayLetter: String = "",
    val showLetterOverlay: Boolean = false
) {
    val games: List<LibraryGameUi>
        get() = listing.listing.games

    val focusedGame: LibraryGameUi?
        get() = games.getOrNull(focusedIndex)

    val sectionLabels: List<String>
        get() = listing.listing.sectionLabels

    val downloadableGamesCount: Int
        get() = games.count { !it.isDownloaded && it.id in listing.rommGameIds }

    val optionRows: List<CollectionOption>
        get() = collectionOptionRows(downloadableCount = downloadableGamesCount, pinned = isPinned)

    val hasDialogOpen: Boolean
        get() = showEditDialog || showDeleteDialog || showRemoveGameDialog
}

@HiltViewModel
class CollectionDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val collectionRepository: CollectionRepository,
    private val romMRepository: RomMRepository,
    private val isPinnedUseCase: IsPinnedUseCase,
    private val pinCollectionUseCase: PinCollectionUseCase,
    private val unpinCollectionUseCase: UnpinCollectionUseCase,
    private val downloadGameUseCase: DownloadGameUseCase,
    private val notificationManager: NotificationManager,
    private val positions: VirtualBrowsePositions,
    browserDependencies: GameSetBrowser.Dependencies,
    gameActionsDependencies: GameSetGameActions.Dependencies,
    downloadIndicatorSource: DownloadIndicatorSource,
    showcaseSource: com.nendo.argosy.ui.common.PresentationShowcaseSource,
    private val focusLeds: com.nendo.argosy.ui.screens.common.FocusLedColors
) : ViewModel() {

    private val presentation = com.nendo.argosy.ui.common.PresentationFocus(
        "collections.detail",
        this,
        showcaseSource,
        viewModelScope
    )

    private val collectionId: Long = checkNotNull(savedStateHandle["collectionId"])
    private val stickyKey = "col:$collectionId"

    val browser = browserDependencies.create(viewModelScope, FilterMemoryScope.collection(collectionId))

    val gameActions = gameActionsDependencies.create(viewModelScope) { uiState.value.focusedGame?.id }

    val downloadIndicators: StateFlow<Map<Long, GameDownloadIndicator>> = downloadIndicatorSource.indicators

    private data class ModalState(
        val focusedIndex: Int = 0,
        val scrollTrigger: Int = 0,
        val showOptionsModal: Boolean = false,
        val optionsModalFocusIndex: Int = 0,
        val showEditDialog: Boolean = false,
        val showDeleteDialog: Boolean = false,
        val showRemoveGameDialog: Boolean = false,
        val gameToRemove: LibraryGameUi? = null,
        val isPinned: Boolean = false
    )

    private val _modalState = MutableStateFlow(ModalState(focusedIndex = positions.get(stickyKey)))
    private val _refreshTrigger = MutableStateFlow(0)
    private val _overlayLetter = MutableStateFlow("")
    private val _overlayVisible = MutableStateFlow(false)
    private var overlayJob: Job? = null

    init {
        loadPinStatus()
    }

    private fun loadPinStatus() {
        viewModelScope.launch {
            val isPinned = isPinnedUseCase.isRegularPinned(collectionId)
            _modalState.update { it.copy(isPinned = isPinned) }
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val visibleGames = _refreshTrigger.flatMapLatest {
        combine(
            collectionRepository.observeCollectionById(collectionId),
            browser.listing(collectionRepository.observeGamesInCollection(collectionId))
        ) { collection, listing -> collection to listing }
    }

    private val core = combine(
        visibleGames,
        _modalState,
        browser.filter,
        browser.layout,
        browser.gamesFocus
    ) { (collection, listing), modalState, filter, layout, gamesFocus ->
        val clamped = modalState.focusedIndex.coerceIn(0, (listing.listing.games.size - 1).coerceAtLeast(0))
        CollectionDetailUiState(
            collection = collection,
            listing = listing,
            layout = layout,
            filter = filter,
            gamesFocus = gamesFocus,
            focusedIndex = clamped,
            scrollTrigger = modalState.scrollTrigger,
            showOptionsModal = modalState.showOptionsModal,
            optionsModalFocusIndex = modalState.optionsModalFocusIndex,
            showEditDialog = modalState.showEditDialog,
            showDeleteDialog = modalState.showDeleteDialog,
            showRemoveGameDialog = modalState.showRemoveGameDialog,
            gameToRemove = modalState.gameToRemove,
            isPinned = modalState.isPinned
        )
    }

    val uiState: StateFlow<CollectionDetailUiState> = combine(
        core,
        _overlayLetter,
        _overlayVisible
    ) { state, letter, visible ->
        state.copy(overlayLetter = letter, showLetterOverlay = visible)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CollectionDetailUiState()
    )

    val navigator = browser.navigator(
        labels = { uiState.value.sectionLabels },
        currentLabel = { uiState.value.let { it.listing.listing.sectionLabelForGameIndex(it.focusedIndex) } },
        offersAction = { uiState.value.collection != null },
        move = ::moveFocus,
        jump = ::jumpToSection
    )

    init {
        viewModelScope.launch {
            uiState
                .map { state ->
                    state.focusedGame?.let { com.nendo.argosy.ui.common.PresentationTarget.Game(it.id) }
                        ?: state.collection?.let { collection ->
                            com.nendo.argosy.ui.common.PresentationTarget.GameSet(
                                "collection:$collectionId",
                                collection.name
                            ) { collectionRepository.getGameIdsInCollection(collectionId) }
                        }
                        ?: com.nendo.argosy.ui.common.PresentationTarget.Nothing
                }
                .distinctUntilChanged()
                .collect { presentation.show(it) }
        }
    }

    fun republishCompanionDetail() = presentation.startDescribing()

    suspend fun followFocusLeds() =
        focusLeds.follow(uiState.map { state -> state.focusedGame?.let { it.id to it.gradientColors } })

    fun clearCompanionDetail() = presentation.stopDescribing()

    private fun setFocus(index: Int, jump: Boolean = false) {
        _modalState.update {
            it.copy(focusedIndex = index, scrollTrigger = if (jump) it.scrollTrigger + 1 else it.scrollTrigger)
        }
        positions.set(stickyKey, index)
    }

    private fun moveFocus(direction: GamesViewDirection): Boolean {
        val state = uiState.value
        val target = browser.moveFocus(
            direction,
            state.focusedIndex,
            state.listing.listing,
            state.layout.columnsCount
        ) ?: return false
        setFocus(target)
        return true
    }

    /**
     * A tap on game [index]: the second tap on the focused game runs the player's tap action.
     */
    fun handleItemTap(index: Int, hooks: GameSetGameHooks) {
        val state = uiState.value
        val game = state.games.getOrNull(index) ?: return
        if (index == state.focusedIndex && state.gamesFocus.onGames) {
            gameActions.press(game.id, GamePress.TOUCH_TAP, hooks)
            return
        }
        browser.resetStickyColumn()
        setFocus(index)
        navigator.focusGames()
        browser.playNavigateSound()
    }

    fun handleGameLongPress(index: Int, hooks: GameSetGameHooks) {
        val state = uiState.value
        if (state.hasDialogOpen || state.showOptionsModal) return
        val game = state.games.getOrNull(index) ?: return
        browser.resetStickyColumn()
        setFocus(index)
        navigator.focusGames()
        gameActions.press(game.id, GamePress.TOUCH_LONG_PRESS, hooks)
    }

    fun jumpToSection(label: String) {
        val target = uiState.value.listing.listing.firstGameIndexOfSection(label) ?: return
        browser.resetStickyColumn()
        setFocus(target, jump = true)
        showLetterOverlay(label)
    }

    private fun jumpToAdjacentSection(direction: Int): Boolean {
        val state = uiState.value
        val labels = state.sectionLabels
        if (labels.isEmpty()) return false
        val current = labels.indexOf(state.listing.listing.sectionLabelForGameIndex(state.focusedIndex))
        val target = if (current < 0) 0 else (current + direction).mod(labels.size)
        jumpToSection(labels[target])
        return true
    }

    private fun showLetterOverlay(label: String) {
        overlayJob?.cancel()
        _overlayLetter.value = label
        _overlayVisible.value = true
        overlayJob = viewModelScope.launch {
            delay(600)
            _overlayVisible.value = false
        }
    }

    fun showOptionsModal() {
        if (uiState.value.collection == null) return
        _modalState.update { it.copy(showOptionsModal = true, optionsModalFocusIndex = 0) }
    }

    fun hideOptionsModal() {
        _modalState.update { it.copy(showOptionsModal = false) }
    }

    private fun moveOptionsFocus(delta: Int) {
        val maxIndex = (uiState.value.optionRows.size - 1).coerceAtLeast(0)
        _modalState.update { it.copy(optionsModalFocusIndex = (it.optionsModalFocusIndex + delta).coerceIn(0, maxIndex)) }
    }

    fun selectOption(option: CollectionOption) {
        hideOptionsModal()
        when (option) {
            CollectionOption.DOWNLOAD_ALL -> downloadAllGames()
            CollectionOption.PIN -> togglePin()
            CollectionOption.RENAME -> showEditDialog()
            CollectionOption.DELETE -> showDeleteDialog()
        }
    }

    private fun confirmOptionSelection() {
        val state = uiState.value
        state.optionRows.getOrNull(state.optionsModalFocusIndex)?.let(::selectOption)
    }

    private fun downloadAllGames() {
        val state = uiState.value
        val downloadable = state.games.filter { !it.isDownloaded && it.id in state.listing.rommGameIds }
        if (downloadable.isEmpty()) return

        viewModelScope.launch {
            var queued = 0
            for (game in downloadable) {
                downloadGameUseCase(game.id)
                queued++
            }
            notificationManager.show(
                title = NotificationText.Res(R.string.notif_collection_downloads_queued_title),
                subtitle = NotificationText.Plural(
                    R.plurals.notif_collection_downloads_queued_subtitle,
                    queued,
                    listOf(queued)
                ),
                type = NotificationType.INFO,
                duration = NotificationDuration.MEDIUM
            )
        }
    }

    private fun showEditDialog() {
        _modalState.update { it.copy(showEditDialog = true) }
    }

    fun hideEditDialog() {
        _modalState.update { it.copy(showEditDialog = false) }
    }

    private fun showDeleteDialog() {
        _modalState.update { it.copy(showDeleteDialog = true) }
    }

    fun hideDeleteDialog() {
        _modalState.update { it.copy(showDeleteDialog = false) }
    }

    private fun requestRemoveGame(gameId: Long) {
        val game = uiState.value.games.firstOrNull { it.id == gameId } ?: return
        _modalState.update { it.copy(gameToRemove = game, showRemoveGameDialog = true) }
    }

    fun hideRemoveGameDialog() {
        _modalState.update { it.copy(showRemoveGameDialog = false, gameToRemove = null) }
    }

    fun confirmRemoveGame() {
        val game = _modalState.value.gameToRemove ?: return
        viewModelScope.launch {
            romMRepository.removeGameFromCollectionWithSync(game.id, collectionId)
            hideRemoveGameDialog()
            _refreshTrigger.value++
        }
    }

    fun updateCollectionName(name: String) {
        viewModelScope.launch {
            romMRepository.updateCollectionWithSync(collectionId, name, null)
            hideEditDialog()
        }
    }

    fun deleteCollection(onDeleted: () -> Unit) {
        viewModelScope.launch {
            romMRepository.deleteCollectionWithSync(collectionId)
            hideDeleteDialog()
            onDeleted()
        }
    }

    private fun togglePin() {
        viewModelScope.launch {
            val isPinned = _modalState.value.isPinned
            if (isPinned) {
                unpinCollectionUseCase.unpinRegular(collectionId)
            } else {
                pinCollectionUseCase.pinRegular(collectionId)
            }
            _modalState.update { it.copy(isPinned = !isPinned) }
        }
    }

    private fun openFilter() {
        navigator.focusGames()
        if (!browser.filter.value.showFilterMenu) browser.toggleFilterMenu()
    }

    fun gameHooks(onGameSelect: (Long) -> Unit, onGamePlay: PlayGameRoute, onSearch: () -> Unit) = GameSetGameHooks(
        onGameSelect = onGameSelect,
        onGamePlay = onGamePlay,
        onFilter = ::openFilter,
        onRemoveFromCollection = ::requestRemoveGame,
        onSearch = onSearch
    )

    private val inputScreen = object : GameSetInputScreen {
        override val focusedGameId: Long? get() = uiState.value.focusedGame?.id
        override val isOnGames: Boolean get() = uiState.value.gamesFocus.onGames
        override val isBlocked: Boolean get() = uiState.value.hasDialogOpen
        override val isOptionsOpen: Boolean get() = uiState.value.showOptionsModal
        override fun moveOptions(delta: Int) = moveOptionsFocus(delta)
        override fun confirmOption() = confirmOptionSelection()
        override fun openSetOptions() = showOptionsModal()
        override fun jumpSection(direction: Int): Boolean = jumpToAdjacentSection(direction)

        override fun dismissTop(): Boolean {
            val state = uiState.value
            when {
                state.showEditDialog -> hideEditDialog()
                state.showDeleteDialog -> hideDeleteDialog()
                state.showRemoveGameDialog -> hideRemoveGameDialog()
                state.showOptionsModal -> hideOptionsModal()
                else -> return false
            }
            return true
        }
    }

    fun createInputHandler(onBack: () -> Unit, hooks: GameSetGameHooks): InputHandler =
        gameActions.routeInput(browser.routeInput(gameSetInput(inputScreen, navigator, gameActions, hooks, onBack)))
}
