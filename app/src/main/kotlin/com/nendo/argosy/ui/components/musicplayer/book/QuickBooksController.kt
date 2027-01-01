package com.nendo.argosy.ui.components.musicplayer.book

import com.nendo.argosy.data.audiobook.AudiobookRepository
import com.nendo.argosy.data.local.entity.AudiobookInProgress
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.libretro.slot.GameSlots
import com.nendo.argosy.ui.audio.book.AudiobookPlayer
import com.nendo.argosy.ui.audio.book.BOOK_SKIP_SECONDS
import com.nendo.argosy.ui.audio.book.BOOK_SPEED_STEP
import com.nendo.argosy.ui.audio.book.MAX_BOOK_SPEED
import com.nendo.argosy.ui.audio.book.MIN_BOOK_SPEED
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val VOLUME_STEP = 10

/**
 * State and actions of the audiobook side of the music page.
 */
class QuickBooksController(
    private val player: AudiobookPlayer,
    private val repository: AudiobookRepository,
    private val controls: ControlsPreferencesRepository,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(QuickBooksUi())
    val state: StateFlow<QuickBooksUi> = _state.asStateFlow()

    private var refresh: Job? = null

    init {
        scope.launch {
            player.state.collect { book ->
                _state.update { ui ->
                    val isNew = book?.itemId != ui.book?.itemId
                    ui.copy(
                        book = book,
                        row = when {
                            isNew || (ui.row == QuickBookRow.GAME_VOLUME && book?.isInGame != true) ->
                                QuickBookRow.TRANSPORT
                            else -> ui.row
                        },
                        button = if (isNew) BookTransportButton.PLAY_PAUSE else ui.button,
                        chapterFocus = ui.chapterFocus.coerceIn(0, ((book?.chapters?.size ?: 1) - 1).coerceAtLeast(0))
                    )
                }
            }
        }
        if (!GameSlots.isSlotProcess) scope.launch {
            repository.servers.collect { servers -> _state.update { it.copy(isSignedIn = servers.isNotEmpty()) } }
        }
        scope.launch {
            controls.preferences.collect { prefs -> _state.update { it.copy(gameVolume = prefs.audiobookGameVolume) } }
        }
        scope.launch { repository.continueListening.collect(::showShelf) }
    }

    private suspend fun showShelf(books: List<AudiobookInProgress>) {
        val covers = books.map { QuickBookCover(it, repository.coverUrl(it.book)) }
        _state.update {
            it.copy(shelf = covers, shelfFocus = it.shelfFocus.coerceIn(0, (covers.size - 1).coerceAtLeast(0)))
        }
    }

    fun samplePosition() {
        val seconds = player.position() ?: return
        _state.update { it.copy(positionSeconds = seconds) }
    }

    fun openShelf() {
        refresh?.cancel()
        _state.update { it.copy(isShelfOpen = true, shelfFocus = 0, isShelfLoading = true, hasShelfFailed = false) }
        refresh = scope.launch {
            val answers = repository.servers.first().map { repository.refreshContinueListening(it.id) }
            showShelf(repository.continueListening.first())
            _state.update { it.copy(isShelfLoading = false, hasShelfFailed = answers.any { answer -> answer.isFailure }) }
        }
    }

    fun closeShelf() {
        refresh?.cancel()
        _state.update { it.copy(isShelfOpen = false) }
    }

    fun playFromShelf(index: Int) {
        val book = _state.value.shelf.getOrNull(index)?.inProgress?.book ?: return
        closeShelf()
        player.start(book.serverId, book.itemId)
    }

    fun move(delta: Int): Boolean {
        val before = _state.value
        val after = if (before.isShelfOpen) {
            val target = before.shelfFocus + delta
            if (target in before.shelf.indices) before.copy(shelfFocus = target) else before
        } else {
            before.afterRowStep(delta)
        }
        if (after == before) return false
        _state.update { it.copy(row = after.row, chapterFocus = after.chapterFocus, shelfFocus = after.shelfFocus) }
        return true
    }

    /**
     * Whether left and right do something on the focused row, at its limit or not.
     */
    val takesSteps: Boolean
        get() = _state.value.isShelfOpen || _state.value.row <= QuickBookRow.GAME_VOLUME

    /**
     * One step left or right on the focused row. False when nothing changed.
     */
    fun step(delta: Int): Boolean {
        val ui = _state.value
        if (ui.isShelfOpen) return false
        when (ui.row) {
            QuickBookRow.TRANSPORT -> {
                val buttons = BookTransportButton.entries
                focusButton(buttons[(ui.button.ordinal + delta).mod(buttons.size)])
            }
            QuickBookRow.SPEED -> return stepSpeed(delta)
            QuickBookRow.SLEEP -> player.setSleepTimer(ui.book?.sleepTimer.stepped(delta))
            QuickBookRow.GAME_VOLUME -> return stepGameVolume(delta)
            QuickBookRow.BOOKS, QuickBookRow.MUSIC, QuickBookRow.CHAPTERS -> return false
        }
        return true
    }

    /**
     * Presses the focused row, and answers false when it has nothing to press. The play in
     * background button belongs to the music page, which gets it through [onBackground].
     */
    fun confirm(onBackground: () -> Unit): Boolean {
        val ui = _state.value
        if (ui.isShelfOpen) {
            if (ui.offersShelfRetry) openShelf() else playFromShelf(ui.shelfFocus)
            return ui.offersShelfRetry || ui.shelf.isNotEmpty()
        }
        when (ui.row) {
            QuickBookRow.TRANSPORT -> press(ui.button, onBackground)
            QuickBookRow.SPEED, QuickBookRow.GAME_VOLUME -> return false
            QuickBookRow.SLEEP -> _state.update { it.copy(sleepPickerToken = it.sleepPickerToken + 1) }
            QuickBookRow.BOOKS -> openShelf()
            QuickBookRow.MUSIC -> player.close()
            QuickBookRow.CHAPTERS -> playChapter(ui.chapterFocus)
        }
        return true
    }

    fun playChapter(index: Int) {
        focusRow(QuickBookRow.CHAPTERS, index)
        player.playChapter(index)
    }

    fun backToMusic() = player.close()

    fun pickSleepTimer(place: Int) = player.setSleepTimer(SLEEP_TIMERS[place])

    fun press(button: BookTransportButton, onBackground: () -> Unit) {
        focusButton(button)
        when (button) {
            BookTransportButton.BACK -> player.skip(-BOOK_SKIP_SECONDS)
            BookTransportButton.PLAY_PAUSE -> player.togglePlay()
            BookTransportButton.FORWARD -> player.skip(BOOK_SKIP_SECONDS)
            BookTransportButton.CHAPTERS -> _state.update { it.atChapter() }
            BookTransportButton.BACKGROUND -> onBackground()
        }
        samplePosition()
    }

    fun focusRow(row: QuickBookRow, chapter: Int = 0) {
        _state.update { it.copy(row = row, chapterFocus = if (row == QuickBookRow.CHAPTERS) chapter else it.chapterFocus) }
    }

    /**
     * Goes back one level. False when the page has nothing of its own to leave.
     */
    fun back(): Boolean {
        val ui = _state.value
        if (ui.isShelfOpen) {
            closeShelf()
            return true
        }
        if (ui.row != QuickBookRow.CHAPTERS) return false
        _state.update { it.copy(row = QuickBookRow.TRANSPORT, button = BookTransportButton.CHAPTERS) }
        return true
    }

    fun setSpeedFraction(fraction: Float) =
        player.setSpeed(MIN_BOOK_SPEED + fraction * (MAX_BOOK_SPEED - MIN_BOOK_SPEED))

    fun setGameVolumeFraction(fraction: Float) =
        setGameVolume((fraction * 100 / VOLUME_STEP).roundToInt() * VOLUME_STEP)

    private fun focusButton(button: BookTransportButton) {
        _state.update { it.copy(row = QuickBookRow.TRANSPORT, button = button) }
    }

    private fun stepSpeed(delta: Int): Boolean {
        val speed = _state.value.book?.speed ?: return false
        player.setSpeed(speed + delta * BOOK_SPEED_STEP)
        return _state.value.book?.speed != speed
    }

    private fun stepGameVolume(delta: Int): Boolean {
        val volume = (_state.value.gameVolume + delta * VOLUME_STEP).coerceIn(0, 100)
        if (volume == _state.value.gameVolume) return false
        setGameVolume(volume)
        return true
    }

    private fun setGameVolume(volume: Int) {
        _state.update { it.copy(gameVolume = volume) }
        player.setGameVolume(volume)
        scope.launch { controls.setAudiobookGameVolume(volume) }
    }
}
