package com.nendo.argosy.ui.screens.audiobooks.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay30
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.resolve
import com.nendo.argosy.data.download.AudiobookDownload
import com.nendo.argosy.data.download.DownloadState
import com.nendo.argosy.ui.audio.book.BookChapter
import com.nendo.argosy.ui.common.toNotificationText
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.musicplayer.book.bookTimeLeft
import com.nendo.argosy.ui.components.musicplayer.book.chapterTitle
import com.nendo.argosy.ui.components.musicplayer.book.sleepLabel
import com.nendo.argosy.ui.components.nowplaying.NowPlayingProgress
import com.nendo.argosy.ui.components.nowplaying.formatPlaybackTime
import com.nendo.argosy.ui.components.shortScreenHintClearance
import com.nendo.argosy.ui.detail.DetailCoverTile
import com.nendo.argosy.ui.detail.FactLine
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.Icon
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.audiobooks.BookUi
import com.nendo.argosy.ui.screens.audiobooks.bookSeries
import com.nendo.argosy.ui.screens.audiobooks.components.bookCoverRatio
import com.nendo.argosy.ui.screens.audiobooks.components.bookDescription
import com.nendo.argosy.ui.screens.audiobooks.components.bookLength
import com.nendo.argosy.ui.screens.media.layout.mediaPosterWidth
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

private const val MS_PER_SECOND = 1000
private const val PERCENT = 100
private const val OVERVIEW_KEY = "overview"

@Composable
internal fun BookPageContent(state: BookPageUi, book: BookUi, viewModel: BookPageViewModel) {
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    val onChapters = state.zone == BookPageZone.CHAPTERS
    LaunchedEffect(onChapters, state.chapterFocus) {
        if (onChapters) {
            listState.animateScrollToItemCentered(state.chapterFocus + 1, reduced, snapFarJumps = true)
        } else if (reduced) {
            listState.scrollToItem(0)
        } else {
            listState.animateScrollToItem(0)
        }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val coverWidth = mediaPosterWidth(maxWidth)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().scrollEdgeFade(listState),
            contentPadding = PaddingValues(bottom = maxOf(Dimens.spacingXl, shortScreenHintClearance()))
        ) {
            item(key = OVERVIEW_KEY) { BookOverview(state, book, viewModel, coverWidth) }
            items(state.chapters, key = { it.index }) { chapter ->
                BookChapterRow(
                    chapter = chapter,
                    state = state,
                    isFocused = onChapters && chapter.index == state.chapterFocus,
                    onClick = { viewModel.playChapter(chapter.index) }
                )
            }
        }
    }
}

@Composable
private fun BookOverview(state: BookPageUi, book: BookUi, viewModel: BookPageViewModel, coverWidth: Dp) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val tokens = ComponentDefaults.MediaDetail
    Row(
        modifier = Modifier.padding(bottom = Dimens.spacingLg),
        horizontalArrangement = Arrangement.spacedBy(tokens.posterGapDp.dp)
    ) {
        DetailCoverTile(
            model = book.coverUrl,
            title = book.title,
            modifier = Modifier.size(width = coverWidth, height = coverWidth / bookCoverRatio(state.hasSquareCovers))
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = bookFacts(book),
                style = type.fact,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = book.title,
                style = type.screenTitle,
                color = theme.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Dimens.spacingXs)
            )
            bookCredits(book)?.let { credits ->
                Text(text = credits, style = type.body, color = theme.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            BookControls(state, viewModel)
            BookProgress(state, book, viewModel)
            state.download?.failure?.let { failure ->
                FactLine(
                    icon = Icons.Default.Download,
                    modifier = Modifier.padding(top = Dimens.spacingXs),
                    strong = failure.toNotificationText().resolve()
                )
            }
            if (!state.isPlayer) BookDescription(book.description)
        }
    }
}

@Composable
private fun bookFacts(book: BookUi): String {
    return listOfNotNull(bookSeries(book),book.year?.toString(), bookLength(book.durationSeconds))
        .joinToString(stringResource(R.string.gamesview_fact_separator))
}

@Composable
private fun bookCredits(book: BookUi): String? = when {
    book.author != null && book.narrator != null -> stringResource(R.string.book_page_author_narrator, book.author, book.narrator)
    book.narrator != null -> stringResource(R.string.book_page_narrator, book.narrator)
    else -> book.author
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookControls(state: BookPageUi, viewModel: BookPageViewModel) {
    val tokens = ComponentDefaults.GameDetail
    FlowRow(
        modifier = Modifier.padding(top = tokens.buttonRowTopDp.dp),
        horizontalArrangement = Arrangement.spacedBy(tokens.buttonGapDp.dp),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        state.controls.forEach { control ->
            BookControlButton(
                control = control,
                state = state,
                isFocused = state.zone == BookPageZone.CONTROLS && state.control == control,
                onClick = { viewModel.press(control) }
            )
        }
    }
}

internal val BookPageUi.playLabelRes: Int
    get() = when {
        playback?.isPlaying == true -> R.string.book_page_pause
        playback == null && book?.isStarted == true -> R.string.book_page_resume
        playback == null && book?.isFinished == true -> R.string.book_page_play_again
        else -> R.string.book_page_play
    }

@Composable
internal fun downloadLabel(download: AudiobookDownload?): String {
    val percent = ((download?.fraction ?: 0f) * PERCENT).toInt()
    return when (download?.state) {
        null -> stringResource(R.string.book_page_download)
        DownloadState.COMPLETED -> stringResource(R.string.book_page_downloaded)
        DownloadState.QUEUED -> stringResource(R.string.book_page_download_queued)
        DownloadState.PAUSED -> stringResource(R.string.book_page_download_paused, percent)
        DownloadState.FAILED -> stringResource(R.string.book_page_download_retry)
        DownloadState.WAITING_FOR_NETWORK -> stringResource(R.string.book_page_download_waiting)
        else -> stringResource(R.string.book_page_download_running, percent)
    }
}

@Composable
private fun BookControlButton(
    control: BookControl,
    state: BookPageUi,
    isFocused: Boolean,
    onClick: () -> Unit
) {
    val playback = state.playback
    when (control) {
        BookControl.BACK -> IconActionButton(
            icon = Icons.Default.Replay30,
            contentDescription = stringResource(R.string.quick_book_back),
            onClick = onClick,
            focused = isFocused,
            onArt = true
        )
        BookControl.FORWARD -> IconActionButton(
            icon = Icons.Default.Forward30,
            contentDescription = stringResource(R.string.quick_book_forward),
            onClick = onClick,
            focused = isFocused,
            onArt = true
        )
        BookControl.PLAY_PAUSE -> ActionButton(
            label = stringResource(state.playLabelRes),
            onClick = onClick,
            focused = isFocused,
            primary = true,
            icon = if (playback?.isPlaying == true) Icons.Default.Pause else Icons.Default.PlayArrow,
            onArt = true
        )
        BookControl.SPEED -> ActionButton(
            label = stringResource(R.string.quick_book_speed_value, playback?.speed ?: 1f),
            onClick = onClick,
            focused = isFocused,
            icon = Icons.Default.Speed,
            onArt = true
        )
        BookControl.SLEEP -> ActionButton(
            label = playback?.sleepTimer?.let { sleepLabel(it) } ?: stringResource(R.string.book_page_sleep),
            onClick = onClick,
            focused = isFocused,
            icon = Icons.Default.Timer,
            onArt = true
        )
        BookControl.DOWNLOAD -> ActionButton(
            label = downloadLabel(state.download),
            onClick = onClick,
            focused = isFocused,
            icon = if (state.download?.isOnDevice == true) Icons.Default.DownloadDone else Icons.Default.Download,
            onArt = true
        )
        BookControl.OPTIONS -> ActionButton(
            label = stringResource(R.string.book_page_options),
            onClick = onClick,
            focused = isFocused,
            icon = Icons.Default.MoreHoriz,
            onArt = true
        )
    }
}

@Composable
private fun BookProgress(state: BookPageUi, book: BookUi, viewModel: BookPageViewModel) {
    val playback = state.playback
    val chapter = state.currentChapter
    val modifier = Modifier.padding(top = Dimens.spacingMd)
    when {
        playback?.hasFailed == true ->
            FactLine(Icons.Default.PlayArrow, modifier, strong = stringResource(R.string.quick_book_failed))
        playback != null && chapter == null ->
            FactLine(Icons.Default.PlayArrow, modifier, strong = stringResource(R.string.quick_book_opening))
        chapter != null -> {
            val seconds by viewModel.position.collectAsState()
            Column(modifier = modifier) {
                NowPlayingProgress(
                    positionMs = ((seconds - chapter.startSeconds).coerceAtLeast(0.0) * MS_PER_SECOND).toLong(),
                    durationMs = (chapter.lengthSeconds * MS_PER_SECOND).toLong(),
                    playing = playback?.isPlaying == true,
                    compact = true
                )
                FactLine(
                    icon = Icons.Default.GraphicEq,
                    strong = chapterTitle(chapter),
                    text = listOf(
                        stringResource(R.string.book_page_chapter_position, chapter.index + 1, state.chapters.size),
                        bookTimeLeft((book.durationSeconds - seconds).coerceAtLeast(0.0))
                    ).joinToString(stringResource(R.string.gamesview_fact_separator)),
                    modifier = Modifier.padding(top = Dimens.spacingXs)
                )
            }
        }
        book.isFinished ->
            FactLine(Icons.Default.CheckCircle, modifier, strong = stringResource(R.string.book_page_finished))
        state.chapters.isNotEmpty() -> FactLine(
            icon = Icons.Default.GraphicEq,
            modifier = modifier,
            strong = pluralStringResource(R.plurals.book_page_chapter_count, state.chapters.size, state.chapters.size)
        )
    }
}

@Composable
private fun BookDescription(description: String?) {
    val text = bookDescription(description)
    if (text.isEmpty()) return
    Text(
        text = text,
        style = LocalArgosyType.current.body,
        color = LocalArgosyTheme.current.textSecondary,
        modifier = Modifier
            .padding(top = Dimens.spacingMd)
            .widthIn(max = ComponentDefaults.MediaDetail.overviewMaxWidthDp.dp)
    )
}

@Composable
private fun BookChapterRow(chapter: BookChapter, state: BookPageUi, isFocused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val current = state.currentChapter
    val isCurrent = chapter.index == current?.index
    val isHeard = state.book?.isFinished == true && !state.isPlayer || current != null && chapter.index < current.index
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val ink = when {
        isCurrent -> theme.accentInk
        isHeard -> theme.textFaint
        else -> theme.textPrimary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .argosyFocusIndicators(focused = isFocused, indicators = FocusIndicators.ListRow, onArt = true, shape = shape)
            .clickableNoFocus(onClick = onClick)
            .heightIn(min = Dimens.menuRowHeight)
            .padding(horizontal = Dimens.spacingMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        if (isCurrent) {
            Icon(
                imageVector = Icons.Default.GraphicEq,
                contentDescription = stringResource(R.string.quick_book_chapter_playing),
                tint = ink,
                modifier = Modifier.size(Dimens.iconSm)
            )
        } else {
            Text(
                text = (chapter.index + 1).toString(),
                style = type.fact,
                color = ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = Dimens.iconSm)
            )
        }
        Text(
            text = chapterTitle(chapter),
            style = type.body.copy(fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium),
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = formatPlaybackTime((chapter.lengthSeconds * MS_PER_SECOND).toLong()),
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1
        )
    }
}
