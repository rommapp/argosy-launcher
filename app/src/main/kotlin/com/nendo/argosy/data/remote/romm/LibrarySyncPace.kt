package com.nendo.argosy.data.remote.romm

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

private const val FULL_PAGE_SIZE = 100
private const val PLAYING_PAGE_SIZE = 50
private const val PLAYING_PAUSE_MS = 5_000L

/**
 * How fast a library sync asks RomM for games: full pages back to back, or smaller pages with a
 * pause before each one during play.
 */
@Singleton
class LibrarySyncPace(private val playingPauseMs: Long) {

    @Inject
    constructor() : this(PLAYING_PAUSE_MS)

    private val playing = MutableStateFlow(false)

    fun slowForPlay(isPlaying: Boolean) {
        playing.value = isPlaying
    }

    /**
     * Waits for the next page's turn. The end of play cuts the wait short.
     */
    suspend fun awaitTurn() {
        if (playing.value) withTimeoutOrNull(playingPauseMs) { playing.first { !it } }
    }

    /**
     * Waits for the next page's turn and returns how many items to ask for.
     */
    suspend fun nextPageSize(): Int {
        awaitTurn()
        return if (playing.value) PLAYING_PAGE_SIZE else FULL_PAGE_SIZE
    }
}
