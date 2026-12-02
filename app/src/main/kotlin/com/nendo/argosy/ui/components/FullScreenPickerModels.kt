package com.nendo.argosy.ui.components

import androidx.annotation.StringRes

/**
 * Which full-screen picker is on screen over the custom grid.
 */
enum class GridPickerKind { TILE, PAGE, FOLDER, FILTER }

data class PickerTab(val key: String, @StringRes val labelRes: Int)

/**
 * One row of the full-screen picker, named by [title] or, when that is blank, [titleRes].
 * [checked] is null on a single-choice row, where [isCurrent] marks the choice already in effect. A
 * header row is never focused.
 */
data class PickerRow(
    val key: String,
    val title: String = "",
    @StringRes val titleRes: Int? = null,
    val subtitle: String? = null,
    @StringRes val subtitleRes: Int? = null,
    val imagePath: String? = null,
    val posterUrl: String? = null,
    val packageName: String? = null,
    val checked: Boolean? = null,
    val isHeader: Boolean = false,
    val needsDownload: Boolean = false,
    val isCurrent: Boolean = false
)

data class PickerSearch(
    val query: String,
    val focused: Boolean,
    val keyboardOpen: Boolean,
    @StringRes val placeholderRes: Int? = null
)

/**
 * Everything the full-screen picker draws, independent of which list it is showing. [tabsFocused]
 * puts the cursor on the tab row; [search] is null for a list with no search. [previewPath] is a
 * picture of the focused row shown beside the list.
 */
data class FullScreenPickerUi(
    val kind: GridPickerKind,
    @StringRes val titleRes: Int? = null,
    val title: String = "",
    @StringRes val subtitleRes: Int? = null,
    val tabs: List<PickerTab> = emptyList(),
    val tabIndex: Int = 0,
    val tabsFocused: Boolean = false,
    val rows: List<PickerRow> = emptyList(),
    val focusIndex: Int = 0,
    val search: PickerSearch? = null,
    val isLoading: Boolean = false,
    @StringRes val emptyRes: Int,
    val previewPath: String? = null,
    val jumpsByLetter: Boolean = false
) {
    val showsTabs: Boolean
        get() = tabs.size > 1

    val listFocused: Boolean
        get() = !tabsFocused && search?.focused != true
}
