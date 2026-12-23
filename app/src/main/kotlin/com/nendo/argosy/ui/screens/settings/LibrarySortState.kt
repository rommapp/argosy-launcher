package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.data.model.SortOption

internal val DisplayState.librarySortOption: SortOption
    get() = SortOption.entries.firstOrNull { it.name == libraryDefaultSort } ?: SortOption.TITLE

internal val DisplayState.librarySortDescending: Boolean
    get() = libraryDefaultSortDescending ?: librarySortOption.defaultDescending
