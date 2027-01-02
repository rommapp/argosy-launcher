package com.nendo.argosy.ui.screens.audiobooks.retro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.clipRect
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelCoverSize
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.retro.rememberRetroPulse
import com.nendo.argosy.ui.screens.audiobooks.BookTile
import com.nendo.argosy.ui.screens.audiobooks.BookUi
import com.nendo.argosy.ui.screens.audiobooks.BooksUiState
import com.nendo.argosy.ui.screens.audiobooks.BooksZone
import com.nendo.argosy.ui.screens.music.retro.plank
import com.nendo.argosy.ui.screens.music.retro.retroTaps
import com.nendo.argosy.ui.screens.music.retro.shelfSwipes
import com.nendo.argosy.ui.theme.reducedMotion
import kotlin.math.roundToInt
import kotlin.math.sign

private const val SLIDE = 26f
private const val SLIDE_MS = 160
private const val NEAR = 3
private const val STACK_LOWER = 8

internal class BookcaseActions(
    val onStep: (delta: Int) -> Unit,
    val onPress: () -> Unit,
    val onHold: () -> Unit
)

private val BookTile.books: List<BookUi>
    get() = when (this) {
        is BookTile.Book -> listOf(book)
        is BookTile.Group -> group.books.take(MOST_IN_STACK)
    }

@Composable
internal fun RetroBookcase(
    state: BooksUiState,
    painter: BookPainter,
    layout: BookcaseLayout,
    actions: BookcaseActions,
    modifier: Modifier = Modifier
) {
    val tiles = state.shelf
    val focus = state.shelfIndex
    val focused = tiles.getOrNull(focus) ?: return
    val showsCovers = state.isLandingPage
    val onShelf = state.zone != BooksZone.HEADER
    val pulse = rememberRetroPulse(LocalRetroAccent.current, active = onShelf)
    val stands = remember(tiles, focus, layout, showsCovers) { layout.beside(tiles, focus, showsCovers) }
    val slide = rememberShelfSlide(focus, key = state.listing.choice)
    PrepareBooks(painter, layout, tiles, focus, stands, showsCovers)
    fun stepsTo(x: Int): Int? = when {
        x in layout.frontLeft until layout.frontLeft + layout.covers.front.width + PAGES_DEPTH -> 0
        else -> stands.firstOrNull { it.holds(x) }?.let { it.index - focus }
    }
    Canvas(
        modifier
            .fillMaxSize()
            .retroTaps(
                onHold = { x, y ->
                    if (y in layout.frontTop until layout.shelf.plankTop) {
                        stepsTo(x)?.let { if (it == 0) actions.onHold() else actions.onStep(it) }
                    }
                },
                onTap = { x, y ->
                    if (y in layout.frontTop until layout.shelf.plankTop) {
                        stepsTo(x)?.let { if (it == 0) actions.onPress() else actions.onStep(it) }
                    }
                }
            )
            .shelfSwipes(onSwipe = actions.onStep)
    ) {
        plank(layout.shelf)
        val bottom = layout.shelf.plankTop
        val shift = slide.value.roundToInt()
        with(painter) {
            stands.forEach { stand ->
                val x = stand.left + shift
                if (x >= pixelWidth || x + stand.width <= 0) return@forEach
                if (showsCovers) {
                    val size = layout.covers.resting
                    tiles[stand.index].books.forEach { front(it, x, bottom - size.height, size, ring = null) }
                } else {
                    var left = x
                    tiles[stand.index].books.forEach { book ->
                        val width = layout.spineWidth(book)
                        spine(book, left, bottom, width, layout.spineHeight(book))
                        left += width + 1
                    }
                }
            }
            val size = layout.covers.front
            val left = layout.frontLeft + shift
            clipRect(bottom = bottom * density) {
                focused.books.withIndex().reversed().forEach { (behind, book) ->
                    val x = left + layout.stackOffset(behind)
                    val y = layout.frontTop + behind * STACK_LOWER
                    front(book, x, y, size, if (behind == 0 && onShelf) pulse() else null)
                }
            }
        }
    }
}

@Composable
private fun rememberShelfSlide(focus: Int, key: Any): Animatable<Float, *> {
    val slide = remember { Animatable(0f) }
    var previous by remember(key) { mutableIntStateOf(focus) }
    val still = reducedMotion()
    LaunchedEffect(focus, key) {
        val step = focus - previous
        previous = focus
        if (step == 0 || still) return@LaunchedEffect slide.snapTo(0f)
        slide.snapTo(SLIDE * sign(step.toFloat()))
        slide.animateTo(0f, tween(SLIDE_MS))
    }
    return slide
}

@Composable
private fun PrepareBooks(
    painter: BookPainter,
    layout: BookcaseLayout,
    tiles: List<BookTile>,
    focus: Int,
    stands: List<ShelfStand>,
    showsCovers: Boolean
) {
    LaunchedEffect(painter, layout, tiles, focus) {
        tiles[focus].books.forEach { painter.prepare(it, layout.covers.front) }
        val resting = if (showsCovers) layout.covers.resting else PixelCoverSize.THUMB
        stands.forEach { stand -> tiles[stand.index].books.forEach { painter.prepare(it, resting) } }
        (focus - NEAR..focus + NEAR).forEach { near ->
            tiles.getOrNull(near)?.books?.firstOrNull()?.let {
                painter.prepare(it, layout.covers.front)
                painter.prepare(it, resting)
            }
        }
    }
}
