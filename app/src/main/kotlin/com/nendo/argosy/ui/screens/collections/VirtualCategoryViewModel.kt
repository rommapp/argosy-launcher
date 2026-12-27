package com.nendo.argosy.ui.screens.collections

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.domain.usecase.collection.CategoryType
import com.nendo.argosy.domain.usecase.collection.GetGamesByCategoryUseCase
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.URLDecoder
import javax.inject.Inject

data class DownloadAllProgress(
    val isActive: Boolean = false,
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val isOnCooldown: Boolean = false
)

data class VirtualCategoryUiState(
    val type: String = "",
    val categoryName: String = "",
    val listing: GameSetListing = GameSetListing(),
    val layout: GameSetLayout = GameSetLayout(),
    val filter: GameSetFilterUi = GameSetFilterUi(),
    val gamesFocus: GamesViewFocus = GamesViewFocus(),
    val focusedIndex: Int = 0,
    val scrollTrigger: Int = 0,
    val isPinned: Boolean = false,
    val downloadAllProgress: DownloadAllProgress = DownloadAllProgress(),
    val overlayLetter: String = "",
    val showLetterOverlay: Boolean = false,
    val showOptionsModal: Boolean = false,
    val optionsModalFocusIndex: Int = 0
) {
    val games: List<LibraryGameUi>
        get() = listing.listing.games

    val focusedGame: LibraryGameUi?
        get() = games.getOrNull(focusedIndex)

    val sectionLabels: List<String>
        get() = listing.listing.sectionLabels

    val downloadableGamesCount: Int
        get() = games.count { !it.isDownloaded && it.id in listing.rommGameIds }

    val canDownloadAll: Boolean
        get() = downloadableGamesCount > 0 &&
                !downloadAllProgress.isActive &&
                !downloadAllProgress.isOnCooldown

    val optionRows: List<CollectionOption>
        get() = collectionOptionRows(
            downloadableCount = if (canDownloadAll) downloadableGamesCount else 0,
            pinned = isPinned,
            editable = false
        )
}

private data class CategoryOptionsState(
    val visible: Boolean = false,
    val focusIndex: Int = 0
)

private data class CategoryFocus(
    val index: Int = 0,
    val scrollTrigger: Int = 0
)

private data class CategoryFlags(
    val isPinned: Boolean,
    val downloadProgress: DownloadAllProgress,
    val overlayLetter: String,
    val overlayVisible: Boolean
)

private data class CategoryBrowse(
    val filter: GameSetFilterUi,
    val layout: GameSetLayout,
    val gamesFocus: GamesViewFocus
)

@HiltViewModel
class VirtualCategoryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    getGamesByCategoryUseCase: GetGamesByCategoryUseCase,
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
        "collections.category",
        this,
        showcaseSource,
        viewModelScope
    )

    private val type: String = checkNotNull(savedStateHandle["type"])
    private val category: String = URLDecoder.decode(checkNotNull(savedStateHandle["category"]), "UTF-8")
    private val stickyKey = "cat:$type:$category"

    val browser = browserDependencies.create(viewModelScope, FilterMemoryScope.category(type, category))

    val gameActions = gameActionsDependencies.create(viewModelScope) { uiState.value.focusedGame?.id }

    val downloadIndicators: StateFlow<Map<Long, GameDownloadIndicator>> = downloadIndicatorSource.indicators

    private val _focus = MutableStateFlow(CategoryFocus(index = positions.get(stickyKey)))
    private val _isPinned = MutableStateFlow(false)
    private val _downloadAllProgress = MutableStateFlow(DownloadAllProgress())
    private val _options = MutableStateFlow(CategoryOptionsState())
    private val _overlayLetter = MutableStateFlow("")
    private val _overlayVisible = MutableStateFlow(false)
    private var overlayJob: Job? = null

    companion object {
        private const val DOWNLOAD_ALL_COOLDOWN_MS = 180_000L
    }

    private val categoryType = when (type) {
        "genres" -> CategoryType.GENRE
        "modes" -> CategoryType.GAME_MODE
        "series" -> CategoryType.SERIES
        else -> CategoryType.GENRE
    }

    init {
        loadPinStatus()
    }

    private fun loadPinStatus() {
        viewModelScope.launch {
            _isPinned.value = isPinnedUseCase.isVirtualPinned(categoryType, category)
        }
    }

    private val flags = combine(
        _isPinned,
        _downloadAllProgress,
        _overlayLetter,
        _overlayVisible
    ) { isPinned, progress, letter, visible ->
        CategoryFlags(isPinned, progress, letter, visible)
    }

    private val browse = combine(browser.filter, browser.layout, browser.gamesFocus) { filter, layout, gamesFocus ->
        CategoryBrowse(filter, layout, gamesFocus)
    }

    private val core = combine(
        browser.listing(getGamesByCategoryUseCase(categoryType, category)),
        browse,
        _focus,
        flags,
        _options
    ) { listing, browsing, focus, flags, options ->
        val clamped = focus.index.coerceIn(0, (listing.listing.games.size - 1).coerceAtLeast(0))
        VirtualCategoryUiState(
            type = type,
            categoryName = category,
            listing = listing,
            layout = browsing.layout,
            filter = browsing.filter,
            gamesFocus = browsing.gamesFocus,
            focusedIndex = clamped,
            scrollTrigger = focus.scrollTrigger,
            isPinned = flags.isPinned,
            downloadAllProgress = flags.downloadProgress,
            overlayLetter = flags.overlayLetter,
            showLetterOverlay = flags.overlayVisible,
            showOptionsModal = options.visible,
            optionsModalFocusIndex = options.focusIndex
        )
    }

    val uiState: StateFlow<VirtualCategoryUiState> = core.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VirtualCategoryUiState(type = type, categoryName = category)
    )

    val navigator = browser.navigator(
        labels = { uiState.value.sectionLabels },
        currentLabel = { uiState.value.let { it.listing.listing.sectionLabelForGameIndex(it.focusedIndex) } },
        offersAction = { true },
        move = ::moveFocus,
        jump = ::jumpToSection
    )

    init {
        viewModelScope.launch {
            uiState
                .map { state ->
                    state.focusedGame?.let { com.nendo.argosy.ui.common.PresentationTarget.Game(it.id) }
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
        _focus.update { CategoryFocus(index, if (jump) it.scrollTrigger + 1 else it.scrollTrigger) }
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
        if (state.downloadAllProgress.isActive || state.showOptionsModal) return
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

    private fun togglePin() {
        viewModelScope.launch {
            val isPinned = _isPinned.value
            if (isPinned) {
                unpinCollectionUseCase.unpinVirtual(categoryType, category)
            } else {
                pinCollectionUseCase.pinVirtual(categoryType, category)
            }
            _isPinned.value = !isPinned
        }
    }

    private val _downloadAllConfirmVisible = MutableStateFlow(false)
    val downloadAllConfirmVisible: StateFlow<Boolean> = _downloadAllConfirmVisible

    private fun requestDownloadAll() {
        if (uiState.value.canDownloadAll) _downloadAllConfirmVisible.value = true
    }

    fun dismissDownloadAllConfirm() {
        _downloadAllConfirmVisible.value = false
    }

    fun confirmDownloadAll() {
        _downloadAllConfirmVisible.value = false
        showDownloadAllModal()
    }

    private fun showDownloadAllModal() {
        val state = uiState.value
        if (!state.canDownloadAll) return

        val downloadable = state.games.filter { !it.isDownloaded && it.id in state.listing.rommGameIds }
        if (downloadable.isEmpty()) return

        _downloadAllProgress.value = DownloadAllProgress(
            isActive = true,
            currentIndex = 0,
            totalCount = downloadable.size,
            isOnCooldown = false
        )

        viewModelScope.launch {
            var queued = 0
            for ((index, game) in downloadable.withIndex()) {
                _downloadAllProgress.update { it.copy(currentIndex = index + 1) }
                downloadGameUseCase(game.id)
                queued++
                delay(50)
            }

            _downloadAllProgress.update { it.copy(isActive = false, isOnCooldown = true) }

            notificationManager.show(
                title = NotificationText.Res(R.string.notif_virtualcategory_downloads_queued_title),
                subtitle = NotificationText.Plural(
                    R.plurals.notif_virtualcategory_downloads_queued_subtitle,
                    queued,
                    listOf(queued)
                ),
                type = NotificationType.INFO,
                duration = NotificationDuration.MEDIUM
            )

            delay(DOWNLOAD_ALL_COOLDOWN_MS)
            _downloadAllProgress.value = DownloadAllProgress()
        }
    }

    fun showOptionsModal() {
        if (uiState.value.downloadAllProgress.isActive) return
        _options.update { it.copy(visible = true, focusIndex = 0) }
    }

    fun hideOptionsModal() {
        _options.update { it.copy(visible = false) }
    }

    private fun moveOptionsFocus(delta: Int) {
        val maxIndex = (uiState.value.optionRows.size - 1).coerceAtLeast(0)
        _options.update { it.copy(focusIndex = (it.focusIndex + delta).coerceIn(0, maxIndex)) }
    }

    fun selectOption(option: CollectionOption) {
        hideOptionsModal()
        when (option) {
            CollectionOption.DOWNLOAD_ALL -> requestDownloadAll()
            CollectionOption.PIN -> togglePin()
            CollectionOption.RENAME, CollectionOption.DELETE -> Unit
        }
    }

    private fun confirmOptionSelection() {
        val state = uiState.value
        state.optionRows.getOrNull(state.optionsModalFocusIndex)?.let(::selectOption)
    }

    private fun openFilter() {
        navigator.focusGames()
        if (!browser.filter.value.showFilterMenu) browser.toggleFilterMenu()
    }

    fun gameHooks(onGameSelect: (Long) -> Unit, onGamePlay: PlayGameRoute, onSearch: () -> Unit) = GameSetGameHooks(
        onGameSelect = onGameSelect,
        onGamePlay = onGamePlay,
        onFilter = ::openFilter,
        onSearch = onSearch
    )

    private val inputScreen = object : GameSetInputScreen {
        override val focusedGameId: Long? get() = uiState.value.focusedGame?.id
        override val isOnGames: Boolean get() = uiState.value.gamesFocus.onGames
        override val isBlocked: Boolean get() = uiState.value.downloadAllProgress.isActive
        override val isOptionsOpen: Boolean get() = uiState.value.showOptionsModal
        override fun moveOptions(delta: Int) = moveOptionsFocus(delta)
        override fun confirmOption() = confirmOptionSelection()
        override fun openSetOptions() = showOptionsModal()
        override fun jumpSection(direction: Int): Boolean = jumpToAdjacentSection(direction)

        override fun dismissTop(): Boolean {
            if (!uiState.value.showOptionsModal) return false
            hideOptionsModal()
            return true
        }
    }

    fun createInputHandler(onBack: () -> Unit, hooks: GameSetGameHooks): InputHandler =
        gameActions.routeInput(browser.routeInput(gameSetInput(inputScreen, navigator, gameActions, hooks, onBack)))
}
