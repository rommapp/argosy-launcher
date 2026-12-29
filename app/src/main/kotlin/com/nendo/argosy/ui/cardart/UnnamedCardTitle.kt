package com.nendo.argosy.ui.cardart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.SectionCardUi
import com.nendo.argosy.ui.gamesview.GamesViewTopTitle
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * Names the focused [card] at the top of a page [pageWidth] wide, when its own picture doesn't.
 */
@Composable
fun UnnamedCardTitle(card: SectionCardUi?, pageWidth: Dp, modifier: Modifier = Modifier) {
    if (card == null || !card.hidesName) return
    val tokens = ComponentDefaults.GamesView
    GamesViewTopTitle(
        title = card.name,
        facts = card.countText.orEmpty(),
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = pageWidth * tokens.topTitleInsetStartRatio,
                end = pageWidth * tokens.topTitleInsetEndRatio,
                top = tokens.headerInsetTopDp.dp
            )
    )
}

/**
 * [UnnamedCardTitle] as one line, for a page whose top is taken.
 */
@Composable
fun UnnamedCardLine(card: SectionCardUi?, modifier: Modifier = Modifier) {
    if (card == null || !card.hidesName) return
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = modifier
            .background(theme.surfaceRaised, RoundedCornerShape(Dimens.radiusControl))
            .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = card.name,
            style = type.row.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        card.countText?.let {
            Text(text = it, style = type.fact, color = theme.textSecondary, maxLines = 1)
        }
    }
}
