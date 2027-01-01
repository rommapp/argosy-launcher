package com.nendo.argosy.ui.screens.gamedetail.delegates

import com.nendo.argosy.data.download.DownloadFormats
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.domain.usecase.download.DownloadGameUseCase
import com.nendo.argosy.ui.screens.common.GameDownloadActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The formats a game can be downloaded in, the stored file first. [usualIndex] is the one its
 * platform is set to, and [isOpen] holds while the menu shows.
 */
data class DownloadAsState(
    val gameId: Long,
    val gameTitle: String,
    val formats: List<String>,
    val usualIndex: Int = 0,
    val focusIndex: Int = 0,
    val isOpen: Boolean = false
)

/**
 * Downloads one game in a format picked for it, whatever its platform is set to.
 */
class DownloadAsDelegate @Inject constructor(
    private val games: GameRepository,
    private val platforms: PlatformRepository,
    private val downloadGame: DownloadGameUseCase,
    private val downloads: GameDownloadActions
) {
    private val _state = MutableStateFlow<DownloadAsState?>(null)

    /**
     * What the game can be downloaded as, or null when the stored file is the only choice.
     */
    val state: StateFlow<DownloadAsState?> = _state.asStateFlow()

    private var lookup: Job? = null

    /**
     * Asks RomM what it can convert [gameId] to.
     */
    fun bind(scope: CoroutineScope, gameId: Long) {
        if (_state.value?.gameId == gameId) return
        lookup?.cancel()
        _state.value = null
        lookup = scope.launch {
            val game = games.getById(gameId) ?: return@launch
            if (DownloadFormats.forPlatform(game.platformSlug).isEmpty()) return@launch
            val offered = downloadGame.formatsOf(gameId).ifEmpty { return@launch }
            val formats = listOf(DownloadFormats.ORIGINAL) + offered
            val usual = formats.indexOf(platforms.downloadFormat(game.platformId)).coerceAtLeast(0)
            _state.value = DownloadAsState(gameId, game.title, formats, usualIndex = usual)
        }
    }

    fun open() = _state.update { it?.copy(isOpen = true, focusIndex = it.usualIndex) }

    fun close() = _state.update { it?.copy(isOpen = false) }

    fun moveFocus(delta: Int): Boolean {
        val state = _state.value ?: return false
        val next = state.focusIndex + delta
        if (next !in state.formats.indices) return false
        _state.update { it?.copy(focusIndex = next) }
        return true
    }

    fun confirmFocused(scope: CoroutineScope) {
        _state.value?.let { choose(scope, it.focusIndex) }
    }

    /**
     * Starts the download in the format at [index] and closes the menu.
     */
    fun choose(scope: CoroutineScope, index: Int) {
        val state = _state.value ?: return
        val format = state.formats.getOrNull(index) ?: return
        close()
        scope.launch { downloads.queueDownload(state.gameId, format) }
    }
}
