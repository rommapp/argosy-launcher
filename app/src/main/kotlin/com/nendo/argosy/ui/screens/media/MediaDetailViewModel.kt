package com.nendo.argosy.ui.screens.media

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.media.MediaAvailabilityVerifier
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.repository.MediaRepository
import com.nendo.argosy.domain.usecase.media.GetRelatedMediaUseCase
import com.nendo.argosy.ui.detail.DetailZone
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.media.delegates.MediaDownloadDelegate
import com.nendo.argosy.ui.screens.media.delegates.MediaDownloadPromptOutcome
import com.nendo.argosy.ui.screens.media.delegates.MediaSeriesDelegate
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

private const val PLAY_TARGET_WAIT_MS = 10_000L

@HiltViewModel
class MediaDetailViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaRepository: MediaRepository,
    private val seriesDelegate: MediaSeriesDelegate,
    private val downloadDelegate: MediaDownloadDelegate,
    private val availabilityVerifier: MediaAvailabilityVerifier,
    private val getRelatedMedia: GetRelatedMediaUseCase,
    private val gradientExtractionDelegate: com.nendo.argosy.ui.screens.common.GradientExtractionDelegate,
    displayPreferencesRepository: DisplayPreferencesRepository
) : ViewModel() {

    private val companionOwner = com.nendo.argosy.ui.dualscreen.SlotOwner.of("media.detail", this)
    private var isDescribing = false

    private val _uiState = MutableStateFlow(MediaDetailUiState())
    val uiState: StateFlow<MediaDetailUiState> = _uiState.asStateFlow()

    private val _backdropSettings = MutableStateFlow(MediaBackdropSettings())
    val backdropSettings: StateFlow<MediaBackdropSettings> = _backdropSettings.asStateFlow()

    private val watchStateVersion = MutableStateFlow(0)

    private var loadedItemId: String? = null
    private var openedSeasonId: String? = null
    private var menuTarget: MediaItemUi? = null
    private var itemJob: Job? = null
    private var seasonsJob: Job? = null
    private var episodesJob: Job? = null
    private var downloadJob: Job? = null
    private var playJob: Job? = null
    private var extrasJob: Job? = null

    init {
        observeGradients()
        viewModelScope.launch {
            displayPreferencesRepository.preferences.collect { prefs ->
                _backdropSettings.value = MediaBackdropSettings(
                    saturation = prefs.backgroundSaturation,
                    opacity = prefs.backgroundOpacity
                )
            }
        }
        viewModelScope.launch {
            mediaRepository.observeDownloadProgress().collect { transfers ->
                _uiState.update { it.copy(transfers = transfers) }
            }
        }
    }

    /**
     * Opens the title the route names, and only the first one it names: More Like This swaps the
     * title without the route changing, and a later call must not drag the screen back.
     */
    fun load(itemId: String) {
        if (loadedItemId != null) return
        openItem(itemId)
    }

    private fun openItem(itemId: String) {
        if (loadedItemId == itemId) return
        loadedItemId = itemId
        openedSeasonId = null
        menuTarget = null
        listOf(itemJob, seasonsJob, episodesJob, downloadJob, playJob, extrasJob).forEach { it?.cancel() }
        itemJob = null
        seasonsJob = null
        episodesJob = null
        downloadJob = null
        playJob = null
        extrasJob = null
        _uiState.update { MediaDetailUiState(isLoading = true, narrow = it.narrow, transfers = it.transfers) }

        availabilityVerifier.verifyOnOpen()
        itemJob = viewModelScope.launch {
            combine(
                mediaRepository.observeItem(itemId),
                mediaRepository.observeUserData(itemId),
                availabilityVerifier.availability
            ) { entity, userData, verified ->
                entity?.toMediaItemUi(
                    mediaRepository,
                    userData,
                    verified,
                    gradientExtractionDelegate.mediaGradients.value
                )
            }.collect { item -> applyItem(itemId, item) }
        }
    }

    private fun applyItem(itemId: String, item: MediaItemUi?) {
        if (itemId != loadedItemId) return
        if (item == null) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = context.getString(R.string.media_detail_item_missing)
                )
            }
            return
        }
        val mode = if (item.isSeries) MediaDetailMode.SERIES else MediaDetailMode.MOVIE
        _uiState.update { state ->
            val applied = state.copy(item = item, mode = mode, isLoading = false, errorMessage = null)
            if (state.item != null) {
                applied
            } else {
                applied.copy(focus = applied.layout.entryFocus())
            }
        }
        if (mode == MediaDetailMode.SERIES && seasonsJob == null) observeSeasons(itemId)
        if (downloadJob == null) observeDownloadSummary(item)
        if (extrasJob == null) loadExtras(itemId)
        publishCompanionDetail()
    }

    private fun MediaDetailLayout.entryFocus(): MediaDetailFocus =
        MediaDetailFocus(MediaDetailSection.OVERVIEW, DetailZone.SECTION, entryIndex(MediaDetailSection.OVERVIEW))

    fun republishCompanionDetail() {
        isDescribing = true
        publishCompanionDetail()
    }

    private fun publishCompanionDetail() {
        if (!isDescribing) return
        DualScreenManagerHolder.instance?.setCompanionDetail(
            companionOwner,
            _uiState.value.item?.toCompanionDetail(context)
        )
    }

    fun clearCompanionDetail() {
        isDescribing = false
        DualScreenManagerHolder.instance?.setCompanionDetail(companionOwner, null)
    }

    fun onPosterLoaded(itemId: String, bitmap: android.graphics.Bitmap) {
        gradientExtractionDelegate.extractForMedia(viewModelScope, itemId, bitmap)
    }

    private fun observeGradients() {
        viewModelScope.launch {
            gradientExtractionDelegate.mediaGradients.collect { gradients ->
                if (gradients.isEmpty()) return@collect
                _uiState.update { state ->
                    state.copy(
                        similar = state.similar.map { item ->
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

    private fun loadExtras(itemId: String) {
        extrasJob = viewModelScope.launch {
            val entity = mediaRepository.getItem(itemId) ?: return@launch
            val cast = mediaRepository.getCredits(itemId)
                .distinctBy { it.personId }
                .map { it.toCastUi(mediaRepository) }
            val related = getRelatedMedia(entity)
            gradientExtractionDelegate.loadPersistedMediaGradients(
                viewModelScope,
                related.map { it.itemId }
            )
            val gradients = gradientExtractionDelegate.mediaGradients.value
            val similar = related.map {
                it.toMediaItemUi(mediaRepository, null, emptyMap(), gradients)
            }
            if (itemId != loadedItemId) return@launch
            _uiState.update { it.copy(cast = cast, similar = similar) }
        }
    }

    private fun observeDownloadSummary(item: MediaItemUi) {
        downloadJob = viewModelScope.launch {
            combine(
                downloadDelegate.pendingCount(item.itemId, item.isSeries),
                availabilityVerifier.availability
            ) { pending, _ -> pending }.collect { pending ->
                if (item.itemId != loadedItemId) return@collect
                val current = _uiState.value.item ?: item
                val summary = downloadDelegate.summaryFor(current, pending)
                _uiState.update { it.copy(downloadSummary = summary) }
            }
        }
    }

    private fun refreshDownloadSummary() {
        val item = _uiState.value.item ?: return
        viewModelScope.launch {
            val pending = _uiState.value.downloadSummary.pending
            val summary = downloadDelegate.summaryFor(item, pending)
            _uiState.update { it.copy(downloadSummary = summary) }
        }
    }

    /**
     * Raises the download choice for [target]: the quality question for a film or one episode, the
     * episode chooser for a show.
     */
    fun openDownloadPrompt(target: MediaItemUi? = _uiState.value.item) {
        if (target == null) return
        viewModelScope.launch {
            when (val outcome = downloadDelegate.openPrompt(target)) {
                is MediaDownloadPromptOutcome.Ready ->
                    _uiState.update { it.copy(downloadPrompt = outcome.prompt) }
                is MediaDownloadPromptOutcome.Refused ->
                    _uiState.update { it.copy(episodesErrorMessage = outcome.reason) }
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

    fun confirmDownloadOption() {
        val state = _uiState.value
        val prompt = state.downloadPrompt ?: return
        val item = state.item ?: return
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
            if (next == null) refreshDownloadSummary()
        }
    }

    fun moveDownloadSideways(towardsEnd: Boolean) {
        _uiState.update { state ->
            val prompt = state.downloadPrompt ?: return@update state
            if (prompt.step != MediaDownloadStep.EPISODES) return@update state
            state.copy(downloadPrompt = downloadDelegate.moveSideways(prompt, towardsEnd))
        }
    }

    fun commitEpisodeSelection() {
        val prompt = _uiState.value.downloadPrompt ?: return
        if (prompt.step != MediaDownloadStep.EPISODES) return
        if (!prompt.episodes.hasSelection) return
        viewModelScope.launch {
            val next = downloadDelegate.confirmEpisodeSelection(prompt)
            _uiState.update { it.copy(downloadPrompt = next) }
            if (next == null) refreshDownloadSummary()
        }
    }

    fun dismissDownloadPrompt() {
        _uiState.update { it.copy(downloadPrompt = null) }
    }

    /**
     * Raises Options over what is focused: the episode while an episode row holds focus, the title
     * anywhere else.
     */
    fun openMenu() {
        val state = _uiState.value
        val item = state.item ?: return
        val episode = state.focusedEpisode
        val target = episode ?: item
        menuTarget = target
        val menuContext = if (episode != null) {
            MediaMenuContext(
                target = MediaMenuTarget.EPISODE,
                isDownloaded = episode.isDownloaded,
                canDownloadSeason = state.episodes.any { !it.isDownloaded },
                seasonHasDownloads = state.episodes.any { it.isDownloaded }
            )
        } else {
            MediaMenuContext(
                target = MediaMenuTarget.TITLE,
                isSeries = item.isSeries,
                isDownloaded = state.downloadSummary.downloaded > 0,
                canStartOver = state.playTarget?.hasResumePosition == true,
                canRefreshEpisodes = item.isSeries && state.selectedSeason != null,
                hasLibrary = item.libraryId != null
            )
        }
        _uiState.update {
            it.copy(
                menu = MediaMenuState(
                    targetItemId = target.itemId,
                    title = target.title,
                    subtitle = menuSubtitleFor(target, item),
                    target = menuContext.target,
                    targetIsSeries = target.isSeries,
                    actions = buildMediaMenu(menuContext),
                    targetPlayed = target.played,
                    targetIsFavorite = target.isFavorite
                )
            )
        }
    }

    private fun menuSubtitleFor(target: MediaItemUi, item: MediaItemUi): String? =
        if (target.itemId == item.itemId) item.year?.toString() else target.episodeLabel(context) ?: item.title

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

    fun dismissMenu() {
        _uiState.update { it.copy(menu = null) }
    }

    @Suppress("CyclomaticComplexMethod")
    fun confirmMenuOption(
        onNavigateToLibrary: (String) -> Unit,
        onPlay: (itemId: String, startOver: Boolean) -> Unit
    ) {
        val state = _uiState.value
        val menu = state.menu ?: return
        if (menu.isBusy) return
        val item = state.item ?: return
        val target = menuTarget ?: item
        when (menu.focusedAction) {
            MediaMenuAction.StartOver -> {
                dismissMenu()
                state.playTarget?.let { onPlay(it.itemId, true) }
            }
            MediaMenuAction.ToggleWatched -> {
                setPlayed(menu.targetItemId, !menu.targetPlayed)
                dismissMenu()
            }
            MediaMenuAction.ToggleFavorite -> {
                setFavorite(menu.targetItemId, !menu.targetIsFavorite)
                dismissMenu()
            }
            MediaMenuAction.Download -> {
                dismissMenu()
                openDownloadPrompt(target)
            }
            MediaMenuAction.RemoveDownloads -> {
                dismissMenu()
                viewModelScope.launch {
                    val prompt = downloadDelegate.openRemovalPrompt(target)
                    _uiState.update { it.copy(downloadPrompt = prompt) }
                }
            }
            MediaMenuAction.DownloadSeason -> {
                dismissMenu()
                val ids = state.episodes.filter { !it.isDownloaded }.map { it.itemId }
                viewModelScope.launch {
                    val prompt = downloadDelegate.openBatchPrompt(item.title, ids)
                    _uiState.update { it.copy(downloadPrompt = prompt) }
                }
            }
            MediaMenuAction.RemoveSeasonDownloads -> {
                dismissMenu()
                val ids = state.episodes.filter { it.isDownloaded }.map { it.itemId }
                _uiState.update {
                    it.copy(downloadPrompt = downloadDelegate.openBatchRemovalPrompt(item.title, ids))
                }
            }
            MediaMenuAction.RefreshSeries -> refreshFromServer()
            MediaMenuAction.GoToLibrary -> {
                val libraryId = item.libraryId ?: return
                dismissMenu()
                onNavigateToLibrary(libraryId)
            }
            MediaMenuAction.OpenDetails, MediaMenuAction.RefreshLibrary, null -> dismissMenu()
        }
    }

    private fun refreshFromServer() {
        val state = _uiState.value
        val seriesId = state.item?.itemId ?: return
        val seasonId = state.selectedSeason?.itemId ?: return
        _uiState.update { it.copy(menu = it.menu?.copy(isBusy = true)) }
        viewModelScope.launch {
            val failure = seriesDelegate.refreshEpisodes(seriesId, seasonId)
            _uiState.update { it.copy(menu = null, episodesErrorMessage = failure) }
        }
    }

    private fun setPlayed(itemId: String, played: Boolean) {
        viewModelScope.launch {
            mediaRepository.setPlayed(itemId, played)
            watchStateVersion.update { it + 1 }
        }
    }

    private fun setFavorite(itemId: String, isFavorite: Boolean) {
        viewModelScope.launch { mediaRepository.setFavorite(itemId, isFavorite) }
    }

    private fun observeSeasons(seriesId: String) {
        seasonsJob = viewModelScope.launch {
            _uiState.update { it.seasonsRefreshStarted() }
            launch {
                val arrived = seriesDelegate.refreshSeasons(seriesId)
                if (seriesId != loadedItemId) return@launch
                _uiState.update { it.seasonsRefreshEnded(arrived) }
            }
            seriesDelegate.seasonsFlow(seriesId).collect { seasons ->
                if (seriesId != loadedItemId) return@collect
                val previousSeasonId = _uiState.value.selectedSeason?.itemId
                val index = seasons.indexOfFirst { it.itemId == previousSeasonId }.takeIf { it >= 0 } ?: 0
                _uiState.update { it.withSeasons(seasons, index) }
                seasons.getOrNull(index)?.let { openSeason(seriesId, it.itemId) }
            }
        }
    }

    private fun openSeason(seriesId: String, seasonId: String) {
        if (openedSeasonId == seasonId && episodesJob?.isActive == true) return
        openedSeasonId = seasonId
        episodesJob?.cancel()
        _uiState.update { it.copy(isLoadingEpisodes = true, episodesErrorMessage = null) }
        episodesJob = viewModelScope.launch {
            launch {
                val failure = seriesDelegate.refreshEpisodes(seriesId, seasonId)
                if (seasonId != openedSeasonId) return@launch
                _uiState.update { it.copy(isLoadingEpisodes = false, episodesErrorMessage = failure) }
            }
            seriesDelegate.episodesFlow(seasonId, watchStateVersion).collect { episodes ->
                if (seasonId != openedSeasonId) return@collect
                _uiState.update { it.copy(episodes = episodes, isLoadingEpisodes = false) }
            }
        }
    }

    /**
     * Opens the season at [index], wrapping, and leaves focus where it is. The episode list empties
     * until the season's own episodes arrive.
     */
    fun selectSeason(index: Int) {
        val state = _uiState.value
        if (state.seasons.isEmpty()) return
        val target = index.mod(state.seasons.size)
        if (target == state.seasonIndex && state.episodes.isNotEmpty()) return
        val seriesId = state.item?.itemId ?: return
        _uiState.update { it.copy(seasonIndex = target, episodes = emptyList()) }
        openSeason(seriesId, state.seasons[target].itemId)
    }

    fun setNarrow(narrow: Boolean) {
        _uiState.update { if (it.narrow == narrow) it else it.copy(narrow = narrow) }
    }

    private fun applyFocus(focus: MediaDetailFocus) {
        _uiState.update { it.copy(focus = focus.within(it.layout)) }
    }

    /**
     * Applies one d-pad press. False when the press moves nothing.
     */
    fun moveFocus(dx: Int, dy: Int): Boolean {
        val state = _uiState.value
        return when (val move = state.focus.moved(dx, dy, state.layout)) {
            is MediaFocusMove.Focus -> { applyFocus(move.focus); true }
            is MediaFocusMove.Season -> { selectSeason(state.seasonIndex + move.delta); true }
            MediaFocusMove.None -> false
        }
    }

    fun stepRail(delta: Int): Boolean {
        val state = _uiState.value
        val next = state.focus.steppedAlongRail(delta, state.layout) ?: return false
        applyFocus(next)
        return true
    }

    /**
     * Puts focus on [section]'s rail row, as a tap on that row does.
     */
    fun focusRail(section: MediaDetailSection) {
        applyFocus(_uiState.value.layout.railFocus(section))
    }

    private fun focusStop(section: MediaDetailSection, index: Int) {
        applyFocus(MediaDetailFocus(section, DetailZone.SECTION, index))
    }

    /**
     * A tap on an Overview stop: focus it and run it.
     */
    fun tapOverviewStop(
        stop: MediaOverviewStop,
        onPlay: (itemId: String, startOver: Boolean) -> Unit
    ) {
        val index = _uiState.value.layout.overviewStops.indexOf(stop)
        if (index < 0) return
        focusStop(MediaDetailSection.OVERVIEW, index)
        runOverviewStop(stop, onPlay)
    }

    private fun runOverviewStop(
        stop: MediaOverviewStop,
        onPlay: (itemId: String, startOver: Boolean) -> Unit
    ) {
        when (stop) {
            MediaOverviewStop.OPTIONS -> openMenu()
            MediaOverviewStop.FAVORITE -> toggleFavorite()
            MediaOverviewStop.DOWNLOAD -> openDownloadPrompt()
            MediaOverviewStop.PLAY -> playPrimary(onPlay)
            MediaOverviewStop.DESCRIPTION -> Unit
        }
    }

    fun tapSeason(index: Int) {
        focusStop(MediaDetailSection.EPISODES, 0)
        selectSeason(index)
    }

    fun tapEpisode(row: Int, onPlay: (itemId: String, startOver: Boolean) -> Unit) {
        val state = _uiState.value
        val episode = state.episodes.getOrNull(row) ?: return
        focusStop(MediaDetailSection.EPISODES, row + state.layout.seasonStripStops)
        onPlay(episode.itemId, false)
    }

    fun longPressEpisode(row: Int) {
        focusStop(MediaDetailSection.EPISODES, row + _uiState.value.layout.seasonStripStops)
        openMenu()
    }

    fun tapCast(index: Int) {
        focusStop(MediaDetailSection.CAST, index)
    }

    /**
     * Opens the title a More Like This tile names, replacing this screen's subject.
     */
    fun tapSimilar(index: Int) {
        val target = _uiState.value.similar.getOrNull(index) ?: return
        openItem(target.itemId)
    }

    fun toggleFavorite() {
        val item = _uiState.value.item ?: return
        setFavorite(item.itemId, !item.isFavorite)
    }

    fun dismissResumePrompt() {
        _uiState.update { it.copy(resumePrompt = null) }
    }

    /**
     * Plays what Play points at. A press on a show whose episodes have not arrived is held for the
     * first target the season produces.
     */
    fun playPrimary(onPlay: (itemId: String, startOver: Boolean) -> Unit) {
        val state = _uiState.value
        state.playTarget?.let {
            onPlay(it.itemId, false)
            return
        }
        if (state.mode != MediaDetailMode.SERIES || playJob?.isActive == true) return
        playJob = viewModelScope.launch {
            val target = withTimeoutOrNull(PLAY_TARGET_WAIT_MS) {
                uiState.mapNotNull { it.playTarget }.first()
            } ?: return@launch
            onPlay(target.itemId, false)
        }
    }

    private fun confirmFocused(onPlay: (itemId: String, startOver: Boolean) -> Unit): InputResult {
        val state = _uiState.value
        val focus = state.shownFocus
        val layout = state.layout
        if (focus.zone == DetailZone.RAIL) {
            return if (moveFocus(1, 0)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
        }
        return when (focus.section) {
            MediaDetailSection.OVERVIEW -> {
                val stop = layout.overviewStop(focus) ?: return InputResult.handled(SoundType.BOUNDARY)
                if (stop == MediaOverviewStop.DESCRIPTION) return InputResult.handled(SoundType.SILENT)
                runOverviewStop(stop, onPlay)
                InputResult.HANDLED
            }
            MediaDetailSection.EPISODES -> {
                if (layout.onSeasonStrip(focus)) {
                    return if (moveFocus(0, 1)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
                }
                val episode = state.focusedEpisode ?: return InputResult.handled(SoundType.BOUNDARY)
                onPlay(episode.itemId, false)
                InputResult.HANDLED
            }
            MediaDetailSection.CAST -> InputResult.handled(SoundType.SILENT)
            MediaDetailSection.SIMILAR -> {
                val target = state.focusedSimilar ?: return InputResult.handled(SoundType.BOUNDARY)
                openItem(target.itemId)
                InputResult.HANDLED
            }
        }
    }

    fun createInputHandler(
        onBack: () -> Unit,
        onPlay: (itemId: String, startOver: Boolean) -> Unit
    ): InputHandler = object : InputHandler {

        private fun moved(dx: Int, dy: Int): InputResult =
            if (moveFocus(dx, dy)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

        override fun onUp(): InputResult = moved(0, -1)

        override fun onDown(): InputResult = moved(0, 1)

        override fun onLeft(): InputResult = moved(-1, 0)

        override fun onRight(): InputResult = moved(1, 0)

        override fun onConfirm(): InputResult = confirmFocused(onPlay)

        override fun onLongConfirm(): InputResult {
            openMenu()
            return InputResult.HANDLED
        }

        override fun onSecondaryAction(): InputResult {
            toggleFavorite()
            return InputResult.HANDLED
        }

        override fun onSelect(): InputResult {
            if (com.nendo.argosy.ui.dualscreen.selectSwapsRoles()) return InputResult.UNHANDLED
            openMenu()
            return InputResult.HANDLED
        }

        override fun onPrevSection(): InputResult =
            if (stepRail(-1)) InputResult.handled(SoundType.SECTION_CHANGE) else InputResult.handled(SoundType.BOUNDARY)

        override fun onNextSection(): InputResult =
            if (stepRail(1)) InputResult.handled(SoundType.SECTION_CHANGE) else InputResult.handled(SoundType.BOUNDARY)

        override fun onBack(): InputResult {
            val state = _uiState.value
            val out = state.focus.steppedOut(state.layout)
            if (out != null) applyFocus(out) else onBack()
            return InputResult.HANDLED
        }
    }
}
