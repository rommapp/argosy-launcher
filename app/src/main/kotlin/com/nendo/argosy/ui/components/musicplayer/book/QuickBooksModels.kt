package com.nendo.argosy.ui.components.musicplayer.book

import com.nendo.argosy.data.local.entity.AudiobookInProgress
import com.nendo.argosy.ui.audio.book.BookPlaybackState
import com.nendo.argosy.ui.audio.book.SleepTimer

enum class QuickBookRow { TRANSPORT, SPEED, SLEEP, GAME_VOLUME, BOOKS, MUSIC, CHAPTERS }

enum class BookTransportButton { BACK, PLAY_PAUSE, FORWARD, CHAPTERS, BACKGROUND }

private const val SECONDS_PER_MINUTE = 60
private val SLEEP_MINUTES = listOf(15, 30, 45, 60)

data class QuickBookCover(val inProgress: AudiobookInProgress, val coverUrl: String?)

/**
 * The audiobook side of the music page. The book in the player shows while there is one, and
 * [isShelfOpen] puts the books in progress over it. [sleepPickerToken] goes up each time Confirm
 * lands on the sleep timer.
 */
data class QuickBooksUi(
    val isSignedIn: Boolean = false,
    val book: BookPlaybackState? = null,
    val positionSeconds: Double = 0.0,
    val gameVolume: Int = 100,
    val row: QuickBookRow = QuickBookRow.TRANSPORT,
    val button: BookTransportButton = BookTransportButton.PLAY_PAUSE,
    val chapterFocus: Int = 0,
    val sleepPickerToken: Int = 0,
    val isShelfOpen: Boolean = false,
    val shelf: List<QuickBookCover> = emptyList(),
    val shelfFocus: Int = 0,
    val isShelfLoading: Boolean = false,
    val hasShelfFailed: Boolean = false
) {
    val isShown: Boolean get() = isShelfOpen || book != null

    val offersShelfRetry: Boolean get() = shelf.isEmpty() && hasShelfFailed && !isShelfLoading

    val secondsLeft: Double
        get() = book?.let { (it.durationSeconds - positionSeconds).coerceAtLeast(0.0) } ?: 0.0

    val rows: List<QuickBookRow>
        get() = QuickBookRow.entries.filter { row ->
            when (row) {
                QuickBookRow.GAME_VOLUME -> book?.isInGame == true
                QuickBookRow.CHAPTERS -> !book?.chapters.isNullOrEmpty()
                else -> true
            }
        }

    fun afterRowStep(delta: Int): QuickBooksUi {
        if (row == QuickBookRow.CHAPTERS) {
            val target = chapterFocus + delta
            return when {
                target < 0 -> copy(row = QuickBookRow.MUSIC)
                target >= (book?.chapters?.size ?: 0) -> this
                else -> copy(chapterFocus = target)
            }
        }
        val next = rows.getOrNull(rows.indexOf(row) + delta) ?: return this
        return if (next == QuickBookRow.CHAPTERS) atChapter() else copy(row = next)
    }

    fun atChapter(): QuickBooksUi = copy(row = QuickBookRow.CHAPTERS, chapterFocus = book?.chapterIndex ?: 0)
}

/**
 * The sleep timers on offer, in order, starting with none.
 */
val SLEEP_TIMERS: List<SleepTimer?> =
    listOf(null) + SLEEP_MINUTES.map { SleepTimer.Countdown(it * SECONDS_PER_MINUTE) } + SleepTimer.EndOfChapter

/**
 * This timer's place in [SLEEP_TIMERS]. A running countdown holds the place of the shortest one
 * that still covers it.
 */
fun SleepTimer?.place(): Int = when (this) {
    null -> 0
    SleepTimer.EndOfChapter -> SLEEP_TIMERS.lastIndex
    is SleepTimer.Countdown ->
        SLEEP_TIMERS.indexOfFirst { it is SleepTimer.Countdown && it.remainingSeconds >= remainingSeconds }
            .coerceAtLeast(1)
}

fun SleepTimer?.stepped(delta: Int): SleepTimer? = SLEEP_TIMERS[(place() + delta).mod(SLEEP_TIMERS.size)]
