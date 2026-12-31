package com.nendo.argosy.ui.screens.music

import com.nendo.argosy.domain.model.MusicAlbum
import com.nendo.argosy.domain.model.MusicColumn
import com.nendo.argosy.domain.model.MusicColumnKind
import com.nendo.argosy.domain.model.MusicColumnsPage
import com.nendo.argosy.domain.model.MusicGrouping
import com.nendo.argosy.domain.model.MusicPlaylistGroup
import com.nendo.argosy.ui.components.music.MusicPlaylistPickerState
import com.nendo.argosy.domain.model.MusicSourceFilter
import com.nendo.argosy.domain.model.MusicSourceKind
import com.nendo.argosy.domain.model.MusicTrack

const val MUSIC_SETTINGS_SECTION = "navidrome"

/**
 * The Music screen. [position] is the strip cursor, unbounded while the strip [wraps] and the
 * focused index when it does not. [sources] is null until the configured sources are first known.
 */
data class MusicPlayingUi(
    val sourceId: String? = null,
    val trackId: String? = null,
    val isPlaying: Boolean = false
)

data class MusicStackUi(
    val columnKey: String,
    val albums: List<MusicAlbum>,
    val index: Int
) {
    val front: MusicAlbum? get() = albums.getOrNull(index)
}

enum class MusicZone { COLUMNS, TABS, HEADER }

enum class MusicHeaderButton { SEARCH, LISTENING }

enum class MusicContentsAction { PLAY, SHUFFLE }

enum class MusicSearchStatus { IDLE, LOADING, READY, FAILED }

enum class MusicSearchZone { FIELD, KINDS, GRID }

/**
 * Search on the Music screen. [draft] is the text in the field and [query] the text last
 * submitted; [hits] only follow [query]. A null [kind] shows every kind. [columns] is how many
 * tiles the results grid lays across.
 */
data class MusicSearchUiState(
    val draft: String = "",
    val query: String = "",
    val kind: MusicSearchKind? = null,
    val hits: List<MusicSearchHit> = emptyList(),
    val status: MusicSearchStatus = MusicSearchStatus.IDLE,
    val zone: MusicSearchZone = MusicSearchZone.FIELD,
    val index: Int = 0,
    val keyboardOpen: Boolean = true,
    val columns: Int = 1
) {
    val kinds: List<MusicSearchKind?>
        get() = listOf<MusicSearchKind?>(null) + MusicSearchKind.entries.filter { kind -> hits.any { it.kind == kind } }

    val groups: List<Pair<MusicSearchKind, List<MusicSearchHit>>>
        get() = MusicSearchKind.entries
            .filter { kind == null || it == kind }
            .map { shown -> shown to hits.filter { it.kind == shown } }
            .filter { it.second.isNotEmpty() }

    val visibleHits: List<MusicSearchHit> get() = groups.flatMap { it.second }

    val showsKinds: Boolean get() = status == MusicSearchStatus.READY && hits.isNotEmpty()

    private val stopCount: Int
        get() = when (status) {
            MusicSearchStatus.READY -> visibleHits.size
            MusicSearchStatus.FAILED -> 1
            MusicSearchStatus.IDLE, MusicSearchStatus.LOADING -> 0
        }

    private fun aboveGrid(): MusicSearchUiState =
        if (showsKinds) copy(zone = MusicSearchZone.KINDS, index = kinds.indexOf(kind).coerceAtLeast(0))
        else copy(zone = MusicSearchZone.FIELD, index = 0)

    /**
     * The state after one d-pad step, or null when the step moves nothing. A step along the
     * kinds selects the kind it lands on.
     */
    fun moved(dx: Int, dy: Int): MusicSearchUiState? = when (zone) {
        MusicSearchZone.FIELD -> when {
            dx > 0 && showsKinds -> aboveGrid()
            dy > 0 && stopCount > 0 -> copy(zone = MusicSearchZone.GRID, index = 0)
            else -> null
        }
        MusicSearchZone.KINDS -> when {
            dx != 0 -> {
                val target = index + dx
                when {
                    target in kinds.indices -> copy(index = target, kind = kinds[target])
                    target < 0 -> copy(zone = MusicSearchZone.FIELD, index = 0)
                    else -> null
                }
            }
            dy > 0 && stopCount > 0 -> copy(zone = MusicSearchZone.GRID, index = 0)
            else -> null
        }
        MusicSearchZone.GRID -> {
            val sizes = if (status == MusicSearchStatus.READY) groups.map { it.second.size } else listOf(stopCount)
            val target = musicGridMove(sizes, columns, index, dx, dy)
            when {
                target != null -> copy(index = target)
                dy < 0 -> aboveGrid()
                else -> null
            }
        }
    }

    /**
     * The state after the shoulders step [delta] kinds, wrapping; null when one kind or none shows.
     */
    fun kindStepped(delta: Int): MusicSearchUiState? {
        val shown = kinds
        if (!showsKinds || shown.size < 2) return null
        val target = (shown.indexOf(kind).coerceAtLeast(0) + delta).mod(shown.size)
        return copy(
            kind = shown[target],
            index = if (zone == MusicSearchZone.KINDS) target else 0
        )
    }
}

data class MusicUiState(
    val zone: MusicZone = MusicZone.COLUMNS,
    val headerButton: MusicHeaderButton = MusicHeaderButton.SEARCH,
    val search: MusicSearchUiState? = null,
    val sources: Set<MusicSourceKind>? = null,
    val grouping: MusicGrouping = MusicGrouping.ARTISTS,
    val filter: MusicSourceFilter = MusicSourceFilter.ALL,
    val page: MusicColumnsPage? = null,
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val position: Int = 0,
    val slotCount: Int = 1,
    val contents: MusicContentsUiState? = null,
    val options: MusicOptionsState? = null,
    val filterPicker: MusicFilterState? = null,
    val playlistDialog: MusicPlaylistDialog? = null,
    val showsPlaylistPermission: Boolean = false,
    val hasQueue: Boolean = false,
    val playing: MusicPlayingUi = MusicPlayingUi(),
    val stack: MusicStackUi? = null,
    val jumpLabel: String? = null,
    val showsJumpLabel: Boolean = false
) {
    val focusedStack: MusicStackUi? get() = stack?.takeIf { it.columnKey == focusedColumn?.key }
    val canFlip: Boolean
        get() = focusedColumn?.let { it.kind != MusicColumnKind.PLAYLIST && it.albumCount > 1 } == true
    val columns: List<MusicColumn> get() = page?.columns.orEmpty()
    val wraps: Boolean get() = columns.size > slotCount
    val focusIndex: Int
        get() = when {
            columns.isEmpty() -> 0
            wraps -> position.mod(columns.size)
            else -> position.coerceIn(0, columns.lastIndex)
        }
    val focusedColumn: MusicColumn? get() = columns.getOrNull(focusIndex)
    val hasNoSources: Boolean get() = sources?.isEmpty() == true
    val showsColumns: Boolean get() = !hasNoSources && !loadFailed && columns.isNotEmpty()
    val showsChrome: Boolean get() = !hasNoSources && sources != null
}

/**
 * The second level opened on a column. Album columns browse [albums] as a crate and list the
 * focused album's [tracks]; a [isFlat] column lists its tracks directly. A non-null [moveGroup]
 * is move mode: the focused track is lifted and up/down reorders it within that playlist.
 */
data class MusicContentsUiState(
    val column: MusicColumn,
    val albums: List<MusicAlbum> = emptyList(),
    val tracks: List<MusicTrack> = emptyList(),
    val albumIndex: Int = 0,
    val trackIndex: Int = 0,
    val isLoading: Boolean = true,
    val tracksLoading: Boolean = false,
    val loadFailed: Boolean = false,
    val moveGroup: MusicPlaylistGroup? = null,
    val actionFocus: MusicContentsAction? = null
) {
    val isFlat: Boolean get() = column.kind == MusicColumnKind.PLAYLIST || albums.isEmpty()
    val focusedAlbum: MusicAlbum? get() = if (isFlat) null else albums.getOrNull(albumIndex)
    val focusedTrack: MusicTrack? get() = tracks.getOrNull(trackIndex)
    val isMoving: Boolean get() = moveGroup != null
    val canPlayColumn: Boolean get() = !isFlat && !isLoading && !loadFailed
    val showsActions: Boolean get() = !isLoading && !loadFailed && !isMoving
    val steppable: Boolean get() = !isFlat && albums.size > 1

    fun showsArtist(track: MusicTrack): Boolean =
        track.artist != null && (isFlat || track.artist != focusedAlbum?.artist)

    fun followingPlaying(previousId: String?, playingId: String?, listFocused: Boolean): MusicContentsUiState {
        if (!listFocused || isMoving || previousId == null || playingId == null || previousId == playingId) return this
        if (focusedTrack?.key != previousId) return this
        val after = tracks.indices.firstOrNull { it > trackIndex && tracks[it].key == playingId }
        val target = after ?: tracks.indexOfFirst { it.key == playingId }.takeIf { it >= 0 } ?: return this
        return copy(trackIndex = target)
    }
}

enum class MusicOptionAction {
    PLAY,
    SHUFFLE,
    DOWNLOAD,
    ADD_TO_PLAYLIST,
    NOW_PLAYING,
    LISTENING,
    RENAME_PLAYLIST,
    REORDER_PLAYLIST,
    RESET_PLAYLIST_ORDER,
    DELETE_PLAYLIST,
    REMOVE_FROM_PLAYLIST
}

sealed interface MusicOptionsTarget {
    data class Column(val column: MusicColumn) : MusicOptionsTarget
    data class Track(val track: MusicTrack, val column: MusicColumn, val index: Int) : MusicOptionsTarget
}

data class MusicOptionsState(
    val target: MusicOptionsTarget,
    val title: String,
    val actions: List<MusicOptionAction>,
    val focusIndex: Int = 0,
    val picker: MusicPlaylistPickerState? = null,
    val isBusy: Boolean = false,
    val group: MusicPlaylistGroup? = null
) {
    val ownsInput: Boolean get() = picker?.ownsInput != false
}

sealed interface MusicPlaylistDialog {
    val group: MusicPlaylistGroup
    val isBusy: Boolean

    data class Rename(override val group: MusicPlaylistGroup, override val isBusy: Boolean = false) : MusicPlaylistDialog
    data class Delete(override val group: MusicPlaylistGroup, override val isBusy: Boolean = false) : MusicPlaylistDialog
}

data class MusicFilterState(
    val options: List<MusicSourceFilter>,
    val focusIndex: Int
)
