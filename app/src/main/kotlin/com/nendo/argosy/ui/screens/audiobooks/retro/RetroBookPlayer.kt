package com.nendo.argosy.ui.screens.audiobooks.retro

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.audio.book.BOOK_SKIP_SECONDS
import com.nendo.argosy.ui.components.musicplayer.book.chapterTitle
import com.nendo.argosy.ui.components.musicplayer.book.sleepLabel
import com.nendo.argosy.ui.components.nowplaying.formatPlaybackTime
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelMark
import com.nendo.argosy.ui.retro.RetroAccent
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.pixelMark
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.rememberRetroPulse
import com.nendo.argosy.ui.retro.retroGauge
import com.nendo.argosy.ui.retro.retroWindow
import com.nendo.argosy.ui.screens.audiobooks.page.BookControl
import com.nendo.argosy.ui.screens.audiobooks.page.BookPageUi
import com.nendo.argosy.ui.screens.audiobooks.page.BookPageViewModel
import com.nendo.argosy.ui.screens.audiobooks.page.BookPageZone
import com.nendo.argosy.ui.screens.audiobooks.page.downloadLabel
import com.nendo.argosy.ui.screens.audiobooks.page.playLabelRes
import com.nendo.argosy.ui.screens.music.retro.BUTTON_HEIGHT
import com.nendo.argosy.ui.screens.music.retro.BUTTON_MARK_GAP
import com.nendo.argosy.ui.screens.music.retro.RetroButtonText
import com.nendo.argosy.ui.screens.music.retro.retroTaps
import com.nendo.argosy.ui.screens.music.retro.sharedWidths

private const val PAD = 12
private const val TITLE_TOP = 5
private const val GAUGE_TOP = 23
private const val TIMES_TOP = 36
private const val BUTTONS_TOP = 50
private const val BUTTONS_GAP = 5
private const val BUTTON_ROOM = 10
private const val TITLE_GAP = 8
private const val LABEL_TOP = 5
private const val TITLE_LABEL_TOP = 4
private const val MS_PER_SECOND = 1000

private fun timeOf(seconds: Double): String = formatPlaybackTime((seconds.coerceAtLeast(0.0) * MS_PER_SECOND).toLong())

private fun markOf(control: BookControl, state: BookPageUi): PixelMark? = when (control) {
    BookControl.BACK -> PixelMark.REWIND
    BookControl.PLAY_PAUSE -> if (state.playback?.isPlaying == true) PixelMark.PAUSE else PixelMark.PLAY
    BookControl.FORWARD -> PixelMark.FAST_FORWARD
    BookControl.SPEED -> null
    BookControl.SLEEP -> PixelMark.MOON
    BookControl.DOWNLOAD -> if (state.download?.isOnDevice == true) PixelMark.CHECK else PixelMark.DOWNLOAD
    BookControl.OPTIONS -> PixelMark.DOTS
}

@Composable
private fun controlLabel(control: BookControl, state: BookPageUi): String = when (control) {
    BookControl.BACK, BookControl.FORWARD -> BOOK_SKIP_SECONDS.toInt().toString()
    BookControl.PLAY_PAUSE -> stringResource(state.playLabelRes)
    BookControl.SPEED -> stringResource(R.string.quick_book_speed_value, state.playback?.speed ?: 1f)
    BookControl.SLEEP -> state.playback?.sleepTimer?.let { sleepLabel(it) } ?: stringResource(R.string.book_page_sleep)
    BookControl.DOWNLOAD -> downloadLabel(state.download)
    BookControl.OPTIONS -> stringResource(R.string.book_page_options)
}

@Composable
private fun playerTitle(state: BookPageUi): String {
    val playback = state.playback
    val chapter = state.currentChapter
    return when {
        playback?.hasFailed == true -> stringResource(R.string.quick_book_failed)
        chapter != null -> chapterTitle(chapter)
        playback != null -> stringResource(R.string.quick_book_opening)
        state.book?.isFinished == true -> stringResource(R.string.book_page_finished)
        state.chapters.isEmpty() -> ""
        else -> pluralStringResource(R.plurals.book_page_chapter_count, state.chapters.size, state.chapters.size)
    }
}

private class PlayerButton(val control: BookControl, val left: Int, val width: Int, val text: RetroButtonText)

@Composable
private fun rememberButtons(state: BookPageUi, width: Int): List<PlayerButton> {
    val lines = LocalPixelLines.current
    val labels = state.controls.map { controlLabel(it, state) }
    val marks = state.controls.map { markOf(it, state) }
    return remember(lines, state.controls, labels, marks, width) {
        val extras = marks.map { mark -> BUTTON_ROOM + if (mark == null) 0 else mark.width + BUTTON_MARK_GAP }
        val natural = labels.mapIndexed { index, label -> lines.line(label, PixelFont.LABEL).width + extras[index] }
        val widths = sharedWidths(natural, width - 2 * PAD - BUTTONS_GAP * (labels.size - 1))
        var left = PAD
        labels.mapIndexed { index, label ->
            val text = RetroButtonText(lines.fitting(label, PixelFont.LABEL, widths[index] - extras[index]), marks[index])
            PlayerButton(state.controls[index], left, widths[index], text).also { left += widths[index] + BUTTONS_GAP }
        }
    }
}

@Composable
internal fun RetroBookPlayer(state: BookPageUi, viewModel: BookPageViewModel, box: RetroBox) {
    val lines = LocalPixelLines.current
    val accent = LocalRetroAccent.current
    val position by viewModel.position.collectAsState()
    val chapter = state.currentChapter.takeIf { state.playback?.hasFailed != true }
    val onControls = state.zone == BookPageZone.CONTROLS
    val pulse = rememberRetroPulse(accent, active = onControls)
    val buttons = rememberButtons(state, box.width)
    val count = chapter?.let {
        lines.line(stringResource(R.string.book_page_chapter_position, it.index + 1, state.chapters.size), PixelFont.LABEL)
    }
    val titleText = playerTitle(state)
    val titleRoom = box.width - 2 * PAD - (count?.width ?: 0) - TITLE_GAP
    val title = remember(lines, titleText, titleRoom) { lines.fitting(titleText, PixelFont.BODY, titleRoom) }
    val right = box.width - PAD
    Canvas(
        Modifier
            .retroWindow(box.x, box.y, box.width, box.height)
            .retroTaps { x, y ->
                if (y >= BUTTONS_TOP) buttons.firstOrNull { x in it.left until it.left + it.width }?.let { viewModel.press(it.control) }
            }
    ) {
        title.drawShadowed(this, PAD, TITLE_TOP, accent.ink.text)
        if (chapter != null && count != null) {
            count.drawShadowed(this, right - count.width, TITLE_TOP + TITLE_LABEL_TOP, accent.quiet)
            val at = (position - chapter.startSeconds).coerceIn(0.0, chapter.lengthSeconds.coerceAtLeast(0.0))
            val share = if (chapter.lengthSeconds > 0) (at / chapter.lengthSeconds).toFloat() else 0f
            retroGauge(PAD, GAUGE_TOP, box.width - 2 * PAD, share, accent.blockLight, accent.block)
            val length = lines.line(timeOf(chapter.lengthSeconds), PixelFont.LABEL)
            lines.line(timeOf(at), PixelFont.LABEL).drawShadowed(this, PAD, TIMES_TOP, accent.ink.text)
            length.drawShadowed(this, right - length.width, TIMES_TOP, accent.ink.text)
        }
        buttons.forEach { button ->
            playerButton(button, pulse().takeIf { onControls && button.control == state.control }, accent)
        }
    }
}

private fun DrawScope.playerButton(button: PlayerButton, ring: Color?, accent: RetroAccent) {
    if (ring != null) pixelRound(button.left - 2, BUTTONS_TOP - 2, button.width + 4, BUTTON_HEIGHT + 4, 4, ring)
    pixelRound(button.left, BUTTONS_TOP, button.width, BUTTON_HEIGHT, 3, if (ring != null) accent.button else accent.well)
    val text = button.text
    val left = button.left + (button.width - text.width) / 2
    text.mark?.let { pixelMark(it, left, BUTTONS_TOP + (BUTTON_HEIGHT - it.rows.size) / 2, RetroColors.white) }
    text.name.drawShadowed(this, left + text.width - text.name.width, BUTTONS_TOP + LABEL_TOP, RetroColors.white)
}
