package com.nendo.argosy.ui.screens.media.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.media.MediaSeasonUi
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * The seasons of a series as a scrolling tab row. Ten seasons fit here where a picker modal would
 * have hidden them, the shoulder buttons reach the same selection from anywhere on the screen, and
 * Left off the episode list arrives here so a season change never costs a walk to the top of the
 * episodes.
 */
@Composable
fun MediaSeasonTabs(
    seasons: List<MediaSeasonUi>,
    selectedIndex: Int,
    isSectionFocused: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val listState = rememberLazyListState()

    FocusedScroll(listState = listState, focusedIndex = selectedIndex)

    val tokens = ComponentDefaults.MediaDetail
    LazyRow(
        state = listState,
        modifier = modifier.height(tokens.seasonTabHeightDp.dp),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        itemsIndexed(seasons, key = { _, season -> season.itemId }) { index, season ->
            val selected = index == selectedIndex
            val shape = RoundedCornerShape(Dimens.radiusControl)
            Box(
                modifier = Modifier
                    .height(tokens.seasonTabHeightDp.dp)
                    .clip(shape)
                    .then(if (selected) Modifier.background(theme.surfaceRaised, shape) else Modifier)
                    .argosyFocusIndicators(
                        focused = isSectionFocused && selected,
                        indicators = FocusIndicators.TabRow,
                        shape = shape
                    )
                    .clickableNoFocus { onSelect(index) }
                    .padding(horizontal = tokens.seasonTabPadHDp.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = seasonLabel(season),
                    style = LocalArgosyType.current.body.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    color = if (selected) theme.textPrimary else theme.textFaint,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun seasonLabel(season: MediaSeasonUi): String {
    val number = season.seasonNumber ?: return season.name
    return stringResource(R.string.media_season_tab_number, number)
}
