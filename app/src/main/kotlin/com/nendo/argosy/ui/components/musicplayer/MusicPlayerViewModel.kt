package com.nendo.argosy.ui.components.musicplayer

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.data.audiobook.AudiobookRepository
import com.nendo.argosy.data.music.analysis.TrackAnalysisStore
import com.nendo.argosy.data.music.library.MusicLibrary
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.data.preferences.NowPlayingPreferencesRepository
import com.nendo.argosy.domain.model.MusicAlbum
import com.nendo.argosy.domain.model.MusicColumnKind
import com.nendo.argosy.domain.model.MusicGrouping
import com.nendo.argosy.domain.model.MusicSourceFilter
import com.nendo.argosy.domain.model.MusicTrack
import com.nendo.argosy.ui.audio.AmbientAudioManager
import com.nendo.argosy.ui.audio.AmbientMusicSwitch
import com.nendo.argosy.ui.audio.book.AudiobookPlayer
import com.nendo.argosy.ui.components.musicplayer.book.QuickBooksController
import com.nendo.argosy.ui.components.nowplaying.currentTrackAnalysis
import com.nendo.argosy.ui.components.nowplaying.resolvedDurationMs
import com.nendo.argosy.ui.screens.music.MusicLibrarySearch
import com.nendo.argosy.ui.screens.music.MusicPlayback
import com.nendo.argosy.ui.screens.music.MusicTrackResolver
import com.nendo.argosy.ui.screens.settings.delegates.VolumeLevels
import com.nendo.argosy.ui.screens.settings.delegates.adjustInList
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.ceil

private const val TAG = "MusicPlayerVM"

@HiltViewModel
class MusicPlayerViewModel @Inject constructor(
    private val ambientAudioManager: AmbientAudioManager,
    private val controlsPreferences: ControlsPreferencesRepository,
    private val nowPlayingPreferences: NowPlayingPreferencesRepository,
    private val ambientMusicSwitch: AmbientMusicSwitch,
    private val library: MusicLibrary,
    private val musicPlayback: MusicPlayback,
    private val analysisStore: TrackAnalysisStore,
    audiobookPlayer: AudiobookPlayer,
    audiobooks: AudiobookRepository
) : ViewModel() {

    val books = QuickBooksController(audiobookPlayer, audiobooks, controlsPreferences, viewModelScope)

    private val _uiState = MutableStateFlow(MusicPlayerUiState())
    val uiState: StateFlow<MusicPlayerUiState> = _uiState.asStateFlow()

    private val resolver = MusicTrackResolver(library)
    private val librarySearch = MusicLibrarySearch(library)
    private var loadJob: Job? = null
    private var addJob: Job? = null
    private var addedQueueToken: Int? = null
    private var addedQueueSourceId: String? = null

    init {
        viewModelScope.launch {
            ambientAudioManager.playback.collect { playback ->
                _uiState.update { state ->
                    val lastTrack = (playback.tracks.size - 1).coerceAtLeast(0)
                    val sourceChanged = playback.sourceId != state.playback.sourceId
                    val followed = followPlayingFocus(
                        focus = state.trackFocus,
                        previousPlaying = state.playback.index,
                        playing = playback.index,
                        listFocused = state.focusedRow == MusicPlayerRow.TRACKS
                    )
                    val next = state.copy(
                        playback = playback,
                        trackFocus = if (sourceChanged) playback.index else followed.coerceIn(0, lastTrack),
                        trackCursor = if (sourceChanged) null else state.trackCursor
                    )
                    val rowGone = when (state.focusedRow) {
                        MusicPlayerRow.TRANSPORT, MusicPlayerRow.NOW_PLAYING, MusicPlayerRow.VOLUME -> !next.hasQueue
                        MusicPlayerRow.TRACKS -> playback.tracks.isEmpty()
                        MusicPlayerRow.ADD_TRACKS, MusicPlayerRow.AUDIOBOOKS -> false
                    }
                    if (rowGone) next.copy(focusedRow = MusicPlayerRow.ADD_TRACKS) else next
                }
            }
        }
        viewModelScope.launch {
            controlsPreferences.preferences.collect { prefs ->
                _uiState.update {
                    it.copy(
                        launcherEnabled = prefs.ambientAudioEnabled,
                        volumeLevel = prefs.ambientAudioVolume,
                        playInBackground = prefs.ambientAudioPlayInBackground
                    )
                }
            }
        }
        viewModelScope.launch {
            ambientAudioManager.playback.currentTrackAnalysis(analysisStore).collect { analysis ->
                _uiState.update { it.copy(analysis = analysis) }
            }
        }
        viewModelScope.launch {
            nowPlayingPreferences.preferences.collect { prefs ->
                _uiState.update { it.copy(nowPlaying = prefs) }
            }
        }
    }

    fun samplePosition() {
        books.samplePosition()
        val position = ambientAudioManager.positionSnapshot()
        _uiState.update {
            it.copy(
                positionMs = position?.positionMs ?: 0L,
                durationMs = it.playback.resolvedDurationMs(position)
            )
        }
    }

    fun onPageHidden() {
        if (_uiState.value.addTracks != null) closeAddTracks()
        books.closeShelf()
    }

    fun moveRow(delta: Int): Boolean {
        val state = _uiState.value
        val trackCount = state.playback.tracks.size
        val next: MusicPlayerUiState = when (state.focusedRow) {
            MusicPlayerRow.TRANSPORT -> if (delta > 0) state.copy(focusedRow = MusicPlayerRow.NOW_PLAYING) else state
            MusicPlayerRow.NOW_PLAYING -> state.copy(
                focusedRow = if (delta > 0) MusicPlayerRow.VOLUME else MusicPlayerRow.TRANSPORT
            )
            MusicPlayerRow.VOLUME -> state.copy(
                focusedRow = if (delta > 0) MusicPlayerRow.ADD_TRACKS else MusicPlayerRow.NOW_PLAYING
            )
            MusicPlayerRow.ADD_TRACKS -> when {
                delta < 0 -> if (state.hasQueue) state.copy(focusedRow = MusicPlayerRow.VOLUME) else state
                hasAudiobooks -> state.copy(focusedRow = MusicPlayerRow.AUDIOBOOKS)
                else -> state.enteringTracks()
            }
            MusicPlayerRow.AUDIOBOOKS ->
                if (delta < 0) state.copy(focusedRow = MusicPlayerRow.ADD_TRACKS) else state.enteringTracks()
            MusicPlayerRow.TRACKS -> {
                val target = state.trackFocus + delta
                val above = if (hasAudiobooks) MusicPlayerRow.AUDIOBOOKS else MusicPlayerRow.ADD_TRACKS
                when {
                    target < 0 -> state.copy(focusedRow = above, trackCursor = state.leavingCursor())
                    target >= trackCount -> state
                    else -> state.copy(trackFocus = target)
                }
            }
        }
        if (next == state) return false
        _uiState.update { current ->
            current.copy(focusedRow = next.focusedRow, trackFocus = next.trackFocus, trackCursor = next.trackCursor)
        }
        return true
    }

    private val hasAudiobooks: Boolean get() = books.state.value.isSignedIn

    private fun MusicPlayerUiState.enteringTracks(): MusicPlayerUiState {
        if (playback.tracks.isEmpty()) return this
        return copy(
            focusedRow = MusicPlayerRow.TRACKS,
            trackFocus = trackListEntryFocus(
                cursor = trackCursor,
                playingIndex = playback.index,
                sourceId = playback.sourceId,
                trackCount = playback.tracks.size
            )
        )
    }

    fun openAudiobooks() {
        _uiState.update { it.copy(focusedRow = MusicPlayerRow.AUDIOBOOKS) }
        books.openShelf()
    }

    private fun MusicPlayerUiState.leavingCursor(): TrackListCursor =
        TrackListCursor(position = trackFocus, playingIndex = playback.index, sourceId = playback.sourceId)

    fun leaveTrackList(): Boolean {
        val state = _uiState.value
        if (state.focusedRow != MusicPlayerRow.TRACKS) return false
        _uiState.update {
            it.copy(
                focusedRow = if (it.hasQueue) MusicPlayerRow.TRANSPORT else MusicPlayerRow.ADD_TRACKS,
                trackCursor = it.leavingCursor()
            )
        }
        return true
    }

    fun moveHorizontal(delta: Int): Boolean {
        val state = _uiState.value
        return when (state.focusedRow) {
            MusicPlayerRow.TRANSPORT -> {
                val buttons = transportButtons(withPlaylist = false)
                _uiState.update { it.copy(transportButton = buttons.stepFrom(it.transportButton, delta)) }
                true
            }
            MusicPlayerRow.VOLUME -> stepVolume(delta)
            MusicPlayerRow.TRACKS -> delta < 0 && leaveTrackList()
            MusicPlayerRow.ADD_TRACKS, MusicPlayerRow.AUDIOBOOKS, MusicPlayerRow.NOW_PLAYING -> false
        }
    }

    fun focusNowPlayingLink() {
        _uiState.update { it.copy(focusedRow = MusicPlayerRow.NOW_PLAYING) }
    }

    fun focusTransport(button: MusicTransportButton) {
        _uiState.update { it.copy(focusedRow = MusicPlayerRow.TRANSPORT, transportButton = button) }
    }

    fun focusVolume() {
        _uiState.update { it.copy(focusedRow = MusicPlayerRow.VOLUME) }
    }

    fun toggleMusicEnabled(): Boolean {
        val enabled = !_uiState.value.launcherEnabled
        setMusicEnabled(enabled)
        return enabled
    }

    fun setMusicEnabled(enabled: Boolean) {
        _uiState.update { it.copy(launcherEnabled = enabled) }
        viewModelScope.launch {
            controlsPreferences.setAmbientAudioEnabled(enabled)
            ambientAudioManager.setEnabled(enabled)
            if (enabled) ambientAudioManager.fadeIn() else ambientAudioManager.fadeOut()
        }
    }

    fun stepVolume(delta: Int): Boolean {
        val state = _uiState.value
        if (!state.launcherEnabled) return false
        val next = adjustInList(state.volumeLevel, VolumeLevels.AMBIENT_AUDIO, delta) ?: return false
        applyVolumeLevel(next)
        return true
    }

    fun setVolumeFraction(fraction: Float) {
        if (!_uiState.value.launcherEnabled) return
        val levels = VolumeLevels.AMBIENT_AUDIO
        val index = (ceil(fraction.coerceIn(0f, 1f) * levels.size).toInt() - 1).coerceIn(0, levels.lastIndex)
        applyVolumeLevel(levels[index])
    }

    private fun applyVolumeLevel(level: Int) {
        _uiState.update { it.copy(volumeLevel = level) }
        viewModelScope.launch {
            controlsPreferences.setAmbientAudioVolume(level)
            ambientAudioManager.setVolume(level)
        }
    }

    fun confirmRow(): Boolean {
        val state = _uiState.value
        when (state.focusedRow) {
            MusicPlayerRow.TRANSPORT -> return activateTransport(state.transportButton)
            MusicPlayerRow.VOLUME -> toggleMusicEnabled()
            MusicPlayerRow.ADD_TRACKS -> openAddTracks()
            MusicPlayerRow.AUDIOBOOKS -> openAudiobooks()
            MusicPlayerRow.TRACKS -> playTrack(state.trackFocus)
            MusicPlayerRow.NOW_PLAYING -> Unit
        }
        return true
    }

    fun playTrack(position: Int) {
        _uiState.update { it.copy(focusedRow = MusicPlayerRow.TRACKS, trackFocus = position) }
        viewModelScope.launch {
            ensureEnabled()
            ambientAudioManager.playAt(position)
        }
    }

    fun activateTransport(button: MusicTransportButton): Boolean {
        when (button) {
            MusicTransportButton.PREVIOUS -> skipPrevious()
            MusicTransportButton.PLAY_PAUSE -> togglePlayPause()
            MusicTransportButton.NEXT -> return skipNext()
            MusicTransportButton.SHUFFLE -> toggleShuffle()
            MusicTransportButton.ADD_TO_PLAYLIST -> return false
            MusicTransportButton.REPEAT -> {
                val next = _uiState.value.playback.repeat.next
                viewModelScope.launch { ambientMusicSwitch.setRepeat(next) }
            }
            MusicTransportButton.BACKGROUND -> togglePlayInBackground()
        }
        return true
    }

    fun togglePlayInBackground() {
        val next = !_uiState.value.playInBackground
        _uiState.update { it.copy(playInBackground = next) }
        viewModelScope.launch { ambientMusicSwitch.setPlayInBackground(next) }
    }

    fun togglePlayPause() {
        if (_uiState.value.isAudible) {
            ambientAudioManager.pause()
            return
        }
        viewModelScope.launch {
            ensureEnabled()
            ambientAudioManager.play()
        }
    }

    fun skipNext(): Boolean {
        if (!_uiState.value.launcherEnabled) return false
        return ambientAudioManager.skipNext()
    }

    fun skipPrevious() {
        if (!_uiState.value.launcherEnabled) return
        ambientAudioManager.skipPrevious()
    }

    fun toggleShuffle() {
        val next = !_uiState.value.playback.shuffle
        viewModelScope.launch { ambientMusicSwitch.setShuffle(next) }
    }

    private suspend fun ensureEnabled() = ambientMusicSwitch.ensureEnabled()

    fun openAddTracks() {
        loadJob?.cancel()
        addJob?.cancel()
        _uiState.update { it.copy(focusedRow = MusicPlayerRow.ADD_TRACKS, addTracks = MusicAddTracksUi()) }
        loadRecent()
    }

    fun closeAddTracks() {
        addJob?.cancel()
        loadJob?.cancel()
        _uiState.update { it.copy(addTracks = null) }
    }

    fun moveAddTracks(dx: Int, dy: Int): Boolean {
        var moved = false
        _uiState.update { state ->
            val view = state.addTracks ?: return@update state
            val next = view.focusAfter(dx, dy, ComponentDefaults.MusicPlayer.addTracksColumns)
            moved = next != null
            when {
                next == null -> state
                next.zone == AddTracksZone.KINDS ->
                    state.copy(addTracks = view.copy(focus = next, kind = MusicAddTracksUi.KINDS[next.index]))
                else -> state.copy(addTracks = view.copy(focus = next))
            }
        }
        return moved
    }

    fun selectAddTracksKind(index: Int) {
        val kinds = MusicAddTracksUi.KINDS
        if (index !in kinds.indices) return
        updateAddTracks { it.copy(kind = kinds[index], focus = AddTracksFocus(AddTracksZone.KINDS, index)) }
    }

    fun setAddTracksDraft(text: String) {
        updateAddTracks { it.copy(draft = text) }
    }

    fun openAddTracksKeyboard() {
        updateAddTracks { it.copy(focus = AddTracksFocus(AddTracksZone.SEARCH), keyboardOpen = true) }
    }

    fun closeAddTracksKeyboard() {
        updateAddTracks { it.copy(keyboardOpen = false) }
    }

    fun submitAddTracksSearch() {
        val view = _uiState.value.addTracks ?: return
        val query = view.draft.trim()
        updateAddTracks { it.copy(query = query, kind = null, keyboardOpen = false, nothingPlayable = false) }
        if (query.isEmpty()) loadRecent() else loadHits(query)
    }

    /**
     * Confirm on the focused stop of the Add Tracks view. False when the header holds focus,
     * which the input handler owns.
     */
    fun confirmAddTracks(): Boolean {
        val view = _uiState.value.addTracks ?: return false
        when (view.focus.zone) {
            AddTracksZone.HEADER -> return false
            AddTracksZone.SEARCH -> openAddTracksKeyboard()
            AddTracksZone.KINDS -> Unit
            AddTracksZone.GRID -> confirmAddTracksItem(view.focus.index)
        }
        return true
    }

    fun confirmAddTracksItem(index: Int) {
        val view = _uiState.value.addTracks ?: return
        updateAddTracks { it.copy(focus = AddTracksFocus(AddTracksZone.GRID, index)) }
        if (view.status == AddTracksStatus.FAILED) {
            if (view.isSearching) loadHits(view.query) else loadRecent()
            return
        }
        view.items.getOrNull(index)?.let(::add)
    }

    private fun add(item: AddTracksItem) {
        if (_uiState.value.addTracks?.pendingKey != null) return
        addJob = viewModelScope.launch {
            if (item is AddTracksItem.Launcher) {
                ensureEnabled()
                ambientAudioManager.activateLauncher()
                closeAddTracks()
                return@launch
            }
            updateAddTracks { it.copy(pendingKey = item.key, nothingPlayable = false) }
            val tracks = attempt("Tracks for ${item.key}") { tracksOf(item) }.orEmpty()
            if (tracks.isEmpty()) {
                updateAddTracks { it.copy(pendingKey = null, nothingPlayable = true) }
                return@launch
            }
            if (enqueue(item, tracks)) closeAddTracks() else updateAddTracks { it.copy(pendingKey = null) }
        }
    }

    private suspend fun tracksOf(item: AddTracksItem): List<MusicTrack> = when (item) {
        AddTracksItem.Launcher -> emptyList()
        is AddTracksItem.Album -> withContext(Dispatchers.IO) { library.albumTracks(item.album) }
        is AddTracksItem.Hit -> resolver.columnTracks(item.hit.column, item.hit.kind.grouping, MusicSourceFilter.ALL)
    }

    private suspend fun enqueue(item: AddTracksItem, tracks: List<MusicTrack>): Boolean {
        val token = addedQueueToken
        val playing = ambientAudioManager.playback.value
        if (token != null && playing.tracks.isNotEmpty() && playing.sourceId == addedQueueSourceId) {
            val before = playing.tracks.size
            musicPlayback.append(token, tracks)
            if (ambientAudioManager.playback.value.tracks.size > before) return true
        }
        val sourceId = when (item) {
            is AddTracksItem.Hit -> item.hit.column.key
            else -> item.key
        }
        val started = musicPlayback.start(sourceId, labelOf(item), tracks, 0)
        addedQueueToken = started
        addedQueueSourceId = sourceId.takeIf { started != null }
        return started != null
    }

    private fun labelOf(item: AddTracksItem): String? = when (item) {
        AddTracksItem.Launcher -> null
        is AddTracksItem.Album -> item.album.title
        is AddTracksItem.Hit -> item.hit.column.title
    }

    private fun loadRecent() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            updateAddTracks { it.copy(status = AddTracksStatus.LOADING) }
            val recent = attempt("Recent music") {
                listOf(AddTracksItem.Launcher) + recentAlbums().map { AddTracksItem.Album(it) }
            }
            updateAddTracks { view -> view.loaded(recent != null) { it.copy(recent = recent.orEmpty()) } }
        }
    }

    private fun loadHits(query: String) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            updateAddTracks { it.copy(status = AddTracksStatus.LOADING) }
            val hits = attempt("Music search") { if (hasSources()) librarySearch.search(query) else emptyList() }
            updateAddTracks { view -> view.loaded(hits != null) { it.copy(hits = hits.orEmpty()) } }
        }
    }

    private fun MusicAddTracksUi.loaded(ok: Boolean, fill: (MusicAddTracksUi) -> MusicAddTracksUi): MusicAddTracksUi {
        val filled = fill(this).copy(status = if (ok) AddTracksStatus.READY else AddTracksStatus.FAILED)
        val keepsFocus = filled.focus.zone == AddTracksZone.HEADER || filled.keyboardOpen || filled.stopCount == 0
        return if (keepsFocus) filled else filled.copy(focus = AddTracksFocus(AddTracksZone.GRID))
    }

    private suspend fun hasSources(): Boolean = library.configuredSources().first().isNotEmpty()

    private suspend fun recentAlbums(): List<MusicAlbum> {
        if (!hasSources()) return emptyList()
        return withContext(Dispatchers.IO) {
            val page = library.columns(MusicGrouping.ALBUMS, MusicSourceFilter.ALL)
            val recent = page.columns.firstOrNull { it.kind == MusicColumnKind.RECENT } ?: return@withContext emptyList()
            library.contents(recent.key, MusicGrouping.ALBUMS, MusicSourceFilter.ALL)?.albums.orEmpty()
        }
    }

    private suspend fun <T> attempt(what: String, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "$what failed: ${e.message}")
        null
    }

    private fun updateAddTracks(transform: (MusicAddTracksUi) -> MusicAddTracksUi) {
        _uiState.update { state -> state.copy(addTracks = state.addTracks?.let(transform)) }
    }
}
