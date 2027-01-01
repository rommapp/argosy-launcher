package com.nendo.argosy.ui.components.musicplayer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.MusicArt
import com.nendo.argosy.domain.model.MusicQueueTrack
import com.nendo.argosy.domain.model.MusicSelection
import com.nendo.argosy.ui.components.LocalQuickPanelRowsFocused
import com.nendo.argosy.ui.components.QuickRowFrame
import com.nendo.argosy.ui.components.QuickSwitchedSliderRow
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.musicplayer.book.QuickBookPage
import com.nendo.argosy.ui.components.musicplayer.book.QuickBookShelf
import com.nendo.argosy.ui.components.nowplaying.DiscArt
import com.nendo.argosy.ui.components.nowplaying.NowPlayingProgress
import com.nendo.argosy.ui.components.nowplaying.PlaybackTransportRow
import com.nendo.argosy.ui.components.nowplaying.displayArt
import com.nendo.argosy.ui.components.nowplaying.displayArtist
import com.nendo.argosy.ui.components.nowplaying.displayTitle
import com.nendo.argosy.ui.components.quickPanelHeaderPadding
import com.nendo.argosy.ui.components.quickPercentLabel
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rowGap
import com.nendo.argosy.ui.screens.music.formatMusicDuration
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.scrollEdgeFade
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive

/**
 * [onOpenNowPlaying] opens the Now Playing screen and [onOpenMusic] the Music screen; each is
 * null where the panel cannot open an Argosy screen, which shows its control disabled.
 */
@Composable
fun QuickSettingsMusicPage(
    viewModel: MusicPlayerViewModel,
    onOpenMusic: (() -> Unit)?,
    onOpenNowPlaying: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel) {
        while (isActive) {
            viewModel.samplePosition()
            delay(ComponentDefaults.MusicPlayer.positionPollMs.toLong())
        }
    }

    val books by viewModel.books.state.collectAsState()
    val book = books.book
    val addTracks = state.addTracks
    when {
        books.isShelfOpen -> QuickBookShelf(state = books, controller = viewModel.books)
        book != null -> QuickBookPage(
            state = books,
            book = book,
            controller = viewModel.books,
            playInBackground = state.playInBackground,
            onBackground = viewModel::togglePlayInBackground
        )
        addTracks != null -> QuickMusicAddTracks(view = addTracks, viewModel = viewModel, onOpenMusic = onOpenMusic)
        else -> MusicPlayerMain(
            state = state,
            viewModel = viewModel,
            hasAudiobooks = books.isSignedIn,
            onOpenNowPlaying = onOpenNowPlaying
        )
    }
}

@Composable
private fun MusicPlayerMain(
    state: MusicPlayerUiState,
    viewModel: MusicPlayerViewModel,
    hasAudiobooks: Boolean,
    onOpenNowPlaying: (() -> Unit)?
) {
    val launcherLabel = stringResource(R.string.ui_quick_settings_music_source_launcher)
    val rowsFocused = LocalQuickPanelRowsFocused.current
    Column(modifier = Modifier.fillMaxSize()) {
        if (state.hasQueue) {
            NowPlayingHeader(state = state, launcherLabel = launcherLabel)
            TransportRow(
                state = state,
                onButton = { button ->
                    viewModel.focusTransport(button)
                    viewModel.activateTransport(button)
                }
            )
            MusicLinkRow(
                icon = Icons.Default.Album,
                label = stringResource(R.string.now_playing_quick_open),
                isFocused = rowsFocused && state.focusedRow == MusicPlayerRow.NOW_PLAYING,
                onClick = onOpenNowPlaying?.let { open ->
                    {
                        viewModel.focusNowPlayingLink()
                        open()
                    }
                }
            )
            QuickSwitchedSliderRow(
                icon = Icons.Default.MusicNote,
                label = stringResource(R.string.ui_quick_settings_music_volume),
                on = state.launcherEnabled,
                fraction = state.volumeFraction,
                valueText = quickPercentLabel(state.volumeFraction),
                isFocused = rowsFocused && state.focusedRow == MusicPlayerRow.VOLUME,
                onFocus = viewModel::focusVolume,
                onToggle = viewModel::setMusicEnabled,
                onFractionChange = viewModel::setVolumeFraction
            )
        } else {
            EmptyNowPlaying()
        }
        MusicLinkRow(
            icon = Icons.Default.Add,
            label = stringResource(R.string.ui_quick_settings_music_add_tracks_row),
            isFocused = rowsFocused && state.focusedRow == MusicPlayerRow.ADD_TRACKS,
            onClick = viewModel::openAddTracks
        )
        if (hasAudiobooks) {
            MusicLinkRow(
                icon = Icons.AutoMirrored.Filled.MenuBook,
                label = stringResource(R.string.quick_book_row),
                isFocused = rowsFocused && state.focusedRow == MusicPlayerRow.AUDIOBOOKS,
                onClick = viewModel::openAudiobooks
            )
        }
        TrackList(
            state = state,
            onPlay = { position -> viewModel.playTrack(position) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
internal fun MusicLinkRow(icon: ImageVector, label: String, isFocused: Boolean, onClick: (() -> Unit)?) {
    val enabled = onClick != null
    QuickRowFrame(isFocused = isFocused, onClick = onClick, enabled = enabled) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            Box(
                modifier = Modifier.width(ComponentDefaults.SwitchedSlider.chipSizeDp.dp),
                contentAlignment = Alignment.Center
            ) {
                RowIcon(icon = icon, focused = isFocused && enabled)
            }
            RowText(
                label = label,
                modifier = Modifier.weight(1f),
                focused = isFocused && enabled,
                labelMaxLines = 1
            )
            RowChevron(focused = isFocused && enabled)
        }
    }
}

@Composable
private fun EmptyNowPlaying() {
    val theme = LocalArgosyTheme.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacingLg, vertical = Dimens.spacingLg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Icon(
            imageVector = Icons.Default.MusicNote,
            contentDescription = null,
            tint = theme.textFaint,
            modifier = Modifier.size(Dimens.iconXl)
        )
        Text(
            text = stringResource(R.string.ui_quick_settings_music_nothing_playing),
            style = LocalArgosyType.current.row,
            color = theme.textSecondary
        )
    }
}

@Composable
private fun TrackList(
    state: MusicPlayerUiState,
    onPlay: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val tracks = state.playback.tracks
    val listState = rememberLazyListState()
    val tracksFocused = state.focusedRow == MusicPlayerRow.TRACKS
    val rowsFocused = LocalQuickPanelRowsFocused.current
    val anchor = if (tracksFocused) state.trackFocus else state.playback.index
    val reduced = reducedMotion()
    LaunchedEffect(anchor, tracks.size) {
        snapshotFlow { listState.layoutInfo.viewportSize.height }
            .collectLatest { if (anchor in tracks.indices) listState.animateScrollToItemCentered(anchor, reduced) }
    }
    if (tracks.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth()) {
            if (state.hasQueue) QuickMusicMessage(stringResource(R.string.ui_quick_settings_music_queue_empty))
        }
        return
    }
    Column(modifier = modifier.fillMaxWidth()) {
        GroupHeader(
            title = stringResource(R.string.ui_quick_settings_music_up_next_header),
            modifier = Modifier.quickPanelHeaderPadding(),
            ruled = true,
            inset = false
        ) {
            Text(
                text = stringResource(
                    R.string.ui_quick_settings_music_track_position,
                    state.playback.index + 1,
                    state.playback.count
                ),
                style = LocalArgosyType.current.fact,
                color = theme.textSecondary,
                maxLines = 1
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .scrollEdgeFade(listState, length = Dimens.spacingLg)
        ) {
            itemsIndexed(tracks, key = { position, track -> "$position:${track.id}" }) { position, track ->
                TrackRow(
                    track = track,
                    isCurrent = position == state.playback.index,
                    isFocused = rowsFocused && tracksFocused && position == state.trackFocus,
                    onClick = { onPlay(position) }
                )
            }
        }
    }
}

@Composable
private fun TrackRow(
    track: MusicQueueTrack,
    isCurrent: Boolean,
    isFocused: Boolean,
    onClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    QuickRowFrame(isFocused = isFocused, onClick = onClick, twoLine = true) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(rowGap)
        ) {
            QuickMusicCover(
                art = track.art ?: track.coverPath?.let { MusicArt.Local(it) },
                modifier = Modifier.size(ComponentDefaults.MusicPlayer.rowCoverDp.dp)
            )
            RowText(
                label = track.title,
                modifier = Modifier.weight(1f),
                supporting = track.gameTitle ?: track.artist,
                focused = isFocused,
                chosen = isCurrent,
                labelStyle = LocalArgosyType.current.body,
                supportingStyle = LocalArgosyType.current.fact,
                labelMaxLines = 1,
                supportingMaxLines = 1
            )
            if (isCurrent) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = stringResource(R.string.ui_quick_settings_music_now_playing),
                    tint = theme.accentInk,
                    modifier = Modifier.size(Dimens.iconSm)
                )
            }
            track.durationSec?.let { seconds ->
                Text(
                    text = formatMusicDuration(seconds),
                    style = LocalArgosyType.current.fact,
                    color = theme.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun NowPlayingHeader(state: MusicPlayerUiState, launcherLabel: String) {
    val playback = state.playback
    val title = playback.displayTitle ?: stringResource(R.string.ui_quick_settings_music_nothing_playing)
    val artist = playback.displayArtist
    val sourceLabel = if (playback.sourceId == MusicSelection.LAUNCHER_ID) {
        launcherLabel
    } else {
        playback.sourceLabel.orEmpty().takeUnless { it == artist }.orEmpty()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacingLg, vertical = Dimens.spacingSm)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DiscArt(
                art = playback.displayArt,
                style = state.nowPlaying.style,
                spinning = state.nowPlaying.spin,
                playing = state.isAudible,
                modifier = Modifier.size(ComponentDefaults.MusicPlayer.coverSizeDp.dp)
            )
            Spacer(modifier = Modifier.width(Dimens.spacingMd))
            NowPlayingText(
                title = title,
                artist = artist,
                sourceLabel = sourceLabel,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(Dimens.spacingSm))
        NowPlayingProgress(
            positionMs = state.positionMs,
            durationMs = state.durationMs,
            playing = state.isAudible,
            compact = true,
            analysis = state.analysis
        )
    }
}

@Composable
private fun NowPlayingText(
    title: String,
    artist: String?,
    sourceLabel: String,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    Column(modifier = modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (artist != null) {
            Text(
                text = artist,
                style = MaterialTheme.typography.bodySmall,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (sourceLabel.isNotEmpty()) {
            Text(
                text = sourceLabel,
                style = MaterialTheme.typography.labelSmall,
                color = theme.accentInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TransportRow(
    state: MusicPlayerUiState,
    onButton: (MusicTransportButton) -> Unit
) {
    val rowsFocused = LocalQuickPanelRowsFocused.current
    PlaybackTransportRow(
        isAudible = state.isAudible,
        shuffle = state.playback.shuffle,
        repeat = state.playback.repeat,
        playInBackground = state.playInBackground,
        focusedButton = state.transportButton.takeIf {
            rowsFocused && state.focusedRow == MusicPlayerRow.TRANSPORT
        },
        buttonSize = ComponentDefaults.MusicPlayer.transportButtonDp.dp,
        playButtonSize = ComponentDefaults.MusicPlayer.playButtonDp.dp,
        horizontalArrangement = Arrangement.SpaceEvenly,
        onButton = onButton,
        modifier = Modifier.padding(horizontal = Dimens.spacingLg, vertical = Dimens.spacingSm)
    )
}
