package com.nendo.argosy.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.HintCluster
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardTapTarget
import com.nendo.argosy.ui.primitives.ArgosyTextField
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.primitives.Overlay
import com.nendo.argosy.ui.primitives.OverlayTier
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.scrollEdgeFade

/**
 * The filter drawer: the categories with their current values on the left, the focused
 * category's options on the right. A drawer where the screen is wide enough for it and a full
 * cover where it is not. Visuals only; the host routes input through [FilterPanelState.pressed].
 */
@Composable
fun LibraryFilterDrawer(
    visible: Boolean,
    panel: FilterPanelState,
    searchFieldFocus: FocusRequester,
    onDismiss: () -> Unit,
    onCategorySelect: (FilterCategory) -> Unit,
    onOptionSelect: (Int) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchFieldFocused: () -> Unit,
    onSearchFieldTap: () -> Unit,
    onReset: () -> Unit,
    onClearAll: () -> Unit
) {
    val tokens = ComponentDefaults.FilterDrawer
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val fitsDrawer = tokens.widthDp.dp <= maxWidth * tokens.drawerMaxScreenRatio
        Overlay(
            onDismiss = onDismiss,
            visible = visible,
            tier = if (fitsDrawer) OverlayTier.Drawer else OverlayTier.Takeover,
            maxWidth = tokens.widthDp.dp
        ) {
            FilterDrawerContent(
                panel = panel,
                searchFieldFocus = searchFieldFocus,
                onCategorySelect = onCategorySelect,
                onOptionSelect = onOptionSelect,
                onSearchQueryChange = onSearchQueryChange,
                onSearchFieldFocused = onSearchFieldFocused,
                onSearchFieldTap = onSearchFieldTap,
                onReset = onReset,
                onClearAll = onClearAll
            )
        }
    }
}

@Composable
private fun FilterDrawerContent(
    panel: FilterPanelState,
    searchFieldFocus: FocusRequester,
    onCategorySelect: (FilterCategory) -> Unit,
    onOptionSelect: (Int) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchFieldFocused: () -> Unit,
    onSearchFieldTap: () -> Unit,
    onReset: () -> Unit,
    onClearAll: () -> Unit
) {
    val tokens = ComponentDefaults.FilterDrawer
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = tokens.paddingHorizontalDp.dp,
                end = tokens.paddingHorizontalDp.dp,
                top = tokens.paddingTopDp.dp,
                bottom = Dimens.spacingMd
            )
    ) {
        Text(
            text = stringResource(R.string.library_filter_drawer_title),
            style = type.sectionTitle.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary,
            modifier = Modifier.padding(horizontal = Dimens.spacingSm)
        )
        Text(
            text = if (panel.activeFilters.activeCount > 0) {
                panel.activeFilters.summary(context)
            } else {
                stringResource(R.string.library_filter_none_active)
            },
            style = type.body,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = Dimens.spacingSm)
        )
        Spacer(modifier = Modifier.height(Dimens.spacingMd))
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(tokens.columnGapDp.dp)
        ) {
            FilterCategoryColumn(
                panel = panel,
                onCategorySelect = onCategorySelect,
                onClearAll = onClearAll,
                modifier = Modifier.width(tokens.categoryColumnWidthDp.dp).fillMaxHeight()
            )
            Box(
                modifier = Modifier
                    .width(Dimens.borderThin)
                    .fillMaxHeight()
                    .background(theme.hairlineLow)
            )
            FilterOptionColumn(
                panel = panel,
                searchFieldFocus = searchFieldFocus,
                onOptionSelect = onOptionSelect,
                onSearchQueryChange = onSearchQueryChange,
                onSearchFieldFocused = onSearchFieldFocused,
                onSearchFieldTap = onSearchFieldTap,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
        if (panel.activeFilters.isActive(panel.currentFilterCategory)) {
            HintCluster(
                hints = listOf(InputButton.Y to stringResource(R.string.library_filter_hint_reset)),
                modifier = Modifier.align(Alignment.End),
                onHintClick = { onReset() }
            )
        }
    }
}

@Composable
private fun FilterCategoryColumn(
    panel: FilterPanelState,
    onCategorySelect: (FilterCategory) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val tokens = ComponentDefaults.FilterDrawer
    val currentShape = RoundedCornerShape(Dimens.radiusControl)
    Column(modifier = modifier) {
        panel.availableCategories.forEach { category ->
            val isCurrent = category == panel.currentFilterCategory
            Box(
                modifier = if (isCurrent && panel.inOptions) {
                    Modifier.background(theme.textPrimary.copy(alpha = tokens.currentCategoryFillAlpha), currentShape)
                } else {
                    Modifier
                }
            ) {
                OptionItem(
                    label = stringResource(category.labelRes),
                    value = categoryValue(panel, category).takeIf { it.isNotBlank() },
                    isFocused = isCurrent && !panel.inOptions && !panel.isClearAllFocused,
                    labelMaxLines = 1,
                    onClick = { onCategorySelect(category) }
                )
            }
        }
        if (panel.showsClearAll) {
            Spacer(modifier = Modifier.height(Dimens.spacingMd))
            OptionItem(
                label = stringResource(R.string.library_filter_clear_all),
                icon = Icons.Default.FilterAltOff,
                isFocused = panel.isClearAllFocused,
                labelMaxLines = 1,
                onClick = onClearAll
            )
        }
    }
}

@Composable
private fun categoryValue(panel: FilterPanelState, category: FilterCategory): String {
    val filters = panel.activeFilters
    val entry = filters.entries.firstOrNull { it.category == category }
    return when {
        entry != null -> entry.valueText()
        category == FilterCategory.SORT -> stringResource(filters.sort.option.labelRes)
        category == FilterCategory.SOURCE -> stringResource(filters.source.labelRes)
        category == FilterCategory.SEARCH -> ""
        else -> stringResource(R.string.library_filter_value_any)
    }
}

@Composable
private fun FilterOptionColumn(
    panel: FilterPanelState,
    searchFieldFocus: FocusRequester,
    onOptionSelect: (Int) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchFieldFocused: () -> Unit,
    onSearchFieldTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val category = panel.currentFilterCategory
    val isSearch = category == FilterCategory.SEARCH
    val options = panel.currentCategoryOptions(context)
    val leadingStops = panel.filterLeadingStops
    val listState = rememberLazyListState()
    FocusedScroll(
        listState = listState,
        focusedIndex = if (panel.inOptions) (panel.optionIndex - leadingStops).coerceAtLeast(0) else -1
    )
    Column(modifier = modifier) {
        GroupHeader(
            title = stringResource(
                when {
                    isSearch -> R.string.library_filter_search_header
                    panel.isCurrentCategoryMultiSelect -> R.string.library_filter_pick_any
                    else -> R.string.library_filter_pick_one
                }
            ),
            modifier = Modifier.padding(vertical = Dimens.spacingXs)
        )
        if (isSearch) {
            ControllerKeyboardTapTarget(onTap = onSearchFieldTap, modifier = Modifier.fillMaxWidth()) {
                ArgosyTextField(
                    value = panel.activeFilters.searchQuery,
                    onValueChange = onSearchQueryChange,
                    focused = panel.inOptions && panel.isFilterSearchFieldFocused,
                    placeholder = stringResource(R.string.library_filter_search_placeholder),
                    leadingIcon = Icons.Default.Search,
                    focusRequester = searchFieldFocus,
                    onFocusChanged = { if (it.isFocused) onSearchFieldFocused() }
                )
            }
            if (options.isNotEmpty()) {
                GroupHeader(
                    title = stringResource(R.string.library_filter_recent_searches),
                    modifier = Modifier.padding(top = Dimens.spacingMd, bottom = Dimens.spacingXs)
                )
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .scrollEdgeFade(listState)
        ) {
            itemsIndexed(options, key = { index, option -> "$index:$option" }) { index, option ->
                val stopIndex = index + leadingStops
                val isSelected = panel.isOptionSelected(index)
                OptionItem(
                    label = option,
                    subtext = sortDirectionLabel(panel, index).takeIf { category == FilterCategory.SORT && isSelected },
                    icon = Icons.Default.History.takeIf { isSearch },
                    isFocused = panel.inOptions && stopIndex == panel.optionIndex,
                    isSelected = isSelected,
                    labelMaxLines = 1,
                    onClick = { onOptionSelect(stopIndex) }
                )
            }
        }
    }
}

@Composable
private fun sortDirectionLabel(panel: FilterPanelState, index: Int): String? {
    if (SortOption.entries.getOrNull(index) != panel.activeFilters.sort.option) return null
    return stringResource(
        if (panel.activeFilters.sort.descending) {
            R.string.library_filter_sort_descending
        } else {
            R.string.library_filter_sort_ascending
        }
    )
}

private fun FilterPanelState.isOptionSelected(index: Int): Boolean = when {
    currentFilterCategory == FilterCategory.SEARCH -> false
    isCurrentCategoryMultiSelect -> index in selectedIndicesInCurrentCategory
    currentFilterCategory == FilterCategory.SORT -> index == selectedSortIndex
    currentFilterCategory == FilterCategory.PLAYERS -> index == selectedPlayersIndex
    else -> index == selectedSourceIndex
}
