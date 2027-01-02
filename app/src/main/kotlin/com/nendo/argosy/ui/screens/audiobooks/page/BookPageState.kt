package com.nendo.argosy.ui.screens.audiobooks.page

import com.nendo.argosy.data.download.AudiobookDownload
import com.nendo.argosy.ui.audio.book.BOOK_SPEED_STEP
import com.nendo.argosy.ui.audio.book.BookChapter
import com.nendo.argosy.ui.audio.book.BookPlaybackState
import com.nendo.argosy.ui.audio.book.MAX_BOOK_SPEED
import com.nendo.argosy.ui.audio.book.MIN_BOOK_SPEED
import com.nendo.argosy.ui.audio.book.chapterAt
import com.nendo.argosy.ui.screens.audiobooks.BookUi
import kotlin.math.roundToInt

enum class BookControl { BACK, PLAY_PAUSE, FORWARD, SPEED, SLEEP, DOWNLOAD, OPTIONS }

enum class BookOption { START_OVER, MARK_FINISHED, MARK_NOT_FINISHED, REMOVE_FROM_LISTENING, DOWNLOAD, CANCEL_DOWNLOAD }

enum class BookPagePicker { SPEED, SLEEP, OPTIONS }

enum class BookPageZone { CONTROLS, CHAPTERS }

/**
 * The speeds on offer, slowest first.
 */
val BOOK_SPEEDS: List<Float> =
    (0..((MAX_BOOK_SPEED - MIN_BOOK_SPEED) / BOOK_SPEED_STEP).roundToInt()).map { MIN_BOOK_SPEED + it * BOOK_SPEED_STEP }

fun speedPlace(speed: Float): Int =
    ((speed - MIN_BOOK_SPEED) / BOOK_SPEED_STEP).roundToInt().coerceIn(BOOK_SPEEDS.indices)

/**
 * One book's page. [playback] is the player while it holds this book, which turns the page into its
 * player. [download] is null for a book that isn't on this device or on its way here.
 */
data class BookPageUi(
    val book: BookUi? = null,
    val chapters: List<BookChapter> = emptyList(),
    val playback: BookPlaybackState? = null,
    val download: AudiobookDownload? = null,
    val asksRemoval: Boolean = false,
    val hasSquareCovers: Boolean = true,
    val zone: BookPageZone = BookPageZone.CONTROLS,
    val control: BookControl = BookControl.PLAY_PAUSE,
    val chapterFocus: Int = 0,
    val picker: BookPagePicker? = null,
    val isLoading: Boolean = true,
    val hasFailed: Boolean = false
) {
    val isPlayer: Boolean get() = playback != null

    val controls: List<BookControl>
        get() = if (isPlayer) {
            BookControl.entries - BookControl.DOWNLOAD
        } else {
            listOf(BookControl.PLAY_PAUSE, BookControl.DOWNLOAD, BookControl.OPTIONS)
        }

    /**
     * The chapter the book is on, or null when it hasn't been started.
     */
    val currentChapter: BookChapter?
        get() = when {
            playback != null && playback.chapters.isNotEmpty() -> playback.chapter
            book?.isStarted == true -> chapters.chapterAt(book.positionSeconds)
            else -> null
        }

    val options: List<BookOption>
        get() = BookOption.entries.filter { option ->
            when (option) {
                BookOption.START_OVER -> isPlayer || book?.isStarted == true
                BookOption.MARK_FINISHED -> book?.isFinished == false
                BookOption.MARK_NOT_FINISHED -> book?.isFinished == true && !isPlayer
                BookOption.REMOVE_FROM_LISTENING -> book?.isStarted == true && !isPlayer
                BookOption.DOWNLOAD -> isPlayer && download == null
                BookOption.CANCEL_DOWNLOAD -> download?.isOnDevice == false
            }
        }

    fun movedAcross(delta: Int): BookPageUi? {
        if (zone != BookPageZone.CONTROLS) return null
        return controls.getOrNull(controls.indexOf(control) + delta)?.let { copy(control = it) }
    }

    fun movedDown(delta: Int): BookPageUi? = when {
        zone == BookPageZone.CONTROLS -> if (delta > 0) atChapters() else null
        chapterFocus + delta < 0 -> atControls()
        chapterFocus + delta > chapters.lastIndex -> null
        else -> copy(chapterFocus = chapterFocus + delta)
    }

    fun atChapters(): BookPageUi? =
        if (chapters.isEmpty()) null else copy(zone = BookPageZone.CHAPTERS, chapterFocus = currentChapter?.index ?: 0)

    fun atControls(): BookPageUi = copy(zone = BookPageZone.CONTROLS, control = BookControl.PLAY_PAUSE)

    /**
     * The state with focus and picker on something the page still has.
     */
    fun settled(): BookPageUi = copy(
        control = if (control in controls) control else BookControl.PLAY_PAUSE,
        chapterFocus = chapterFocus.coerceIn(0, (chapters.size - 1).coerceAtLeast(0)),
        zone = if (chapters.isEmpty()) BookPageZone.CONTROLS else zone,
        picker = picker?.takeIf { it == BookPagePicker.OPTIONS || isPlayer }
    )
}
