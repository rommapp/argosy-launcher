package com.nendo.argosy.ui.screens.audiobooks.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.filter.FilterDrawer
import com.nendo.argosy.ui.components.filter.FilterDrawerActions
import com.nendo.argosy.ui.components.filter.FilterDrawerCategory
import com.nendo.argosy.ui.components.filter.FilterDrawerOption
import com.nendo.argosy.ui.components.filter.FilterDrawerUi
import com.nendo.argosy.ui.components.filter.FilterOptionList
import com.nendo.argosy.ui.components.filter.FilterPickHeader
import com.nendo.argosy.ui.screens.audiobooks.BookFilterCategory
import com.nendo.argosy.ui.screens.audiobooks.BookFilterDelegate
import com.nendo.argosy.ui.screens.audiobooks.BookFilterPanel
import com.nendo.argosy.ui.screens.audiobooks.BookFilters
import com.nendo.argosy.ui.screens.audiobooks.BookShow
import com.nendo.argosy.ui.screens.audiobooks.BookSort

@Composable
fun BookFilterDrawer(filter: BookFilterDelegate) {
    val state by filter.state.collectAsState()
    val panel = state.panel
    val context = LocalContext.current
    val separator = context.getString(R.string.gamesview_fact_separator)
    val categories = remember(panel.genres, panel.servers) { panel.categories }
    val categoryRows = remember(categories, panel.filters, context) {
        categories.map { FilterDrawerCategory(context.getString(it.labelRes), bookFilterValue(context, panel.filters, it)) }
    }
    val summary = remember(categories, panel.filters, context) {
        bookFilterValues(context, panel.filters).joinToString(separator).takeIf { it.isNotEmpty() }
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
            options = remember(panel.category, panel.filters, panel.genres, panel.servers, context) {
                bookFilterOptions(context, panel)
            },
            focusedIndex = if (panel.inOptions) panel.optionIndex else -1,
            onSelect = filter::selectOption,
            modifier = modifier
        ) {
            FilterPickHeader(isMultiSelect = panel.isMultiSelect)
        }
    }
}

internal fun bookFilterValues(context: Context, filters: BookFilters): List<String> =
    BookFilterCategory.entries.filter(filters::isActive).map { bookFilterValue(context, filters, it) }

private fun bookFilterValue(context: Context, filters: BookFilters, category: BookFilterCategory): String =
    when (category) {
        BookFilterCategory.SORT -> context.getString(filters.sort.labelRes)
        BookFilterCategory.SHOW -> context.getString(filters.show.labelRes)
        BookFilterCategory.GENRE -> pickedValue(context, filters.genres.toList())
        BookFilterCategory.SERVER -> pickedValue(context, filters.servers.map { it.name })
    }

private fun pickedValue(context: Context, picked: List<String>): String = when (picked.size) {
    0 -> context.getString(R.string.library_filter_value_any)
    1 -> picked.first()
    else -> context.getString(R.string.library_filter_value_more, picked.first(), picked.size - 1)
}

private fun bookFilterOptions(context: Context, panel: BookFilterPanel): List<FilterDrawerOption> = when (panel.category) {
    BookFilterCategory.SORT -> BookSort.entries.mapIndexed { index, sort ->
        val isSelected = panel.isSelected(index)
        val direction = if (panel.filters.descending) R.string.library_filter_sort_descending else R.string.library_filter_sort_ascending
        FilterDrawerOption(context.getString(sort.labelRes), isSelected, context.getString(direction).takeIf { isSelected })
    }
    BookFilterCategory.SHOW -> BookShow.entries.mapIndexed { index, show ->
        FilterDrawerOption(context.getString(show.labelRes), panel.isSelected(index))
    }
    BookFilterCategory.GENRE -> panel.genres.mapIndexed { index, genre -> FilterDrawerOption(genre, panel.isSelected(index)) }
    BookFilterCategory.SERVER ->
        panel.servers.mapIndexed { index, server -> FilterDrawerOption(server.name, panel.isSelected(index)) }
}
