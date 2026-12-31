package com.nendo.argosy.ui.gamesview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.ui.components.PlatformIconAssets
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * The width a set's name keeps beside the focused title on a page [pageWidth] wide, or null when
 * the page is too narrow to show both.
 */
fun gamesViewSetTitleRoom(pageWidth: Dp): Dp? {
    val tokens = ComponentDefaults.GamesView
    val room = pageWidth * tokens.topTitleInsetStartRatio - tokens.headerInsetStartDp.dp
    return room.takeIf { it >= tokens.topTitleHeaderMinWidthDp.dp }
}

/**
 * The width of the details pane beside the games on a page [pageWidth] wide, or null when its
 * share of the page is too narrow to read.
 */
fun gamesViewPaneWidth(pageWidth: Dp): Dp? {
    val tokens = ComponentDefaults.GamesView
    val width = pageWidth * tokens.paneWidthRatio - tokens.paneGapDp.dp - tokens.paneInsetEndDp.dp
    return width.takeIf { it >= tokens.paneMinWidthDp.dp }
}

internal fun gamesViewTitleExtras(header: GamesViewHeaderUi): Dp {
    val icon = if (header.platformSlug.isNullOrBlank()) 0.dp else ComponentDefaults.GamesView.headerIconDp.dp + Dimens.spacingSm
    val arrow = if (header.hasSwitcher) Dimens.iconSm + Dimens.spacingSm else 0.dp
    return Dimens.spacingXs * 2 + icon + arrow
}

/**
 * The name of the set in view with its facts under it. With a switcher the name is a button, marked
 * by an arrow. [small] draws the name one type step down.
 */
@Composable
fun GamesViewSetTitle(
    header: GamesViewHeaderUi,
    focused: Boolean,
    maxWidth: Dp,
    onSwitcherClick: () -> Unit,
    modifier: Modifier = Modifier,
    small: Boolean = false
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val context = LocalContext.current
    val iconUri = remember(header.platformSlug) {
        header.platformSlug?.takeIf { it.isNotBlank() }?.let { PlatformIconAssets.resolveAssetUri(context, it) }
    }
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .widthIn(max = maxWidth)
                .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
                .clip(shape)
                .clickableNoFocus(enabled = header.hasSwitcher, onClick = onSwitcherClick)
                .padding(horizontal = Dimens.spacingXs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            if (iconUri != null) {
                AsyncImage(
                    model = iconUri,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(ComponentDefaults.GamesView.headerIconDp.dp)
                )
            }
            Text(
                text = header.title,
                style = if (small) type.sectionTitle.copy(fontWeight = FontWeight.Bold) else type.screenTitle,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (header.hasSwitcher) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = theme.textSecondary,
                    modifier = Modifier.size(Dimens.iconSm)
                )
            }
        }
        Row(
            modifier = Modifier.widthIn(max = maxWidth).padding(start = Dimens.spacingXs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            Text(
                text = header.facts,
                style = type.fact,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            header.chips.forEach { chip -> GamesViewChip(text = chip) }
        }
    }
}

@Composable
private fun GamesViewChip(text: String) {
    val theme = LocalArgosyTheme.current
    val tokens = ComponentDefaults.GamesView
    Box(
        modifier = Modifier
            .background(
                theme.accent.copy(alpha = tokens.chipFillAlpha),
                RoundedCornerShape(Dimens.radiusSmall)
            )
            .padding(
                horizontal = tokens.chipPaddingHorizontalDp.dp,
                vertical = tokens.chipPaddingVerticalDp.dp
            )
    ) {
        Text(
            text = text,
            style = LocalArgosyType.current.caption,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * The focused item's name and one line of facts, centered at the top of the page.
 */
@Composable
fun GamesViewTopTitle(title: String, facts: String, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = title,
            style = type.sectionTitle.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = facts,
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
