package com.nendo.argosy.ui.dualscreen.media

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Movie
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.dualscreen.CompanionFact
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.screens.media.MediaBackdropSettings
import com.nendo.argosy.ui.screens.media.MediaGridLook
import com.nendo.argosy.ui.screens.media.MediaItemUi
import com.nendo.argosy.ui.screens.media.components.MEDIA_FACT_SEPARATOR
import com.nendo.argosy.ui.screens.media.components.MediaCastRail
import com.nendo.argosy.ui.screens.media.components.MediaEpisodeRow
import com.nendo.argosy.ui.screens.media.components.MediaLibraryArt
import com.nendo.argosy.ui.screens.media.components.MediaMessageState
import com.nendo.argosy.ui.screens.media.components.MediaPosterCard
import com.nendo.argosy.ui.screens.media.components.MediaSeasonTabs
import com.nendo.argosy.ui.screens.media.episodeLabel
import com.nendo.argosy.ui.screens.media.runtimeLabel
import com.nendo.argosy.ui.screens.media.toCompanionDetail
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.backdrop.BackdropRole
import com.nendo.argosy.ui.theme.backdrop.surfaceBackdrop
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.scrollEdgeFade
import kotlinx.coroutines.launch

/**
 * The title the player has open, on the screen the video isn't on: the season and episode list
 * for a show, or the poster, facts, description, cast and related titles for a film. Every control
 * is a touch target; the controller stays with the player.
 */
@Composable
fun CompanionMediaPanel(itemId: String, bottomInset: Dp, modifier: Modifier = Modifier) {
    val manager = DualScreenManagerHolder.instance ?: return
    val presenter = remember(manager) { CompanionMediaPresenter(manager) }
    LaunchedEffect(presenter, itemId) { presenter.follow(itemId) }
    val state by presenter.state.collectAsState()
    val playback by manager.mediaPlayback.collectAsState()
    val scope = rememberCoroutineScope()
    val play: (String) -> Unit = { id -> scope.launch { presenter.play(id) } }
    val nowPlaying = state.nowPlaying

    Box(modifier = modifier.fillMaxSize().surfaceBackdrop(BackdropRole.CONTENT)) {
        MediaLibraryArt(imageUrl = nowPlaying?.backdropUrl.orEmpty(), settings = MediaBackdropSettings())
        when {
            nowPlaying == null -> if (state.isLoading) {
                MediaMessageState(
                    icon = Icons.Outlined.Movie,
                    title = stringResource(R.string.dual_media_loading_title),
                    message = null
                )
            }
            state.isShowMode -> Column(modifier = Modifier.fillMaxSize()) {
                EpisodeHeader(item = nowPlaying, isPlaying = playback?.isPlaying)
                ShowBody(state, bottomInset, presenter::selectSeason, play)
            }
            else -> FilmBody(state, nowPlaying, playback?.isPlaying, bottomInset, play)
        }
    }
}

@Composable
private fun ShowBody(
    state: CompanionMediaState,
    bottomInset: Dp,
    onSeasonSelected: (Int) -> Unit,
    onEpisodeTapped: (String) -> Unit
) {
    val listState = rememberLazyListState()
    val nowPlayingIndex = state.episodes.indexOfFirst { it.itemId == state.nowPlayingEpisodeId }
    val reduced = reducedMotion()
    LaunchedEffect(state.episodes, state.nowPlayingEpisodeId) {
        if (nowPlayingIndex >= 0) listState.animateScrollToItemCentered(nowPlayingIndex, reduced)
    }
    Column(modifier = Modifier.fillMaxSize()) {
        if (state.seasons.isNotEmpty()) {
            MediaSeasonTabs(
                seasons = state.seasons,
                selectedIndex = state.selectedSeasonIndex.coerceAtLeast(0),
                isSectionFocused = false,
                onSelect = onSeasonSelected,
                modifier = Modifier.padding(horizontal = Dimens.spacingLg)
            )
        }
        if (state.episodes.isEmpty()) {
            val busy = state.isLoading || state.isFetchingEpisodes
            MediaMessageState(
                icon = Icons.Outlined.Movie,
                title = when {
                    busy -> stringResource(R.string.dual_media_episodes_loading_title)
                    state.episodeFetchError != null -> stringResource(R.string.dual_media_episodes_error_title)
                    else -> stringResource(R.string.dual_media_episodes_empty_title)
                },
                message = state.episodeFetchError?.takeIf { !busy }
            )
            return@Column
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().scrollEdgeFade(listState),
            contentPadding = PaddingValues(top = Dimens.spacingSm, bottom = bottomInset + Dimens.spacingLg),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            items(items = state.episodes, key = { it.itemId }) { episode ->
                MediaEpisodeRow(
                    episode = episode,
                    isFocused = false,
                    isNowPlaying = episode.itemId == state.nowPlayingEpisodeId,
                    onClick = { onEpisodeTapped(episode.itemId) },
                    onLongClick = { onEpisodeTapped(episode.itemId) },
                    modifier = Modifier.padding(horizontal = Dimens.spacingMd)
                )
            }
        }
    }
}

@Composable
private fun FilmBody(
    state: CompanionMediaState,
    film: MediaItemUi,
    isPlaying: Boolean?,
    bottomInset: Dp,
    onTitleTapped: (String) -> Unit
) {
    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().scrollEdgeFade(listState),
        contentPadding = PaddingValues(top = Dimens.spacingLg, bottom = bottomInset + Dimens.spacingLg),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        item(key = "film") { FilmHeader(film, isPlaying) }
        if (state.cast.isNotEmpty()) {
            item(key = "cast") {
                PanelHeading(stringResource(R.string.dual_media_cast_header))
                MediaCastRail(cast = state.cast, focusedIndex = 0, isSectionFocused = false, onSelect = {})
            }
        }
        if (state.related.isNotEmpty()) {
            item(key = "related") {
                PanelHeading(stringResource(R.string.dual_media_related_header))
                RelatedTitles(state.related, onTitleTapped)
            }
        }
    }
}

@Composable
private fun RelatedTitles(titles: List<MediaItemUi>, onTitleTapped: (String) -> Unit) {
    val tokens = ComponentDefaults.MediaLibrary
    val listState = rememberLazyListState()
    LazyRow(
        state = listState,
        modifier = Modifier.scrollEdgeFade(listState, orientation = Orientation.Horizontal),
        contentPadding = PaddingValues(horizontal = Dimens.spacingLg, vertical = Dimens.spacingSm),
        horizontalArrangement = Arrangement.spacedBy(tokens.shelfGapDp.dp)
    ) {
        items(items = titles, key = { it.itemId }) { title ->
            MediaPosterCard(
                item = title,
                isFocused = false,
                look = MediaGridLook(),
                onClick = { onTitleTapped(title.itemId) },
                onLongClick = { onTitleTapped(title.itemId) },
                onPosterLoaded = { _, _ -> },
                modifier = Modifier.width(tokens.shelfPosterWidthCompactDp.dp)
            )
        }
    }
}

@Composable
private fun PanelHeading(title: String) {
    GroupHeader(
        title = title,
        modifier = Modifier.padding(
            start = Dimens.spacingLg,
            end = Dimens.spacingLg,
            top = Dimens.spacingSm,
            bottom = Dimens.spacingXs
        ),
        inset = false
    )
}

@Composable
private fun FilmHeader(film: MediaItemUi, isPlaying: Boolean?) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val tokens = ComponentDefaults.MediaDetail
    val context = LocalContext.current
    val facts = remember(film, context) { film.copy(resumeTicks = 0).toCompanionDetail(context).facts }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.spacingLg),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)
    ) {
        AsyncImage(
            model = film.posterUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(tokens.posterWidthDp.dp, tokens.posterHeightDp.dp)
                .clip(RoundedCornerShape(Dimens.radiusSmall))
                .background(theme.surfaceRaised)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
            NowPlayingTitle(title = film.title, isPlaying = isPlaying, maxLines = 2)
            FactList(facts)
            film.overview?.let { Text(text = it, style = type.body, color = theme.textSecondary) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FactList(facts: List<CompanionFact>) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        facts.forEach { fact ->
            Column {
                Text(text = fact.label, style = type.caption, color = theme.textFaint, maxLines = 1)
                Text(
                    text = fact.value,
                    style = type.body.copy(fontWeight = FontWeight.SemiBold),
                    color = theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EpisodeHeader(item: MediaItemUi, isPlaying: Boolean?) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val context = LocalContext.current
    val line = listOfNotNull(item.episodeLabel(context), item.title.takeIf { it.isNotBlank() }, item.runtimeLabel(context))
        .joinToString(MEDIA_FACT_SEPARATOR)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacingLg, vertical = Dimens.spacingMd),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = item.thumbUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(Dimens.mediaBackdropWidth)
                .height(Dimens.mediaBackdropHeight)
                .clip(RoundedCornerShape(Dimens.radiusSmall))
                .background(theme.surfaceRaised)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
            NowPlayingTitle(title = item.seriesName ?: item.title, isPlaying = isPlaying, maxLines = 1)
            Text(
                text = line,
                style = type.fact,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            item.overview?.let { overview ->
                Text(
                    text = overview,
                    style = type.body,
                    color = theme.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun NowPlayingTitle(title: String, isPlaying: Boolean?, maxLines: Int) {
    val theme = LocalArgosyTheme.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        if (isPlaying != null) {
            Icon(
                imageVector = if (isPlaying) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                contentDescription = stringResource(
                    if (isPlaying) {
                        R.string.dual_media_transport_playing_description
                    } else {
                        R.string.dual_media_transport_paused_description
                    }
                ),
                tint = if (isPlaying) theme.accentInk else theme.textFaint,
                modifier = Modifier.size(Dimens.iconMd)
            )
        }
        Text(
            text = title,
            style = LocalArgosyType.current.sectionTitle,
            color = theme.textPrimary,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
}
