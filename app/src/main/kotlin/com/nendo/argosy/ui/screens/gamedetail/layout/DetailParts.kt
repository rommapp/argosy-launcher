package com.nendo.argosy.ui.screens.gamedetail.layout

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.common.rememberResolvedCoverPath
import com.nendo.argosy.ui.primitives.NavRow
import com.nendo.argosy.ui.screens.gamedetail.DetailFocus
import com.nendo.argosy.ui.screens.gamedetail.DetailSection
import com.nendo.argosy.ui.screens.gamedetail.DetailZone
import com.nendo.argosy.ui.screens.gamedetail.GameDetailUi
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

internal val DetailSection.labelRes: Int
    @StringRes get() = when (this) {
        DetailSection.OVERVIEW -> R.string.gamedetail_rail_overview
        DetailSection.SCREENSHOTS -> R.string.gamedetail_menu_screenshots
        DetailSection.ACHIEVEMENTS -> R.string.gamedetail_menu_achievements
        DetailSection.DOCUMENTS -> R.string.gamedetail_menu_documents
        DetailSection.REVIEWS -> R.string.gamedetail_menu_reviews
        DetailSection.RELATED -> R.string.gamedetail_menu_related_games
    }

internal val DetailSection.icon: ImageVector
    get() = when (this) {
        DetailSection.OVERVIEW -> Icons.Default.Info
        DetailSection.SCREENSHOTS -> Icons.Default.Image
        DetailSection.ACHIEVEMENTS -> Icons.Default.EmojiEvents
        DetailSection.DOCUMENTS -> Icons.AutoMirrored.Filled.MenuBook
        DetailSection.REVIEWS -> Icons.Default.ThumbUp
        DetailSection.RELATED -> Icons.Default.Gamepad
    }

internal fun DetailFocus.indexIn(section: DetailSection): Int =
    if (this.section == section && zone == DetailZone.SECTION) index else -1

@Composable
internal fun DetailRail(
    sections: List<DetailSection>,
    focus: DetailFocus,
    onSelect: (DetailSection) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(ComponentDefaults.GameDetail.railRowGapDp.dp)
    ) {
        sections.forEach { section ->
            NavRow(
                icon = section.icon,
                label = stringResource(section.labelRes),
                focused = focus.zone == DetailZone.RAIL && focus.section == section,
                current = focus.section == section,
                onClick = { onSelect(section) },
                minHeight = ComponentDefaults.GameDetail.railRowHeightDp.dp
            )
        }
    }
}

@Composable
internal fun DetailCover(
    game: GameDetailUi,
    modifier: Modifier = Modifier,
    titleOnTile: Boolean = true
) {
    val theme = LocalArgosyTheme.current
    val coverPath = rememberResolvedCoverPath(game.id, game.coverPath)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(theme.surfaceRaised),
        contentAlignment = Alignment.BottomStart
    ) {
        if (coverPath != null) {
            AsyncImage(
                model = rememberFileImageModel(coverPath),
                contentDescription = game.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (titleOnTile) {
            Text(
                text = game.title,
                style = LocalArgosyType.current.row.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(Dimens.spacingMd)
            )
        }
    }
}

@Composable
internal fun SectionHeader(
    game: GameDetailUi,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val theme = LocalArgosyTheme.current
    val tokens = ComponentDefaults.GameDetail
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(tokens.miniHeaderHeightDp.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        DetailCover(
            game = game,
            modifier = Modifier.size(width = tokens.miniCoverWidthDp.dp, height = tokens.miniCoverHeightDp.dp),
            titleOnTile = false
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = game.title,
                style = LocalArgosyType.current.row.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = game.platformName,
                style = LocalArgosyType.current.fact,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailing()
    }
}

@Composable
internal fun FactLine(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    text: String? = null,
    strong: String? = null,
    iconTint: Color? = null
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint ?: theme.textSecondary,
            modifier = Modifier.size(Dimens.iconSm)
        )
        if (strong != null) {
            Text(
                text = strong,
                style = type.body.copy(fontWeight = FontWeight.SemiBold),
                color = theme.textPrimary,
                maxLines = 1
            )
        }
        if (!text.isNullOrEmpty()) {
            Text(
                text = text,
                style = type.body,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal suspend fun LazyGridState.centerOn(index: Int, reduced: Boolean) {
    val info = layoutInfo
    val itemHeight = (info.visibleItemsInfo.firstOrNull { it.index == index } ?: info.visibleItemsInfo.firstOrNull())
        ?.size?.height ?: 0
    val viewport = info.viewportEndOffset - info.viewportStartOffset
    val offset = -((viewport - itemHeight) / 2).coerceAtLeast(0)
    if (reduced) scrollToItem(index, offset) else animateScrollToItem(index, offset)
}
