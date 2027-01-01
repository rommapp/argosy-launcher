package com.nendo.argosy.ui.audio.book

import kotlinx.coroutines.flow.StateFlow

/**
 * The one audiobook player, as a screen steers it. A game in its own process steers the player of
 * Argosy's main process through the same calls.
 */
interface BookControls {
    val state: StateFlow<BookPlaybackState?>

    /**
     * Seconds from the start of the book in the player, or null without one.
     */
    fun position(): Double?

    /**
     * Opens a book where it was left on any device, or at [fromSeconds], and plays it.
     */
    fun start(serverId: String, itemId: String, fromSeconds: Double? = null)
    fun togglePlay()
    fun skip(seconds: Double)
    fun playChapter(index: Int)
    fun setSpeed(speed: Float)
    fun setSleepTimer(timer: SleepTimer?)

    /**
     * Changes how loud the book is in the game running now.
     */
    fun setGameVolume(percent: Int)

    /**
     * Keeps the position, lets go of the book and gives the sound back to music.
     */
    fun close()

    /**
     * Asks every server for the books in progress. False when one of them did not answer.
     */
    suspend fun refreshInProgress(): Boolean
}

fun nearestBookSpeed(speed: Float): Float =
    (Math.round(speed / BOOK_SPEED_STEP) * BOOK_SPEED_STEP).coerceIn(MIN_BOOK_SPEED, MAX_BOOK_SPEED)
