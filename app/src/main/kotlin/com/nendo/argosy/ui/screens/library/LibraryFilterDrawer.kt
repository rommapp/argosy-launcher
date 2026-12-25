package com.nendo.argosy.ui.screens.library

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.filter.FilterDrawer
import com.nendo.argosy.ui.components.filter.FilterDrawerActions
import com.nendo.argosy.ui.components.filter.FilterDrawerCategory
import com.nendo.argosy.ui.components.filter.FilterDrawerOption
import com.nendo.argosy.ui.components.filter.FilterDrawerUi
import com.nendo.argosy.ui.components.filter.FilterOptionList
import com.nendo.argosy.ui.components.filter.FilterPickHeader
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardTapTarget
import com.nendo.argosy.ui.primitives.ArgosyTextField
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.theme.Dimens

/**
 * The filter drawer over a list of games. Visuals only; the host routes input through
 * [FilterPanelState.pressed].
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
    val context = LocalContext.current
    val categories = remember(panel.filterOptions) { panel.availableCategories }
    val categoryRows = remember(categories, panel.activeFilters, context) {
        categories.map { category ->
            FilterDrawerCategory(
                label = context.getString(category.labelRes),
                value = categoryValue(context, panel.activeFilters, category).takeIf { it.isNotBlank() }
            )
        }
    }
    FilterDrawer(
        visible = visible,
        ui = FilterDrawerUi(
            summary = remember(panel.activeFilters, context) {
                panel.activeFilters.takeIf { it.activeCount > 0 }?.summary(context)
            },
            categories = categoryRows,
            currentIndex = categories.indexOf(panel.currentFilterCategory),
            inOptions = panel.inOptions,
            showsClearAll = panel.showsClearAll,
            isClearAllFocused = panel.isClearAllFocused,
            canReset = panel.activeFilters.isActive(panel.currentFilterCategory)
        ),
        actions = FilterDrawerActions(
            onDismiss = onDismiss,
            onCategorySelect = { index -> categories.getOrNull(index)?.let(onCategorySelect) },
            onReset = onReset,
            onClearAll = onClearAll
        )
    ) { modifier ->
        val isSearch = panel.currentFilterCategory == FilterCategory.SEARCH
        val options = remember(
            panel.currentFilterCategory,
            panel.activeFilters,
            panel.filterOptions,
            panel.recentSearches,
            panel.hiddenGameCount,
            context
        ) { drawerOptions(context, panel) }
        val leadingStops = panel.filterLeadingStops
        FilterOptionList(
            options = options,
            focusedIndex = if (panel.inOptions) panel.optionIndex - leadingStops else -1,
            onSelect = { index -> onOptionSelect(index + leadingStops) },
            modifier = modifier
        ) {
            if (isSearch) {
                FilterSearchField(
                    panel = panel,
                    showsRecents = options.isNotEmpty(),
                    fieldFocus = searchFieldFocus,
                    onQueryChange = onSearchQueryChange,
                    onFocused = onSearchFieldFocused,
                    onTap = onSearchFieldTap
                )
            } else {
                FilterPickHeader(isMultiSelect = panel.isCurrentCategoryMultiSelect)
            }
        }
    }
}

@Composable
private fun FilterSearchField(
    panel: FilterPanelState,
    showsRecents: Boolean,
    fieldFocus: FocusRequester,
    onQueryChange: (String) -> Unit,
    onFocused: () -> Unit,
    onTap: () -> Unit
) {
    GroupHeader(
        title = stringResource(R.string.library_filter_search_header),
        modifier = Modifier.padding(vertical = Dimens.spacingXs)
    )
    ControllerKeyboardTapTarget(onTap = onTap, modifier = Modifier.fillMaxWidth()) {
        ArgosyTextField(
            value = panel.activeFilters.searchQuery,
            onValueChange = onQueryChange,
            focused = panel.inOptions && panel.isFilterSearchFieldFocused,
            placeholder = stringResource(R.string.library_filter_search_placeholder),
            leadingIcon = Icons.Default.Search,
            focusRequester = fieldFocus,
            onFocusChanged = { if (it.isFocused) onFocused() }
        )
    }
    if (showsRecents) {
        GroupHeader(
            title = stringResource(R.string.library_filter_recent_searches),
            modifier = Modifier.padding(top = Dimens.spacingMd, bottom = Dimens.spacingXs)
        )
    }
}

private fun categoryValue(context: Context, filters: ActiveFilters, category: FilterCategory): String {
    val entry = filters.entries.firstOrNull { it.category == category }
    return when {
        entry != null -> entry.valueText(context)
        category == FilterCategory.SORT -> context.getString(filters.sort.option.labelRes)
        category == FilterCategory.SOURCE -> context.getString(filters.source.labelRes)
        category == FilterCategory.SEARCH -> ""
        else -> context.getString(R.string.library_filter_value_any)
    }
}

private fun drawerOptions(context: Context, panel: FilterPanelState): List<FilterDrawerOption> {
    val category = panel.currentFilterCategory
    return panel.currentCategoryOptions(context).mapIndexed { index, option ->
        val isSelected = panel.isOptionSelected(index)
        FilterDrawerOption(
            label = option,
            isSelected = isSelected,
            subtext = if (category == FilterCategory.SORT && isSelected) sortDirectionLabel(context, panel, index) else null,
            icon = Icons.Default.History.takeIf { category == FilterCategory.SEARCH }
        )
    }
}

private fun sortDirectionLabel(context: Context, panel: FilterPanelState, index: Int): String? {
    if (SortOption.entries.getOrNull(index) != panel.activeFilters.sort.option) return null
    return context.getString(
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
