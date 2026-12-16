package com.nendo.argosy.ui.screens.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.MusicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.MusicColumnKind
import com.nendo.argosy.domain.model.MusicTrack
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus

@Composable
fun MusicContentsView(
    contents: MusicContentsUiState,
    playingTrackId: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectAlbum: (Int) -> Unit,
    onPlayTrack: (Int) -> Unit,
    onTrackOptions: (Int) -> Unit,
    onAction: (MusicContentsAction) -> Unit,
    onMoveTrack: (Int) -> Unit,
    onEndMove: () -> Unit,
    modifier: Modifier = Modifier,
    split: Boolean = false
) {
    val backdrop = if (contents.isFlat) {
        contents.column.heroArt ?: contents.column.sleeves.firstOrNull()
    } else {
        contents.focusedAlbum?.art
    }
    Box(modifier = modifier.fillMaxSize()) {
        if (!split) backdrop?.let { BlurredHero(it) }
        when {
            contents.isLoading -> Column(Modifier.fillMaxSize()) {
                ContentsHead(contents = contents, onBack = onBack, onAction = onAction)
                MusicLoadingState()
            }
            contents.loadFailed -> Column(Modifier.fillMaxSize()) {
                ContentsHead(contents = contents, onBack = onBack, onAction = onAction)
                MusicMessageState(
                    icon = Icons.Outlined.CloudOff,
                    title = stringResource(R.string.music_library_contents_error),
                    message = null,
                    actionLabel = stringResource(R.string.music_library_error_retry),
                    actionIcon = Icons.Default.Refresh,
                    onAction = onRetry
                )
            }
            split -> SplitContents(
                contents = contents,
                playingTrackId = playingTrackId,
                onBack = onBack,
                onAction = onAction,
                onSelectAlbum = onSelectAlbum,
                onPlayTrack = onPlayTrack,
                onTrackOptions = onTrackOptions,
                onMoveTrack = onMoveTrack,
                onEndMove = onEndMove
            )
            else -> Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXl)
            ) {
                val coverWeight = ComponentDefaults.MusicColumns.contentsCoverWeightRatio
                Column(
                    modifier = Modifier
                        .weight(coverWeight)
                        .fillMaxHeight()
                ) {
                    ContentsHead(contents = contents, onBack = onBack, onAction = onAction)
                    CoverPane(
                        contents = contents,
                        onSelectAlbum = onSelectAlbum,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
                Column(
                    Modifier
                        .weight(1f - coverWeight)
                        .fillMaxHeight()
                        .padding(top = Dimens.spacingLg)
                ) {
                    TracksHeading(contents)
                    TrackList(
                        contents = contents,
                        playingTrackId = playingTrackId,
                        onPlayTrack = onPlayTrack,
                        onTrackOptions = onTrackOptions,
                        onMoveTrack = onMoveTrack,
                        onEndMove = onEndMove
                    )
                }
            }
        }
    }
}

private val MusicContentsUiState.steppable: Boolean get() = !isFlat && albums.size > 1

@Composable
private fun SplitContents(
    contents: MusicContentsUiState,
    playingTrackId: String?,
    onBack: () -> Unit,
    onAction: (MusicContentsAction) -> Unit,
    onSelectAlbum: (Int) -> Unit,
    onPlayTrack: (Int) -> Unit,
    onTrackOptions: (Int) -> Unit,
    onMoveTrack: (Int) -> Unit,
    onEndMove: () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wide = maxWidth / maxHeight >= ComponentDefaults.HomeColumns.wideAspectMin
        val widthFraction = if (wide) ComponentDefaults.MusicColumns.contentsReadingWidthRatio else 1f
        Column(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(widthFraction)
        ) {
            ContentsHead(contents = contents, onBack = onBack, onAction = onAction)
            if (contents.steppable) {
                AlbumStepper(
                    contents = contents,
                    onSelectAlbum = onSelectAlbum,
                    modifier = Modifier.padding(start = Dimens.spacingLg)
                )
            }
            Column(Modifier.padding(start = Dimens.spacingLg)) {
                TracksHeading(contents)
                TrackList(
                    contents = contents,
                    playingTrackId = playingTrackId,
                    onPlayTrack = onPlayTrack,
                    onTrackOptions = onTrackOptions,
                    onMoveTrack = onMoveTrack,
                    onEndMove = onEndMove
                )
            }
        }
    }
}

@Composable
private fun AlbumStepper(
    contents: MusicContentsUiState,
    onSelectAlbum: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val albums = contents.albums
    val index = contents.albumIndex
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
        modifier = modifier
    ) {
        IconActionButton(
            icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = stringResource(R.string.music_library_contents_previous_album),
            onClick = { onSelectAlbum((index - 1).mod(albums.size)) }
        )
        Text(
            text = stringResource(R.string.music_library_contents_position, index + 1, albums.size),
            style = LocalArgosyType.current.fact,
            color = LocalArgosyTheme.current.textSecondary
        )
        IconActionButton(
            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = stringResource(R.string.music_library_contents_next_album),
            onClick = { onSelectAlbum((index + 1).mod(albums.size)) }
        )
    }
}

@Composable
private fun ContentsHead(
    contents: MusicContentsUiState,
    onBack: () -> Unit,
    onAction: (MusicContentsAction) -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val column = contents.column
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Dimens.spacingLg, end = Dimens.spacingLg, top = Dimens.spacingMd)
    ) {
        IconActionButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.music_library_contents_back_desc),
            onClick = onBack
        )
        Text(
            text = stringResource(column.kind.kickerRes),
            style = type.caption,
            color = theme.accentInk,
            maxLines = 1,
            modifier = Modifier.padding(top = Dimens.spacingSm)
        )
        Text(
            text = musicColumnTitle(column).ifEmpty { stringResource(column.kind.kickerRes) },
            style = type.hero,
            color = theme.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = musicColumnFacts(column),
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Dimens.spacingXs)
        )
        if (contents.showsActions) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
                modifier = Modifier.padding(top = Dimens.spacingMd)
            ) {
                ActionButton(
                    label = stringResource(R.string.music_library_contents_play),
                    onClick = { onAction(MusicContentsAction.PLAY) },
                    focused = contents.actionFocus == MusicContentsAction.PLAY,
                    icon = Icons.Filled.PlayArrow,
                    onArt = true
                )
                ActionButton(
                    label = stringResource(R.string.music_library_contents_shuffle),
                    onClick = { onAction(MusicContentsAction.SHUFFLE) },
                    focused = contents.actionFocus == MusicContentsAction.SHUFFLE,
                    icon = Icons.Filled.Shuffle,
                    onArt = true
                )
            }
        }
    }
}

@Composable
private fun CoverPane(
    contents: MusicContentsUiState,
    onSelectAlbum: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val albums = contents.albums
    val index = contents.albumIndex
    val column = contents.column
    val isFlat = contents.isFlat
    val (sleeves, titles) = remember(isFlat, column, albums, index) {
        if (isFlat) {
            column.sleeves to column.sleeveTitles
        } else {
            val stack = albums.drop(index).take(STACK_DEPTH)
            stack.mapNotNull { it.art } to stack.filter { it.art != null }.map { it.title }
        }
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (sleeves.isNotEmpty()) {
                MusicSleeveStack(
                    sleeves = sleeves,
                    titles = titles,
                    hiddenCount = 0,
                    sizeRatio = ComponentDefaults.MusicColumns.contentsSleeveRatio,
                    centerBias = ComponentDefaults.MusicColumns.contentsSleeveBiasRatio
                )
            }
        }
        if (contents.steppable) {
            AlbumStepper(
                contents = contents,
                onSelectAlbum = onSelectAlbum,
                modifier = Modifier.padding(bottom = withNavBarClearance(Dimens.spacingMd))
            )
        }
    }
}

@Composable
private fun TracksHeading(contents: MusicContentsUiState) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val separator = stringResource(R.string.music_library_separator)
    val album = contents.focusedAlbum
    val trackCount = contents.tracks.size
    val durationSec = remember(contents.tracks) { contents.tracks.sumOf { it.durationSec ?: 0 } }
    Column(Modifier.padding(end = Dimens.spacingLg, bottom = Dimens.spacingSm)) {
        if (album != null) {
            val facts = buildList {
                album.artist?.let(::add)
                album.year?.let { add(it.toString()) }
                if (durationSec > 0) add(formatMusicDuration(durationSec))
            }.joinToString(separator)
            Text(
                text = album.title,
                style = type.sectionTitle,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (facts.isNotEmpty()) {
                Text(
                    text = facts,
                    style = type.fact,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = Dimens.spacingSm)
                )
            }
        }
        GroupHeader(
            title = stringResource(R.string.music_library_contents_tracks),
            ruled = true,
            inset = false
        ) {
            if (trackCount > 0) {
                Text(
                    text = pluralStringResource(R.plurals.music_library_count_tracks, trackCount, trackCount),
                    style = type.fact,
                    color = theme.textSecondary
                )
            }
        }
    }
}

private const val STACK_DEPTH = 3

@Composable
private fun TrackList(
    contents: MusicContentsUiState,
    playingTrackId: String?,
    onPlayTrack: (Int) -> Unit,
    onTrackOptions: (Int) -> Unit,
    onMoveTrack: (Int) -> Unit,
    onEndMove: () -> Unit,
    bottomClearance: Dp = Dimens.spacingLg
) {
    when {
        contents.tracksLoading -> MusicLoadingState()
        contents.tracks.isEmpty() -> MusicMessageState(
            icon = Icons.Outlined.MusicOff,
            title = stringResource(R.string.music_library_contents_empty),
            message = null
        )
        else -> {
            val listState = rememberLazyListState()
            val reduced = reducedMotion()
            LaunchedEffect(contents.trackIndex, contents.tracks) {
                listState.animateScrollToItemCentered(contents.trackIndex, reduced)
            }
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    end = Dimens.spacingLg,
                    top = Dimens.spacingSm,
                    bottom = withNavBarClearance(bottomClearance)
                ),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
                modifier = Modifier.fillMaxSize()
            ) {
                val repeatsAllowed = contents.column.kind == MusicColumnKind.PLAYLIST
                itemsIndexed(
                    contents.tracks,
                    key = { index, track -> if (repeatsAllowed) "$index:${track.key}" else track.key }
                ) { index, track ->
                    val focused = index == contents.trackIndex && contents.actionFocus == null
                    val lifted = focused && contents.isMoving
                    TrackRow(
                        track = track,
                        number = track.trackNumber ?: (index + 1),
                        showArtist = contents.isFlat || track.artist != contents.focusedAlbum?.artist,
                        isFocused = focused,
                        isLifted = lifted,
                        isPlaying = track.key == playingTrackId,
                        canMoveUp = index > 0,
                        canMoveDown = index < contents.tracks.lastIndex,
                        onClick = {
                            when {
                                lifted -> onEndMove()
                                contents.isMoving -> Unit
                                else -> onPlayTrack(index)
                            }
                        },
                        onLongClick = { if (!contents.isMoving) onTrackOptions(index) },
                        onMoveUp = { onMoveTrack(-1) },
                        onMoveDown = { onMoveTrack(1) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackRow(
    track: MusicTrack,
    number: Int,
    showArtist: Boolean,
    isFocused: Boolean,
    isLifted: Boolean,
    isPlaying: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.menuRowHeight)
            .argosyFocusIndicators(
                focused = isFocused,
                indicators = FocusIndicators.ListRow,
                tint = if (isLifted) theme.accent else null,
                shape = shape
            )
            .clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val numberWidth = ComponentDefaults.MusicColumns.trackNumberWidthDp.dp
        if (isPlaying) {
            Icon(
                imageVector = Icons.Filled.GraphicEq,
                contentDescription = stringResource(R.string.music_library_badge_playing),
                tint = theme.accentInk,
                modifier = Modifier
                    .width(numberWidth)
                    .size(Dimens.iconSm)
            )
        } else {
            Text(
                text = number.toString(),
                style = type.fact,
                color = theme.textFaint,
                modifier = Modifier.width(numberWidth)
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = type.body,
                fontWeight = if (isPlaying) FontWeight.SemiBold else null,
                color = if (isPlaying) theme.accentInk else theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val artist = track.artist
            if (showArtist && artist != null) {
                Text(
                    text = artist,
                    style = type.fact,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        track.durationSec?.let { seconds ->
            Text(
                text = formatMusicDuration(seconds),
                style = type.fact,
                color = theme.textSecondary,
                modifier = Modifier.padding(start = Dimens.spacingSm)
            )
        }
        if (isLifted) {
            IconActionButton(
                icon = Icons.Filled.KeyboardArrowUp,
                contentDescription = stringResource(R.string.music_library_contents_move_up),
                onClick = onMoveUp,
                enabled = canMoveUp
            )
            IconActionButton(
                icon = Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(R.string.music_library_contents_move_down),
                onClick = onMoveDown,
                enabled = canMoveDown
            )
        }
    }
}
