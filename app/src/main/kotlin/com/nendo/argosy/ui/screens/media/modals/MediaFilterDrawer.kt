package com.nendo.argosy.ui.screens.media.modals

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.filter.FilterDrawer
import com.nendo.argosy.ui.components.filter.FilterDrawerActions
import com.nendo.argosy.ui.components.filter.FilterDrawerCategory
import com.nendo.argosy.ui.components.filter.FilterDrawerOption
import com.nendo.argosy.ui.components.filter.FilterDrawerUi
import com.nendo.argosy.ui.components.filter.FilterOptionList
import com.nendo.argosy.ui.components.filter.FilterPickHeader
import com.nendo.argosy.ui.screens.media.MEDIA_SORTS
import com.nendo.argosy.ui.screens.media.MediaFilterCategory
import com.nendo.argosy.ui.screens.media.MediaFilterPanel
import com.nendo.argosy.ui.screens.media.delegates.MediaFilterDelegate

private const val SUMMARY_SEPARATOR = " · "

@Composable
fun MediaFilterDrawer(filter: MediaFilterDelegate) {
    val state by filter.state.collectAsState()
    val panel = state.panel
    val values = panel.categories.map { mediaFilterValue(panel, it) }
    FilterDrawer(
        visible = state.isOpen,
        ui = FilterDrawerUi(
            summary = panel.categories.indices
                .filter { panel.filters.isActive(panel.categories[it]) }
                .joinToString(SUMMARY_SEPARATOR) { values[it] }
                .takeIf { it.isNotEmpty() },
            categories = panel.categories.mapIndexed { index, category ->
                FilterDrawerCategory(label = stringResource(category.labelRes), value = values[index])
            },
            currentIndex = panel.categories.indexOf(panel.category),
            inOptions = panel.inOptions,
            showsClearAll = panel.showsClearAll,
            isClearAllFocused = panel.isClearAllFocused,
            canReset = panel.filters.isActive(panel.category)
        ),
        actions = FilterDrawerActions(
            onDismiss = filter::close,
            onCategorySelect = { index -> panel.categories.getOrNull(index)?.let(filter::selectCategory) },
            onReset = filter::resetCategory,
            onClearAll = filter::clearAll
        )
    ) { modifier ->
        FilterOptionList(
            options = mediaFilterOptions(panel),
            focusedIndex = if (panel.inOptions) panel.optionIndex else -1,
            onSelect = filter::selectOption,
            modifier = modifier
        ) {
            FilterPickHeader(isMultiSelect = panel.isMultiSelect)
        }
    }
}

@Composable
private fun mediaFilterValue(panel: MediaFilterPanel, category: MediaFilterCategory): String = when (category) {
    MediaFilterCategory.SORT -> stringResource(panel.filters.sort.option.labelRes)
    MediaFilterCategory.SHOW -> stringResource(panel.filters.show.labelRes)
    MediaFilterCategory.GENRE -> {
        val genres = panel.filters.genres
        when (genres.size) {
            0 -> stringResource(R.string.library_filter_value_any)
            1 -> genres.first()
            else -> stringResource(R.string.library_filter_value_more, genres.first(), genres.size - 1)
        }
    }
}

@Composable
private fun mediaFilterOptions(panel: MediaFilterPanel): List<FilterDrawerOption> = when (panel.category) {
    MediaFilterCategory.SORT -> MEDIA_SORTS.mapIndexed { index, option ->
        val isSelected = panel.isSelected(index)
        FilterDrawerOption(
            label = stringResource(option.labelRes),
            isSelected = isSelected,
            subtext = stringResource(
                if (panel.filters.sort.descending) {
                    R.string.library_filter_sort_descending
                } else {
                    R.string.library_filter_sort_ascending
                }
            ).takeIf { isSelected }
        )
    }
    MediaFilterCategory.SHOW -> panel.shows.mapIndexed { index, show ->
        FilterDrawerOption(label = stringResource(show.labelRes), isSelected = panel.isSelected(index))
    }
    MediaFilterCategory.GENRE -> panel.genres.mapIndexed { index, genre ->
        FilterDrawerOption(label = genre, isSelected = panel.isSelected(index))
    }
}
