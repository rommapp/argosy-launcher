package com.nendo.argosy.ui.screens.media

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.local.entity.MediaItemEntity
import com.nendo.argosy.data.media.MediaAvailabilityVerifier
import com.nendo.argosy.data.remote.jellyfin.JellyfinResult
import com.nendo.argosy.data.repository.MediaRepository
import com.nendo.argosy.domain.model.MediaPlayTarget
import com.nendo.argosy.domain.usecase.media.ResolveMediaPlayTargetUseCase
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.common.GradientExtractionDelegate
import com.nendo.argosy.ui.screens.home.ColumnsState
import com.nendo.argosy.ui.screens.media.delegates.MediaDownloadDelegate
import com.nendo.argosy.ui.screens.media.delegates.MediaDownloadPromptOutcome
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MediaLibraryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaRepository: MediaRepository,
    private val availabilityVerifier: MediaAvailabilityVerifier,
    private val downloadDelegate: MediaDownloadDelegate,
    private val gradientExtractionDelegate: GradientExtractionDelegate,
    private val resolveMediaPlayTarget: ResolveMediaPlayTargetUseCase,
    private val quickNavigation: com.nendo.argosy.data.preferences.QuickNavigationSource,
    preferencesRepository: com.nendo.argosy.data.preferences.UserPreferencesRepository
) : ViewModel() {

    private val companionOwner = com.nendo.argosy.ui.dualscreen.SlotOwner.of("media.library", this)
    private var isDescribing = false

    private val _uiState = MutableStateFlow(MediaLibraryUiState())
    val uiState: StateFlow<MediaLibraryUiState> = _uiState.asStateFlow()

    private val _backdropSettings = MutableStateFlow(MediaBackdropSettings())
    val backdropSettings: StateFlow<MediaBackdropSettings> = _backdropSettings.asStateFlow()

    private val selectedLibraryId = MutableStateFlow<String?>(null)
    private val showReload = MutableStateFlow(0)
    private var promptItem: MediaItemUi? = null

    init {
        observeSignInState()
        observeLibraries()
        observeShelves()
        observeItems()
        observeGradients()
        observeTransfers()
        observeFocusedShow()
        observeFocusForCompanion()
        availabilityVerifier.verifyOnOpen()
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                _backdropSettings.value = MediaBackdropSettings(
                    saturation = prefs.backgroundSaturation,
                    opacity = prefs.backgroundOpacity
                )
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
        selectedLibraryId.value = state.selectedLibrary?.libraryId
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
            selectedLibraryId
                .filterNotNull()
                .flatMapLatest { libraryId -> mediaRepository.observeLibraryItems(libraryId) }
                .distinctUntilChanged(::sameApartFromGradients)
                .combine(availabilityVerifier.availability) { entities, verified -> entities to verified }
                .map { (entities, verified) ->
                    gradientExtractionDelegate.loadPersistedMediaGradients(
                        viewModelScope,
                        entities.map { it.itemId }
                    )
                    val userData = mediaRepository.getUserDataFor(entities.map { it.itemId })
                    val gradients = gradientExtractionDelegate.mediaGradients.value
                    entities.map {
                        it.toMediaItemUi(mediaRepository, userData[it.itemId], verified, gradients)
                    }
                }
                .flowOn(Dispatchers.Default)
                .collect { items ->
                    _uiState.update { state ->
                        state.copy(
                            items = items,
                            focusedIndex = state.focusedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)),
                            shows = state.showsFor(items, state.showEpisodes),
                            isLoading = false
                        )
                    }
                }
        }
    }

    private fun MediaLibraryUiState.showsFor(
        items: List<MediaItemUi>,
        episodes: Map<String, List<MediaItemUi>>
    ): ColumnsState =
        if (view == MediaLibraryView.SHOWS) shows.rebuiltWith(buildShowColumns(items, episodes)) else shows

    private fun sameApartFromGradients(old: List<MediaItemEntity>, new: List<MediaItemEntity>): Boolean =
        old.size == new.size && old.indices.all { i ->
            old[i] == new[i] || old[i].copy(gradientColors = null) == new[i].copy(gradientColors = null)
        }

    private fun observeGradients() {
        viewModelScope.launch(Dispatchers.Default) {
            gradientExtractionDelegate.mediaGradients.collect { gradients ->
                if (gradients.isEmpty()) return@collect
                _uiState.update { state ->
                    state.copy(
                        items = state.items.map { item ->
                            gradients[item.itemId]
                                ?.takeIf { it != item.gradientColors }
                                ?.let { item.copy(gradientColors = it) }
                                ?: item
                        }
                    )
                }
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

    private fun observeFocusedShow() {
        viewModelScope.launch {
            combine(_uiState.map { it.focusedShow?.itemId }.distinctUntilChanged(), showReload) { id, _ -> id }
                .collectLatest { showId ->
                    if (showId == null || _uiState.value.showEpisodes.containsKey(showId)) return@collectLatest
                    delay(ComponentDefaults.MediaLibrary.showsLoadDebounceMs.toLong())
                    loadShowEpisodes(showId)
                }
        }
    }

    private suspend fun loadShowEpisodes(showId: String) {
        var entities = mediaRepository.getSeriesEpisodes(showId)
        if (entities.isEmpty() && resolveMediaPlayTarget.fetchFirstSeason(showId)) {
            entities = mediaRepository.getSeriesEpisodes(showId)
        }
        val userData = mediaRepository.getUserDataFor(entities.map { it.itemId })
        val verified = availabilityVerifier.availability.value
        val episodes = entities.map { it.toMediaItemUi(mediaRepository, userData[it.itemId], verified) }
        val next = resolveMediaPlayTarget.nextOf(episodes.map { it.itemId })
        val start = episodes.indexOfFirst { it.itemId == next }.coerceAtLeast(0)
        _uiState.update { state ->
            val loaded = state.showEpisodes + (showId to episodes)
            val rebuilt = state.showsFor(state.items, loaded)
            state.copy(
                showEpisodes = loaded,
                shows = rebuilt.copy(itemIndex = rebuilt.itemIndex + (showId to start))
            )
        }
    }

    /**
     * Drops the loaded episodes of the focused show and reads them again, for a return from the
     * player with new watch state.
     */
    fun reloadFocusedShow() {
        val showId = _uiState.value.focusedShow?.itemId ?: return
        _uiState.update { it.copy(showEpisodes = it.showEpisodes - showId) }
        showReload.update { it + 1 }
    }

    fun onPosterLoaded(itemId: String, bitmap: android.graphics.Bitmap) {
        gradientExtractionDelegate.extractForMedia(viewModelScope, itemId, bitmap)
    }

    fun setColumnsCount(columns: Int) {
        if (columns <= 0) return
        _uiState.update { if (it.columnsCount == columns) it else it.copy(columnsCount = columns) }
    }

    fun setShowsSlotCount(slots: Int) {
        _uiState.update { it.copy(shows = it.shows.withSlotCount(slots)) }
    }

    /**
     * Shows the tab at [index] of the header strip, wrapping.
     */
    fun selectTab(index: Int) {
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
                shows = ColumnsState(slotCount = it.shows.slotCount),
                showEpisodes = emptyMap(),
                isLoading = target is MediaLibraryTab.Library
            )
        }
        selectedLibraryId.value = (target as? MediaLibraryTab.Library)?.library?.libraryId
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

    private fun cycleTab(direction: Int) {
        val state = _uiState.value
        if (state.tabs.size < 2) return
        selectTab(state.selectedTabIndex + direction)
        _uiState.update { if (it.zone == MediaLibraryZone.HEADER) it.copy(headerIndex = it.selectedTabIndex) else it }
    }

    /**
     * A tap on a header stop: a tab is shown, and the Search button is focused for the caller to
     * open.
     */
    fun tapHeader(index: Int) {
        val state = _uiState.value
        if (index < state.tabs.size) selectTab(index)
        _uiState.update { it.copy(zone = MediaLibraryZone.HEADER, headerIndex = index) }
    }

    private fun moveHeader(dx: Int): Boolean {
        val state = _uiState.value
        val target = state.headerIndex + dx
        if (target < 0 || target > state.searchHeaderIndex) return false
        if (target < state.tabs.size) selectTab(target)
        _uiState.update { it.copy(headerIndex = target) }
        return true
    }

    private fun enterHeader() {
        _uiState.update { it.copy(zone = MediaLibraryZone.HEADER, headerIndex = it.selectedTabIndex) }
    }

    private fun enterContent(): Boolean {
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
     * Moves the Shows cursor [offset] columns, as a tap on a column does.
     */
    fun focusShowColumn(offset: Int) {
        _uiState.update { state ->
            state.copy(zone = MediaLibraryZone.CONTENT, shows = state.shows.movedBy(offset) ?: state.shows)
        }
    }

    private fun moveContent(dx: Int, dy: Int): Boolean {
        val state = _uiState.value
        return when (state.view) {
            MediaLibraryView.UP_NEXT -> moveOnShelves(state, dx, dy)
            MediaLibraryView.POSTERS -> moveOnGrid(state, dx, dy)
            MediaLibraryView.SHOWS -> moveOnColumns(state, dx, dy)
        }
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

    private fun moveOnGrid(state: MediaLibraryUiState, dx: Int, dy: Int): Boolean {
        val size = state.items.size
        if (size == 0) {
            if (dy < 0) { enterHeader(); return true }
            return false
        }
        if (dx != 0) {
            _uiState.update { it.copy(focusedIndex = (it.focusedIndex + dx).mod(size)) }
            return true
        }
        val columns = state.columnsCount.coerceAtLeast(1)
        val target = state.focusedIndex + dy * columns
        when {
            target in 0 until size -> _uiState.update { it.copy(focusedIndex = target) }
            dy < 0 -> enterHeader()
            state.focusedIndex / columns < (size - 1) / columns -> _uiState.update { it.copy(focusedIndex = size - 1) }
            else -> return false
        }
        return true
    }

    private fun moveOnColumns(state: MediaLibraryUiState, dx: Int, dy: Int): Boolean {
        val next = if (dx != 0) state.shows.movedBy(dx) else state.shows.steppedBy(dy)
        if (next == null) {
            if (dy < 0) { enterHeader(); return true }
            return false
        }
        _uiState.update { it.copy(shows = next) }
        return true
    }

    private fun observeFocusForCompanion() {
        viewModelScope.launch {
            _uiState
                .map { it.focusedItem }
                .distinctUntilChanged()
                .collect { publishCompanionDetail(it) }
        }
    }

    fun republishCompanionDetail() {
        isDescribing = true
        publishCompanionDetail(_uiState.value.focusedItem)
    }

    private fun publishCompanionDetail(item: MediaItemUi?) {
        if (!isDescribing) return
        DualScreenManagerHolder.instance?.setCompanionDetail(
            companionOwner,
            item?.toCompanionDetail(context)
        )
    }

    fun clearCompanionDetail() {
        isDescribing = false
        DualScreenManagerHolder.instance?.setCompanionDetail(companionOwner, null)
    }

    fun refresh() {
        if (_uiState.value.isRefreshing) return
        availabilityVerifier.verifyOnOpen()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRefreshing = true,
                    refreshLabel = R.string.media_library_viewmodel_refresh_label,
                    errorMessage = null
                )
            }
            when (val result = mediaRepository.refreshLibraries()) {
                is JellyfinResult.Success -> _uiState.update {
                    it.copy(isRefreshing = false, refreshLabel = null, isLoading = false)
                }
                is JellyfinResult.Error -> _uiState.update {
                    it.copy(isRefreshing = false, refreshLabel = null, isLoading = false, errorMessage = result.message)
                }
            }
        }
    }

    /**
     * Plays [item]: a resume prompt for a film or episode stopped part way, playback for any other,
     * and for a show the episode the viewer is up to, or its detail page when none is known.
     */
    fun play(item: MediaItemUi, onPlay: (String) -> Unit, onOpenDetails: (String) -> Unit) {
        if (!item.isSeries) {
            if (!openResumePrompt(item)) onPlay(item.itemId)
            return
        }
        viewModelScope.launch {
            when (val target = resolveMediaPlayTarget(item.itemId)) {
                is MediaPlayTarget.Play -> onPlay(target.itemId)
                is MediaPlayTarget.OpenDetail -> onOpenDetails(target.itemId)
            }
        }
    }

    private fun openResumePrompt(item: MediaItemUi): Boolean {
        if (!item.isPlayable || !item.hasResumePosition) return false
        _uiState.update {
            it.copy(
                resumePrompt = MediaResumePrompt(
                    itemId = item.itemId,
                    title = item.title,
                    subtitle = item.episodeLabel(context) ?: item.year?.toString(),
                    resumeTicks = item.resumeTicks
                )
            )
        }
        return true
    }

    fun dismissResumePrompt() {
        _uiState.update { it.copy(resumePrompt = null) }
    }

    /**
     * Raises Options over the focused item, or over the library alone when nothing is focused.
     */
    fun openMenu() {
        val item = _uiState.value.focusedItem
        promptItem = item
        val actions = buildMediaMenu(
            MediaMenuContext(
                target = MediaMenuTarget.LIBRARY_ITEM,
                hasItem = item != null,
                isSeries = item?.isSeries == true,
                isDownloaded = item?.isDownloaded == true
            )
        )
        _uiState.update {
            it.copy(
                menu = MediaMenuState(
                    targetItemId = item?.itemId.orEmpty(),
                    title = item?.title ?: context.getString(R.string.media_library_title),
                    subtitle = item?.let { focused -> focused.seriesName ?: focused.year?.toString() },
                    target = MediaMenuTarget.LIBRARY_ITEM,
                    targetIsSeries = item?.isSeries == true,
                    actions = actions,
                    targetPlayed = item?.played == true,
                    targetIsFavorite = item?.isFavorite == true
                )
            )
        }
    }

    fun dismissMenu() = _uiState.update { it.copy(menu = null) }

    fun moveMenuFocus(delta: Int) {
        _uiState.update { state ->
            val menu = state.menu ?: return@update state
            if (menu.actions.isEmpty()) return@update state
            state.copy(menu = menu.copy(focusedIndex = (menu.focusedIndex + delta).mod(menu.actions.size)))
        }
    }

    fun focusMenuOption(index: Int) {
        _uiState.update { state ->
            val menu = state.menu ?: return@update state
            if (menu.actions.isEmpty()) return@update state
            state.copy(menu = menu.copy(focusedIndex = index.coerceIn(0, menu.actions.lastIndex)))
        }
    }

    fun confirmMenuOption(onOpenDetails: (String) -> Unit) {
        val menu = _uiState.value.menu ?: return
        if (menu.isBusy) return
        val item = promptItem
        dismissMenu()
        when (menu.focusedAction) {
            MediaMenuAction.OpenDetails -> item?.let { onOpenDetails(it.detailItemId) }
            MediaMenuAction.ToggleWatched -> {
                val played = !menu.targetPlayed
                viewModelScope.launch {
                    mediaRepository.setPlayed(menu.targetItemId, played)
                    reloadFocusedShow()
                }
            }
            MediaMenuAction.ToggleFavorite -> {
                val favorite = !menu.targetIsFavorite
                viewModelScope.launch { mediaRepository.setFavorite(menu.targetItemId, favorite) }
            }
            MediaMenuAction.Download -> item?.let { openDownloadPrompt(it) }
            MediaMenuAction.RemoveDownloads -> item?.let { target ->
                viewModelScope.launch {
                    val prompt = downloadDelegate.openRemovalPrompt(target)
                    _uiState.update { it.copy(downloadPrompt = prompt) }
                }
            }
            MediaMenuAction.RefreshLibrary -> refresh()
            MediaMenuAction.StartOver,
            MediaMenuAction.DownloadSeason,
            MediaMenuAction.RemoveSeasonDownloads,
            MediaMenuAction.RefreshSeries,
            MediaMenuAction.GoToLibrary,
            null -> Unit
        }
    }

    private fun openDownloadPrompt(item: MediaItemUi) {
        viewModelScope.launch {
            when (val outcome = downloadDelegate.openPrompt(item)) {
                is MediaDownloadPromptOutcome.Ready ->
                    _uiState.update { it.copy(downloadPrompt = outcome.prompt) }
                is MediaDownloadPromptOutcome.Refused ->
                    _uiState.update { it.copy(errorMessage = outcome.reason) }
            }
        }
    }

    fun moveDownloadFocus(delta: Int) {
        _uiState.update { state ->
            val prompt = state.downloadPrompt ?: return@update state
            state.copy(downloadPrompt = downloadDelegate.moveFocus(prompt, delta))
        }
    }

    fun focusDownloadOption(index: Int) {
        _uiState.update { state ->
            val prompt = state.downloadPrompt ?: return@update state
            state.copy(downloadPrompt = downloadDelegate.focus(prompt, index))
        }
    }

    fun moveDownloadSideways(towardsEnd: Boolean) {
        _uiState.update { state ->
            val prompt = state.downloadPrompt ?: return@update state
            if (prompt.step != MediaDownloadStep.EPISODES) return@update state
            state.copy(downloadPrompt = downloadDelegate.moveSideways(prompt, towardsEnd))
        }
    }

    fun confirmDownloadOption() {
        val prompt = _uiState.value.downloadPrompt ?: return
        val item = promptItem ?: return
        if (prompt.step == MediaDownloadStep.EPISODES) {
            when {
                prompt.episodes.isCancelFocused -> dismissDownloadPrompt()
                prompt.episodes.isConfirmFocused -> commitEpisodeSelection()
                else -> _uiState.update {
                    it.copy(downloadPrompt = downloadDelegate.toggleEpisode(prompt))
                }
            }
            return
        }
        viewModelScope.launch {
            val next = downloadDelegate.advance(prompt, item)
            _uiState.update { it.copy(downloadPrompt = next) }
        }
    }

    fun commitEpisodeSelection() {
        val prompt = _uiState.value.downloadPrompt ?: return
        if (prompt.step != MediaDownloadStep.EPISODES) return
        if (!prompt.episodes.hasSelection) return
        viewModelScope.launch {
            val next = downloadDelegate.confirmEpisodeSelection(prompt)
            _uiState.update { it.copy(downloadPrompt = next) }
        }
    }

    fun dismissDownloadPrompt() = _uiState.update { it.copy(downloadPrompt = null) }

    fun createInputHandler(
        onBack: () -> Unit,
        onItemSelect: (String) -> Unit,
        onPlay: (String) -> Unit,
        onSearch: () -> Unit
    ): InputHandler = object : InputHandler {

        private fun result(moved: Boolean): InputResult =
            if (moved) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

        private val inHeader: Boolean get() = _uiState.value.zone == MediaLibraryZone.HEADER

        override fun onUp(): InputResult = result(!inHeader && moveContent(0, -1))

        override fun onDown(): InputResult = result(if (inHeader) enterContent() else moveContent(0, 1))

        override fun onLeft(): InputResult = result(if (inHeader) moveHeader(-1) else moveContent(-1, 0))

        override fun onRight(): InputResult = result(if (inHeader) moveHeader(1) else moveContent(1, 0))

        override fun onConfirm(): InputResult {
            val state = _uiState.value
            if (inHeader) {
                if (state.headerIndex == state.searchHeaderIndex) {
                    onSearch()
                    return InputResult.HANDLED
                }
                return result(enterContent())
            }
            val item = state.focusedItem ?: return InputResult.handled(SoundType.BOUNDARY)
            play(item, onPlay, onItemSelect)
            return InputResult.HANDLED
        }

        override fun onSecondaryAction(): InputResult {
            val item = _uiState.value.focusedItem?.takeIf { !inHeader }
                ?: return InputResult.handled(SoundType.BOUNDARY)
            onItemSelect(item.detailItemId)
            return InputResult.HANDLED
        }

        override fun onSelect(): InputResult {
            if (com.nendo.argosy.ui.dualscreen.selectSwapsRoles()) return InputResult.UNHANDLED
            openMenu()
            return InputResult.HANDLED
        }

        override fun onLongConfirm(): InputResult {
            openMenu()
            return InputResult.HANDLED
        }

        override fun onBack(): InputResult {
            onBack()
            return InputResult.HANDLED
        }

        override fun onPrevTrigger(): InputResult = tabButton(-1, onBumper = false)

        override fun onNextTrigger(): InputResult = tabButton(1, onBumper = false)

        override fun onPrevSection(): InputResult = tabButton(-1, onBumper = true)

        override fun onNextSection(): InputResult = tabButton(1, onBumper = true)

        private fun tabButton(direction: Int, onBumper: Boolean): InputResult {
            if (onBumper == quickNavigation.enabled.value) return InputResult.UNHANDLED
            cycleTab(direction)
            return InputResult.HANDLED
        }
    }
}
