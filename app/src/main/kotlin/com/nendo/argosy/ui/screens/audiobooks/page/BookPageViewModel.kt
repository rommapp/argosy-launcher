package com.nendo.argosy.ui.screens.audiobooks.page

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.data.audiobook.AudiobookDetails
import com.nendo.argosy.data.audiobook.AudiobookRepository
import com.nendo.argosy.data.download.AudiobookDownloadManager
import com.nendo.argosy.data.download.AudiobookRef
import com.nendo.argosy.data.download.DownloadState
import com.nendo.argosy.data.model.AudiobookPosition
import com.nendo.argosy.ui.audio.book.AudiobookPlayer
import com.nendo.argosy.ui.audio.book.BOOK_SKIP_SECONDS
import com.nendo.argosy.ui.audio.book.BookTimeline
import com.nendo.argosy.ui.components.musicplayer.book.SLEEP_TIMERS
import com.nendo.argosy.ui.screens.audiobooks.BookKey
import com.nendo.argosy.ui.screens.audiobooks.toBookUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * A book's page, which is its player too while [AudiobookPlayer] holds the book.
 */
@HiltViewModel
class BookPageViewModel @Inject constructor(
    private val repository: AudiobookRepository,
    private val player: AudiobookPlayer,
    private val downloads: AudiobookDownloadManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(BookPageUi())
    val uiState: StateFlow<BookPageUi> = _uiState.asStateFlow()

    private val _position = MutableStateFlow(0.0)

    /**
     * Seconds from the start of the book.
     */
    val position: StateFlow<Double> = _position.asStateFlow()

    private var key: BookKey? = null

    private val ref: AudiobookRef? get() = key?.let { AudiobookRef(it.serverId, it.itemId) }

    fun load(wanted: BookKey) {
        if (key == wanted) return
        key = wanted
        viewModelScope.launch { repository.observeBook(wanted.serverId, wanted.itemId).collect { show(it) } }
        viewModelScope.launch {
            repository.hasSquareCovers.collect { square -> _uiState.update { it.copy(hasSquareCovers = square) } }
        }
        viewModelScope.launch {
            downloads.downloads.collect { all ->
                _uiState.update { state -> state.copy(download = all.firstOrNull { it.ref == ref }) }
            }
        }
        viewModelScope.launch {
            player.state.collect { playing ->
                val mine = playing?.takeIf { it.serverId == wanted.serverId && it.itemId == wanted.itemId }
                _uiState.update { it.copy(playback = mine).settled() }
                samplePosition()
            }
        }
        viewModelScope.launch {
            val answer = repository.refreshBook(wanted.serverId, wanted.itemId)
            _uiState.update { it.copy(isLoading = false, hasFailed = answer.isFailure) }
        }
    }

    private suspend fun show(details: AudiobookDetails?) {
        if (details == null) return
        val book = details.book.toBookUi(details.progress, repository.coverUrl(details.book))
        val chapters = BookTimeline(details.files, details.chapters).chapters
        _uiState.update { it.copy(book = book, chapters = chapters).settled() }
        samplePosition()
    }

    fun samplePosition() {
        val state = _uiState.value
        _position.value = player.position().takeIf { state.isPlayer } ?: state.book?.positionSeconds ?: 0.0
    }

    fun moveAcross(delta: Int): Boolean = change { it.movedAcross(delta) }

    fun moveDown(delta: Int): Boolean = change { it.movedDown(delta) }

    fun showChapters(): Boolean = change { it.atChapters() }

    fun showControls() = _uiState.update { it.atControls() }

    /**
     * Goes back one level. False when the page has nothing of its own to leave.
     */
    fun back(): Boolean = change { state -> state.atControls().takeIf { state.zone == BookPageZone.CHAPTERS } }

    private fun change(next: (BookPageUi) -> BookPageUi?): Boolean {
        var hasChanged = false
        _uiState.update { state ->
            val changed = next(state)
            hasChanged = changed != null
            changed ?: state
        }
        return hasChanged
    }

    fun confirm() {
        val state = _uiState.value
        if (state.zone == BookPageZone.CHAPTERS) playChapter(state.chapterFocus) else press(state.control)
    }

    fun press(control: BookControl) {
        _uiState.update { it.copy(zone = BookPageZone.CONTROLS, control = control).settled() }
        when (control) {
            BookControl.BACK -> player.skip(-BOOK_SKIP_SECONDS)
            BookControl.PLAY_PAUSE -> if (_uiState.value.isPlayer) player.togglePlay() else start()
            BookControl.FORWARD -> player.skip(BOOK_SKIP_SECONDS)
            BookControl.SPEED -> pick(BookPagePicker.SPEED)
            BookControl.SLEEP -> pick(BookPagePicker.SLEEP)
            BookControl.DOWNLOAD -> pressDownload()
            BookControl.OPTIONS -> pick(BookPagePicker.OPTIONS)
        }
        samplePosition()
    }

    private fun pressDownload() {
        val book = ref ?: return
        when (_uiState.value.download?.state) {
            null, DownloadState.PAUSED, DownloadState.FAILED -> downloads.download(book)
            DownloadState.COMPLETED -> _uiState.update { it.copy(asksRemoval = true) }
            else -> downloads.pause(book)
        }
    }

    fun confirmRemoval() {
        closeRemoval()
        ref?.let(downloads::remove)
    }

    fun closeRemoval() = _uiState.update { it.copy(asksRemoval = false) }

    private fun start() {
        key?.let { player.start(it.serverId, it.itemId) }
    }

    fun openOptions() = pick(BookPagePicker.OPTIONS)

    private fun pick(picker: BookPagePicker) = _uiState.update { it.copy(picker = picker).settled() }

    fun closePicker() = _uiState.update { it.copy(picker = null) }

    fun playChapter(index: Int) {
        val state = _uiState.value
        val chapter = state.chapters.getOrNull(index) ?: return
        _uiState.update { it.copy(zone = BookPageZone.CHAPTERS, chapterFocus = index) }
        if (state.playback?.chapters.isNullOrEmpty()) startAt(chapter.startSeconds) else player.playChapter(index)
        samplePosition()
    }

    fun pickSpeed(place: Int) {
        player.setSpeed(BOOK_SPEEDS[place])
        closePicker()
    }

    fun pickSleepTimer(place: Int) {
        player.setSleepTimer(SLEEP_TIMERS[place])
        closePicker()
    }

    fun pickOption(option: BookOption) {
        closePicker()
        val isPlayer = _uiState.value.isPlayer
        when (option) {
            BookOption.START_OVER -> if (isPlayer) player.playChapter(0) else startAt(0.0)
            BookOption.MARK_FINISHED -> if (isPlayer) player.finish() else leaveAt(0.0, isFinished = true)
            BookOption.MARK_NOT_FINISHED -> leaveAt(0.0, isFinished = false)
            BookOption.REMOVE_FROM_LISTENING -> key?.let { book ->
                viewModelScope.launch { repository.removeFromContinueListening(book.serverId, book.itemId) }
            }
            BookOption.DOWNLOAD -> ref?.let(downloads::download)
            BookOption.CANCEL_DOWNLOAD -> ref?.let(downloads::remove)
        }
    }

    private fun startAt(seconds: Double) {
        val length = _uiState.value.book?.durationSeconds ?: return
        val book = key ?: return
        viewModelScope.launch {
            repository.recordPosition(book.serverId, book.itemId, AudiobookPosition(seconds, length))
            player.start(book.serverId, book.itemId)
        }
    }

    private fun leaveAt(seconds: Double, isFinished: Boolean) {
        val length = _uiState.value.book?.durationSeconds ?: return
        val book = key ?: return
        viewModelScope.launch {
            repository.saveProgress(book.serverId, book.itemId, AudiobookPosition(seconds, length, isFinished))
        }
    }
}
