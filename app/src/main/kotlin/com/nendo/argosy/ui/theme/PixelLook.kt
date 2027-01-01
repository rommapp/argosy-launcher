package com.nendo.argosy.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.ReadyMadePatterns
import com.nendo.argosy.data.preferences.RetroPatternsRepository
import com.nendo.argosy.data.preferences.ScreenRoom
import com.nendo.argosy.data.preferences.ScreenRoomStore
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.domain.model.ReadyMadePattern
import com.nendo.argosy.domain.model.RetroAccentFrom
import com.nendo.argosy.domain.model.RetroConfig
import com.nendo.argosy.domain.model.RetroPattern
import com.nendo.argosy.ui.common.CoverGlowSource
import com.nendo.argosy.ui.retro.ConsoleInView
import com.nendo.argosy.ui.retro.consoleAccent
import com.nendo.argosy.ui.retro.coverAccent
import com.nendo.argosy.ui.screens.common.GradientExtractionDelegate
import dagger.Lazy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

private const val ACCENT_SETTLE_MS = 220L

/**
 * Whether the whole app draws in the 16-bit look. It is one value for the process, readable outside
 * composition, and a composable that reads it is drawn again when it changes. [config] is what the
 * player set for the look, [gameAccent] the selected game's accent while the accent follows the games
 * and a page shows any, and [patterns] the backdrops the player drew.
 */
object PixelLook {
    var isOn: Boolean by mutableStateOf(false)
        internal set

    var config: RetroConfig by mutableStateOf(RetroConfig())
        internal set

    var gameAccent: Color? by mutableStateOf(null)
        internal set

    var patterns: List<RetroPattern> by mutableStateOf(emptyList())
        internal set

    /**
     * The patterns that come with Argosy, empty while the player has them off.
     */
    var readyMadePatterns: List<ReadyMadePattern> by mutableStateOf(emptyList())
        internal set

    internal val console = MutableStateFlow<ConsoleInView?>(null)

    internal var pagesWithBars: Int by mutableIntStateOf(0)
}

/**
 * Whether [layout] brings the 16-bit look on a screen with [room].
 */
fun wearsPixelLook(layout: HomeLayoutSettings, room: ScreenRoom): Boolean =
    room.fit(layout).selected == HomeLayoutKind.RETRO

/**
 * Keeps [PixelLook] in step with the chosen Home layout, its settings and the selected game.
 */
@Singleton
class PixelLookWatcher @Inject constructor(
    private val displayPreferences: DisplayPreferencesRepository,
    private val screenRoom: ScreenRoomStore,
    private val coverGlow: Lazy<CoverGlowSource>,
    private val gradients: Lazy<GradientExtractionDelegate>,
    private val games: Lazy<GameRepository>,
    private val drawnPatterns: RetroPatternsRepository,
    private val readyMade: ReadyMadePatterns
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun start(scope: CoroutineScope) {
        scope.launch { drawnPatterns.patterns.collect { PixelLook.patterns = it } }
        scope.launch {
            drawnPatterns.usesReadyMade
                .flatMapLatest { isOn -> if (isOn) readyMade.all else flowOf(emptyList()) }
                .collect { PixelLook.readyMadePatterns = it }
        }
        val worn = combine(displayPreferences.preferences, screenRoom.room) { display, room ->
            display.homeLayout.retro.takeIf { wearsPixelLook(display.homeLayout, room) }
        }
        scope.launch {
            worn.distinctUntilChanged()
                .onEach { config ->
                    if (config != null) PixelLook.config = config
                    PixelLook.isOn = config != null
                }
                .map { it?.accentFrom ?: RetroAccentFrom.MINE }
                .distinctUntilChanged()
                .flatMapLatest(::accents)
                .collect { PixelLook.gameAccent = it }
        }
    }

    @OptIn(FlowPreview::class)
    private fun accents(from: RetroAccentFrom): Flow<Color?> = when (from) {
        RetroAccentFrom.MINE -> flowOf(null)
        RetroAccentFrom.CONSOLE -> consoles().debounce(ACCENT_SETTLE_MS).map(::consoleAccent)
        RetroAccentFrom.COVER -> covers().debounce(ACCENT_SETTLE_MS)
    }.distinctUntilChanged()

    private fun consoles(): Flow<String?> = combine(
        PixelLook.console,
        coverGlow.get().focusedGame.map { id -> id?.let { games.get().getById(it) }?.platformSlug }
    ) { page, game -> page?.platformSlug ?: game }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun covers(): Flow<Color?> = coverGlow.get().focusedGame.flatMapLatest { game ->
        if (game == null) flowOf(null) else gradients.get().gradients.mapNotNull { it[game]?.first }.map(::coverAccent)
    }
}
