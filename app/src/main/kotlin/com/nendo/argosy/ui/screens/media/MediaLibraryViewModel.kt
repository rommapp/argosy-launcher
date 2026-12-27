package com.nendo.argosy.ui.screens.media

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.data.local.entity.MediaItemEntity
import com.nendo.argosy.data.media.MediaAvailabilityVerifier
import com.nendo.argosy.data.remote.jellyfin.JellyfinResult
import com.nendo.argosy.data.repository.MediaRepository
import com.nendo.argosy.domain.model.MediaPlayTarget
import com.nendo.argosy.domain.usecase.media.ResolveMediaPlayTargetUseCase
import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.gamesview.gamesViewLaneMove
import com.nendo.argosy.ui.screens.common.GradientExtractionDelegate
import com.nendo.argosy.ui.screens.home.games.toGamesViewSettings
import com.nendo.argosy.ui.screens.media.delegates.MediaButtons
import com.nendo.argosy.ui.screens.media.delegates.MediaFilterDelegate
import com.nendo.argosy.ui.screens.media.delegates.MediaItemMenu
import com.nendo.argosy.ui.screens.media.delegates.MediaSearchDelegate
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class MediaLibraryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaRepository: MediaRepository,
    private val availabilityVerifier: MediaAvailabilityVerifier,
    val itemMenu: MediaItemMenu,
    val filter: MediaFilterDelegate,
    private val gradientExtractionDelegate: GradientExtractionDelegate,
    private val resolveMediaPlayTarget: ResolveMediaPlayTargetUseCase,
    val buttons: MediaButtons,
    private val quickNavigation: com.nendo.argosy.data.preferences.QuickNavigationSource,
    displayPreferencesRepository: com.nendo.argosy.data.preferences.DisplayPreferencesRepository
) : ViewModel() {

    private val companionOwner = com.nendo.argosy.ui.dualscreen.SlotOwner.of("media.library", this)
    private var isDescribing = false

    private val _uiState = MutableStateFlow(MediaLibraryUiState())
    val uiState: StateFlow<MediaLibraryUiState> = _uiState.asStateFlow()

    private val _backdropSettings = MutableStateFlow(MediaBackdropSettings())
    val backdropSettings: StateFlow<MediaBackdropSettings> = _backdropSettings.asStateFlow()

    private val openLibrary = MutableStateFlow(OpenLibrary())
    private val loadedItems = MutableStateFlow<List<MediaItemUi>?>(null)

    val search = MediaSearchDelegate(viewModelScope, _uiState, ::findItems)

    val quickNavigationEnabled: StateFlow<Boolean> get() = quickNavigation.enabled

    val buttonOverrides = buttons.overrides(viewModelScope)

    init {
        itemMenu.bind(
            viewModelScope,
            onChanged = ::refreshWatchState,
            onRefreshLibrary = ::refresh,
            onEditButtons = buttonOverrides::open
        )
        observeSignInState()
        observeLibraries()
        observeShelves()
        observeItems()
        observeListing()
        observeGradients()
        observeTransfers()
        observeFocusForCompanion()
        availabilityVerifier.verifyOnOpen()
        viewModelScope.launch {
            displayPreferencesRepository.preferences.collect { prefs ->
                _backdropSettings.value = MediaBackdropSettings(
                    saturation = prefs.backgroundSaturation,
                    opacity = prefs.backgroundOpacity
                )
                val grid = prefs.homeLayout.autoGrid.toGamesViewSettings(boxArt3d = false)
                _uiState.update { it.copy(look = MediaGridLook(grid.density, grid.showTitles)) }
            }
        }
    }

    private fun observeSignInState() {
        viewModelScope.launch {
            mediaRepository.isSignedIn.collect { signedIn ->
                _uiState.update { it.copy(isSignedIn = signedIn, isLoading = signedIn && it.libraries.isEmpty()) }
            }
        }
    }

    private fun observeLibraries() {
        viewModelScope.launch {
            mediaRepository.observeLibraries().collect { entities ->
                val libraries = entities.map { it.toMediaLibraryUi() }
                _uiState.update { state ->
                    state.copy(libraries = libraries, isLoading = state.isLoading && libraries.isEmpty())
                }
                syncSelectedLibrary()
                if (libraries.isEmpty() && _uiState.value.isSignedIn) refresh()
            }
        }
    }

    private fun syncSelectedLibrary() {
        val state = _uiState.value
        val libraryId = state.selectedLibrary?.libraryId
        filter.showLibrary(libraryId)
        openLibrary.update { it.copy(libraryId = libraryId) }
        if (state.view == MediaLibraryView.UP_NEXT && state.isLoading) {
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    private fun observeShelves() {
        viewModelScope.launch {
            combine(
                mediaRepository.observeContinueWatching(),
                mediaRepository.observeNextUp(),
                availabilityVerifier.availability
            ) { continuing, nextUp, verified -> Triple(continuing, nextUp, verified) }
                .map { (continuing, nextUp, verified) ->
                    listOf(
                        MediaShelfKind.CONTINUE_WATCHING to continuing,
                        MediaShelfKind.NEXT_UP to nextUp
                    ).mapNotNull { (kind, entities) -> shelfOf(kind, entities, verified) }
                }
                .flowOn(Dispatchers.Default)
                .collect { shelves ->
                    _uiState.update { state ->
                        val kept = shelves.map { shelf ->
                            val previous = state.shelves.firstOrNull { it.kind == shelf.kind }?.focusedIndex ?: 0
                            shelf.copy(focusedIndex = previous.coerceIn(0, shelf.items.lastIndex))
                        }
                        state.copy(
                            shelves = kept,
                            shelfIndex = state.shelfIndex.coerceIn(0, (kept.size - 1).coerceAtLeast(0))
                        )
                    }
                    syncSelectedLibrary()
                }
        }
    }

    private suspend fun shelfOf(
        kind: MediaShelfKind,
        entities: List<MediaItemEntity>,
        verified: Map<String, com.nendo.argosy.data.media.MediaAvailability>
    ): MediaShelfUi? {
        if (entities.isEmpty()) return null
        val userData = mediaRepository.getUserDataFor(entities.map { it.itemId })
        return MediaShelfUi(
            kind = kind,
            items = entities.map { it.toMediaItemUi(mediaRepository, userData[it.itemId], verified) }
        )
    }

    private fun observeItems() {
        viewModelScope.launch {
            openLibrary
                .items { libraryId -> mediaRepository.observeLibraryItems(libraryId) }
                .combine(availabilityVerifier.availability) { entities, verified -> entities to verified }
                .map { (entities, verified) -> toItems(entities, verified) }
                .flowOn(Dispatchers.Default)
                .collect { items ->
                    filter.setLibraryItems(items)
                    loadedItems.value = items
                }
        }
    }

    private fun observeListing() {
        viewModelScope.launch {
            val filters = filter.state.map { it.panel.filters }.distinctUntilChanged()
            combine(loadedItems, filters) { items, chosen -> items?.let { mediaListingOf(it, chosen) to chosen } }
                .flowOn(Dispatchers.Default)
                .collect { listed ->
                    val (listing, chosen) = listed ?: return@collect
                    val gradients = gradientExtractionDelegate.mediaGradients.value
                    _uiState.update { it.withListing(listing, chosen).withGradients(gradients) }
                }
        }
    }

    private suspend fun toItems(
        entities: List<MediaItemEntity>,
        verified: Map<String, com.nendo.argosy.data.media.MediaAvailability>
    ): List<MediaItemUi> {
        val ids = entities.map { it.itemId }
        gradientExtractionDelegate.loadPersistedMediaGradients(viewModelScope, ids)
        val userData = mediaRepository.getUserDataFor(ids)
        val gradients = gradientExtractionDelegate.mediaGradients.value
        return entities.map { it.toMediaItemUi(mediaRepository, userData[it.itemId], verified, gradients) }
    }

    private suspend fun findItems(query: String): List<MediaItemUi> = withContext(Dispatchers.Default) {
        toItems(mediaRepository.search(query), availabilityVerifier.availability.value)
    }

    private fun observeGradients() {
        viewModelScope.launch(Dispatchers.Default) {
            gradientExtractionDelegate.mediaGradients.collect { gradients ->
                if (gradients.isEmpty()) return@collect
                _uiState.update { it.withGradients(gradients) }
            }
        }
    }

    private fun observeTransfers() {
        viewModelScope.launch {
            mediaRepository.observeDownloadProgress().collect { transfers ->
                _uiState.update { it.copy(transfers = transfers) }
            }
        }
    }

    fun onPosterLoaded(itemId: String, bitmap: android.graphics.Bitmap) {
        gradientExtractionDelegate.extractForMedia(viewModelScope, itemId, bitmap)
    }

    fun setColumnsCount(columns: Int) {
        if (columns <= 0) return
        _uiState.update { if (it.columnsCount == columns) it else it.copy(columnsCount = columns) }
    }

    private fun selectTab(index: Int) {
        val state = _uiState.value
        if (state.tabs.isEmpty()) return
        val target = state.tabs[index.mod(state.tabs.size)]
        if (target.key == state.selectedTab?.key) {
            _uiState.update { it.copy(selectedTabKey = target.key) }
            return
        }
        _uiState.update {
            it.copy(
                selectedTabKey = target.key,
                focusedIndex = 0,
                items = emptyList(),
                sections = emptyList(),
                isFilteredOut = false,
                isLoading = target is MediaLibraryTab.Library
            )
        }
        loadedItems.value = null
        filter.showLibrary((target as? MediaLibraryTab.Library)?.library?.libraryId)
        openLibrary.update { it.reopenedAs((target as? MediaLibraryTab.Library)?.library?.libraryId) }
    }

    /**
     * Opens the named library. An id that is not among the libraries yet is left alone; the caller
     * offers it again once the list lands.
     */
    fun selectLibraryById(libraryId: String) {
        val index = _uiState.value.tabs.indexOfFirst { it.key == libraryId }
        if (index < 0) return
        selectTab(index)
    }

    fun cycleTab(direction: Int) {
        val state = _uiState.value
        if (state.tabs.size < 2) return
        selectTab(state.selectedTabIndex + direction)
        leaveJumpList()
    }

    /**
     * Shows the library picked from the list and puts focus on its titles.
     */
    fun chooseTab(key: String) {
        val index = _uiState.value.tabs.indexOfFirst { it.key == key }
        if (index >= 0) selectTab(index)
        _uiState.update { it.copy(isSwitcherOpen = false, zone = MediaLibraryZone.CONTENT) }
    }

    fun closeSwitcher() = _uiState.update { it.copy(isSwitcherOpen = false) }

    private fun leaveJumpList() = _uiState.update {
        if (it.zone == MediaLibraryZone.JUMP_LIST) it.copy(zone = MediaLibraryZone.CONTENT) else it
    }

    /**
     * Opens the filter over the library in view. False on a tab with nothing to filter.
     */
    fun openFilter(): Boolean {
        if (!filter.open()) return false
        leaveJumpList()
        return true
    }

    fun pressHeaderButton(button: MediaHeaderButton) {
        when (button) {
            MediaHeaderButton.SWITCHER -> _uiState.update { it.copy(isSwitcherOpen = it.tabs.size > 1) }
            MediaHeaderButton.FILTER -> openFilter()
            MediaHeaderButton.SEARCH -> search.open()
        }
    }

    private fun moveHeader(dx: Int): Boolean {
        val target = _uiState.value.headerStop(dx) ?: return false
        _uiState.update { it.copy(headerButton = target) }
        return true
    }

    private fun enterHeader() {
        _uiState.update { it.copy(zone = MediaLibraryZone.HEADER, headerButton = it.headerButtons.first()) }
    }

    fun enterContent(): Boolean {
        if (_uiState.value.focusedItem == null) return false
        _uiState.update { it.copy(zone = MediaLibraryZone.CONTENT) }
        return true
    }

    fun focusShelfItem(shelfIndex: Int, itemIndex: Int) {
        _uiState.update { state ->
            val shelf = state.shelves.getOrNull(shelfIndex) ?: return@update state
            state.copy(
                zone = MediaLibraryZone.CONTENT,
                shelfIndex = shelfIndex,
                shelves = state.shelves.map {
                    if (it.kind == shelf.kind) it.copy(focusedIndex = itemIndex.coerceIn(0, it.items.lastIndex)) else it
                }
            )
        }
    }

    fun setFocusedIndex(index: Int) {
        val size = _uiState.value.items.size
        if (size == 0) return
        _uiState.update { it.copy(zone = MediaLibraryZone.CONTENT, focusedIndex = index.coerceIn(0, size - 1)) }
    }

    /**
     * One d-pad step among the header, the jump list and the titles. False when nothing moved.
     */
    fun move(direction: GamesViewDirection): Boolean {
        val state = _uiState.value
        val dx = when (direction) {
            GamesViewDirection.LEFT -> -1
            GamesViewDirection.RIGHT -> 1
            else -> 0
        }
        val dy = when (direction) {
            GamesViewDirection.UP -> -1
            GamesViewDirection.DOWN -> 1
            else -> 0
        }
        return when {
            state.zone == MediaLibraryZone.HEADER -> if (dx != 0) moveHeader(dx) else dy > 0 && enterContent()
            state.zone == MediaLibraryZone.JUMP_LIST -> if (dy != 0) moveToSection(dy) else dx > 0 && enterContent()
            state.view == MediaLibraryView.UP_NEXT -> moveOnShelves(state, dx, dy)
            else -> moveOnGrid(state, direction)
        }
    }

    /**
     * Moves focus [delta] groups of the sort away, onto the first title there.
     */
    fun jumpSection(delta: Int): Boolean {
        if (!moveToSection(delta)) return false
        _uiState.update { it.copy(zone = MediaLibraryZone.CONTENT) }
        return true
    }

    fun tapSection(label: String) {
        val start = _uiState.value.sections.firstOrNull { it.label == label } ?: return
        setFocusedIndex(start.index)
    }

    private fun moveToSection(delta: Int): Boolean {
        val next = _uiState.value.withSectionJump(delta) ?: return false
        _uiState.update { it.copy(focusedIndex = next.focusedIndex) }
        return true
    }

    private fun moveOnShelves(state: MediaLibraryUiState, dx: Int, dy: Int): Boolean {
        if (dy != 0) {
            val target = state.shelfIndex + dy
            if (target < 0) { enterHeader(); return true }
            if (target > state.shelves.lastIndex) return false
            _uiState.update { it.copy(shelfIndex = target) }
            return true
        }
        val shelf = state.focusedShelf ?: return false
        val target = shelf.focusedIndex + dx
        if (target !in shelf.items.indices) return false
        focusShelfItem(state.shelfIndex, target)
        return true
    }

    private fun moveOnGrid(state: MediaLibraryUiState, direction: GamesViewDirection): Boolean {
        val target = gamesViewLaneMove(
            index = state.focusedIndex,
            count = state.items.size,
            lanes = state.columnsCount,
            direction = direction,
            horizontal = false
        )
        when {
            target != null -> _uiState.update { it.copy(focusedIndex = target) }
            direction == GamesViewDirection.UP -> enterHeader()
            direction == GamesViewDirection.LEFT && state.showsJumpList ->
                _uiState.update { it.copy(zone = MediaLibraryZone.JUMP_LIST) }
            else -> return false
        }
        return true
    }

    /**
     * Reads the titles in view again without clearing them, for current watched marks and progress.
     */
    fun refreshWatchState() {
        openLibrary.update { it.reopenedAs(it.libraryId) }
        search.refresh()
    }

    private fun observeFocusForCompanion() {
        viewModelScope.launch {
            _uiState
                .map { it.focusedItem }
                .distinctUntilChanged()
                .collectLatest(::publishCompanionDetail)
        }
    }

    fun republishCompanionDetail() {
        isDescribing = true
        viewModelScope.launch { publishCompanionDetail(_uiState.value.focusedItem) }
    }

    private suspend fun publishCompanionDetail(item: MediaItemUi?) {
        if (!isDescribing) return
        val detail = item?.let { mediaRepository.companionDetailOf(it, context) }
        if (!isDescribing || item?.itemId != _uiState.value.focusedItem?.itemId) return
        DualScreenManagerHolder.instance?.setCompanionDetail(companionOwner, detail)
    }

    fun clearCompanionDetail() {
        isDescribing = false
        DualScreenManagerHolder.instance?.setCompanionDetail(companionOwner, null)
    }

    fun refresh() {
        if (_uiState.value.isRefreshing) return
        availabilityVerifier.verifyOnOpen()
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            when (val result = mediaRepository.refreshLibraries()) {
                is JellyfinResult.Success -> _uiState.update {
                    it.copy(isRefreshing = false, isLoading = false)
                }
                is JellyfinResult.Error -> _uiState.update {
                    it.copy(isRefreshing = false, isLoading = false, errorMessage = result.message)
                }
            }
        }
    }

    /**
     * Plays [item] from where it was left, or for a show the episode the viewer is up to, or its
     * detail page when none is known.
     */
    fun play(item: MediaItemUi, onPlay: (String) -> Unit, onOpenDetails: (String) -> Unit) {
        if (!item.isSeries) {
            onPlay(item.itemId)
            return
        }
        viewModelScope.launch {
            when (val target = resolveMediaPlayTarget(item.itemId)) {
                is MediaPlayTarget.Play -> onPlay(target.itemId)
                is MediaPlayTarget.OpenDetail -> onOpenDetails(target.itemId)
            }
        }
    }

    fun toggleFavorite(item: MediaItemUi) {
        viewModelScope.launch {
            mediaRepository.setFavorite(item.itemId, !item.isFavorite)
            refreshWatchState()
        }
    }

    /**
     * Raises Options over the focused item, or over the library alone when nothing is focused.
     */
    fun openMenu() = itemMenu.open(_uiState.value.focusedItem)
}
