package com.nendo.argosy.ui.screens.music.retro

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.MusicColumn
import com.nendo.argosy.domain.model.MusicTrack
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLine
import com.nendo.argosy.ui.retro.PixelLines
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.retroWindow
import com.nendo.argosy.ui.screens.music.MusicActionsDelegate
import com.nendo.argosy.ui.screens.music.MusicUiState
import com.nendo.argosy.ui.screens.music.formatMusicDuration
import com.nendo.argosy.ui.screens.music.musicColumnBadge
import com.nendo.argosy.ui.screens.music.musicColumnFacts
import com.nendo.argosy.ui.screens.music.musicColumnTitle
import com.nendo.argosy.ui.screens.music.musicFrontTitle
import kotlinx.coroutines.delay

private const val PAD = 13
private const val TOP = 9
private const val UPRIGHT_TRACKS_TOP = 100
private const val ROW = 16
private const val TRACK_ROW = 18
private const val TEXT_SHARE = 48
private const val PERCENT = 100
private const val NUMBER_ROOM = 24
private const val TIME_GAP = 8
private const val RULE_ALPHA = 0.22f
private const val MOST_FACT_ROWS = 2
private const val MOST_TRACKS = 16
private const val RESTS_FOR_MS = 350L

internal class RetroTrackLine(val number: PixelLine, val title: PixelLine, val time: PixelLine?, val artist: PixelLine? = null)

internal fun PixelLines.trackLine(track: MusicTrack, number: Int, width: Int, artist: String? = null): RetroTrackLine {
    val time = track.durationSec?.let { line(formatMusicDuration(it), PixelFont.BODY) }
    val room = width - (time?.let { it.width + TIME_GAP } ?: 0)
    return RetroTrackLine(
        number = line(number.toString(), PixelFont.LABEL),
        title = fitting(track.title, PixelFont.BODY, room),
        time = time,
        artist = artist?.let { fitting(it, PixelFont.LABEL, room) }
    )
}

@Composable
internal fun rememberFirstTracks(actions: MusicActionsDelegate, state: MusicUiState): List<MusicTrack> {
    val column = state.focusedColumn
    val front = state.focusedStack?.front
    var tracks by remember(column, front) { mutableStateOf(emptyList<MusicTrack>()) }
    LaunchedEffect(column, front) {
        if (column == null) return@LaunchedEffect
        delay(RESTS_FOR_MS)
        tracks = actions.firstTracks(column, front, MOST_TRACKS)
    }
    return tracks
}

private class DetailsText(val title: PixelLine, val facts: List<PixelLine>, val front: PixelLine?, val badge: PixelLine?, val note: PixelLine?)

@Composable
private fun rememberDetailsText(state: MusicUiState, column: MusicColumn, width: Int, rows: Int): DetailsText {
    val lines = LocalPixelLines.current
    val title = musicColumnTitle(column)
    val facts = musicColumnFacts(column)
    val front = musicFrontTitle(column, state.focusedStack?.front)
    val badge = musicColumnBadge(column, isPlaying = column.key == state.playing.sourceId)
    val note = if (state.page?.offline == true) stringResource(R.string.music_library_offline) else null
    val factRows = (rows - 1 - listOfNotNull(front, badge, note).size).coerceIn(1, MOST_FACT_ROWS)
    return remember(lines, width, title, facts, front, badge, note, factRows) {
        DetailsText(
            title = lines.fitting(title, PixelFont.BODY, width),
            facts = lines.wrapped(facts, PixelFont.BODY, width, most = factRows),
            front = front?.let { lines.fitting(it, PixelFont.BODY, width) },
            badge = badge?.let { lines.fitting(it, PixelFont.LABEL, width) },
            note = note?.let { lines.fitting(it, PixelFont.BODY, width) }
        )
    }
}

@Composable
internal fun RetroShelfDetails(
    state: MusicUiState,
    tracks: List<MusicTrack>,
    layout: RetroShelfLayout,
    modifier: Modifier = Modifier
) {
    val column = state.focusedColumn ?: return
    val lines = LocalPixelLines.current
    val accent = LocalRetroAccent.current
    val quiet = accent.quiet
    val ink = accent.ink
    val inner = layout.windowWidth - 2 * PAD
    val textWidth = if (layout.isUpright) inner else inner * TEXT_SHARE / PERCENT
    val rule = if (layout.isUpright) 0 else PAD + textWidth + PAD / 2
    val right = layout.windowWidth - PAD
    val titleLeft = rule + NUMBER_ROOM + PAD / 2
    val tracksTop = if (layout.isUpright) UPRIGHT_TRACKS_TOP else TOP
    val textBottom = if (layout.isUpright) tracksTop - TOP else layout.windowHeight - TOP
    val text = rememberDetailsText(state, column, textWidth, rows = (textBottom - TOP) / ROW)
    val shown = ((layout.windowHeight - tracksTop) / TRACK_ROW).coerceAtLeast(0)
    val rows = remember(lines, tracks, shown, right, titleLeft) {
        tracks.take(shown).mapIndexed { index, track ->
            lines.trackLine(track, track.trackNumber ?: (index + 1), right - titleLeft)
        }
    }
    Canvas(modifier.retroWindow(layout.margin, layout.windowTop, layout.windowWidth, layout.windowHeight)) {
        var y = TOP - 1
        fun DrawScope.row(line: PixelLine, white: Boolean) {
            line.drawShadowed(this, PAD, y, if (white) ink.text else quiet)
            y += ROW
        }
        row(text.title, white = true)
        text.facts.forEach { row(it, white = true) }
        text.front?.let { row(it, white = false) }
        text.note?.let { row(it, white = false) }
        text.badge?.drawShadowed(this, PAD, y + 3, ink.good)
        val ruleInk = ink.text.copy(alpha = RULE_ALPHA)
        if (layout.isUpright) {
            pixelRect(PAD, tracksTop - TOP, inner, 1, ruleInk)
        } else {
            pixelRect(rule, TOP + 1, 1, layout.windowHeight - 2 * TOP - 2, ruleInk)
        }
        rows.forEachIndexed { index, track ->
            val top = tracksTop - 1 + index * TRACK_ROW
            track.number.drawShadowed(this, titleLeft - PAD / 2 - track.number.width, top + 4, ink.signal)
            track.title.drawShadowed(this, titleLeft, top, ink.text)
            track.time?.let { it.drawShadowed(this, right - it.width, top, quiet) }
        }
    }
}
