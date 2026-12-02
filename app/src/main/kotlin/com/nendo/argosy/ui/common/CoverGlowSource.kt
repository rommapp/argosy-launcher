package com.nendo.argosy.ui.common

import android.content.Context
import androidx.compose.runtime.Composable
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
import com.nendo.argosy.ui.theme.LocalLauncherTheme
import com.nendo.argosy.util.SafeCoroutineScope
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn

private class CoverGlowFocus(val gameId: Long, val hasCover: Boolean)

/**
 * The cover colours every cover glow draws, taken from the game most recently focused on any
 * screen. One instance serves the whole process, so both displays of a dual-screen device draw the
 * same colours. Empty until a focused game yields colours, and empty again for a focused game with
 * no cover; empty selects the theme fallback.
 */
@Singleton
class CoverGlowSource @Inject constructor(
    private val gradientExtractionDelegate: GradientExtractionDelegate
) {
    private val scope = SafeCoroutineScope(Dispatchers.Default, "CoverGlowSource")
    private val focused = MutableStateFlow<CoverGlowFocus?>(null)

    val seeds: StateFlow<List<Color>> =
        combine(focused, gradientExtractionDelegate.gradients) { focus, gradients ->
            focus?.let { it to gradients[it.gameId] }
        }
            .runningFold(emptyList<Color>()) { held, step ->
                step?.let { (focus, gradient) -> nextCoverGlowSeeds(held, gradient, focus.hasCover) } ?: held
            }
            .distinctUntilChanged()
            .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /**
     * Makes [gameId] the game the glow follows, and asks the shared gradient cache for its colours
     * when they are not loaded yet.
     */
    fun focus(gameId: Long, coverPath: String?) {
        focused.value = CoverGlowFocus(gameId, hasCover = coverPath != null)
        if (gradientExtractionDelegate.hasGradient(gameId)) return
        gradientExtractionDelegate.loadPersistedGradientsForGames(scope, listOf(gameId))
        gradientExtractionDelegate.extractForGame(scope, gameId, coverPath)
    }
}

/**
 * The seed colours to show next. A sampled pair replaces [held]; a game with no cover to sample
 * yields none, which selects the theme fallback; a cover still being sampled keeps [held].
 */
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
 * Tells the shared cover glow which game this screen has focused. Null leaves the colours as they
 * are.
 */
@Composable
fun ReportCoverGlowFocus(gameId: Long?, coverPath: String?) {
    val source = LocalCoverGlowSource.current ?: return
    LaunchedEffect(source, gameId, coverPath) {
        if (gameId != null) source.focus(gameId, coverPath)
    }
}

@Composable
fun rememberCoverGlowPalette(): CoverGlowPalette {
    val seeds by (LocalCoverGlowSource.current?.seeds ?: NoSeeds).collectAsState()
    val isDarkTheme = LocalLauncherTheme.current.isDarkTheme
    val fallback = LocalArgosyTheme.current.focusAccent
    return remember(seeds, fallback, isDarkTheme) {
        coverGlowPalette(seeds = seeds, fallback = fallback, isDarkTheme = isDarkTheme)
    }
}

private val NoSeeds: StateFlow<List<Color>> = MutableStateFlow(emptyList<Color>()).asStateFlow()
