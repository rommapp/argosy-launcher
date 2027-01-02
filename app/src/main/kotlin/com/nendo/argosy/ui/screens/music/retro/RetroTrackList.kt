package com.nendo.argosy.ui.screens.music.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLine
import com.nendo.argosy.ui.retro.PixelMark
import com.nendo.argosy.ui.retro.PixelSprite
import com.nendo.argosy.ui.retro.RetroAccent
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.SpriteInk
import com.nendo.argosy.ui.retro.pixelMark
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.pixelSprite
import com.nendo.argosy.ui.retro.retroScrollbar
import com.nendo.argosy.ui.screens.music.MusicContentsUiState
import com.nendo.argosy.ui.screens.music.MusicPlayingUi
import com.nendo.argosy.ui.screens.music.musicAlbumFacts
import kotlin.math.abs
import kotlin.math.sign

private const val PAD = 12
private const val HEAD_TOP = 8
private const val RULE_ALPHA = 0.3f
private const val ROW = 19
private const val ROW_WITH_ARTIST = 28
private const val ROWS_GAP = 5
private const val FOOT = 7
private const val NUMBER_RIGHT = 32
private const val TITLE_LEFT = 40
private const val RIGHT_ROOM = 18
private const val BAR_RIGHT = 10
private const val ROW_LEFT = 7
private const val ROW_RIGHT = 13
private const val HAND_LEFT = -4
private const val MOVE_WIDTH = 24
private const val COUNT_GAP = 10

internal class RetroTrackRows(val width: Int, height: Int, val count: Int, hasFacts: Boolean, withArtist: Boolean) {
    val rule = HEAD_TOP + BODY_ROW * (if (hasFacts) 2 else 1) + 1
    val top = rule + ROWS_GAP
    val pitch = if (withArtist) ROW_WITH_ARTIST else ROW
    val shown = ((height - top - FOOT) / pitch).coerceIn(1, count.coerceAtLeast(1))
    val right = width - RIGHT_ROOM

    fun first(focus: Int, dragged: Int): Int =
        (firstRow(focus, shown, count) + dragged).coerceIn(0, (count - shown).coerceAtLeast(0))

    fun rowAt(y: Int, first: Int): Int? {
        val row = (y - top).floorDiv(pitch)
        return (first + row).takeIf { row in 0 until shown && it < count }
    }

    fun moveAt(x: Int): Int? = when {
        x >= right - MOVE_WIDTH -> 1
        x >= right - 2 * MOVE_WIDTH -> -1
        else -> null
    }
}

@Composable
internal fun RetroTrackList(
    contents: MusicContentsUiState,
    playing: MusicPlayingUi,
    actions: RetroRecordActions,
    width: Int,
    height: Int,
    modifier: Modifier
) {
    val lines = LocalPixelLines.current
    val accent = LocalRetroAccent.current
    val tracks = contents.tracks
    val album = contents.focusedAlbum
    val facts = album?.let { musicAlbumFacts(it, tracks) }.orEmpty()
    val rows = remember(contents, width, height, facts) {
        RetroTrackRows(width, height, tracks.size, facts.isNotEmpty(), tracks.any(contents::showsArtist))
    }
    var dragged by remember(contents.trackIndex, tracks, rows.shown) { mutableIntStateOf(0) }
    val first = rows.first(contents.trackIndex, dragged)
    val shown = remember(lines, contents, rows, first) {
        val room = rows.right - TITLE_LEFT - if (contents.isMoving) 2 * MOVE_WIDTH else 0
        tracks.drop(first).take(rows.shown).mapIndexed { row, track ->
            val artist = track.artist.takeIf { contents.showsArtist(track) }
            lines.trackLine(track, track.trackNumber ?: (first + row + 1), room, artist)
        }
    }
    val head = album?.title ?: stringResource(R.string.music_library_contents_tracks)
    val count = lines.line(pluralStringResource(R.plurals.music_library_count_tracks, tracks.size, tracks.size), PixelFont.LABEL)
    val title = remember(lines, head, count, width) {
        lines.fitting(head, PixelFont.BODY, width - 2 * PAD - count.width - COUNT_GAP)
    }
    val factsLine = remember(lines, facts, width) { lines.fitting(facts, PixelFont.BODY, width - 2 * PAD) }
    val turn = rememberRecordTurn(active = playing.isPlaying && tracks.any { it.key == playing.trackId })
    fun onTap(x: Int, y: Int) {
        val index = rows.rowAt(y, first) ?: return
        val move = rows.moveAt(x)
        when {
            !contents.isMoving -> actions.onTrack(index)
            index != contents.trackIndex -> Unit
            move == null -> actions.onEndMove()
            index + move in tracks.indices -> actions.onMove(move)
        }
    }
    Canvas(
        modifier
            .retroTaps(
                onHold = { _, y -> if (!contents.isMoving) rows.rowAt(y, first)?.let(actions.onTrackHold) },
                onTap = ::onTap
            )
            .dragsRows(rows.pitch) { delta ->
                dragged = rows.first(contents.trackIndex, dragged + delta) - rows.first(contents.trackIndex, 0)
            }
    ) {
        title.drawShadowed(this, PAD, HEAD_TOP, accent.ink.signal)
        count.drawShadowed(this, width - PAD - count.width, HEAD_TOP + 4, accent.quiet)
        if (facts.isNotEmpty()) factsLine.drawShadowed(this, PAD, HEAD_TOP + BODY_ROW, accent.quiet)
        pixelRect(PAD - 4, rows.rule, width - 2 * PAD + 8, 1, accent.ink.text.copy(alpha = RULE_ALPHA))
        shown.forEachIndexed { row, line ->
            val index = first + row
            val isFocused = index == contents.trackIndex && contents.actionFocus == null
            val look = RowLook(
                isFocused = isFocused,
                isLifted = isFocused && contents.isMoving,
                playingStep = if (tracks[index].key == playing.trackId) turn() else null,
                canMoveUp = index > 0,
                canMoveDown = index < tracks.lastIndex
            )
            track(line, rows, rows.top + row * rows.pitch, look, accent)
        }
        val barHeight = rows.shown * rows.pitch
        retroScrollbar(width - BAR_RIGHT, rows.top, barHeight, first, rows.shown, tracks.size, accent.block)
    }
}

private class RowLook(
    val isFocused: Boolean,
    val isLifted: Boolean,
    val playingStep: Int?,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean
)

private fun DrawScope.track(line: RetroTrackLine, rows: RetroTrackRows, y: Int, look: RowLook, accent: RetroAccent) {
    if (look.isFocused) {
        val face = if (look.isLifted) RetroColors.signal else accent.button
        pixelRound(ROW_LEFT, y, rows.width - ROW_LEFT - ROW_RIGHT, rows.pitch - 1, 3, face)
    }
    fun DrawScope.text(line: PixelLine, x: Int, top: Int, isQuiet: Boolean = false) = when {
        look.isLifted -> line.drawTo(this, x, top, RetroColors.signalInk)
        look.isFocused -> line.drawShadowed(this, x, top, RetroColors.white)
        look.playingStep != null && !isQuiet -> line.drawShadowed(this, x, top, accent.ink.good)
        else -> line.drawShadowed(this, x, top, if (isQuiet) accent.quiet else accent.ink.text)
    }
    val middle = y + (rows.pitch - ROW) / 2
    if (look.playingStep != null) {
        val bars = when {
            look.isLifted -> RetroColors.signalInk
            look.isFocused -> RetroColors.good
            else -> accent.ink.good
        }
        playingBars(NUMBER_RIGHT - BARS_WIDTH, middle + 4, look.playingStep, bars)
    } else {
        text(line.number, NUMBER_RIGHT - line.number.width, middle + 5, isQuiet = true)
    }
    text(line.title, TITLE_LEFT, if (line.artist != null) y else middle + 1)
    line.artist?.let { text(it, TITLE_LEFT, y + 16, isQuiet = true) }
    if (look.isLifted) {
        moveMark(PixelMark.UP, rows.right - 2 * MOVE_WIDTH, middle, look.canMoveUp)
        moveMark(PixelMark.DOWN, rows.right - MOVE_WIDTH, middle, look.canMoveDown)
    } else {
        line.time?.let { text(it, rows.right - it.width, middle + 1, isQuiet = true) }
    }
    if (look.isFocused) pixelSprite(PixelSprite.HAND, HAND_LEFT, middle + 4, SpriteInk(accent = accent.block))
}

private const val MARK_OFF_ALPHA = 0.3f

private fun DrawScope.moveMark(mark: PixelMark, x: Int, y: Int, canMove: Boolean) {
    val color = if (canMove) RetroColors.signalInk else RetroColors.signalInk.copy(alpha = MARK_OFF_ALPHA)
    pixelMark(mark, x + (MOVE_WIDTH - mark.width) / 2, y + 7, color, shadow = false)
}

@Composable
internal fun Modifier.dragsRows(pitch: Int, onRows: (delta: Int) -> Unit): Modifier {
    val currentPitch by rememberUpdatedState(pitch)
    val currentOnRows by rememberUpdatedState(onRows)
    return pointerInput(Unit) {
        var travelled = 0f
        detectVerticalDragGestures(onDragStart = { travelled = 0f }) { change, amount ->
            change.consume()
            travelled += amount
            val row = currentPitch * density
            while (abs(travelled) >= row) {
                currentOnRows(if (travelled < 0) 1 else -1)
                travelled -= sign(travelled) * row
            }
        }
    }
}
