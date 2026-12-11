package com.nendo.argosy.ui.screens.collections

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.CollectionCover
import com.nendo.argosy.data.preferences.GameConfirmAction
import com.nendo.argosy.data.preferences.QuickNavigationSource
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.repository.CollectionRepository
import com.nendo.argosy.data.repository.DownloadFileStatusRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.domain.usecase.collection.CategoryWithCount
import com.nendo.argosy.domain.usecase.collection.CollectionWithCount
import com.nendo.argosy.domain.usecase.collection.GetCollectionsUseCase
import com.nendo.argosy.domain.usecase.collection.GetVirtualCollectionCategoriesUseCase
import com.nendo.argosy.domain.usecase.collection.IsPinnedUseCase
import com.nendo.argosy.domain.usecase.collection.PinCollectionUseCase
import com.nendo.argosy.domain.usecase.collection.RefreshAllCollectionsUseCase
import com.nendo.argosy.domain.usecase.collection.UnpinCollectionUseCase
import com.nendo.argosy.ui.common.PresentationFocus
import com.nendo.argosy.ui.common.PresentationShowcaseSource
import com.nendo.argosy.ui.common.PresentationTarget
import com.nendo.argosy.ui.common.needsAndroidInstall
import com.nendo.argosy.ui.common.resolveDownloaded
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.ui.gameoptions.GameOptionsContext
import com.nendo.argosy.ui.gameoptions.GameOptionsController
import com.nendo.argosy.ui.gameoptions.GameOptionsGame
import com.nendo.argosy.ui.gameoptions.GameOptionsHost
import com.nendo.argosy.ui.gameoptions.buildGameOptions
import com.nendo.argosy.ui.gameoptions.gameOptionsOpeningFocus
import com.nendo.argosy.ui.input.GamePress
import com.nendo.argosy.ui.input.GamePressAction
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.gamePressAction
import com.nendo.argosy.ui.input.holdPress
import com.nendo.argosy.ui.screens.collections.dialogs.CollectionOption
import com.nendo.argosy.ui.screens.common.GameActionsDelegate
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext

/**
 * The sections of the Collections screen. [kind] is the category route a section's shelves open
 * under, and null for the player's own collections.
 */
enum class CollectionsTab(@StringRes val labelRes: Int, val kind: VirtualBrowseKind?) {
    YOURS(R.string.collections_tab_yours, null),
    GENRES(R.string.collections_tab_genres, VirtualBrowseKind.GENRES),
    GAME_MODES(R.string.collections_tab_game_modes, VirtualBrowseKind.GAME_MODES),
    SERIES(R.string.collections_tab_series, VirtualBrowseKind.SERIES)
}

/**
 * The game whose Options menu is open over a shelf, with what the menu's rows are built from.
 */
data class ShelfGameMenu(
    val gameId: Long,
    val title: String,
    val game: GameOptionsGame,
    val confirmAction: GameConfirmAction
) {
    val context: GameOptionsContext
        get() = GameOptionsContext(host = GameOptionsHost.QUICK_MENU, game = game, confirmAction = confirmAction)

    val rows: List<GameOptionRow> get() = buildGameOptions(context)
}

data class CollectionsUiState(
    val collections: List<CollectionWithCount> = emptyList(),
    val genres: List<CategoryWithCount> = emptyList(),
    val gameModes: List<CategoryWithCount> = emptyList(),
    val series: List<CategoryWithCount> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val focus: CollectionsFocus = CollectionsFocus(),
    val showCreateDialog: Boolean = false,
    val showDeleteDialog: Boolean = false,
    val editingCollection: CollectionWithCount? = null,
    val pinnedCollectionIds: Set<Long> = emptySet(),
    val showOptionsModal: Boolean = false,
    val optionsFocusedIndex: Int = 0,
    val gameMenu: ShelfGameMenu? = null
) {
    val tabs: List<CollectionsTab>
        get() = CollectionsTab.entries.filter { it != CollectionsTab.SERIES || series.isNotEmpty() }

    val tab: CollectionsTab
        get() = focus.tab.takeIf { it in tabs } ?: CollectionsTab.YOURS

    fun categoriesOf(tab: CollectionsTab): List<CategoryWithCount> = when (tab) {
        CollectionsTab.YOURS -> emptyList()
        CollectionsTab.GENRES -> genres
        CollectionsTab.GAME_MODES -> gameModes
        CollectionsTab.SERIES -> series
    }

    fun countOf(tab: CollectionsTab): Int =
        if (tab == CollectionsTab.YOURS) collections.size else categoriesOf(tab).size

    val rowCount: Int
        get() = if (tab == CollectionsTab.YOURS) collections.size + 1 else categoriesOf(tab).size

    val focusedIndex: Int
        get() = focus.index.coerceIn(0, (rowCount - 1).coerceAtLeast(0))

    val isJumpListFocused: Boolean
        get() = focus.onJumpList && !focus.onStrip && jumpStarts.isNotEmpty()

    val isRowFocused: Boolean
        get() = !focus.onStrip && !isJumpListFocused && rowCount > 0

    val isNewCollectionItemFocused: Boolean
        get() = isRowFocused && tab == CollectionsTab.YOURS && focusedIndex == collections.size

    val focusedCollection: CollectionWithCount?
        get() = if (isRowFocused && tab == CollectionsTab.YOURS) collections.getOrNull(focusedIndex) else null

    val focusedCategory: CategoryWithCount?
        get() = if (isRowFocused && tab != CollectionsTab.YOURS) categoriesOf(tab).getOrNull(focusedIndex) else null

    val openShelfCovers: List<CollectionCover>
        get() = when {
            focus.onStrip -> emptyList()
            tab == CollectionsTab.YOURS -> collections.getOrNull(focusedIndex)?.covers.orEmpty()
            else -> categoriesOf(tab).getOrNull(focusedIndex)?.covers.orEmpty()
        }

    val focusedCoverIndex: Int?
        get() = focus.cover?.takeIf { isRowFocused && it in openShelfCovers.indices }

    val focusedCover: CollectionCover?
        get() = focusedCoverIndex?.let(openShelfCovers::getOrNull)

    val jumpStarts: List<ShelfJumpStart>
        get() {
            val categories = categoriesOf(tab)
            if (categories.size < ComponentDefaults.CollectionShelf.jumpListMinShelves) return emptyList()
            return shelfJumpStarts(categories.map { it.name })
        }

    val section: CollectionsSectionShape
        get() = CollectionsSectionShape(
            rowCount = rowCount,
            coverCount = openShelfCovers.size,
            jumpStarts = jumpStarts.map { it.index }
        )

    val isFocusedCollectionPinned: Boolean
        get() = focusedCollection?.let { it.id in pinnedCollectionIds } ?: false

    val availableOptions: List<CollectionOption>
        get() = if (focusedCollection != null) listOf(CollectionOption.RENAME, CollectionOption.DELETE) else emptyList()

    val focusedOption: CollectionOption?
        get() = availableOptions.getOrNull(optionsFocusedIndex)

    val hasDialogOpen: Boolean
        get() = showCreateDialog || showDeleteDialog
}

private data class CollectionData(
    val collections: List<CollectionWithCount>,
    val genres: List<CategoryWithCount>,
    val gameModes: List<CategoryWithCount>,
    val series: List<CategoryWithCount>
)

private data class DialogState(
    val showCreate: Boolean,
    val showDelete: Boolean,
    val editing: CollectionWithCount?,
    val showOptionsModal: Boolean,
    val optionsFocusedIndex: Int
)

private data class MiscState(
    val isRefreshing: Boolean,
    val pinnedIds: Set<Long>,
    val gameMenu: ShelfGameMenu?
)

@HiltViewModel
class CollectionsViewModel @Inject constructor(
    private val getCollectionsUseCase: GetCollectionsUseCase,
    private val getVirtualCollectionCategoriesUseCase: GetVirtualCollectionCategoriesUseCase,
    private val romMRepository: RomMRepository,
    private val refreshAllCollectionsUseCase: RefreshAllCollectionsUseCase,
    private val isPinnedUseCase: IsPinnedUseCase,
    private val pinCollectionUseCase: PinCollectionUseCase,
    private val unpinCollectionUseCase: UnpinCollectionUseCase,
    private val collectionRepository: CollectionRepository,
    private val gameRepository: GameRepository,
    private val downloadFileStatusRepository: DownloadFileStatusRepository,
    private val gameActions: GameActionsDelegate,
    private val preferencesRepository: UserPreferencesRepository,
    showcaseSource: PresentationShowcaseSource,
    private val quickNavigation: QuickNavigationSource
) : ViewModel() {

    private val presentation = PresentationFocus("collections.list", this, showcaseSource, viewModelScope)

    val gameOptions = GameOptionsController()

    private val _focus = MutableStateFlow(CollectionsFocus())
    private val _showCreateDialog = MutableStateFlow(false)
    private val _showDeleteDialog = MutableStateFlow(false)
    private val _editingCollection = MutableStateFlow<CollectionWithCount?>(null)
    private val _isRefreshing = MutableStateFlow(false)
    private val _localRefreshTrigger = MutableStateFlow(0)
    private val _pinnedCollectionIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _showOptionsModal = MutableStateFlow(false)
    private val _optionsFocusedIndex = MutableStateFlow(0)
    private val _gameMenu = MutableStateFlow<ShelfGameMenu?>(null)
    private var lastRefreshTime = 0L

    init {
        refreshCollections(force = true)
        loadPinnedIds()
    }

    private fun observePresentationFocus() {
        viewModelScope.launch {
            uiState
                .map { state ->
                    state.focusedCollection?.let { collection ->
                        PresentationTarget.GameSet("collection:${collection.id}", collection.name) {
                            collectionRepository.getGameIdsInCollection(collection.id)
                        }
                    } ?: PresentationTarget.Nothing
                }
                .distinctUntilChanged()
                .collect { presentation.show(it) }
        }
    }

    fun republishCompanionDetail() = presentation.startDescribing()

    fun clearCompanionDetail() = presentation.stopDescribing()

    private fun loadPinnedIds() {
        viewModelScope.launch {
            val pinnedIds = withContext(Dispatchers.IO) {
                val collections = getCollectionsUseCase().stateIn(viewModelScope).value
                collections.filter { isPinnedUseCase.isRegularPinned(it.id) }.map { it.id }.toSet()
            }
            _pinnedCollectionIds.value = pinnedIds
        }
    }

    fun refreshCollections(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastRefreshTime < REFRESH_DEBOUNCE_MS) return
        if (_isRefreshing.value) return

        lastRefreshTime = now
        viewModelScope.launch {
            _isRefreshing.value = true
            refreshAllCollectionsUseCase()
            _isRefreshing.value = false
        }
    }

    fun refreshLocal() {
        _localRefreshTrigger.value++
    }

    companion object {
        private const val REFRESH_DEBOUNCE_MS = 30_000L
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<CollectionsUiState> = _localRefreshTrigger.flatMapLatest {
        val dataFlow = combine(
            getCollectionsUseCase(),
            getVirtualCollectionCategoriesUseCase.getGenres(),
            getVirtualCollectionCategoriesUseCase.getGameModes(),
            getVirtualCollectionCategoriesUseCase.getSeries()
        ) { collections, genres, gameModes, series ->
            CollectionData(collections, genres, gameModes, series)
        }
        val dialogFlow = combine(
            _showCreateDialog, _showDeleteDialog, _editingCollection, _showOptionsModal, _optionsFocusedIndex
        ) { create, delete, editing, showOptions, optionsIndex ->
            DialogState(create, delete, editing, showOptions, optionsIndex)
        }
        val miscFlow = combine(_isRefreshing, _pinnedCollectionIds, _gameMenu) { refreshing, pinnedIds, gameMenu ->
            MiscState(refreshing, pinnedIds, gameMenu)
        }
        combine(dataFlow, _focus, dialogFlow, miscFlow) { data, focus, dialogs, misc ->
            CollectionsUiState(
                collections = data.collections,
                genres = data.genres,
                gameModes = data.gameModes,
                series = data.series,
                isLoading = false,
                isRefreshing = misc.isRefreshing,
                focus = focus,
                showCreateDialog = dialogs.showCreate,
                showDeleteDialog = dialogs.showDelete,
                editingCollection = dialogs.editing,
                pinnedCollectionIds = misc.pinnedIds,
                showOptionsModal = dialogs.showOptionsModal,
                optionsFocusedIndex = dialogs.optionsFocusedIndex,
                gameMenu = misc.gameMenu
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CollectionsUiState()
    )

    init {
        observePresentationFocus()
    }

    private fun move(dx: Int, dy: Int): Boolean {
        val state = uiState.value
        val current = state.focus.copy(
            tab = state.tab,
            index = state.focusedIndex,
            cover = state.focusedCoverIndex,
            onJumpList = state.isJumpListFocused
        )
        val next = current.moved(dx, dy, state.section, state.tabs) ?: return false
        _focus.value = next
        return true
    }

    private fun jump(delta: Int): Boolean {
        val state = uiState.value
        if (state.focus.onStrip) return false
        val target = shelfJumpTarget(state.focusedIndex, delta, state.section.jumpStarts) ?: return false
        _focus.update { it.copy(index = target, cover = null) }
        return true
    }

    fun stepTab(delta: Int) {
        val state = uiState.value
        _focus.value = state.focus.copy(tab = state.tab).stepped(delta, state.tabs)
    }

    fun selectTab(tab: CollectionsTab) {
        _focus.value = CollectionsFocus(tab = tab, onStrip = true)
    }

    fun focusRow(index: Int) {
        _focus.update { it.copy(onStrip = false, onJumpList = false, index = index, cover = null) }
    }

    fun focusCover(index: Int, cover: Int) {
        _focus.update { it.copy(onStrip = false, onJumpList = false, index = index, cover = cover) }
    }

    /**
     * A tap on a jump label: the shelves move to the first shelf under [label] and take focus.
     */
    fun jumpToLabel(label: String) {
        val start = uiState.value.jumpStarts.firstOrNull { it.label == label } ?: return
        focusRow(start.index)
    }

    fun showCreateDialog() {
        _showCreateDialog.value = true
    }

    fun hideCreateDialog() {
        _showCreateDialog.value = false
    }

    fun handleCollectionLongPress(index: Int) {
        val state = uiState.value
        if (state.hasDialogOpen || state.showOptionsModal) return
        if (state.tab != CollectionsTab.YOURS || index !in state.collections.indices) return
        focusRow(index)
        openOptionsModal()
    }

    fun showOptionsModal() {
        if (uiState.value.focusedCollection != null) openOptionsModal()
    }

    private fun openOptionsModal() {
        _optionsFocusedIndex.value = 0
        _showOptionsModal.value = true
    }

    fun hideOptionsModal() {
        _showOptionsModal.value = false
        _optionsFocusedIndex.value = 0
    }

    fun moveOptionsUp() {
        val currentIndex = _optionsFocusedIndex.value
        if (currentIndex > 0) {
            _optionsFocusedIndex.value = currentIndex - 1
        }
    }

    fun moveOptionsDown() {
        val state = uiState.value
        val currentIndex = _optionsFocusedIndex.value
        if (currentIndex < state.availableOptions.size - 1) {
            _optionsFocusedIndex.value = currentIndex + 1
        }
    }

    fun selectOption() {
        val state = uiState.value
        val collection = state.focusedCollection ?: return
        when (state.focusedOption) {
            CollectionOption.RENAME -> {
                _editingCollection.value = collection
                hideOptionsModal()
                _showCreateDialog.value = true
            }
            CollectionOption.DELETE -> {
                _editingCollection.value = collection
                hideOptionsModal()
                _showDeleteDialog.value = true
            }
            CollectionOption.DOWNLOAD_ALL, CollectionOption.REMOVE_GAME, CollectionOption.CLOSE_GAME, null -> {}
        }
    }

    fun showDeleteDialog(collection: CollectionWithCount) {
        _editingCollection.value = collection
        _showDeleteDialog.value = true
    }

    fun hideDeleteDialog() {
        _showDeleteDialog.value = false
        _editingCollection.value = null
    }

    fun createCollection(name: String) {
        viewModelScope.launch {
            romMRepository.createCollectionWithSync(name)
            hideCreateDialog()
        }
    }

    fun updateCollection(collectionId: Long, name: String) {
        viewModelScope.launch {
            romMRepository.updateCollectionWithSync(collectionId, name, null)
            hideCreateDialog()
            _editingCollection.value = null
        }
    }

    fun deleteCollection(collectionId: Long) {
        viewModelScope.launch {
            romMRepository.deleteCollectionWithSync(collectionId)
            hideDeleteDialog()
        }
    }

    fun togglePinFocused() {
        val collection = uiState.value.focusedCollection ?: return
        viewModelScope.launch {
            val isPinned = collection.id in _pinnedCollectionIds.value
            if (isPinned) {
                unpinCollectionUseCase.unpinRegular(collection.id)
                _pinnedCollectionIds.update { it - collection.id }
            } else {
                pinCollectionUseCase.pinRegular(collection.id)
                _pinnedCollectionIds.update { it + collection.id }
            }
        }
    }

    /**
     * Opens the shelf under focus: a collection, the New Collection dialog, or a category.
     */
    fun openFocused(onCollectionClick: (Long) -> Unit, onCategoryClick: (String, String) -> Unit) {
        val state = uiState.value
        val kind = state.tab.kind
        when {
            state.focus.onStrip -> move(0, 1)
            state.isJumpListFocused -> move(1, 0)
            state.isNewCollectionItemFocused -> showCreateDialog()
            kind == null -> state.focusedCollection?.let { onCollectionClick(it.id) }
            else -> state.focusedCategory?.let { onCategoryClick(kind.route, it.name) }
        }
    }

    /**
     * Runs what [press] does to the cover under focus: Play or Details by the Confirm setting, or
     * the game's Options menu.
     */
    fun pressCover(press: GamePress, onGameSelect: (Long) -> Unit, onGamePlay: (Long) -> Unit): InputResult {
        val cover = uiState.value.focusedCover ?: return InputResult.handled(SoundType.BOUNDARY)
        val confirmAction = preferencesRepository.gameConfirmAction
        when (gamePressAction(confirmAction, press)) {
            GamePressAction.PLAY -> onGamePlay(cover.gameId)
            GamePressAction.DETAILS -> onGameSelect(cover.gameId)
            GamePressAction.OPTIONS -> openGameMenu(cover.gameId, confirmAction)
        }
        return InputResult.HANDLED
    }

    private fun openGameMenu(gameId: Long, confirmAction: GameConfirmAction) {
        viewModelScope.launch {
            val menu = withContext(Dispatchers.IO) {
                val game = gameRepository.getById(gameId) ?: return@withContext null
                ShelfGameMenu(
                    gameId = gameId,
                    title = game.title,
                    game = GameOptionsGame(
                        isDownloaded = game.resolveDownloaded(downloadFileStatusRepository),
                        needsInstall = game.needsAndroidInstall,
                        isFavorite = game.isFavorite
                    ),
                    confirmAction = confirmAction
                )
            } ?: return@launch
            if (uiState.value.focusedCover?.gameId != gameId) return@launch
            _gameMenu.value = menu
            gameOptions.open(gameOptionsOpeningFocus(menu.rows, menu.context))
        }
    }

    fun closeGameMenu() {
        gameOptions.close()
        _gameMenu.value = null
    }

    /**
     * Runs [row] of the open game Options menu. Play and Details close the menu; Favorite keeps
     * it open on the flipped row.
     */
    fun runGameOption(row: GameOptionRow, onGameSelect: (Long) -> Unit, onGamePlay: (Long) -> Unit): InputResult {
        val menu = _gameMenu.value ?: return InputResult.HANDLED
        when (row.id) {
            GameOptionId.RESUME, GameOptionId.PLAY, GameOptionId.DOWNLOAD -> {
                closeGameMenu()
                onGamePlay(menu.gameId)
            }
            GameOptionId.DETAILS -> {
                closeGameMenu()
                onGameSelect(menu.gameId)
            }
            GameOptionId.FAVORITE -> viewModelScope.launch {
                val isFavorite = gameActions.toggleFavorite(menu.gameId) ?: return@launch
                _gameMenu.update { open ->
                    if (open?.gameId != menu.gameId) open else open.copy(game = open.game.copy(isFavorite = isFavorite))
                }
            }
            else -> Unit
        }
        return InputResult.HANDLED
    }

    fun createInputHandler(
        onBack: () -> Unit,
        onCollectionClick: (Long) -> Unit,
        onCategoryClick: (String, String) -> Unit,
        onGameSelect: (Long) -> Unit,
        onGamePlay: (Long) -> Unit
    ): InputHandler = object : InputHandler {
        private fun moved(dx: Int, dy: Int): InputResult {
            val state = uiState.value
            if (state.hasDialogOpen) return InputResult.UNHANDLED
            if (state.showOptionsModal) {
                if (dy < 0) moveOptionsUp()
                if (dy > 0) moveOptionsDown()
                return InputResult.HANDLED
            }
            if (move(dx, dy)) return InputResult.HANDLED
            return if (dx < 0) InputResult.UNHANDLED else InputResult.HANDLED
        }

        override fun onUp(): InputResult = moved(0, -1)

        override fun onDown(): InputResult = moved(0, 1)

        override fun onLeft(): InputResult = moved(-1, 0)

        override fun onRight(): InputResult = moved(1, 0)

        override fun onConfirm(): InputResult {
            val state = uiState.value
            if (state.hasDialogOpen) return InputResult.UNHANDLED
            if (state.showOptionsModal) {
                selectOption()
                return InputResult.HANDLED
            }
            if (state.focusedCover != null) return pressCover(GamePress.CONFIRM, onGameSelect, onGamePlay)
            openFocused(onCollectionClick, onCategoryClick)
            return InputResult.HANDLED
        }

        override fun onBack(): InputResult {
            val state = uiState.value
            when {
                state.showCreateDialog -> hideCreateDialog()
                state.showDeleteDialog -> hideDeleteDialog()
                state.showOptionsModal -> hideOptionsModal()
                state.isJumpListFocused -> move(1, 0)
                state.focusedCover != null -> focusRow(state.focusedIndex)
                else -> onBack()
            }
            return InputResult.HANDLED
        }

        private fun shoulder(delta: Int): InputResult {
            val state = uiState.value
            if (state.hasDialogOpen) return InputResult.UNHANDLED
            if (!state.showOptionsModal) stepTab(delta)
            return InputResult.HANDLED
        }

        private val quickNavigationOn: Boolean get() = quickNavigation.enabled.value

        private fun bumper(delta: Int): InputResult = when {
            !quickNavigationOn -> shoulder(delta)
            uiState.value.showOptionsModal -> InputResult.HANDLED
            else -> InputResult.UNHANDLED
        }

        override fun onPrevSection(): InputResult = bumper(-1)

        override fun onNextSection(): InputResult = bumper(1)

        private fun listJump(delta: Int): InputResult {
            val state = uiState.value
            if (state.hasDialogOpen) return InputResult.UNHANDLED
            if (state.showOptionsModal) return InputResult.HANDLED
            return if (jump(delta)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
        }

        override fun onPrevTrigger(): InputResult = if (quickNavigationOn) shoulder(-1) else listJump(-1)

        override fun onNextTrigger(): InputResult = if (quickNavigationOn) shoulder(1) else listJump(1)

        override fun onRightStickUp(): InputResult = if (quickNavigationOn) listJump(-1) else InputResult.UNHANDLED

        override fun onRightStickDown(): InputResult = if (quickNavigationOn) listJump(1) else InputResult.UNHANDLED

        override fun onSecondaryAction(): InputResult {
            val state = uiState.value
            if (state.showOptionsModal) return InputResult.HANDLED
            if (state.focusedCover == null && state.focusedCollection != null) togglePinFocused()
            return InputResult.HANDLED
        }

        override fun onContextMenu(): InputResult {
            val state = uiState.value
            if (state.showOptionsModal) return InputResult.HANDLED
            refreshCollections()
            return InputResult.HANDLED
        }

        override fun onSelect(): InputResult {
            val state = uiState.value
            if (state.showOptionsModal) return InputResult.HANDLED
            if (com.nendo.argosy.ui.dualscreen.selectSwapsRoles()) return InputResult.UNHANDLED
            if (state.focusedCover != null) return pressCover(GamePress.SELECT, onGameSelect, onGamePlay)
            return openOptionsForFocused(state)
        }

        override fun onLongSelect(): InputResult =
            if (uiState.value.showOptionsModal) InputResult.HANDLED else InputResult.UNHANDLED

        override fun onLongConfirm(): InputResult {
            val state = uiState.value
            if (state.showOptionsModal) return InputResult.HANDLED
            if (state.focusedCover != null) {
                return pressCover(holdPress(InputDispatcher.currentConfirmSource), onGameSelect, onGamePlay)
            }
            return openOptionsForFocused(state)
        }

        private fun openOptionsForFocused(state: CollectionsUiState): InputResult {
            if (state.focusedCollection == null) return InputResult.UNHANDLED
            showOptionsModal()
            return InputResult.HANDLED
        }
    }
}
