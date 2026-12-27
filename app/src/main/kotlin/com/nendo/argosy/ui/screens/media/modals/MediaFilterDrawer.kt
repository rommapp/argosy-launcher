package com.nendo.argosy.ui.screens.media.modals

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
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
import com.nendo.argosy.ui.screens.media.MediaFilters
import com.nendo.argosy.ui.screens.media.delegates.MediaFilterDelegate

private const val SUMMARY_SEPARATOR = " · "

@Composable
fun MediaFilterDrawer(filter: MediaFilterDelegate) {
    val state by filter.state.collectAsState()
    val panel = state.panel
    val context = LocalContext.current
    val categories = remember(panel.genres) { panel.categories }
    val categoryRows = remember(categories, panel.filters, context) {
        categories.map { category ->
            FilterDrawerCategory(
                label = context.getString(category.labelRes),
                value = mediaFilterValue(context, panel.filters, category)
            )
        }
    }
    val summary = remember(categories, panel.filters, context) {
        categories.filter(panel.filters::isActive)
            .joinToString(SUMMARY_SEPARATOR) { mediaFilterValue(context, panel.filters, it) }
            .takeIf { it.isNotEmpty() }
    }
    FilterDrawer(
        visible = state.isOpen,
        ui = FilterDrawerUi(
            summary = summary,
            categories = categoryRows,
            currentIndex = categories.indexOf(panel.category),
            inOptions = panel.inOptions,
            showsClearAll = panel.showsClearAll,
            isClearAllFocused = panel.isClearAllFocused,
            canReset = panel.filters.isActive(panel.category)
        ),
        actions = FilterDrawerActions(
            onDismiss = filter::close,
            onCategorySelect = { index -> categories.getOrNull(index)?.let(filter::selectCategory) },
            onReset = filter::resetCategory,
            onClearAll = filter::clearAll
        )
    ) { modifier ->
        FilterOptionList(
            options = remember(panel.category, panel.filters, panel.genres, panel.isSeriesLibrary, context) {
                mediaFilterOptions(context, panel)
            },
            focusedIndex = if (panel.inOptions) panel.optionIndex else -1,
            onSelect = filter::selectOption,
            modifier = modifier
        ) {
            FilterPickHeader(isMultiSelect = panel.isMultiSelect)
        }
    }
}

internal fun mediaFilterValue(context: Context, filters: MediaFilters, category: MediaFilterCategory): String =
    when (category) {
        MediaFilterCategory.SORT -> context.getString(filters.sort.option.labelRes)
        MediaFilterCategory.SHOW -> context.getString(filters.show.labelRes)
        MediaFilterCategory.GENRE -> {
            val genres = filters.genres
            when (genres.size) {
                0 -> context.getString(R.string.library_filter_value_any)
                1 -> genres.first()
                else -> context.getString(R.string.library_filter_value_more, genres.first(), genres.size - 1)
            }
        }
    }

private fun mediaFilterOptions(context: Context, panel: MediaFilterPanel): List<FilterDrawerOption> = when (panel.category) {
    MediaFilterCategory.SORT -> MEDIA_SORTS.mapIndexed { index, option ->
        val isSelected = panel.isSelected(index)
        FilterDrawerOption(
            label = context.getString(option.labelRes),
            isSelected = isSelected,
            subtext = context.getString(
                if (panel.filters.sort.descending) {
                    R.string.library_filter_sort_descending
                } else {
                    R.string.library_filter_sort_ascending
                }
            ).takeIf { isSelected }
        )
    }
    MediaFilterCategory.SHOW -> panel.shows.mapIndexed { index, show ->
        FilterDrawerOption(label = context.getString(show.labelRes), isSelected = panel.isSelected(index))
    }
    MediaFilterCategory.GENRE -> panel.genres.mapIndexed { index, genre ->
        FilterDrawerOption(label = genre, isSelected = panel.isSelected(index))
    }
}
