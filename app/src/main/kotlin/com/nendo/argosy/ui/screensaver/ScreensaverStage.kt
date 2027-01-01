package com.nendo.argosy.ui.screensaver

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The screensaver as every screen of the app sees it.
 */
object ScreensaverStage {
    private val _holdsScreen = MutableStateFlow(false)
    private val _isShowing = MutableStateFlow(false)
    private val _startedAtMs =MutableStateFlow(0L)
    private val _presentationsInView = MutableStateFlow(0)
    private val _previews =MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /**
     * Whether the screens stay on for the screensaver, before it starts and while it runs.
     */
    val holdsScreen: StateFlow<Boolean> = _holdsScreen.asStateFlow()

    /**
     * When it last started, on the clock of [android.os.SystemClock.elapsedRealtime].
     */
    val startedAtMs: StateFlow<Long> = _startedAtMs.asStateFlow()

    /**
     * Requests to start it at once.
     */
    val previews: SharedFlow<Unit> = _previews.asSharedFlow()

    /**
     * The game drawn now, which opens when the player confirms.
     */
    @Volatile
    var shownGameId: Long? = null
        private set

    /**
     * How many presentation screens the player can see now. Another app on top of one takes it out.
     */
    val presentationsInView: StateFlow<Int> = _presentationsInView.asStateFlow()

    fun presentationAppeared() = _presentationsInView.update { it + 1 }

    fun presentationLeft() = _presentationsInView.update { it - 1 }

    fun show(gameId: Long) {
        shownGameId = gameId
    }

    /**
     * Whether it covers the app now, its way in and out included.
     */
    val isShowing: StateFlow<Boolean> = _isShowing.asStateFlow()

    fun setShowing(showing: Boolean) {
        _isShowing.value = showing
    }

    fun holdScreen(holds: Boolean) {
        _holdsScreen.value = holds
    }

    fun markStarted(atMs: Long) {
        _startedAtMs.value = atMs
    }

    fun startNow() {
        _previews.tryEmit(Unit)
    }
}
