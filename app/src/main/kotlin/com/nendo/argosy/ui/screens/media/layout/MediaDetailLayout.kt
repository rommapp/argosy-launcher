package com.nendo.argosy.ui.screens.media.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Recommend
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.GameTitle
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.shortScreenHintClearance
import com.nendo.argosy.ui.detail.DetailCoverTile
import com.nendo.argosy.ui.detail.DetailFrame
import com.nendo.argosy.ui.detail.DetailRailEntry
import com.nendo.argosy.ui.detail.DetailScrim
import com.nendo.argosy.ui.detail.DetailZone
import com.nendo.argosy.ui.detail.FactLine
import com.nendo.argosy.ui.detail.MainActionRow
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.media.MediaBackdropSettings
import com.nendo.argosy.ui.screens.media.MediaDetailMode
import com.nendo.argosy.ui.screens.media.MediaDetailSection
import com.nendo.argosy.ui.screens.media.MediaDetailUiState
import com.nendo.argosy.ui.screens.media.MediaDetailViewModel
import com.nendo.argosy.ui.screens.media.MediaDownloadSummary
import com.nendo.argosy.ui.screens.media.MediaItemUi
import com.nendo.argosy.ui.screens.media.MediaOverviewStop
import com.nendo.argosy.ui.screens.media.components.MediaBackdrop
import com.nendo.argosy.ui.screens.media.episodeLabel
import com.nendo.argosy.ui.screens.media.formatRuntime
import com.nendo.argosy.ui.screens.media.runtimeLabel
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

private const val FACT_SEPARATOR = " · "
private const val CREDIT_SEPARATOR = "  •  "

internal val MediaDetailSection.labelRes: Int
    get() = when (this) {
        MediaDetailSection.OVERVIEW -> R.string.media_rail_overview
        MediaDetailSection.EPISODES -> R.string.media_rail_episodes
        MediaDetailSection.CAST -> R.string.media_rail_cast
        MediaDetailSection.SIMILAR -> R.string.media_rail_similar
    }

internal val MediaDetailSection.icon: ImageVector
    get() = when (this) {
        MediaDetailSection.OVERVIEW -> Icons.Default.Info
        MediaDetailSection.EPISODES -> Icons.AutoMirrored.Filled.List
        MediaDetailSection.CAST -> Icons.Default.Groups
        MediaDetailSection.SIMILAR -> Icons.Default.Recommend
    }

@Composable
internal fun MediaDetailBackdrop(
    imageUrl: String,
    settings: MediaBackdropSettings,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        MediaBackdrop(imageUrl = imageUrl, settings = settings, modifier = Modifier.fillMaxSize())
        DetailScrim()
    }
}

@Composable
internal fun MediaDetailContent(
    item: MediaItemUi,
    uiState: MediaDetailUiState,
    viewModel: MediaDetailViewModel,
    onPlay: (itemId: String, startOver: Boolean) -> Unit,
    onBackTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val layout = uiState.layout
    val focus = uiState.shownFocus
    val entries = layout.sections.map { DetailRailEntry(it.icon, stringResource(it.labelRes)) }
    DetailFrame(
        entries = entries,
        currentIndex = layout.sections.indexOf(focus.section),
        railFocused = focus.zone == DetailZone.RAIL,
        onSelectEntry = { index -> layout.sections.getOrNull(index)?.let(viewModel::focusRail) },
        onBackTap = onBackTap,
        backDescription = stringResource(R.string.media_detail_back_desc),
        modifier = modifier,
        onNarrowChanged = viewModel::setNarrow
    ) {
        val inSection = focus.zone == DetailZone.SECTION
        when (focus.section) {
            MediaDetailSection.OVERVIEW -> MediaOverviewSection(
                item = item,
                uiState = uiState,
                focusedStop = layout.overviewStop(focus),
                onStop = { stop -> viewModel.tapOverviewStop(stop, onPlay) }
            )
            MediaDetailSection.EPISODES -> MediaEpisodesSection(
                item = item,
                uiState = uiState,
                stripFocused = layout.onSeasonStrip(focus),
                focusedRow = layout.episodeRow(focus) ?: -1,
                onSeason = viewModel::tapSeason,
                onEpisode = { row -> viewModel.tapEpisode(row, onPlay) },
                onEpisodeLongPress = viewModel::longPressEpisode
            )
            MediaDetailSection.CAST -> MediaCastSection(
                item = item,
                cast = uiState.cast,
                focusedIndex = if (inSection) focus.index else -1,
                columns = layout.castColumns,
                onTap = viewModel::tapCast
            )
            MediaDetailSection.SIMILAR -> MediaSimilarSection(
                item = item,
                titles = uiState.similar,
                focusedIndex = if (inSection) focus.index else -1,
                columns = layout.similarColumns,
                onTap = viewModel::tapSimilar,
                onPosterLoaded = viewModel::onPosterLoaded
            )
        }
    }
}

@Composable
private fun MediaOverviewSection(
    item: MediaItemUi,
    uiState: MediaDetailUiState,
    focusedStop: MediaOverviewStop?,
    onStop: (MediaOverviewStop) -> Unit
) {
    val tokens = ComponentDefaults.MediaDetail
    val scrollState = rememberScrollState()
    val reduced = reducedMotion()
    var buttonsBottom by remember { mutableIntStateOf(0) }
    val hintClearance = shortScreenHintClearance()
    val hintClearancePx = with(LocalDensity.current) { hintClearance.roundToPx() }
    LaunchedEffect(focusedStop, scrollState.maxValue, buttonsBottom, hintClearancePx) {
        val target = when (focusedStop) {
            null -> return@LaunchedEffect
            MediaOverviewStop.DESCRIPTION -> scrollState.maxValue
            else -> (buttonsBottom + hintClearancePx - scrollState.viewportSize).coerceAtLeast(0)
        }
        if (reduced) scrollState.scrollTo(target) else scrollState.animateScrollTo(target)
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val posterWidth = mediaPosterWidth(maxWidth)
        val cramped = maxWidth - tokens.posterGapDp.dp - posterWidth < tokens.infoMinWidthDp.dp
        Row(
            modifier = Modifier
                .fillMaxSize()
                .scrollEdgeFade(scrollState)
                .verticalScroll(scrollState)
                .padding(bottom = maxOf(Dimens.spacingXl, hintClearance)),
            horizontalArrangement = Arrangement.spacedBy(tokens.posterGapDp.dp)
        ) {
            val progress = if (item.isSeries) uiState.playTarget?.progressFraction ?: 0f else item.progressFraction
            DetailCoverTile(
                model = item.posterUrl.takeIf { it.isNotBlank() },
                title = item.title,
                modifier = Modifier.size(
                    width = posterWidth,
                    height = posterWidth * (tokens.posterHeightDp / tokens.posterWidthDp.toFloat())
                )
            ) {
                if (progress > 0f) {
                    ArgosyProgressBar(
                        progress = progress,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(ComponentDefaults.GameDetail.progressHeightDp.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Column(modifier = Modifier.onSizeChanged { buttonsBottom = it.height }) {
                    MediaOverviewTitle(item = item, cramped = cramped)
                    MediaOverviewButtons(item = item, uiState = uiState, focusedStop = focusedStop, onStop = onStop)
                }
                MediaOverviewStatus(item = item, uiState = uiState)
                MediaOverviewDescription(
                    item = item,
                    focused = focusedStop == MediaOverviewStop.DESCRIPTION,
                    onClick = { onStop(MediaOverviewStop.DESCRIPTION) }
                )
            }
        }
    }
}

internal fun mediaPosterWidth(available: Dp): Dp {
    val tokens = ComponentDefaults.MediaDetail
    return (available - tokens.posterGapDp.dp - tokens.infoMinWidthDp.dp)
        .coerceIn(tokens.posterMinWidthDp.dp, tokens.posterWidthDp.dp)
}

@Composable
private fun MediaOverviewTitle(item: MediaItemUi, cramped: Boolean) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val context = LocalContext.current
    val seasons = item.childCount?.takeIf { item.isSeries && it > 0 }
        ?.let { pluralStringResource(R.plurals.media_detail_chip_season_count, it, it) }
    val facts = listOfNotNull(
        item.year?.toString(),
        item.runtimeLabel(context),
        seasons,
        item.officialRating
    ).joinToString(FACT_SEPARATOR)
    if (facts.isNotEmpty()) {
        Text(
            text = facts,
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
    GameTitle(
        title = item.title,
        titleStyle = if (cramped) type.screenTitle else type.hero,
        titleColor = theme.textPrimary,
        adaptiveSize = true,
        maxLines = 2,
        modifier = Modifier.padding(top = Dimens.spacingXs)
    )
}

@Composable
private fun MediaOverviewButtons(
    item: MediaItemUi,
    uiState: MediaDetailUiState,
    focusedStop: MediaOverviewStop?,
    onStop: (MediaOverviewStop) -> Unit
) {
    val gameTokens = ComponentDefaults.GameDetail
    MainActionRow(
        gap = gameTokens.buttonGapDp.dp,
        mainLast = true,
        modifier = Modifier.padding(top = gameTokens.buttonRowTopDp.dp),
        main = {
            ActionButton(
                label = playLabel(uiState),
                onClick = { onStop(MediaOverviewStop.PLAY) },
                focused = focusedStop == MediaOverviewStop.PLAY,
                primary = true,
                icon = Icons.Default.PlayArrow,
                onArt = true
            )
        },
        rest = { iconOnly ->
            MediaSideButton(
                label = stringResource(R.string.media_rail_options),
                icon = Icons.Default.MoreHoriz,
                iconOnly = iconOnly,
                focused = focusedStop == MediaOverviewStop.OPTIONS,
                onClick = { onStop(MediaOverviewStop.OPTIONS) },
                glyph = InputButton.SELECT
            )
            MediaSideButton(
                label = if (item.isFavorite) {
                    stringResource(R.string.media_rail_favorited)
                } else {
                    stringResource(R.string.media_rail_favorite)
                },
                icon = if (item.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                iconOnly = iconOnly,
                focused = focusedStop == MediaOverviewStop.FAVORITE,
                onClick = { onStop(MediaOverviewStop.FAVORITE) },
                glyph = InputButton.Y
            )
            if (uiState.mode == MediaDetailMode.MOVIE) {
                val complete = uiState.downloadSummary.isComplete
                MediaSideButton(
                    label = if (complete) {
                        stringResource(R.string.media_rail_download_complete)
                    } else {
                        stringResource(R.string.media_rail_download)
                    },
                    icon = if (complete) Icons.Default.DownloadDone else Icons.Default.Download,
                    iconOnly = iconOnly,
                    focused = focusedStop == MediaOverviewStop.DOWNLOAD,
                    onClick = { onStop(MediaOverviewStop.DOWNLOAD) }
                )
            }
        }
    )
}

@Composable
private fun MediaSideButton(
    label: String,
    icon: ImageVector,
    iconOnly: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
    glyph: InputButton? = null
) {
    if (iconOnly) {
        IconActionButton(icon = icon, contentDescription = label, onClick = onClick, focused = focused, onArt = true)
    } else {
        ActionButton(label = label, onClick = onClick, focused = focused, glyph = glyph, icon = icon, onArt = true)
    }
}

@Composable
private fun playLabel(uiState: MediaDetailUiState): String {
    val target = uiState.playTarget
    val episode = target?.episodeLabel(LocalContext.current)
    return when {
        target == null -> stringResource(R.string.media_rail_play)
        target.hasResumePosition && episode != null ->
            stringResource(R.string.media_detail_action_resume_episode, episode)
        target.hasResumePosition -> stringResource(R.string.media_detail_action_resume)
        episode != null -> stringResource(R.string.media_rail_play_episode, episode)
        else -> stringResource(R.string.media_rail_play)
    }
}

@Composable
private fun MediaOverviewStatus(item: MediaItemUi, uiState: MediaDetailUiState) {
    val theme = LocalArgosyTheme.current
    val context = LocalContext.current
    val target = uiState.playTarget
    val remaining = target?.remainingTicks?.let { formatRuntime(context, it) }
    Column(
        modifier = Modifier.padding(top = Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(ComponentDefaults.MediaDetail.statusGapDp.dp)
    ) {
        when {
            target == null -> Unit
            item.isSeries && remaining != null -> FactLine(
                icon = Icons.Default.PlayArrow,
                strong = stringResource(R.string.media_detail_status_episode_left, target.title, remaining),
                iconTint = theme.accent
            )
            item.isSeries -> FactLine(
                icon = Icons.Default.PlayArrow,
                strong = target.episodeLabel(context),
                text = target.title
            )
            remaining != null -> FactLine(
                icon = Icons.Default.PlayArrow,
                strong = stringResource(R.string.media_detail_status_time_left, remaining),
                iconTint = theme.accent
            )
        }
        FactLine(
            icon = Icons.Default.Download,
            strong = downloadStatus(item, uiState.downloadSummary),
            text = unavailableNote(uiState.downloadSummary)
        )
        item.communityRating?.let { rating ->
            FactLine(
                icon = Icons.Default.Star,
                strong = stringResource(R.string.media_detail_status_rated, "%.1f".format(rating))
            )
        }
    }
}

@Composable
private fun downloadStatus(item: MediaItemUi, summary: MediaDownloadSummary): String = when {
    item.isSeries && summary.pending > 0 -> stringResource(
        R.string.media_rail_download_progress_queued,
        summary.downloaded,
        summary.known,
        summary.pending
    )
    item.isSeries && summary.downloaded > 0 -> stringResource(
        R.string.media_detail_status_episodes_downloaded,
        summary.downloaded,
        summary.known
    )
    summary.pending > 0 -> stringResource(R.string.media_detail_status_downloading)
    summary.downloaded > 0 -> stringResource(R.string.media_rail_download_complete)
    else -> stringResource(R.string.media_detail_status_not_downloaded)
}

@Composable
private fun unavailableNote(summary: MediaDownloadSummary): String? = when {
    summary.unavailable == 0 -> null
    summary.known == 1 -> stringResource(R.string.media_rail_download_note_one_unavailable)
    else -> pluralStringResource(
        R.plurals.media_rail_download_note_unavailable,
        summary.unavailable,
        summary.unavailable
    )
}

@Composable
private fun MediaOverviewDescription(item: MediaItemUi, focused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val maxWidth = ComponentDefaults.MediaDetail.overviewMaxWidthDp.dp
    item.overview?.let { overview ->
        Text(
            text = overview,
            style = type.body,
            color = theme.textSecondary,
            modifier = Modifier
                .padding(top = Dimens.spacingMd)
                .widthIn(max = maxWidth)
                .argosyFocusIndicators(
                    focused = focused,
                    indicators = FocusIndicators.ListRow,
                    onArt = true,
                    shape = RoundedCornerShape(Dimens.radiusControl)
                )
                .clickableNoFocus(onClick = onClick)
                .padding(Dimens.spacingSm)
        )
    }
    val credits = listOfNotNull(item.genres, item.studios)
        .joinToString(CREDIT_SEPARATOR) { it.replace(", ", CREDIT_SEPARATOR) }
    if (credits.isNotEmpty()) {
        Text(
            text = credits,
            style = type.body.copy(fontWeight = FontWeight.SemiBold),
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(start = Dimens.spacingSm, top = Dimens.spacingSm)
                .widthIn(max = maxWidth)
        )
    }
}
