package com.nendo.argosy.ui.screens.media.delegates

import com.nendo.argosy.data.local.entity.MediaItemEntity
import com.nendo.argosy.data.media.MediaAvailability
import com.nendo.argosy.data.repository.MediaRepository
import com.nendo.argosy.ui.screens.media.MediaItemUi
import com.nendo.argosy.ui.screens.media.MediaShelfKind
import com.nendo.argosy.ui.screens.media.MediaShelfUi
import com.nendo.argosy.ui.screens.media.mediaDiscoverShelves
import com.nendo.argosy.ui.screens.media.sameApartFromGradients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val RAIL_WAIT_MS = 1_500L

/**
 * The rows of the media landing page. Continue Watching and Next Up come from the server, and the
 * rest from the titles stored on the device.
 */
class MediaShelvesDelegate(
    private val mediaRepository: MediaRepository,
    private val availability: Flow<Map<String, MediaAvailability>>,
    private val toItems: suspend (List<MediaItemEntity>, Map<String, MediaAvailability>) -> List<MediaItemUi>
) {
    private val watchStateReads = MutableStateFlow(0)

    /**
     * The rows from top to bottom, or null while no library is known.
     */
    val shelves: Flow<List<MediaShelfUi>?> = combine(
        mediaRepository.observeContinueWatching().emptyWhileWaiting(),
        mediaRepository.observeNextUp().emptyWhileWaiting(),
        observeTitles(),
        availability,
        watchStateReads
    ) { continuing, nextUp, titles, verified, _ ->
        if (titles == null) return@combine null
        val rails = listOf(MediaShelfKind.CONTINUE_WATCHING to continuing, MediaShelfKind.NEXT_UP to nextUp)
            .filter { (_, entities) -> entities.isNotEmpty() }
            .map { (kind, entities) -> MediaShelfUi(kind, toItems(entities, verified)) }
        val started = rails.flatMapTo(mutableSetOf()) { rail -> rail.items.map { it.detailItemId } }
        rails + mediaDiscoverShelves(toItems(titles, verified), started, LocalDate.now().toEpochDay())
    }
        .conflate()
        .flowOn(Dispatchers.Default)

    fun refreshWatchState() = watchStateReads.update { it + 1 }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeTitles(): Flow<List<MediaItemEntity>?> =
        mediaRepository.observeLibraries()
            .map { libraries -> libraries.map { it.libraryId } }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                if (ids.isEmpty()) {
                    flowOf(null)
                } else {
                    combine(ids.map(mediaRepository::observeLibraryItems)) { it.toList().flatten() }
                        .distinctUntilChanged(::sameApartFromGradients)
                }
            }

    private fun Flow<List<MediaItemEntity>>.emptyWhileWaiting(): Flow<List<MediaItemEntity>> = channelFlow {
        val fallback = launch {
            delay(RAIL_WAIT_MS)
            send(emptyList())
        }
        collect {
            fallback.cancel()
            send(it)
        }
    }
}
