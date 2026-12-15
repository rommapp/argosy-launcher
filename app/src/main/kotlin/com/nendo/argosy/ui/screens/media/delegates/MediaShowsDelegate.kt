package com.nendo.argosy.ui.screens.media.delegates

import com.nendo.argosy.data.media.MediaAvailabilityVerifier
import com.nendo.argosy.data.repository.MediaRepository
import com.nendo.argosy.domain.model.MediaPlayTarget
import com.nendo.argosy.domain.usecase.media.ResolveMediaPlayTargetUseCase
import com.nendo.argosy.ui.screens.home.ColumnsState
import com.nendo.argosy.ui.screens.media.MediaItemUi
import com.nendo.argosy.ui.screens.media.MediaLibraryUiState
import com.nendo.argosy.ui.screens.media.MediaLibraryView
import com.nendo.argosy.ui.screens.media.MediaLibraryZone
import com.nendo.argosy.ui.screens.media.buildShowColumns
import com.nendo.argosy.ui.screens.media.toMediaItemUi
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The Shows view of the media library: the column cursor, the episodes of the focused show, and
 * which episode a show plays from.
 */
class MediaShowsDelegate(
    private val state: MutableStateFlow<MediaLibraryUiState>,
    private val scope: CoroutineScope,
    private val mediaRepository: MediaRepository,
    private val availabilityVerifier: MediaAvailabilityVerifier,
    private val resolveMediaPlayTarget: ResolveMediaPlayTargetUseCase
) {
    private val showReload = MutableStateFlow(0)

    fun start() {
        scope.launch {
            combine(state.map { it.focusedShow?.itemId }.distinctUntilChanged(), showReload) { id, _ -> id }
                .collectLatest { showId ->
                    if (showId == null || state.value.showEpisodes.containsKey(showId)) return@collectLatest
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
        state.update { current ->
            val loaded = current.showEpisodes + (showId to episodes)
            val rebuilt = current.showsFor(current.items, loaded)
            current.copy(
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
        val showId = state.value.focusedShow?.itemId ?: return
        state.update { it.copy(showEpisodes = it.showEpisodes - showId) }
        showReload.update { it + 1 }
    }

    fun setSlotCount(slots: Int) {
        state.update { it.copy(shows = it.shows.withSlotCount(slots)) }
    }

    /**
     * Moves the Shows cursor [offset] columns, as a tap on a column does.
     */
    fun focusColumn(offset: Int) {
        state.update { current ->
            current.copy(zone = MediaLibraryZone.CONTENT, shows = current.shows.movedBy(offset) ?: current.shows)
        }
    }

    /**
     * Plays the episode the viewer is up to in the show [showId], or opens its detail page when
     * none is known.
     */
    fun playShow(showId: String, onPlay: (String) -> Unit, onOpenDetails: (String) -> Unit) {
        scope.launch {
            when (val target = resolveMediaPlayTarget(showId)) {
                is MediaPlayTarget.Play -> onPlay(target.itemId)
                is MediaPlayTarget.OpenDetail -> onOpenDetails(target.itemId)
            }
        }
    }
}

/**
 * The Shows columns rebuilt over [items] and [episodes]; any other view keeps its columns as they
 * are.
 */
fun MediaLibraryUiState.showsFor(
    items: List<MediaItemUi>,
    episodes: Map<String, List<MediaItemUi>>
): ColumnsState =
    if (view == MediaLibraryView.SHOWS) shows.rebuiltWith(buildShowColumns(items, episodes)) else shows
