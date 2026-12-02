package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import coil.compose.AsyncImage
import com.nendo.argosy.domain.model.RaTileContent
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

@Composable
internal fun RaGameShelf(
    content: RaTileContent.TrackedGame,
    ra: RaTileUi,
    shelf: List<RaBrowseEntry>,
    size: RaTileSize,
    selectedIndex: Int?,
    band: Modifier,
    onBadgeTap: ((Int) -> Unit)?
) {
    val theme = LocalArgosyTheme.current
    val mode = content.featuredMode
    val ink = mode.ink()
    val ledge = if (content.mastered) mode.fill() else theme.hairlineHigh
    val leadsWithUnlock = shelf.firstOrNull() is RaBrowseEntry.Unlocked
    when (size) {
        RaTileSize.SMALL -> Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(Dimens.spacingSm),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            RaShelfRow(
                entries = shelf,
                firstIndex = 0,
                slots = ComponentDefaults.RaTile.gameShelfSmall,
                badgeSize = raTokenDp(ComponentDefaults.RaTile.smallBadgeDp),
                ra = ra,
                mode = mode,
                selectedIndex = selectedIndex,
                ledge = ledge,
                onBadgeTap = onBadgeTap
            )
            Spacer(modifier = Modifier.weight(1f))
            Column(modifier = band) {
                if (content.mastered) {
                    Text(
                        text = stringResource(ra.labels.mastered),
                        style = MaterialTheme.typography.labelMedium,
                        color = ink,
                        maxLines = 1
                    )
                    RaCount(content = content, labels = ra.labels, color = theme.textPrimary)
                } else {
                    RaCount(content = content, labels = ra.labels, color = ink)
                    RaProgressBar(content = content)
                }
            }
        }
        RaTileSize.WIDE -> Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(Dimens.spacingSm),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            RaGameTitle(content = content, maxLines = 1, modifier = band)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = band) {
                    Text(
                        text = content.unlocks.toString(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = ink,
                        maxLines = 1
                    )
                    Text(
                        text = stringResource(ra.labels.ofTotal, content.total),
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textDim,
                        maxLines = 1
                    )
                }
                RaShelfRow(
                    entries = shelf,
                    firstIndex = 0,
                    slots = ComponentDefaults.RaTile.gameShelfWide,
                    badgeSize = raTokenDp(ComponentDefaults.RaTile.wideGameBadgeDp),
                    ra = ra,
                    mode = mode,
                    selectedIndex = selectedIndex,
                    ledge = ledge,
                    onBadgeTap = onBadgeTap,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        RaTileSize.TALL -> Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(Dimens.spacingSm),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            Column(modifier = band) {
                RaGameTitle(content = content, maxLines = 2)
                RaCount(content = content, labels = ra.labels, color = ink)
            }
            Spacer(modifier = Modifier.weight(1f))
            remember(shelf) { shelf.chunked(TALL_SHELF_COLUMNS) }.forEachIndexed { row, entries ->
                RaShelfRow(
                    entries = entries,
                    firstIndex = row * TALL_SHELF_COLUMNS,
                    slots = TALL_SHELF_COLUMNS,
                    badgeSize = raTokenDp(ComponentDefaults.RaTile.tallBadgeDp),
                    ra = ra,
                    mode = mode,
                    selectedIndex = selectedIndex,
                    ledge = ledge,
                    onBadgeTap = onBadgeTap
                )
            }
            RaProgressBar(content = content)
        }
        RaTileSize.LARGE -> Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(Dimens.spacingMd),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(band),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RaCoverThumb(content = content, ra = ra)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = content.gameTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = theme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(if (content.mastered) ra.labels.mastered else mode.labelIn(ra.labels)),
                        style = MaterialTheme.typography.labelMedium,
                        color = ink,
                        maxLines = 1
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    RaCount(content = content, labels = ra.labels, color = ink)
                    Text(
                        text = pluralStringResource(ra.labels.points, content.points, content.points),
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textDim,
                        maxLines = 1
                    )
                }
            }
            RaShelfRow(
                entries = shelf,
                firstIndex = 0,
                slots = size.shelfCapacity(followsGame = true),
                badgeSize = raTokenDp(ComponentDefaults.RaTile.largeBadgeDp),
                ra = ra,
                mode = mode,
                selectedIndex = selectedIndex,
                ledge = ledge,
                onBadgeTap = onBadgeTap,
                dividerAfterFirst = leadsWithUnlock
            )
            shelf.getOrNull(selectedIndex ?: 0)?.let { focused ->
                RaFocusDescription(
                    entry = focused,
                    labels = ra.labels,
                    ink = ink,
                    showGame = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(band)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            if (raProgressUsesRail(content.total)) RaRail(content = content) else RaProgressBar(content = content)
        }
    }
}

@Composable
private fun RaGameTitle(content: RaTileContent.TrackedGame, maxLines: Int, modifier: Modifier = Modifier) {
    Text(
        text = content.gameTitle,
        style = MaterialTheme.typography.titleMedium,
        color = LocalArgosyTheme.current.textPrimary,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
private fun RaCoverThumb(content: RaTileContent.TrackedGame, ra: RaTileUi) {
    val thumb = DpSize(
        raTokenDp(ComponentDefaults.RaTile.coverThumbWidthDp),
        raTokenDp(ComponentDefaults.RaTile.coverThumbHeightDp)
    )
    val cover = rememberFileImageModel(ra.groundGame?.coverPath ?: content.gameCoverPath)
    Box(
        modifier = Modifier
            .size(thumb)
            .clip(RoundedCornerShape(Dimens.radiusSm))
    ) {
        if (cover != null) {
            AsyncImage(
                model = cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
