package com.nendo.argosy.ui.audio.book

import com.nendo.argosy.data.audiobook.AudiobookDetails
import com.nendo.argosy.data.audiobook.AudiobookRepository
import com.nendo.argosy.data.model.AudiobookPosition
import com.nendo.argosy.data.model.AudiobookServer
import com.nendo.argosy.ui.audio.AmbientAudioManager
import com.nendo.argosy.ui.audio.GamePlaybackPolicy
import com.nendo.argosy.ui.audio.GameSessionAudio
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

private const val TAG = "AudiobookPlayer"
private const val TICK_MS = 1_000L
private const val TICKS_PER_STORE = 5
private const val TICKS_PER_SEND = 30
private const val SERVER_POSITION_WAIT_MS = 4_000L
private const val FINISHED_WITHIN_SECONDS = 5.0

/**
 * Plays one audiobook at a time and keeps its position here and on its server. Music is silent while
 * a book is open, and starting music closes the book.
 */
@Singleton
class AudiobookPlayer(
    private val repository: AudiobookRepository,
    private val outputs: BookOutput.Factory,
    private val music: AmbientAudioManager,
    private val scope: CoroutineScope,
    clock: () -> Long
) {
    @Inject
    constructor(
        repository: AudiobookRepository,
        outputs: StreamingBookOutputFactory,
        music: AmbientAudioManager
    ) : this(
        repository,
        outputs,
        music,
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        System::currentTimeMillis
    )

    private val _state = MutableStateFlow<BookPlaybackState?>(null)
    val state: StateFlow<BookPlaybackState?> = _state.asStateFlow()

    private val _jumps = MutableStateFlow(0)

    /**
     * Counts the moves to another place in the book.
     */
    val jumps: StateFlow<Int> = _jumps.asStateFlow()

    private val listening = BookListeningLog(clock)
    private var output: BookOutput? = null
    private var timeline: BookTimeline? = null
    private var opening: Job? = null
    private var ticking: Job? = null
    private var gameSession: GameSessionAudio? = null

    init {
        music.onMusicStarted = ::close
        music.onVideoStarted = ::pause
        scope.launch { repository.servers.collect(::closeWithoutServer) }
    }

    /**
     * Seconds from the start of the book in the player, or null without one.
     */
    fun position(): Double? {
        val current = output ?: return null
        return timeline?.secondsAt(current.position)
    }

    /**
     * Opens a book where it was left on any device and plays it.
     */
    fun start(serverId: String, itemId: String) {
        val open = _state.value
        if (open != null && open.serverId == serverId && open.itemId == itemId && output != null) {
            play()
            return
        }
        opening?.cancel()
        opening = scope.launch { open(serverId, itemId) }
    }

    fun play() {
        val current = output
        if (current == null) {
            _state.value?.takeIf { it.hasFailed }?.let { start(it.serverId, it.itemId) }
            return
        }
        _state.update { it?.copy(hasFailed = false) }
        current.setVolume(volume())
        current.play()
    }

    fun pause() {
        output?.pause()
    }

    fun togglePlay() {
        if (_state.value?.isPlaying == true) pause() else play()
    }

    fun skip(seconds: Double) {
        position()?.let { seekTo(it + seconds) }
    }

    fun seekTo(seconds: Double) {
        val book = timeline ?: return
        output?.seekTo(book.locate(seconds))
        showChapter(book.clamp(seconds))
        _jumps.update { it + 1 }
        if (_state.value?.isPlaying != true) store(ends = false, sends = true)
    }

    fun playChapter(index: Int) {
        val chapter = timeline?.chapters?.getOrNull(index) ?: return
        seekTo(chapter.startSeconds)
        play()
    }

    fun setSpeed(speed: Float) {
        val open = _state.value ?: return
        val chosen = ((speed / BOOK_SPEED_STEP).roundToInt() * BOOK_SPEED_STEP).coerceIn(MIN_BOOK_SPEED, MAX_BOOK_SPEED)
        output?.setSpeed(chosen)
        _state.update { it?.copy(speed = chosen) }
        scope.launch { repository.setSpeed(open.serverId, open.itemId, chosen.takeIf { it != 1f }) }
    }

    fun setSleepTimer(timer: SleepTimer?) {
        _state.update { it?.copy(sleepTimer = timer) }
    }

    /**
     * Keeps the position, lets go of the book and gives the sound back to music.
     */
    fun close() {
        opening?.cancel()
        opening = null
        if (_state.value == null) return
        letGo()
        _state.value = null
        music.releaseSilence()
    }

    /**
     * Marks the open book as finished and closes it.
     */
    fun finish() {
        store(ends = true, sends = true, isFinished = true)
        close()
    }

    /**
     * Applies the running game, or null once it has ended. A book pauses in a game music may not
     * play through.
     */
    fun setGameSession(session: GameSessionAudio?) {
        gameSession = session
        if (session != null && !playsThrough(session)) pause()
        _state.update { it?.copy(isInGame = session != null) }
        output?.setVolume(volume())
    }

    /**
     * Changes how loud the book is in the game running now.
     */
    fun setGameVolume(percent: Int) {
        gameSession = gameSession?.copy(bookVolumePercent = percent)
        output?.setVolume(volume())
    }

    /**
     * Whether a book goes on with no Argosy screen in front.
     */
    fun playsThroughGame(): Boolean = gameSession?.let(::playsThrough) == true

    private fun closeWithoutServer(servers: List<AudiobookServer>) {
        val open = _state.value ?: return
        if (servers.none { it.id == open.serverId }) close()
    }

    private suspend fun open(serverId: String, itemId: String) {
        if (_state.value == null) music.holdSilence() else letGo()
        _state.value = BookPlaybackState(serverId, itemId, "", null, null, 0.0, emptyList(), isLoading = true)
        withTimeoutOrNull(SERVER_POSITION_WAIT_MS) { repository.refreshContinueListening(serverId) }
        val details = playable(serverId, itemId)
        if (details == null) {
            _state.update { it?.copy(isLoading = false, hasFailed = true) }
            return
        }
        val book = BookTimeline(details.files, details.chapters)
        val kept = details.progress?.takeUnless { it.isFinished }?.currentTimeSeconds ?: 0.0
        val startSeconds = book.clamp(kept)
        val speed = details.progress?.speed ?: 1f
        timeline = book
        _state.value = BookPlaybackState(
            serverId = serverId,
            itemId = itemId,
            title = details.book.title,
            author = details.book.author,
            coverUrl = repository.coverUrl(details.book),
            durationSeconds = book.durationSeconds,
            chapters = book.chapters,
            chapterIndex = book.chapterAt(startSeconds)?.index ?: 0,
            isLoading = true,
            speed = speed,
            isInGame = gameSession != null
        )
        try {
            output = outputs.open(details, book.locate(startSeconds), OutputEvents()).also { it.setSpeed(speed) }
        } catch (e: IOException) {
            Logger.warn(TAG, "The book did not open: ${e.javaClass.simpleName}")
            _state.update { it?.copy(isLoading = false, hasFailed = true) }
            return
        }
        play()
    }

    private suspend fun playable(serverId: String, itemId: String): AudiobookDetails? {
        val known = repository.observeBook(serverId, itemId).first()
        if (known != null && known.files.isNotEmpty()) return known
        repository.refreshBook(serverId, itemId)
        return repository.observeBook(serverId, itemId).first()?.takeIf { it.files.isNotEmpty() }
    }

    private fun letGo() {
        store(ends = true, sends = true)
        ticking?.cancel()
        ticking = null
        output?.release()
        output = null
        timeline = null
    }

    private fun playsThrough(session: GameSessionAudio): Boolean =
        GamePlaybackPolicy.keepPlayingDuringGame(sourceIsLauncher = false, themePreviewActive = false, session = session)

    private fun volume(): Float {
        val session = gameSession ?: return 1f
        return GamePlaybackPolicy.duckedVolume(1f, session.bookVolumePercent)
    }

    private fun showChapter(seconds: Double) {
        val index = timeline?.chapterAt(seconds)?.index ?: return
        _state.update { if (it == null || it.chapterIndex == index) it else it.copy(chapterIndex = index) }
    }

    private fun tick() {
        ticking?.cancel()
        ticking = scope.launch {
            var ticks = 0
            while (true) {
                delay(TICK_MS)
                ticks++
                val seconds = position() ?: return@launch
                countSleep(seconds)
                showChapter(seconds)
                if (ticks % TICKS_PER_STORE == 0) store(ends = false, sends = ticks % TICKS_PER_SEND == 0)
            }
        }
    }

    private fun countSleep(seconds: Double) {
        val open = _state.value ?: return
        when (val timer = open.sleepTimer) {
            null -> return
            SleepTimer.EndOfChapter ->
                if ((timeline?.chapterAt(seconds)?.index ?: open.chapterIndex) > open.chapterIndex) endSleepTimer()
            is SleepTimer.Countdown ->
                if (timer.remainingSeconds <= 1) {
                    endSleepTimer()
                } else {
                    setSleepTimer(SleepTimer.Countdown(timer.remainingSeconds - 1))
                }
        }
    }

    private fun endSleepTimer() {
        setSleepTimer(null)
        pause()
    }

    private fun store(ends: Boolean, sends: Boolean, isFinished: Boolean = false) {
        val open = _state.value ?: return
        val seconds = position() ?: return
        val heard = listening.take(seconds, ends)
        if (heard == null && ends && !isFinished) return
        val place = AudiobookPosition(seconds, open.durationSeconds, isFinished)
        scope.launch {
            withContext(NonCancellable) {
                heard?.let { repository.recordListening(open.serverId, open.itemId, it) }
                repository.recordPosition(open.serverId, open.itemId, place)
                if (sends) repository.sendPending(open.serverId)
            }
        }
    }

    private inner class OutputEvents : BookOutput.Listener {
        override fun onPlayingChanged(isPlaying: Boolean) {
            _state.update { it?.copy(isPlaying = isPlaying) }
            val seconds = position() ?: return
            if (isPlaying) {
                listening.onPlaying(seconds)
                tick()
            } else {
                listening.onPaused()
                ticking?.cancel()
                store(ends = false, sends = true)
            }
        }

        override fun onLoadingChanged(isLoading: Boolean) {
            _state.update { it?.copy(isLoading = isLoading) }
        }

        override fun onEnded() {
            val nearEnd = (position() ?: 0.0) >= (timeline?.durationSeconds ?: 0.0) - FINISHED_WITHIN_SECONDS
            store(ends = true, sends = true, isFinished = nearEnd)
        }

        override fun onFailed() {
            _state.update { it?.copy(isPlaying = false, isLoading = false, hasFailed = true) }
        }
    }
}
