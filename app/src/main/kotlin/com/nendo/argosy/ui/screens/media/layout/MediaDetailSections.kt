package com.nendo.argosy.ui.screens.media.layout

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.outlined.Inbox
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.MediaCard
import com.nendo.argosy.ui.components.mediaPosterAspectRatio
import com.nendo.argosy.ui.detail.DetailCoverTile
import com.nendo.argosy.ui.detail.DetailSectionHeader
import com.nendo.argosy.ui.detail.centerOn
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.screens.media.MediaCastUi
import com.nendo.argosy.ui.screens.media.MediaDetailUiState
import com.nendo.argosy.ui.screens.media.MediaItemUi
import com.nendo.argosy.ui.screens.media.components.MediaCastTile
import com.nendo.argosy.ui.screens.media.components.MediaEpisodeRow
import com.nendo.argosy.ui.screens.media.components.MediaMessageState
import com.nendo.argosy.ui.screens.media.components.MediaSeasonTabs
import com.nendo.argosy.ui.screens.media.toTileUi
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

@Composable
private fun MediaSectionHeader(item: MediaItemUi) {
    val tokens = ComponentDefaults.MediaDetail
    DetailSectionHeader(
        title = item.title,
        cover = {
            DetailCoverTile(
                model = item.posterUrl.takeIf { it.isNotBlank() },
                title = item.title,
                modifier = Modifier.size(width = tokens.miniPosterWidthDp.dp, height = tokens.miniPosterHeightDp.dp),
                titleOnTile = false
            )
        }
    )
}

@Composable
internal fun MediaEpisodesSection(
    item: MediaItemUi,
    uiState: MediaDetailUiState,
    stripFocused: Boolean,
    focusedRow: Int,
    onSeason: (Int) -> Unit,
    onEpisode: (Int) -> Unit,
    onEpisodeLongPress: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val episodesError = uiState.episodesErrorMessage
    Column(modifier = modifier.fillMaxSize()) {
        MediaSectionHeader(item = item)
        if (uiState.hasSeasons) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
            ) {
                MediaSeasonTabs(
                    seasons = uiState.seasons,
                    selectedIndex = uiState.seasonIndex,
                    isSectionFocused = stripFocused,
                    onSelect = onSeason,
                    modifier = Modifier.weight(1f)
                )
                val held = uiState.episodes.count { it.isDownloaded }
                if (held > 0) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = stringResource(R.string.media_download_badge_present),
                        tint = theme.textSecondary,
                        modifier = Modifier.size(Dimens.iconSm)
                    )
                    Text(
                        text = stringResource(R.string.media_detail_season_held, held, uiState.episodes.size),
                        style = type.fact,
                        color = theme.textSecondary,
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = Modifier.height(Dimens.spacingSm))
        }
        Box(modifier = Modifier.weight(1f)) {
            when {
                uiState.episodes.isNotEmpty() -> MediaEpisodeList(
                    uiState = uiState,
                    focusedRow = focusedRow,
                    onEpisode = onEpisode,
                    onEpisodeLongPress = onEpisodeLongPress
                )

                uiState.isLoadingEpisodes || uiState.seasonsLoading -> Row(
                    modifier = Modifier.padding(Dimens.spacingSm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
                ) {
                    BusyIndicator()
                    Text(
                        text = stringResource(R.string.media_detail_episodes_loading),
                        style = type.body,
                        color = theme.textSecondary
                    )
                }

                episodesError != null || uiState.seasonsUnavailable -> MediaMessageState(
                    icon = Icons.Outlined.Inbox,
                    title = stringResource(R.string.media_detail_episodes_error_title),
                    message = episodesError
                )

                uiState.hasSeasons -> MediaMessageState(
                    icon = Icons.Outlined.Inbox,
                    title = stringResource(R.string.media_detail_season_empty_title),
                    message = null
                )

                else -> MediaMessageState(
                    icon = Icons.Outlined.Inbox,
                    title = stringResource(R.string.media_detail_seasons_empty_title),
                    message = stringResource(R.string.media_detail_seasons_empty_message)
                )
            }
        }
    }
}

@Composable
private fun MediaEpisodeList(
    uiState: MediaDetailUiState,
    focusedRow: Int,
    onEpisode: (Int) -> Unit,
    onEpisodeLongPress: (Int) -> Unit
) {
    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = focusedRow)
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = Dimens.spacingXl),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
        modifier = Modifier
            .fillMaxSize()
            .scrollEdgeFade(listState)
    ) {
        itemsIndexed(items = uiState.episodes, key = { _, episode -> episode.itemId }) { index, episode ->
            MediaEpisodeRow(
                episode = episode,
                isFocused = index == focusedRow,
                onClick = { onEpisode(index) },
                onLongClick = { onEpisodeLongPress(index) },
                transfer = uiState.transfers[episode.itemId]
            )
        }
    }
}

@Composable
internal fun MediaCastSection(
    item: MediaItemUi,
    cast: List<MediaCastUi>,
    focusedIndex: Int,
    columns: Int,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = ComponentDefaults.GameDetail
    val gridState = rememberLazyGridState()
    val reduced = reducedMotion()
    LaunchedEffect(focusedIndex) {
        if (focusedIndex >= 0) gridState.centerOn(focusedIndex, reduced)
    }
    Column(modifier = modifier.fillMaxSize()) {
        MediaSectionHeader(item = item)
        Spacer(modifier = Modifier.height(tokens.miniHeaderGapDp.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns.coerceAtLeast(1)),
            state = gridState,
            horizontalArrangement = Arrangement.spacedBy(tokens.gridGapDp.dp),
            verticalArrangement = Arrangement.spacedBy(tokens.gridGapDp.dp),
            contentPadding = PaddingValues(horizontal = Dimens.spacingSm, vertical = Dimens.spacingSm),
            modifier = Modifier
                .weight(1f)
                .scrollEdgeFade(gridState)
        ) {
            itemsIndexed(cast, key = { _, person -> person.personId }) { index, person ->
                MediaCastTile(
                    person = person,
                    isFocused = index == focusedIndex,
                    onClick = { onTap(index) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
internal fun MediaSimilarSection(
    item: MediaItemUi,
    titles: List<MediaItemUi>,
    focusedIndex: Int,
    columns: Int,
    onTap: (Int) -> Unit,
    onPosterLoaded: (String, Bitmap) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = ComponentDefaults.GameDetail
    val gridState = rememberLazyGridState()
    val reduced = reducedMotion()
    LaunchedEffect(focusedIndex) {
        if (focusedIndex >= 0) gridState.centerOn(focusedIndex, reduced)
    }
    Column(modifier = modifier.fillMaxSize()) {
        MediaSectionHeader(item = item)
        Spacer(modifier = Modifier.height(tokens.miniHeaderGapDp.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns.coerceAtLeast(1)),
            state = gridState,
            horizontalArrangement = Arrangement.spacedBy(tokens.gridGapDp.dp),
            verticalArrangement = Arrangement.spacedBy(tokens.gridGapDp.dp),
            contentPadding = PaddingValues(horizontal = Dimens.spacingSm, vertical = Dimens.spacingSm),
            modifier = Modifier
                .weight(1f)
                .scrollEdgeFade(gridState)
        ) {
            itemsIndexed(titles, key = { _, title -> title.itemId }) { index, title ->
                MediaCard(
                    media = title.toTileUi(),
                    isFocused = index == focusedIndex,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(mediaPosterAspectRatio),
                    focusScale = 1f,
                    onPosterLoaded = onPosterLoaded,
                    interactionModifier = Modifier.clickableNoFocus { onTap(index) }
                )
            }
        }
    }
}
