package com.nendo.argosy.ui.screens.audiobooks.retro

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.resolve
import com.nendo.argosy.data.download.AudiobookDownload
import com.nendo.argosy.data.download.DownloadState
import com.nendo.argosy.ui.common.toNotificationText
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.gamebuttons.overlayShown
import com.nendo.argosy.ui.input.LocalHintTapDispatch
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.RetroPage
import com.nendo.argosy.ui.retro.RetroPageBars
import com.nendo.argosy.ui.retro.rememberMenuSkin
import com.nendo.argosy.ui.retro.retroGauge
import com.nendo.argosy.ui.retro.retroWindow
import com.nendo.argosy.ui.screens.audiobooks.BookUi
import com.nendo.argosy.ui.screens.audiobooks.bookSeries
import com.nendo.argosy.ui.screens.audiobooks.components.bookState
import com.nendo.argosy.ui.screens.audiobooks.page.BookControl
import com.nendo.argosy.ui.screens.audiobooks.page.BookPageUi
import com.nendo.argosy.ui.screens.audiobooks.page.BookPageViewModel
import com.nendo.argosy.ui.screens.audiobooks.page.BookPageZone
import com.nendo.argosy.ui.screens.audiobooks.page.playLabelRes
import com.nendo.argosy.ui.screens.music.retro.BODY_ROW
import com.nendo.argosy.ui.screens.music.retro.RetroMessage
import com.nendo.argosy.ui.screens.music.retro.RetroMusicLoading
import com.nendo.argosy.ui.screens.music.retro.RetroMusicMessage
import com.nendo.argosy.ui.screens.music.retro.wrapped
import kotlin.math.roundToInt

private const val GAUGE_UP = 20
private const val STATE_UP = 38
private const val SMALL_ROW = 12
private const val TITLE_ROWS = 2
private const val MESSAGE_HEIGHT = 130
private const val STEP_SECONDS = 5.0

/**
 * A book's page in the 16-bit look: the book on one side, its player and its chapters on the other.
 */
@Composable
fun RetroBookPage(state: BookPageUi, viewModel: BookPageViewModel, modifier: Modifier = Modifier) {
    val press: (InputButton) -> Unit = LocalHintTapDispatch.current ?: {}
    RetroPage(
        bars = RetroPageBars(
            route = Screen.Audiobooks.route,
            jump = null,
            buttons = if (overlayShown()) emptyList() else bookButtons(state)
        ),
        skin = rememberMenuSkin(),
        onJump = {},
        onPress = press,
        modifier = modifier
    ) {
        val width = maxWidth.value.roundToInt()
        val height = maxHeight.value.roundToInt()
        val layout = remember(width, height, state.hasSquareCovers) { RetroBookLayout(width, height, state.hasSquareCovers) }
        val book = state.book
        if (book == null) {
            val player = layout.player
            val window = Modifier.retroWindow((width - player.width) / 2, (height - MESSAGE_HEIGHT) / 2, player.width, MESSAGE_HEIGHT)
            if (state.isLoading) {
                RetroMusicLoading(window)
            } else {
                RetroMusicMessage(RetroMessage(stringResource(R.string.book_page_failed)), window)
            }
        } else {
            BookInfo(bookNow(state, book, viewModel), state.download?.failure?.toNotificationText()?.resolve(), layout)
            RetroBookPlayer(state, viewModel, layout.player)
            RetroBookChapters(state, viewModel::playChapter, layout.chapters)
        }
    }
}

@Composable
private fun bookNow(state: BookPageUi, book: BookUi, viewModel: BookPageViewModel): BookUi {
    val position = viewModel.position.collectAsState()
    val seconds by remember(position) { derivedStateOf { (position.value / STEP_SECONDS).toInt() * STEP_SECONDS } }
    return if (state.isPlayer) book.copy(positionSeconds = seconds, isFinished = false) else book
}

@Composable
private fun BookInfo(book: BookUi, downloadFailure: String?, layout: RetroBookLayout) {
    val painter = rememberBookPainter()
    val lines = LocalPixelLines.current
    val accent = LocalRetroAccent.current
    LaunchedEffect(painter, book.coverUrl, layout.cover) { painter.prepare(book, layout.cover) }
    val small = listOfNotNull(
        downloadFailure,
        book.author,
        book.narrator?.let { stringResource(R.string.book_page_narrator, it) },
        bookSeries(book)
    )
    val title = remember(lines, book.title, layout) { lines.wrapped(book.title, PixelFont.BODY, layout.textWidth, TITLE_ROWS) }
    val facts = remember(lines, small, layout) { small.map { lines.fitting(it, PixelFont.LABEL, layout.textWidth) } }
    val stateText = bookState(book)
    val stateLine = remember(lines, stateText, layout) { lines.fitting(stateText, PixelFont.BODY, layout.textWidth) }
    val box = layout.info
    Canvas(Modifier.retroWindow(box.x, box.y, box.width, box.height)) {
        with(painter) { front(book, layout.coverLeft, INFO_PAD, layout.cover, ring = null) }
        title.forEachIndexed { row, line ->
            line.drawShadowed(this, layout.textLeft, layout.textTop + row * BODY_ROW, accent.ink.text)
        }
        val factsTop = layout.textTop + title.size * BODY_ROW + 4
        val stateTop = box.height - STATE_UP
        facts.forEachIndexed { row, line ->
            val top = factsTop + row * SMALL_ROW
            if (top + SMALL_ROW <= stateTop) line.drawShadowed(this, layout.textLeft, top, accent.quiet)
        }
        stateLine.drawShadowed(this, layout.textLeft, stateTop, accent.ink.signal)
        val share = if (book.isFinished) 1f else book.progressFraction
        retroGauge(layout.textLeft, box.height - GAUGE_UP, layout.textWidth, share ?: 0f, accent.blockLight, accent.block)
    }
}

private fun downloadActionRes(download: AudiobookDownload?): Int = when (download?.state) {
    null -> R.string.book_page_download
    DownloadState.COMPLETED -> R.string.book_page_remove_download_confirm
    DownloadState.PAUSED -> R.string.book_page_download_resume
    DownloadState.FAILED -> R.string.book_page_download_retry
    else -> R.string.book_page_pause
}

@Composable
private fun bookButtons(state: BookPageUi): List<Pair<InputButton, String>> {
    val back = InputButton.B to stringResource(R.string.book_page_back)
    if (state.book == null) return listOf(back)
    val label = when {
        state.zone == BookPageZone.CHAPTERS -> R.string.book_page_play
        state.control == BookControl.BACK -> R.string.quick_book_back
        state.control == BookControl.FORWARD -> R.string.quick_book_forward
        state.control == BookControl.SPEED -> R.string.book_page_speed_title
        state.control == BookControl.SLEEP -> R.string.book_page_sleep
        state.control == BookControl.OPTIONS -> R.string.book_page_options
        state.control == BookControl.DOWNLOAD -> downloadActionRes(state.download)
        else -> state.playLabelRes
    }
    return listOf(InputButton.A to stringResource(label), back)
}
