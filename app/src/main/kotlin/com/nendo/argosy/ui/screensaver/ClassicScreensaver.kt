package com.nendo.argosy.ui.screensaver

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.retro.DriftingPattern
import com.nendo.argosy.ui.retro.PixelCoverSize
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelGrid
import com.nendo.argosy.ui.retro.PixelText
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.pixelCover
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.rememberFadedSkin
import com.nendo.argosy.ui.retro.rememberPageSkin
import com.nendo.argosy.ui.retro.rememberPixelCoverStore
import com.nendo.argosy.ui.retro.rememberRetroAccent
import com.nendo.argosy.ui.theme.reducedMotion
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val CARD_WIDTH = 176
private const val CARD_HEIGHT = 212
private const val CARD_CORNER = 4
private const val FACE_CORNER = 3
private const val CARD_EDGE = 3
private const val COVER_TOP = 12
private const val COVER_ROOM = 148
private const val PLATFORM_TOP = 168
private const val TITLE_TOP = 182
private const val TEXT_INSET = 10
private const val PIXELS_PER_SECOND_ACROSS = 30f
private const val PIXELS_PER_SECOND_DOWN = 22f
private const val LONGEST_FRAME_SECONDS = 0.1f
private const val NANOS_PER_SECOND = 1_000_000_000f
private const val FADE_STEPS = 5
private const val FADE_STEP_MS = 60L

/**
 * A card's place in a field, in whole pixels, moving until it meets an edge and turns.
 */
class BouncingCard(private var left: Float, private var top: Float) {
    private var right = true
    private var down = true

    val x: Int get() = left.roundToInt()
    val y: Int get() = top.roundToInt()

    /**
     * Moves on by [seconds] in a field the card's corner can go [roomX] by [roomY] in. True when it met
     * an edge.
     */
    fun move(seconds: Float, roomX: Int, roomY: Int): Boolean {
        left += seconds * PIXELS_PER_SECOND_ACROSS * if (right) 1 else -1
        top += seconds * PIXELS_PER_SECOND_DOWN * if (down) 1 else -1
        val turnsAcross = left <= 0f && !right || left >= roomX && right
        val turnsDown = top <= 0f && !down || top >= roomY && down
        if (turnsAcross) right = !right
        if (turnsDown) down = !down
        left = left.coerceIn(0f, roomX.coerceAtLeast(0).toFloat())
        top = top.coerceIn(0f, roomY.coerceAtLeast(0).toFloat())
        return turnsAcross || turnsDown
    }
}

@Composable
internal fun ClassicScreensaver(slide: ScreensaverSlide, onShown: (gameId: Long) -> Unit, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(slide) }
    var seen by remember { mutableIntStateOf(FADE_STEPS) }
    val waiting by rememberUpdatedState(slide)
    var meetings by remember { mutableIntStateOf(0) }
    val skin = rememberFadedSkin(rememberPageSkin(shown.game.platformSlug, shown.game))
    val still = reducedMotion()
    LaunchedEffect(meetings, if (still) slide else null) {
        onShown(shown.game.id)
        if (waiting == shown) return@LaunchedEffect
        while (seen > 0) {
            delay(FADE_STEP_MS)
            seen--
        }
        shown = waiting
        onShown(shown.game.id)
        while (seen < FADE_STEPS) {
            delay(FADE_STEP_MS)
            seen++
        }
    }
    PixelGrid(modifier) {
        val roomX = maxWidth.value.toInt() - CARD_WIDTH
        val roomY = maxHeight.value.toInt() - CARD_HEIGHT
        val card = remember { BouncingCard(roomX / 3f, roomY / 4f) }
        var place by remember { mutableStateOf(card.x to card.y) }
        LaunchedEffect(roomX, roomY, still) {
            if (still) return@LaunchedEffect
            var last = withFrameNanos { it }
            while (true) withFrameNanos { now ->
                val seconds = ((now - last) / NANOS_PER_SECOND).coerceAtMost(LONGEST_FRAME_SECONDS)
                last = now
                if (card.move(seconds, roomX, roomY)) meetings++
                place = card.x to card.y
            }
        }
        DriftingPattern(skin)
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                translationX = place.first * density
                translationY = place.second * density
            }
        ) { GameCard(shown, seen / FADE_STEPS.toFloat()) }
    }
}

@Composable
private fun GameCard(slide: ScreensaverSlide, seen: Float) {
    val store = rememberPixelCoverStore()
    val accent = rememberRetroAccent()
    val size = PixelCoverSize.FOCUSED
    LaunchedEffect(store, slide.coverPath) { slide.coverPath?.let { store.prepare(it, size) } }
    Canvas(Modifier.fillMaxSize()) {
        pixelRound(CARD_EDGE, CARD_EDGE, CARD_WIDTH, CARD_HEIGHT, CARD_CORNER, Color.Black.copy(alpha = SHADE))
        pixelRound(0, 0, CARD_WIDTH, CARD_HEIGHT, CARD_CORNER, accent.ring[1])
        pixelRound(CARD_EDGE, CARD_EDGE, CARD_WIDTH - 2 * CARD_EDGE, CARD_HEIGHT - 2 * CARD_EDGE, FACE_CORNER, accent.fill)
    }
    Box(Modifier.fillMaxSize().alpha(seen)) {
        val cover = store.cover(slide.coverPath, size)
        if (cover != null) {
            Canvas(Modifier.fillMaxSize()) {
                pixelCover(cover, (CARD_WIDTH - cover.width) / 2, COVER_TOP + (COVER_ROOM - cover.height) / 2, grey = false, fill = null)
            }
        }
        CardLine(slide.platformName.uppercase(), PixelFont.LABEL, RetroColors.white, PLATFORM_TOP)
        CardLine(slide.game.title, PixelFont.TITLE, RetroColors.white, TITLE_TOP, maxLines = 2)
    }
}

private const val SHADE = 0.5f

@Composable
private fun CardLine(text: String, font: PixelFont, color: Color, top: Int, maxLines: Int = 1) {
    PixelText(
        text = text,
        font = font,
        color = color,
        maxLines = maxLines,
        textAlign = TextAlign.Center,
        modifier = Modifier.offset(x = TEXT_INSET.dp, y = top.dp).width((CARD_WIDTH - 2 * TEXT_INSET).dp)
    )
}
