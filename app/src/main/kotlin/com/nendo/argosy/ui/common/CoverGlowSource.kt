package com.nendo.argosy.ui.common

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.nendo.argosy.ui.components.CoverGlowPalette
import com.nendo.argosy.ui.components.coverGlowPalette
import com.nendo.argosy.ui.screens.common.GradientExtractionDelegate
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.util.SafeCoroutineScope
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

private class CoverGlowFocus(val reporter: Any, val gameId: Long, val hasCover: Boolean)

/**
 * The cover colours every cover glow draws, taken from the game most recently focused on a screen
 * that is still open. One instance serves the whole process, and both displays of a dual-screen
 * device draw the same colours. Empty while no open screen has focused a game, and for a focused
 * game with no cover; empty selects the theme colour.
 */
@Singleton
class CoverGlowSource @Inject constructor(
    private val gradientExtractionDelegate: GradientExtractionDelegate
) {
    private val scope = SafeCoroutineScope(Dispatchers.Default, "CoverGlowSource")
    private val focused = MutableStateFlow<List<CoverGlowFocus>>(emptyList())

    val seeds: StateFlow<List<Color>> =
        combine(focused, gradientExtractionDelegate.gradients) { open, gradients ->
            open.lastOrNull()?.let { it to gradients[it.gameId] }
        }
            .runningFold(emptyList<Color>()) { held, step ->
                step?.let { (focus, gradient) -> nextCoverGlowSeeds(held, gradient, focus.hasCover) }.orEmpty()
            }
            .distinctUntilChanged()
            .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /**
     * The game most recently focused, kept after its screen closes. Null until a screen focuses one.
     */
    val lastFocusedGame: StateFlow<Long?> =
        focused.mapNotNull { it.lastOrNull()?.gameId }.stateIn(scope, SharingStarted.Eagerly, null)

    /**
     * Makes [gameId] the game the glow follows until [reporter] focuses another or is released, and
     * asks the shared gradient cache for its colours when they are not loaded yet.
     */
    fun focus(reporter: Any, gameId: Long, coverPath: String?) {
        focused.update { open ->
            open.filterNot { it.reporter === reporter } + CoverGlowFocus(reporter, gameId, hasCover = coverPath != null)
        }
        if (gradientExtractionDelegate.hasGradient(gameId)) return
        gradientExtractionDelegate.loadPersistedGradientsForGames(scope, listOf(gameId))
        gradientExtractionDelegate.extractForGame(scope, gameId, coverPath)
    }

    /**
     * The main color of [gameId]'s cover, read from the shared gradient cache. Null until it is known.
     */
    fun coverColor(gameId: Long): Flow<Color?> = gradientExtractionDelegate.gradients
        .onStart {
            if (!gradientExtractionDelegate.hasGradient(gameId)) {
                gradientExtractionDelegate.loadPersistedGradientsForGames(scope, listOf(gameId))
            }
        }
        .map { it[gameId]?.first }

    /**
     * Drops the game [reporter] focused. The glow returns to the game focused before it on a screen
     * still open, or to the theme colour when there is none.
     */
    fun release(reporter: Any) {
        focused.update { open -> open.filterNot { it.reporter === reporter } }
    }
}

internal fun nextCoverGlowSeeds(
    held: List<Color>,
    gradient: Pair<Color, Color>?,
    hasCover: Boolean
): List<Color> = when {
    gradient != null -> gradient.toList()
    !hasCover -> emptyList()
    else -> held
}

val LocalCoverGlowSource = staticCompositionLocalOf<CoverGlowSource?> { null }

@EntryPoint
@InstallIn(SingletonComponent::class)
interface CoverGlowSourceEntryPoint {
    fun coverGlowSource(): CoverGlowSource
}

fun coverGlowSource(context: Context): CoverGlowSource =
    EntryPointAccessors.fromApplication(context.applicationContext, CoverGlowSourceEntryPoint::class.java)
        .coverGlowSource()

/**
 * Tells the shared cover glow which game this screen has focused. Null keeps the last game this
 * screen focused. The glow lets go of it once the screen leaves.
 */
@Composable
fun ReportCoverGlowFocus(gameId: Long?, coverPath: String?) {
    val source = LocalCoverGlowSource.current ?: return
    val reporter = remember { Any() }
    DisposableEffect(source, reporter) {
        onDispose { source.release(reporter) }
    }
    LaunchedEffect(source, gameId, coverPath) {
        if (gameId != null) source.focus(reporter, gameId, coverPath)
    }
}

@Composable
fun rememberCoverGlowPalette(): CoverGlowPalette {
    val seeds by (LocalCoverGlowSource.current?.seeds ?: NoSeeds).collectAsState()
    val isDarkTheme = LocalArgosyTheme.current.isDark
    val fallback = LocalArgosyTheme.current.accent
    return remember(seeds, fallback, isDarkTheme) {
        coverGlowPalette(seeds = seeds, fallback = fallback, isDarkTheme = isDarkTheme)
    }
}

private val NoSeeds: StateFlow<List<Color>> = MutableStateFlow(emptyList<Color>()).asStateFlow()
