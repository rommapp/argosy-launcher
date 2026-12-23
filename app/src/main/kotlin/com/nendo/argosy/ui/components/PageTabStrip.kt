package com.nendo.argosy.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.common.groupedCount
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

data class PageTab(val key: String, val label: String, val count: Int? = null)

/**
 * The row of tabs under a page's title, inset to line up with it. [focused] marks the selected tab
 * as holding focus.
 */
@Composable
fun PageTabStrip(
    tabs: List<PageTab>,
    selectedIndex: Int,
    focused: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val tokens = ComponentDefaults.PageTabs
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val restFill = theme.textPrimary.copy(alpha = ComponentDefaults.RowFrame.restFillAlpha)
    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = selectedIndex)
    LazyRow(
        state = listState,
        modifier = modifier.padding(top = tokens.topDp.dp).height(tokens.heightDp.dp),
        contentPadding = PaddingValues(horizontal = ComponentDefaults.GamesView.headerInsetStartDp.dp),
        horizontalArrangement = Arrangement.spacedBy(tokens.gapDp.dp)
    ) {
        itemsIndexed(tabs, key = { _, tab -> tab.key }) { index, tab ->
            val isSelected = index == selectedIndex
            val isFocused = focused && isSelected
            Row(
                modifier = Modifier
                    .height(tokens.heightDp.dp)
                    .then(if (isSelected && !isFocused) Modifier.background(restFill, shape) else Modifier)
                    .argosyFocusIndicators(
                        focused = isFocused,
                        indicators = FocusIndicators.TabRow,
                        shape = shape
                    )
                    .clip(shape)
                    .clickableNoFocus { onSelect(index) }
                    .padding(horizontal = tokens.paddingDp.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(tokens.countGapDp.dp)
            ) {
                Text(
                    text = tab.label,
                    style = type.body.copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold),
                    color = if (isSelected) theme.textPrimary else theme.textSecondary,
                    maxLines = 1
                )
                if (tab.count != null) {
                    Text(
                        text = groupedCount(tab.count),
                        style = type.fact,
                        color = if (isSelected) theme.textSecondary else theme.textFaint,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
