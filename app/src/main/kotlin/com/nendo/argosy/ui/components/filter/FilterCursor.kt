package com.nendo.argosy.ui.components.filter

internal const val FILTER_OPTION_PAGE = 5

enum class FilterPanelPress { UP, DOWN, LEFT, RIGHT, CONFIRM, BACK, PAGE_UP, PAGE_DOWN }

sealed interface FilterPanelOutcome<out S> {
    data class Moved<S>(val panel: S) : FilterPanelOutcome<S>
    data object Confirm : FilterPanelOutcome<Nothing>
    data object ClearAll : FilterPanelOutcome<Nothing>
    data object Close : FilterPanelOutcome<Nothing>
}

/**
 * The cursor of a two-column filter drawer: categories on the left, the focused category's options
 * on the right, and a Clear All row under the categories. [S] is the implementing state.
 */
interface FilterCursor<S : FilterCursor<S>> {
    val self: S
    val inOptions: Boolean
    val isClearAllFocused: Boolean
    val currentStopCount: Int

    fun movedOption(delta: Int): S
    fun movedCategory(delta: Int): S
    fun withFocus(inOptions: Boolean, onClearAll: Boolean = false): S

    /**
     * What [press] does to the two-column panel: Up and Down move in the column that holds
     * focus, Right or Confirm enters the options, Left or Back returns to the categories and
     * then closes. Down from the last category reaches Clear All while any filter is on.
     */
    fun pressed(press: FilterPanelPress): FilterPanelOutcome<S> = when {
        inOptions -> when (press) {
            FilterPanelPress.UP -> FilterPanelOutcome.Moved(movedOption(-1))
            FilterPanelPress.DOWN -> FilterPanelOutcome.Moved(movedOption(1))
            FilterPanelPress.PAGE_UP -> FilterPanelOutcome.Moved(movedOption(-FILTER_OPTION_PAGE))
            FilterPanelPress.PAGE_DOWN -> FilterPanelOutcome.Moved(movedOption(FILTER_OPTION_PAGE))
            FilterPanelPress.CONFIRM -> FilterPanelOutcome.Confirm
            FilterPanelPress.LEFT, FilterPanelPress.BACK -> FilterPanelOutcome.Moved(withFocus(inOptions = false))
            FilterPanelPress.RIGHT -> FilterPanelOutcome.Moved(self)
        }
        isClearAllFocused -> when (press) {
            FilterPanelPress.UP -> FilterPanelOutcome.Moved(withFocus(inOptions = false))
            FilterPanelPress.CONFIRM -> FilterPanelOutcome.ClearAll
            FilterPanelPress.LEFT, FilterPanelPress.BACK -> FilterPanelOutcome.Close
            FilterPanelPress.DOWN,
            FilterPanelPress.RIGHT,
            FilterPanelPress.PAGE_UP,
            FilterPanelPress.PAGE_DOWN -> FilterPanelOutcome.Moved(self)
        }
        else -> when (press) {
            FilterPanelPress.UP -> FilterPanelOutcome.Moved(movedCategory(-1))
            FilterPanelPress.DOWN -> FilterPanelOutcome.Moved(movedCategory(1))
            FilterPanelPress.RIGHT, FilterPanelPress.CONFIRM ->
                FilterPanelOutcome.Moved(if (currentStopCount > 0) withFocus(inOptions = true) else self)
            FilterPanelPress.LEFT, FilterPanelPress.BACK -> FilterPanelOutcome.Close
            FilterPanelPress.PAGE_UP, FilterPanelPress.PAGE_DOWN -> FilterPanelOutcome.Moved(self)
        }
    }
}
