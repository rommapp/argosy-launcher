package com.nendo.argosy.ui.screens.media.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.data.repository.MediaTransferProgress
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.media.MediaItemUi
import com.nendo.argosy.ui.screens.media.formatRuntime
import com.nendo.argosy.ui.screens.media.runtimeLabel
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

private const val FACT_SEPARATOR = " · "
private const val PERCENT = 100

/**
 * One episode in a season list: its still, number, runtime, title and overview, with its watched
 * and download state at the trailing edge. [transfer] is the episode's download in flight.
 */
@Composable
fun MediaEpisodeRow(
    episode: MediaItemUi,
    isFocused: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isNowPlaying: Boolean = false,
    transfer: MediaTransferProgress? = null
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val context = LocalContext.current
    val tokens = ComponentDefaults.MediaDetail
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val facts = listOfNotNull(
        episode.episodeNumber?.let { stringResource(R.string.media_episode_row_number, it) },
        episode.runtimeLabel(context),
        episode.remainingTicks?.let {
            stringResource(R.string.media_episode_row_time_left, formatRuntime(context, it))
        }
    ).joinToString(FACT_SEPARATOR)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = tokens.episodeRowHeightDp.dp)
            .clip(shape)
            .then(if (isNowPlaying) Modifier.background(theme.surfaceRaised, shape) else Modifier)
            .argosyFocusIndicators(focused = isFocused, indicators = FocusIndicators.ListRow, shape = shape)
            .clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        Box(
            modifier = Modifier
                .width(tokens.episodeThumbWidthDp.dp)
                .height(tokens.episodeThumbHeightDp.dp)
                .clip(RoundedCornerShape(Dimens.radiusSmall))
                .background(theme.surfaceRaised)
        ) {
            AsyncImage(
                model = episode.thumbUrl,
                contentDescription = episode.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (episode.progressFraction > 0f) {
                ArgosyProgressBar(
                    progress = episode.progressFraction,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(ComponentDefaults.GameDetail.progressHeightDp.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                if (isNowPlaying) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.media_episode_row_now_playing),
                        tint = theme.textPrimary,
                        modifier = Modifier.size(Dimens.iconXs)
                    )
                }
                if (facts.isNotEmpty()) {
                    Text(
                        text = facts,
                        style = type.fact,
                        color = if (isFocused) theme.textPrimary else theme.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = episode.title,
                style = type.row.copy(fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold),
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            episode.overview?.let { overview ->
                Text(
                    text = overview,
                    style = type.body,
                    color = if (isFocused) theme.textSecondary else theme.textFaint,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            modifier = Modifier.width(tokens.episodeStatusWidthDp.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.End)
        ) {
            if (episode.played) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = stringResource(R.string.media_episode_row_watched),
                    tint = theme.accent,
                    modifier = Modifier.size(Dimens.iconSm)
                )
            }
            if (transfer != null && !episode.isDownloaded) {
                Text(
                    text = stringResource(
                        R.string.media_episode_row_percent,
                        (transfer.fraction * PERCENT).toInt().coerceIn(0, PERCENT)
                    ),
                    style = type.fact,
                    color = theme.textSecondary,
                    maxLines = 1
                )
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = stringResource(R.string.media_episode_row_downloading),
                    tint = if (transfer.isPaused) theme.textFaint else theme.accent,
                    modifier = Modifier.size(Dimens.iconSm)
                )
            } else {
                MediaDownloadBadge(availability = episode.availability, size = Dimens.iconSm)
            }
        }
    }
}
