package com.nendo.argosy.ui.components.musicplayer.book

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Replay30
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.MusicArt
import com.nendo.argosy.ui.audio.book.BookChapter
import com.nendo.argosy.ui.audio.book.BookPlaybackState
import com.nendo.argosy.ui.audio.book.MAX_BOOK_SPEED
import com.nendo.argosy.ui.audio.book.MIN_BOOK_SPEED
import com.nendo.argosy.ui.audio.book.SleepTimer
import com.nendo.argosy.ui.components.LocalQuickPanelRowsFocused
import com.nendo.argosy.ui.components.QuickRowFrame
import com.nendo.argosy.ui.components.QuickSegmentedRow
import com.nendo.argosy.ui.components.QuickSliderRow
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.musicplayer.MusicLinkRow
import com.nendo.argosy.ui.components.musicplayer.QuickMusicCover
import com.nendo.argosy.ui.components.nowplaying.NowPlayingProgress
import com.nendo.argosy.ui.components.nowplaying.PlayPauseButton
import com.nendo.argosy.ui.components.nowplaying.TransportIconButton
import com.nendo.argosy.ui.components.nowplaying.formatPlaybackTime
import com.nendo.argosy.ui.components.quickPanelHeaderPadding
import com.nendo.argosy.ui.components.quickPercentLabel
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.Icon
import com.nendo.argosy.ui.primitives.LocalFocusedEnumPickerToken
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rowGap
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.scrollEdgeFade

private const val MS_PER_SECOND = 1000
private const val SECONDS_PER_MINUTE = 60

@Composable
internal fun QuickBookPage(
    state: QuickBooksUi,
    book: BookPlaybackState,
    controller: QuickBooksController,
    playInBackground: Boolean,
    onBackground: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        BookHeader(state = state, book = book)
        BookTransport(
            book = book,
            focused = state.button.takeIf { state.row == QuickBookRow.TRANSPORT && LocalQuickPanelRowsFocused.current },
            playInBackground = playInBackground,
            onButton = { controller.press(it, onBackground) }
        )
        BookRows(state = state, book = book, controller = controller, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun BookHeader(state: QuickBooksUi, book: BookPlaybackState) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val status = when {
        book.hasFailed -> stringResource(R.string.quick_book_failed)
        book.durationSeconds <= 0.0 -> stringResource(R.string.quick_book_opening)
        else -> bookTimeLeft(state.secondsLeft)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacingLg, vertical = Dimens.spacingSm)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            QuickMusicCover(
                art = book.coverUrl?.let { MusicArt.Remote(it, it) },
                modifier = Modifier.size(ComponentDefaults.MusicPlayer.coverSizeDp.dp),
                fallback = Icons.AutoMirrored.Filled.MenuBook
            )
            Spacer(modifier = Modifier.width(Dimens.spacingMd))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    style = type.row,
                    color = theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                book.chapter?.let { chapter ->
                    Text(
                        text = chapterTitle(chapter),
                        style = type.body,
                        color = theme.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = status,
                    style = type.fact,
                    color = if (book.hasFailed) theme.textPrimary else theme.accentInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.height(Dimens.spacingSm))
        val chapter = book.chapter
        NowPlayingProgress(
            positionMs = ((state.positionSeconds - (chapter?.startSeconds ?: 0.0)).coerceAtLeast(0.0) * MS_PER_SECOND).toLong(),
            durationMs = ((chapter?.lengthSeconds ?: book.durationSeconds) * MS_PER_SECOND).toLong(),
            playing = book.isPlaying,
            compact = true
        )
    }
}

@Composable
private fun BookTransport(
    book: BookPlaybackState,
    focused: BookTransportButton?,
    playInBackground: Boolean,
    onButton: (BookTransportButton) -> Unit
) {
    val size = ComponentDefaults.MusicPlayer.transportButtonDp.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacingLg, vertical = Dimens.spacingSm),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        BookTransportButton.entries.forEach { button ->
            val isFocused = focused == button
            val press = { onButton(button) }
            when (button) {
                BookTransportButton.PLAY_PAUSE -> PlayPauseButton(
                    isPlaying = book.isPlaying,
                    playDescription = stringResource(R.string.quick_book_play),
                    pauseDescription = stringResource(R.string.quick_book_pause),
                    size = ComponentDefaults.MusicPlayer.playButtonDp.dp,
                    isFocused = isFocused,
                    onClick = press
                )
                BookTransportButton.BACK ->
                    TransportIconButton(Icons.Default.Replay30, stringResource(R.string.quick_book_back), size, isFocused, press)
                BookTransportButton.FORWARD ->
                    TransportIconButton(Icons.Default.Forward30, stringResource(R.string.quick_book_forward), size, isFocused, press)
                BookTransportButton.CHAPTERS -> TransportIconButton(
                    Icons.AutoMirrored.Filled.FormatListBulleted,
                    stringResource(R.string.quick_book_chapters_button),
                    size,
                    isFocused,
                    press
                )
                BookTransportButton.BACKGROUND -> TransportIconButton(
                    icon = Icons.Default.Bedtime,
                    description = stringResource(R.string.quick_book_background),
                    size = size,
                    isFocused = isFocused,
                    onClick = press,
                    showDot = playInBackground
                )
            }
        }
    }
}

@Composable
private fun BookRows(
    state: QuickBooksUi,
    book: BookPlaybackState,
    controller: QuickBooksController,
    modifier: Modifier = Modifier
) {
    val rowsFocused = LocalQuickPanelRowsFocused.current
    val rows = state.rows.filter { it != QuickBookRow.TRANSPORT && it != QuickBookRow.CHAPTERS }
    val anchor = when (state.row) {
        QuickBookRow.TRANSPORT -> 0
        QuickBookRow.CHAPTERS -> rows.size + 1 + state.chapterFocus
        else -> rows.indexOf(state.row).coerceAtLeast(0)
    }
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(anchor) { listState.animateScrollToItemCentered(anchor, reduced) }
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxWidth()
            .scrollEdgeFade(listState, length = Dimens.spacingLg)
    ) {
        items(rows, key = { it.name }) { row ->
            BookRow(row = row, isFocused = rowsFocused && state.row == row, state = state, book = book, controller = controller)
        }
        if (book.chapters.isNotEmpty()) {
            item(key = "chapters") { ChaptersHeader(book) }
            items(book.chapters, key = { it.index }) { chapter ->
                ChapterRow(
                    chapter = chapter,
                    isCurrent = chapter.index == book.chapterIndex,
                    isFocused = rowsFocused && state.row == QuickBookRow.CHAPTERS && state.chapterFocus == chapter.index,
                    onClick = { controller.playChapter(chapter.index) }
                )
            }
        }
    }
}

@Composable
private fun BookRow(
    row: QuickBookRow,
    isFocused: Boolean,
    state: QuickBooksUi,
    book: BookPlaybackState,
    controller: QuickBooksController
) {
    val focus = { controller.focusRow(row) }
    when (row) {
        QuickBookRow.SPEED -> QuickSliderRow(
            icon = Icons.Default.Speed,
            label = stringResource(R.string.quick_book_speed),
            valueText = stringResource(R.string.quick_book_speed_value, book.speed),
            fraction = (book.speed - MIN_BOOK_SPEED) / (MAX_BOOK_SPEED - MIN_BOOK_SPEED),
            isFocused = isFocused,
            onFocus = focus,
            onFractionChange = controller::setSpeedFraction
        )
        QuickBookRow.SLEEP -> CompositionLocalProvider(LocalFocusedEnumPickerToken provides state.sleepPickerToken) {
            QuickSegmentedRow(
                icon = Icons.Default.Timer,
                label = stringResource(R.string.quick_book_sleep),
                options = SLEEP_TIMERS.map { sleepLabel(it) },
                selectedIndex = book.sleepTimer.place(),
                isFocused = isFocused,
                onFocus = focus,
                onSelect = controller::pickSleepTimer,
                inline = false,
                valueText = sleepLabel(book.sleepTimer)
            )
        }
        QuickBookRow.GAME_VOLUME -> QuickSliderRow(
            icon = Icons.AutoMirrored.Filled.VolumeUp,
            label = stringResource(R.string.quick_book_game_volume),
            valueText = quickPercentLabel(state.gameVolume / 100f),
            fraction = state.gameVolume / 100f,
            isFocused = isFocused,
            onFocus = focus,
            onFractionChange = controller::setGameVolumeFraction
        )
        QuickBookRow.BOOKS -> MusicLinkRow(
            icon = Icons.AutoMirrored.Filled.MenuBook,
            label = stringResource(R.string.quick_book_other_books),
            isFocused = isFocused,
            onClick = controller::openShelf
        )
        QuickBookRow.MUSIC -> MusicLinkRow(
            icon = Icons.Default.MusicNote,
            label = stringResource(R.string.quick_book_back_to_music),
            isFocused = isFocused,
            onClick = controller::backToMusic
        )
        QuickBookRow.TRANSPORT, QuickBookRow.CHAPTERS -> Unit
    }
}

@Composable
private fun ChaptersHeader(book: BookPlaybackState) {
    GroupHeader(
        title = stringResource(R.string.quick_book_chapters_header),
        modifier = Modifier.quickPanelHeaderPadding(),
        ruled = true,
        inset = false
    ) {
        Text(
            text = stringResource(R.string.quick_book_chapter_position, book.chapterIndex + 1, book.chapters.size),
            style = LocalArgosyType.current.fact,
            color = LocalArgosyTheme.current.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun ChapterRow(chapter: BookChapter, isCurrent: Boolean, isFocused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    QuickRowFrame(isFocused = isFocused, onClick = onClick) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(rowGap)
        ) {
            RowText(
                label = chapterTitle(chapter),
                modifier = Modifier.weight(1f),
                focused = isFocused,
                chosen = isCurrent,
                labelStyle = LocalArgosyType.current.body,
                labelMaxLines = 1
            )
            if (isCurrent) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = stringResource(R.string.quick_book_chapter_playing),
                    tint = theme.accentInk,
                    modifier = Modifier.size(Dimens.iconSm)
                )
            }
            Text(
                text = formatPlaybackTime((chapter.lengthSeconds * MS_PER_SECOND).toLong()),
                style = LocalArgosyType.current.fact,
                color = theme.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun chapterTitle(chapter: BookChapter): String =
    chapter.title ?: stringResource(R.string.quick_book_chapter_number, chapter.index + 1)

@Composable
internal fun sleepLabel(timer: SleepTimer?): String = when (timer) {
    null -> stringResource(R.string.quick_book_sleep_off)
    SleepTimer.EndOfChapter -> stringResource(R.string.quick_book_sleep_chapter)
    is SleepTimer.Countdown -> stringResource(
        R.string.quick_book_sleep_minutes,
        (timer.remainingSeconds + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE
    )
}

@Composable
internal fun bookTimeLeft(seconds: Double): String {
    val minutes = (seconds / SECONDS_PER_MINUTE).toInt().coerceAtLeast(1)
    return if (minutes < SECONDS_PER_MINUTE) {
        stringResource(R.string.quick_book_left_minutes, minutes)
    } else {
        stringResource(R.string.quick_book_left_hours, minutes / SECONDS_PER_MINUTE, minutes % SECONDS_PER_MINUTE)
    }
}
