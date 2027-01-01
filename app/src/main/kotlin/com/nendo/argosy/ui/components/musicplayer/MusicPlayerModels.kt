package com.nendo.argosy.ui.components.musicplayer

import com.nendo.argosy.data.music.analysis.TrackAnalysis
import com.nendo.argosy.data.preferences.NowPlayingPreferences
import com.nendo.argosy.domain.model.MusicAlbum
import com.nendo.argosy.domain.model.MusicSelection
import com.nendo.argosy.ui.audio.AmbientPlaybackState
import com.nendo.argosy.ui.components.nowplaying.hasQueue
import com.nendo.argosy.ui.components.nowplaying.isAudible
import com.nendo.argosy.ui.screens.music.MusicSearchHit
import com.nendo.argosy.ui.screens.music.MusicSearchKind
import com.nendo.argosy.ui.screens.music.musicGridMove
import com.nendo.argosy.ui.screens.settings.delegates.VolumeLevels
import com.nendo.argosy.ui.screens.settings.delegates.levelIndexIn

enum class MusicPlayerRow {
    TRANSPORT,
    NOW_PLAYING,
    VOLUME,
    ADD_TRACKS,
    AUDIOBOOKS,
    TRACKS
}

enum class MusicTransportButton {
    ADD_TO_PLAYLIST,
    SHUFFLE,
    PREVIOUS,
    PLAY_PAUSE,
    NEXT,
    REPEAT,
    BACKGROUND
}

fun transportButtons(withPlaylist: Boolean): List<MusicTransportButton> =
    if (withPlaylist) MusicTransportButton.entries else MusicTransportButton.entries - MusicTransportButton.ADD_TO_PLAYLIST

fun List<MusicTransportButton>.stepFrom(current: MusicTransportButton, delta: Int): MusicTransportButton =
    this[(indexOf(current).coerceAtLeast(0) + delta).mod(size)]

enum class AddTracksStatus {
    LOADING,
    READY,
    FAILED
}

enum class AddTracksZone {
    HEADER,
    SEARCH,
    KINDS,
    GRID
}

data class AddTracksFocus(val zone: AddTracksZone, val index: Int = 0)

sealed interface AddTracksItem {
    val key: String

    data object Launcher : AddTracksItem {
        override val key: String get() = MusicSelection.LAUNCHER_ID
    }

    data class Album(val album: MusicAlbum) : AddTracksItem {
        override val key: String get() = album.key
    }

    data class Hit(val hit: MusicSearchHit) : AddTracksItem {
        override val key: String get() = hit.key
    }
}

/**
 * The Add Tracks view of the music page. [draft] is the text in the field and [query] the text
 * last submitted; results only follow [query]. [recent] shows while [query] is blank and [hits],
 * narrowed by [kind], while it is not. A null [kind] is every kind.
 */
data class MusicAddTracksUi(
    val draft: String = "",
    val query: String = "",
    val kind: MusicSearchKind? = null,
    val recent: List<AddTracksItem> = emptyList(),
    val hits: List<MusicSearchHit> = emptyList(),
    val status: AddTracksStatus = AddTracksStatus.LOADING,
    val focus: AddTracksFocus = AddTracksFocus(AddTracksZone.SEARCH),
    val keyboardOpen: Boolean = false,
    val pendingKey: String? = null,
    val nothingPlayable: Boolean = false
) {
    val isSearching: Boolean get() = query.isNotBlank()

    val items: List<AddTracksItem>
        get() = if (isSearching) {
            hits.filter { kind == null || it.kind == kind }.map { AddTracksItem.Hit(it) }
        } else {
            recent
        }

    val stopCount: Int
        get() = when (status) {
            AddTracksStatus.READY -> items.size
            AddTracksStatus.FAILED -> 1
            AddTracksStatus.LOADING -> 0
        }

    private fun gridEntry(): AddTracksFocus? =
        if (stopCount > 0) AddTracksFocus(AddTracksZone.GRID) else null

    private fun aboveGrid(): AddTracksFocus =
        if (isSearching) AddTracksFocus(AddTracksZone.KINDS, KINDS.indexOf(kind)) else AddTracksFocus(AddTracksZone.SEARCH)

    /**
     * The focus after one d-pad step with the grid laid [columns] across, or null when the step
     * moves nothing.
     */
    fun focusAfter(dx: Int, dy: Int, columns: Int): AddTracksFocus? = when (focus.zone) {
        AddTracksZone.HEADER -> when {
            dx != 0 -> (focus.index + dx).takeIf { it in 0 until HEADER_STOPS }?.let { focus.copy(index = it) }
            dy > 0 -> AddTracksFocus(AddTracksZone.SEARCH)
            else -> null
        }
        AddTracksZone.SEARCH -> when {
            dy < 0 -> AddTracksFocus(AddTracksZone.HEADER, HEADER_OPEN_MUSIC)
            dy > 0 -> if (isSearching) aboveGrid() else gridEntry()
            else -> null
        }
        AddTracksZone.KINDS -> when {
            dx != 0 -> (focus.index + dx).takeIf { it in KINDS.indices }?.let { focus.copy(index = it) }
            dy < 0 -> AddTracksFocus(AddTracksZone.SEARCH)
            dy > 0 -> gridEntry()
            else -> null
        }
        AddTracksZone.GRID -> {
            val target = musicGridMove(listOf(stopCount), columns, focus.index, dx, dy)
            when {
                target != null -> focus.copy(index = target)
                dy < 0 -> aboveGrid()
                else -> null
            }
        }
    }

    companion object {
        const val HEADER_BACK = 0
        const val HEADER_OPEN_MUSIC = 1
        const val HEADER_STOPS = 2
        val KINDS: List<MusicSearchKind?> = listOf<MusicSearchKind?>(null) + MusicSearchKind.entries
    }
}

data class MusicPlayerUiState(
    val playback: AmbientPlaybackState = AmbientPlaybackState(),
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val launcherEnabled: Boolean = false,
    val volumeLevel: Int = 0,
    val playInBackground: Boolean = false,
    val nowPlaying: NowPlayingPreferences = NowPlayingPreferences(),
    val focusedRow: MusicPlayerRow = MusicPlayerRow.TRANSPORT,
    val transportButton: MusicTransportButton = MusicTransportButton.PLAY_PAUSE,
    val trackFocus: Int = 0,
    val trackCursor: TrackListCursor? = null,
    val addTracks: MusicAddTracksUi? = null,
    val analysis: TrackAnalysis? = null
) {
    val isAudible: Boolean get() = playback.isAudible
    val hasQueue: Boolean get() = playback.hasQueue
    val volumeFraction: Float
        get() = (levelIndexIn(volumeLevel, VolumeLevels.AMBIENT_AUDIO) + 1).toFloat() /
            VolumeLevels.AMBIENT_AUDIO.size
}
