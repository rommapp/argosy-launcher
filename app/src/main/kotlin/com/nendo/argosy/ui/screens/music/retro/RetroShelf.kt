package com.nendo.argosy.ui.screens.music.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.MusicColumn
import com.nendo.argosy.domain.model.MusicColumnKind
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLines
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.retro.rememberRetroPulse
import com.nendo.argosy.ui.screens.home.retro.rememberRetroRowPosition
import com.nendo.argosy.ui.screens.music.MusicUiState
import com.nendo.argosy.ui.screens.music.MusicZone
import com.nendo.argosy.ui.screens.music.musicColumnTitle
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

private const val BEHIND_ACROSS = 7
private const val BEHIND_UP = 6
private const val RING = 4
private const val SWIPE = 74
private const val FLIP_SWIPE = 40
private const val GRAIN_PITCH = 74
private const val BIG_AROUND = 5
private const val PLANK_DARK = 0.35f
private const val PLANK_GRAIN = 0.5f
private const val PLANK_UNDER = 0.68f

private val plankFace = lerp(RetroColors.shipHull, RetroColors.shadow, PLANK_DARK)
private val plankGrain = lerp(RetroColors.shipHull, RetroColors.shadow, PLANK_GRAIN)
private val plankUnder = lerp(RetroColors.shipHull, RetroColors.shadow, PLANK_UNDER)

internal data class RetroShelfActions(
    val onTap: (steps: Int) -> Unit,
    val onHold: (steps: Int) -> Unit,
    val onSwipe: (delta: Int) -> Unit,
    val onFlip: (delta: Int) -> Unit
)

private class OutRecord(val sleeves: RetroSleeves, val name: String, val chip: String?, val frames: List<ImageBitmap>)

@Composable
internal fun RetroShelf(
    state: MusicUiState,
    art: RetroSleeveArt,
    layout: RetroShelfLayout,
    actions: RetroShelfActions,
    modifier: Modifier = Modifier
) {
    val columns = state.columns
    val focus = state.focusIndex
    val focused = columns.getOrNull(focus) ?: return
    val stack = state.focusedStack
    val lines = LocalPixelLines.current
    val pulse = rememberRetroPulse(LocalRetroAccent.current, active = state.zone == MusicZone.COLUMNS)
    val turn = rememberRecordTurn(active = true)
    val position = rememberRetroRowPosition(focus, columns.size, state.wraps, key = state.grouping)
    val nearby = remember(layout, focus, columns.size, state.wraps) { layout.around(focus, columns.size, state.wraps) }
    val names = nearby.associateWith { musicColumnTitle(columns[it]) }
    val sleeves = remember(focused, stack) { shelfSleeves(focused, stack) }
    PrepareSleeves(art, sleeves, nearby.map { columns[it] }, layout.size)
    val name = stack?.front?.title ?: names.getValue(focus)
    val label = art.cover(sleeves.record, layout.size.out)
    val disc = remember(layout.size) { DiscShape(layout.size.out.width) }
    val out = OutRecord(
        sleeves = sleeves,
        name = name,
        chip = when {
            stack != null -> stringResource(R.string.music_library_contents_position, stack.index + 1, stack.albums.size)
            focused.hiddenAlbumCount > 0 -> stringResource(R.string.music_library_more_albums, focused.hiddenAlbumCount)
            else -> null
        },
        frames = rememberRecordFrames(label, plainSleeveColor(name), disc)
    )
    val painter = remember(art, lines) { RetroSleevePainter(art, lines) }
    fun stepsTo(x: Int, y: Int): Int? = nearby.firstOrNull { ShelfPlace(position.offsetOf(it), layout).holds(x, y) }
        ?.let { stepsBetween(focus, it, columns.size, state.wraps) }
    Canvas(
        modifier
            .fillMaxSize()
            .retroTaps(
                onHold = { x, y -> stepsTo(x, y)?.let(actions.onHold) },
                onTap = { x, y -> stepsTo(x, y)?.let(actions.onTap) }
            )
            .shelfSwipes(actions.onSwipe, actions.onFlip)
    ) {
        plank(layout)
        nearby.map { it to position.offsetOf(it) }.sortedByDescending { abs(it.second) }.forEach { (index, offset) ->
            val place = ShelfPlace(offset, layout)
            if (place.left >= pixelWidth || place.left + place.side + layout.size.recordOut <= 0) return@forEach
            if (index == focus && place.standsOut) {
                outRecord(painter, out, place, turn(), pulse().takeIf { state.zone == MusicZone.COLUMNS })
                out.chip?.let { chip(it, place, lines) }
            } else {
                resting(painter, columns[index], names.getValue(index), place)
            }
            if (columns[index].key == state.playing.sourceId) {
                pixelRect(place.left + 2, place.top + 2, BARS_WIDTH + 4, BARS_WIDTH + 2, RetroColors.well)
                playingBars(place.left + 4, place.top + 3, if (state.playing.isPlaying) turn() else 0, RetroColors.good)
            }
        }
    }
}

@Composable
private fun PrepareSleeves(art: RetroSleeveArt, focused: RetroSleeves, nearby: List<MusicColumn>, size: ShelfSize) {
    LaunchedEffect(art, focused, nearby, size) {
        focused.all.forEach { art.prepare(it, size.out) }
        val fronts = nearby.mapNotNull { shelfSleeves(it, null).front }
        fronts.forEach { art.prepare(it, size.resting) }
        fronts.take(BIG_AROUND).forEach { art.prepare(it, size.out) }
    }
}

@Composable
internal fun Modifier.shelfSwipes(onSwipe: (delta: Int) -> Unit, onFlip: (delta: Int) -> Unit = {}): Modifier {
    val currentOnSwipe by rememberUpdatedState(onSwipe)
    val currentOnFlip by rememberUpdatedState(onFlip)
    return pointerInput(Unit) {
        var across = 0f
        var down = 0f
        detectDragGestures(
            onDragStart = {
                across = 0f
                down = 0f
            }
        ) { change, amount ->
            change.consume()
            across += amount.x
            down += amount.y
            val pitch = SWIPE * density
            if (abs(across) >= pitch / 2 && abs(across) > abs(down)) {
                currentOnSwipe(if (across < 0) 1 else -1)
                across -= sign(across) * pitch
                down = 0f
            } else if (abs(down) >= FLIP_SWIPE * density && abs(down) > abs(across)) {
                currentOnFlip(if (down < 0) 1 else -1)
                across = 0f
                down = 0f
            }
        }
    }
}

internal fun DrawScope.plank(layout: RetroShelfLayout) {
    val y = layout.plankTop
    pixelRect(0, y, pixelWidth, 8, plankFace)
    pixelRect(0, y, pixelWidth, 1, RetroColors.shipHull)
    pixelRect(0, y + 8, pixelWidth, PLANK_HEIGHT - 8, plankUnder)
    for (x in layout.margin until pixelWidth step GRAIN_PITCH) pixelRect(x, y + 3, 26, 1, plankGrain)
}

private fun DrawScope.outRecord(painter: RetroSleevePainter, out: OutRecord, place: ShelfPlace, step: Int, ring: Color?) {
    val x = place.left
    val y = place.top
    with(painter) {
        record(out.frames, x + (place.near * place.recordOut).roundToInt(), y, step)
        out.sleeves.behind.withIndex().reversed().forEach { (index, picture) ->
            val left = x - (index + 1) * BEHIND_ACROSS
            val top = y - (index + 1) * BEHIND_UP
            sleeve(picture, out.name, left, top, place.cover)
            pixelRect(left, top, place.side, place.side, RetroColors.dimmed)
        }
        if (ring != null) pixelRound(x - RING, y - RING, place.side + 2 * RING, place.side + RING + 2, 3, ring)
        sleeve(out.sleeves.front, out.name, x, y, place.cover)
    }
}

private fun DrawScope.resting(painter: RetroSleevePainter, column: MusicColumn, name: String, place: ShelfPlace) {
    with(painter) {
        val front = shelfSleeves(column, null).front
        sleeve(front, name, place.left, place.top, place.cover)
        if (front != null && column.kind != MusicColumnKind.ALBUM) tag(name, place.left, place.top, place.side)
    }
    pixelRect(place.left, place.top, place.side, place.side, RetroColors.dimmed)
}

private fun DrawScope.chip(text: String, place: ShelfPlace, lines: PixelLines) {
    val line = lines.line(text, PixelFont.LABEL)
    val width = line.width + 6
    val x = place.left + place.side - width
    val y = place.top + place.side - 12
    pixelRect(x, y, width, 12, RetroColors.track)
    line.drawTo(this, x + 3, y + 2, RetroColors.white)
}
