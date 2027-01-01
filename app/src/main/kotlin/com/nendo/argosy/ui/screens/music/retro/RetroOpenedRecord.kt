package com.nendo.argosy.ui.screens.music.retro

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelCoverSize
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLine
import com.nendo.argosy.ui.retro.PixelLines
import com.nendo.argosy.ui.retro.PixelMark
import com.nendo.argosy.ui.retro.RetroInk
import com.nendo.argosy.ui.retro.pixelMark
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.rememberRetroPulse
import com.nendo.argosy.ui.retro.retroWindow
import com.nendo.argosy.ui.screens.music.MusicContentsAction
import com.nendo.argosy.ui.screens.music.MusicContentsUiState
import com.nendo.argosy.ui.screens.music.MusicPlayingUi
import com.nendo.argosy.ui.screens.music.kickerRes
import com.nendo.argosy.ui.screens.music.musicColumnFacts
import com.nendo.argosy.ui.screens.music.musicColumnTitle

private const val TOP = 7
private const val PAD = 12
private const val SIDE_LEAST = 150
private const val SIDE_MOST = 214
private const val UPRIGHT_SIDE_HEIGHT = 248
private const val WINDOWS_APART = 8
private const val BEHIND_ACROSS = 5
private const val RECORD_ACROSS = 58
private const val STEPPER_TOP = 113
private const val STEPPER_REACH = 5
private const val KICKER_TOP = 134
private const val TITLE_TOP = 144
private const val FACTS_TOP = 176
private const val BUTTONS_UP = 32
private const val BUTTONS_APART = 6
private const val MARK_DROP = 5
private const val NARROW_PAD = 4

internal data class RetroRecordActions(
    val onAction: (MusicContentsAction) -> Unit,
    val onAlbum: (Int) -> Unit,
    val onTrack: (Int) -> Unit,
    val onTrackHold: (Int) -> Unit,
    val onMove: (delta: Int) -> Unit,
    val onEndMove: () -> Unit,
    val onRetry: () -> Unit
)

@Composable
internal fun RetroOpenedRecord(
    contents: MusicContentsUiState,
    playing: MusicPlayingUi,
    art: RetroSleeveArt,
    actions: RetroRecordActions,
    width: Int,
    height: Int
) {
    val margin = RetroShelfLayout.marginOf(width)
    val isUpright = RetroShelfLayout.isUpright(width, height)
    val sideWidth = if (isUpright) width - 2 * margin else (width / 3).coerceIn(SIDE_LEAST, SIDE_MOST)
    val sideHeight = if (isUpright) UPRIGHT_SIDE_HEIGHT else height - TOP - WINDOW_GAP
    val listLeft = if (isUpright) margin else margin + sideWidth + WINDOWS_APART
    val listTop = if (isUpright) TOP + sideHeight + WINDOWS_APART else TOP
    val listWidth = width - margin - listLeft
    val listHeight = height - listTop - WINDOW_GAP
    val list = Modifier.retroWindow(listLeft, listTop, listWidth, listHeight)
    RecordSide(contents, playing, art, actions, sideWidth, sideHeight, Modifier.retroWindow(margin, TOP, sideWidth, sideHeight))
    when {
        contents.isLoading || contents.tracksLoading -> RetroMusicLoading(list)
        contents.loadFailed -> RetroMusicMessage(
            message = RetroMessage(
                title = stringResource(R.string.music_library_contents_error),
                action = stringResource(R.string.music_library_error_retry)
            ),
            modifier = list,
            onAction = actions.onRetry
        )
        contents.tracks.isEmpty() -> RetroMusicMessage(RetroMessage(stringResource(R.string.music_library_contents_empty)), list)
        else -> RetroTrackList(contents, playing, actions, listWidth, listHeight, list)
    }
}

private class SideText(val kicker: PixelLine, val title: List<PixelLine>, val facts: List<PixelLine>, val position: PixelLine?)

@Composable
private fun rememberSideText(contents: MusicContentsUiState, room: Int): SideText {
    val lines = LocalPixelLines.current
    val kicker = stringResource(contents.column.kind.kickerRes)
    val title = musicColumnTitle(contents.column).ifEmpty { kicker }
    val facts = musicColumnFacts(contents.column)
    val position = if (contents.steppable) {
        stringResource(R.string.music_library_contents_position, contents.albumIndex + 1, contents.albums.size)
    } else {
        null
    }
    return remember(lines, room, kicker, title, facts, position) {
        SideText(
            kicker = lines.fitting(kicker, PixelFont.LABEL, room),
            title = lines.wrapped(title, PixelFont.BODY, room, most = 2),
            facts = lines.wrapped(facts, PixelFont.BODY, room, most = 2),
            position = position?.let { lines.line(it, PixelFont.BODY) }
        )
    }
}

private class SideButtons(names: List<String>, lines: PixelLines, room: Int) {
    private val marks = MusicContentsAction.entries.map { it.mark }
    private val besideName = marks.map { it.width + BUTTON_MARK_GAP + 2 * NARROW_PAD }
    val widths = sharedWidths(
        natural = names.mapIndexed { index, name -> lines.line(name, PixelFont.BODY).width + besideName[index] },
        room = room - BUTTONS_APART
    )
    val texts = names.mapIndexed { index, name ->
        RetroButtonText(lines.fitting(name, PixelFont.BODY, widths[index] - besideName[index]), marks[index])
    }

    fun left(index: Int): Int = PAD + widths.take(index).sum() + index * BUTTONS_APART

    fun at(x: Int): MusicContentsAction? =
        MusicContentsAction.entries.getOrNull(widths.indices.firstOrNull { x in left(it) until left(it) + widths[it] } ?: -1)
}

@Composable
private fun rememberSideButtons(room: Int): SideButtons {
    val lines = LocalPixelLines.current
    val names = MusicContentsAction.entries.map { stringResource(it.nameRes) }
    return remember(lines, room, names) { SideButtons(names, lines, room) }
}

@Composable
private fun RecordSide(
    contents: MusicContentsUiState,
    playing: MusicPlayingUi,
    art: RetroSleeveArt,
    actions: RetroRecordActions,
    width: Int,
    height: Int,
    modifier: Modifier
) {
    val lines = LocalPixelLines.current
    val accent = LocalRetroAccent.current
    val room = width - 2 * PAD
    val text = rememberSideText(contents, room)
    val buttons = rememberSideButtons(room)
    val sleeves = remember(contents) { openedSleeves(contents) }
    val name = contents.focusedAlbum?.title ?: musicColumnTitle(contents.column)
    val frames = rememberRecordFrames(art.cover(sleeves.record, PixelCoverSize.SLEEVE), plainSleeveColor(name))
    val isSource = playing.sourceId == contents.column.key || playing.sourceId == contents.focusedAlbum?.key
    val turn = rememberRecordTurn(active = playing.isPlaying && isSource)
    val pulse = rememberRetroPulse(accent, active = contents.actionFocus != null)
    val painter = remember(art, lines) { RetroSleevePainter(art, lines) }
    LaunchedEffect(art, sleeves) { sleeves.all.forEach { art.prepare(it, PixelCoverSize.SLEEVE) } }
    Canvas(
        modifier.retroTaps { x, y ->
            val onStepper = y in STEPPER_TOP - STEPPER_REACH until STEPPER_TOP + BODY_ROW + STEPPER_REACH
            when {
                contents.steppable && onStepper ->
                    actions.onAlbum((contents.albumIndex + if (x < width / 2) -1 else 1).mod(contents.albums.size))
                contents.showsActions && y >= height - BUTTONS_UP -> buttons.at(x)?.let(actions.onAction)
            }
        }
    ) {
        with(painter) {
            record(frames, PAD + minOf(RECORD_ACROSS, room - SLEEVE_SIDE), PAD, turn())
            sleeves.behind.withIndex().reversed().forEach { (index, picture) ->
                val left = PAD + (index + 1) * BEHIND_ACROSS
                sleeve(picture, name, left, PAD, PixelCoverSize.SLEEVE)
                pixelRect(left, PAD, SLEEVE_SIDE, SLEEVE_SIDE, accent.ink.dimmed)
            }
            sleeve(sleeves.front, name, PAD, PAD, PixelCoverSize.SLEEVE)
        }
        text.position?.let { stepper(it, width, accent.ink) }
        text.kicker.drawShadowed(this, PAD, KICKER_TOP, accent.ink.signal)
        text.title.forEachIndexed { row, line -> line.drawShadowed(this, PAD, TITLE_TOP + row * BODY_ROW, accent.ink.text) }
        text.facts.forEachIndexed { row, line -> line.drawShadowed(this, PAD, FACTS_TOP + row * BODY_ROW, accent.quiet) }
        if (contents.showsActions) {
            MusicContentsAction.entries.forEachIndexed { index, action ->
                val ring = if (contents.actionFocus == action) pulse() else null
                retroButton(buttons.left(index), height - BUTTONS_UP, buttons.widths[index], buttons.texts[index], ring, accent)
            }
        }
    }
}

private fun DrawScope.stepper(position: PixelLine, width: Int, ink: RetroInk) {
    pixelMark(PixelMark.LEFT, PAD, STEPPER_TOP + MARK_DROP, ink.signal)
    position.drawShadowed(this, (width - position.width) / 2, STEPPER_TOP, ink.text)
    pixelMark(PixelMark.RIGHT, width - PAD - PixelMark.RIGHT.width, STEPPER_TOP + MARK_DROP, ink.signal)
}

internal val MusicContentsAction.nameRes: Int
    get() = when (this) {
        MusicContentsAction.PLAY -> R.string.music_library_contents_play
        MusicContentsAction.SHUFFLE -> R.string.music_library_contents_shuffle
    }

private val MusicContentsAction.mark: PixelMark
    get() = when (this) {
        MusicContentsAction.PLAY -> PixelMark.PLAY
        MusicContentsAction.SHUFFLE -> PixelMark.SHUFFLE
    }
