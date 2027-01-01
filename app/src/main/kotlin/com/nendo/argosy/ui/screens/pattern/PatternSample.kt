package com.nendo.argosy.ui.screens.pattern

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.nendo.argosy.domain.model.RetroPattern
import com.nendo.argosy.ui.retro.DriftingPattern
import com.nendo.argosy.ui.retro.PixelCover
import com.nendo.argosy.ui.retro.PixelCoverSize
import com.nendo.argosy.ui.retro.RetroAccent
import com.nendo.argosy.ui.retro.RetroSkin
import com.nendo.argosy.ui.retro.drawnWith
import com.nendo.argosy.ui.retro.frameStep
import com.nendo.argosy.ui.retro.pageSkin
import com.nendo.argosy.ui.retro.pixelCover
import com.nendo.argosy.ui.retro.pixelHeight
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.retro.rememberCoverColor
import com.nendo.argosy.ui.retro.rememberPixelCoverStore
import com.nendo.argosy.ui.retro.rememberRetroAccent
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.PixelLook

private const val CARD_EDGE = 3
private const val CARD_SIDES = 16
private const val CARD_CORNER = 4
private const val FACE_CORNER = 3
private const val ROOM_FOR_MEDIUM = 110
private const val ROOM_FOR_LARGE = 128
private const val ROOM_FOR_HOME = 200

@Composable
internal fun rememberPatternSkin(pattern: RetroPattern, platformSlug: String?, gameId: Long?, isDark: Boolean): RetroSkin {
    val shell = PixelLook.config.shell
    val cover = rememberCoverColor(gameId)
    return remember(pattern, platformSlug, cover, isDark, shell) {
        pageSkin(platformSlug, shell, isDark).drawnWith(pattern, cover)
    }
}

/**
 * A pattern as it looks behind one game, in dark or light mode.
 */
data class PatternDemo(
    val pattern: RetroPattern,
    val platformSlug: String?,
    val gameId: Long?,
    val coverPath: String?,
    val isDark: Boolean
)

@Composable
fun PatternDemoPicture(demo: PatternDemo, modifier: Modifier = Modifier) {
    PatternSample(rememberPatternSkin(demo.pattern, demo.platformSlug, demo.gameId, demo.isDark), demo.coverPath, modifier)
}

@Composable
internal fun rememberPatternDemo(state: PatternEditorState): PatternDemo {
    val isDark = isSampleDark(state)
    val sample = state.sample
    return remember(state.grid, state.colors, sample, state.sampleCover, isDark) {
        PatternDemo(RetroPattern("", state.grid, state.colors), sample?.platformSlug, sample?.id, state.sampleCover, isDark)
    }
}

@Composable
internal fun PatternSample(skin: RetroSkin, coverPath: String?, modifier: Modifier = Modifier) {
    val store = rememberPixelCoverStore()
    val accent = rememberRetroAccent()
    OnFrameGrid {
        BoxWithConstraints(modifier.clipToBounds().background(skin.ground)) {
            val size = when {
                maxHeight.value >= ROOM_FOR_HOME -> PixelCoverSize.FOCUSED
                maxHeight.value >= ROOM_FOR_LARGE -> PixelCoverSize.RESTING
                maxHeight.value >= ROOM_FOR_MEDIUM -> PixelCoverSize.TILE_MEDIUM
                else -> PixelCoverSize.TILE
            }
            LaunchedEffect(store, coverPath, size) { coverPath?.let { store.prepare(it, size) } }
            DriftingPattern(skin)
            val cover = store.cover(coverPath, size) ?: return@BoxWithConstraints
            Canvas(Modifier.fillMaxSize()) { card(cover, accent) }
        }
    }
}

@Composable
internal fun OnFrameGrid(content: @Composable () -> Unit) {
    val step = frameStep(LocalDensity.current.density)
    CompositionLocalProvider(LocalDensity provides Density(step.toFloat(), 1f), content = content)
}

private fun DrawScope.card(cover: PixelCover, accent: RetroAccent) {
    val width = cover.width + CARD_SIDES
    val height = cover.height + CARD_SIDES
    val left = (pixelWidth - width) / 2
    val top = (pixelHeight - height) / 2
    pixelRound(left, top, width, height, CARD_CORNER, accent.ring[1])
    pixelRound(left + CARD_EDGE, top + CARD_EDGE, width - 2 * CARD_EDGE, height - 2 * CARD_EDGE, FACE_CORNER, accent.fill)
    pixelCover(cover, left + CARD_SIDES / 2, top + CARD_SIDES / 2, grey = false, fill = null)
}

@Composable
internal fun isSampleDark(state: PatternEditorState): Boolean = state.isDark ?: LocalArgosyTheme.current.isDark
