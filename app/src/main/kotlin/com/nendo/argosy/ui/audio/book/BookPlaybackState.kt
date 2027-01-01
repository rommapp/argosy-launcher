package com.nendo.argosy.ui.audio.book

const val MIN_BOOK_SPEED = 0.5f
const val MAX_BOOK_SPEED = 3f
const val BOOK_SPEED_STEP = 0.1f
const val BOOK_SKIP_SECONDS = 30.0

sealed interface SleepTimer {
    data class Countdown(val remainingSeconds: Int) : SleepTimer
    data object EndOfChapter : SleepTimer
}

/**
 * The book in the player. Its position changes all the time and comes from
 * [AudiobookPlayer.position].
 */
data class BookPlaybackState(
    val serverId: String,
    val itemId: String,
    val title: String,
    val author: String?,
    val coverUrl: String?,
    val durationSeconds: Double,
    val chapters: List<BookChapter>,
    val chapterIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val hasFailed: Boolean = false,
    val speed: Float = 1f,
    val sleepTimer: SleepTimer? = null,
    val isInGame: Boolean = false
) {
    val chapter: BookChapter? get() = chapters.getOrNull(chapterIndex)
}
