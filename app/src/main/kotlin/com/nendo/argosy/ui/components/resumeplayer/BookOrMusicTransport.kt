package com.nendo.argosy.ui.components.resumeplayer

import com.nendo.argosy.data.audiobook.AudiobookRepository
import com.nendo.argosy.data.music.analysis.TrackAnalysis
import com.nendo.argosy.ui.audio.AmbientPlaybackState
import com.nendo.argosy.ui.audio.PlaybackPosition
import com.nendo.argosy.ui.audio.book.AudiobookPlayer
import com.nendo.argosy.ui.audio.book.BOOK_SKIP_SECONDS
import com.nendo.argosy.ui.audio.book.BookPlaybackState
import com.nendo.argosy.ui.audio.book.asPlayback
import com.nendo.argosy.ui.audio.book.chapterPosition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Plays the open book, or music while no book is open. A book's running order is its chapters, and
 * it skips by seconds.
 */
@Singleton
class BookOrMusicTransport internal constructor(
    private val music: ResumePlayerTransport,
    private val books: AudiobookPlayer,
    override val hasSquareBookCovers: Flow<Boolean>,
    scope: CoroutineScope
) : ResumePlayerTransport {
    @Inject
    constructor(music: AmbientResumePlayerTransport, books: AudiobookPlayer, repository: AudiobookRepository) :
        this(music, books, repository.hasSquareCovers, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))

    override val book: StateFlow<BookPlaybackState?> = books.state

    override val playback: StateFlow<AmbientPlaybackState> =
        combine(books.state, music.playback, ::shown)
            .stateIn(scope, SharingStarted.Eagerly, shown(books.state.value, music.playback.value))

    override val analysis: Flow<TrackAnalysis?> =
        combine(books.state, music.analysis) { book, analysis -> analysis.takeIf { book == null } }

    override val stage: Flow<ResumeStagePreferences> = music.stage

    override fun positionSnapshot(): PlaybackPosition? {
        val book = books.state.value ?: return music.positionSnapshot()
        return books.position()?.let(book::chapterPosition)
    }

    override suspend fun togglePlayPause() = forBook({ books.togglePlay() }) { music.togglePlayPause() }

    override suspend fun skipNext() = forBook({ books.skip(BOOK_SKIP_SECONDS) }) { music.skipNext() }

    override suspend fun skipPrevious() = forBook({ books.skip(-BOOK_SKIP_SECONDS) }) { music.skipPrevious() }

    override suspend fun playAt(position: Int) = forBook({ books.playChapter(position) }) { music.playAt(position) }

    private suspend fun forBook(onBook: () -> Unit, onMusic: suspend () -> Unit) =
        if (books.state.value != null) onBook() else onMusic()

    private fun shown(book: BookPlaybackState?, music: AmbientPlaybackState): AmbientPlaybackState =
        book?.asPlayback() ?: music
}
