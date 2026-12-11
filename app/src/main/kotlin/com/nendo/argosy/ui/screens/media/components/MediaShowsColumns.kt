package com.nendo.argosy.ui.screens.media.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.rememberCoverGlowPalette
import com.nendo.argosy.ui.components.GameTitle
import com.nendo.argosy.ui.detail.DetailCoverTile
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.components.CoverGlowBackdrop
import com.nendo.argosy.ui.screens.home.columns.ColumnsScrim
import com.nendo.argosy.ui.screens.home.columns.ColumnsStrip
import com.nendo.argosy.ui.screens.home.columns.ColumnsStripMetrics
import com.nendo.argosy.ui.screens.home.columns.columnsDrawOwnBackdrop
import com.nendo.argosy.ui.screens.home.columns.columnsGeometry
import com.nendo.argosy.ui.screens.home.columns.rememberColumnsStripMetrics
import com.nendo.argosy.ui.screens.home.indicatorFor
import com.nendo.argosy.ui.screens.media.MediaItemUi
import com.nendo.argosy.ui.screens.media.MediaLibraryUiState
import com.nendo.argosy.ui.screens.media.episodeLabel
import com.nendo.argosy.ui.screens.media.formatRuntime
import com.nendo.argosy.ui.screens.media.toShowColumnItem
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private const val FACT_SEPARATOR = " · "
private val Columns = ComponentDefaults.HomeColumns
private val Tokens = ComponentDefaults.MediaLibrary

/**
 * A library of shows as columns: each show a tall window onto its poster, the focused one widened
 * onto the episode it is turned to, and the show's poster and facts along the bottom.
 */
@Composable
fun MediaShowsColumns(
    uiState: MediaLibraryUiState,
    showFocus: Boolean,
    onSlotCount: (Int) -> Unit,
    onColumnTap: (offset: Int) -> Unit,
    onColumnLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = Dp.Hairline
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val geometry = remember(maxWidth) { columnsGeometry(maxWidth.value) }
        val metrics = rememberColumnsStripMetrics(geometry, maxHeight.value)
        val slots = geometry.slotCount
        val reportSlots by rememberUpdatedState(onSlotCount)
        LaunchedEffect(slots) { reportSlots(slots) }

        val state = uiState.shows
        val showsById = remember(uiState.items) { uiState.items.associateBy { it.itemId } }
        val resting = remember(uiState.items) {
            uiState.items.associate { it.itemId to it.toShowColumnItem() }
        }
        if (columnsDrawOwnBackdrop()) {
            CoverGlowBackdrop(
                palette = rememberCoverGlowPalette(),
                inputPulse = state.position,
                modifier = Modifier.matchParentSize()
            )
        }
        val episode = uiState.focusedItem?.takeIf { !it.isSeries }
        ColumnsStrip(
            state = state,
            metrics = metrics,
            showFocus = showFocus,
            open = { 0f },
            push = { 0f },
            onColumnTap = onColumnTap,
            onColumnLongPress = onColumnLongPress,
            downloadIndicatorFor = { item ->
                (item as? HomeRowItem.Media)?.let { uiState.transfers.indicatorFor(it.media) }
                    ?: GameDownloadIndicator.NONE
            },
            modifier = Modifier.matchParentSize(),
            restingItem = { column -> resting[column.id] },
            reason = { column ->
                showsById[column.id]?.childCount?.takeIf { it > 0 }
                    ?.let { pluralStringResource(R.plurals.media_detail_chip_season_count, it, it) }
                    .orEmpty()
            },
            focusedOverlay = { _, _ ->
                if (episode != null) MediaShowsEpisode(episode = episode, metrics = metrics)
            }
        )
        ColumnsScrim(shown = { 1f }, modifier = Modifier.matchParentSize())

        uiState.focusedShow?.let { show ->
            MediaShowsBand(
                show = show,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(
                        start = Tokens.edgeDp.dp,
                        end = Tokens.edgeDp.dp,
                        bottom = Tokens.showsBandBottomDp.dp + bottomInset
                    )
            )
        }
    }
}

@Composable
private fun BoxScope.MediaShowsEpisode(episode: MediaItemUi, metrics: ColumnsStripMetrics) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val context = LocalContext.current
    val blurPx = with(LocalDensity.current) { Columns.kickerShadowBlurDp.dp.toPx() }
    val shadow = Shadow(color = theme.surfaceBase.copy(alpha = Columns.kickerShadowAlpha), blurRadius = blurPx)
    val facts = listOfNotNull(
        episode.episodeLabel(context),
        episode.remainingTicks?.let {
            stringResource(R.string.media_library_fact_time_left, formatRuntime(context, it))
        }
    ).joinToString(FACT_SEPARATOR)
    Column(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .offset(y = -(metrics.surfaceHeight * Columns.captionBottomRatio))
            .padding(horizontal = Columns.kickerPadHDp.dp)
            .width(metrics.focusedWidth - Columns.kickerPadHDp.dp * 2),
        verticalArrangement = Arrangement.spacedBy(Columns.kickerGapDp.dp)
    ) {
        if (facts.isNotEmpty()) {
            Text(
                text = facts,
                style = type.fact.copy(shadow = shadow),
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = episode.title,
            style = type.sectionTitle.copy(fontWeight = FontWeight.Bold, shadow = shadow),
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (episode.progressFraction > 0f) {
            ArgosyProgressBar(
                progress = episode.progressFraction,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ComponentDefaults.GameDetail.progressHeightDp.dp)
            )
        }
    }
}

@Composable
private fun MediaShowsBand(show: MediaItemUi, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)
    ) {
        DetailCoverTile(
            model = show.posterUrl.takeIf { it.isNotBlank() },
            title = show.title,
            modifier = Modifier.size(
                width = Tokens.showsBandPosterWidthDp.dp,
                height = Tokens.showsBandPosterHeightDp.dp
            ),
            titleOnTile = false
        )
        Column(
            modifier = Modifier.widthIn(max = Tokens.showsBandTextWidthDp.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            GameTitle(
                title = show.title,
                titleStyle = type.hero,
                titleColor = theme.textPrimary,
                adaptiveSize = true,
                maxLines = 1
            )
            val facts = mediaItemFacts(show)
            if (facts.isNotEmpty()) {
                Text(
                    text = facts,
                    style = type.fact,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            show.overview?.let { overview ->
                Text(
                    text = overview,
                    style = type.body,
                    color = theme.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
