package com.nendo.argosy.ui.screens.settings.search

import androidx.annotation.StringRes
import com.nendo.argosy.ui.input.ButtonGlyphs

/**
 * A settings row the settings search can find. A section registered as searchable derives row
 * focusability from this type, so a focusable row cannot exist without the label its screen
 * renders and the search index matches.
 */
interface SearchableSetting {
    @get:StringRes
    val labelRes: Int

    @get:StringRes
    val keywordsRes: Int?
        get() = null

    /**
     * Names of the options inside the row's list. Searching for one finds the row.
     */
    val optionNamesRes: List<Int>
        get() = emptyList()

    /**
     * The label the row shows under [glyphs]. Differs from [labelRes] only on a row named after a
     * controller button.
     */
    @StringRes
    fun shownLabelRes(glyphs: ButtonGlyphs): Int = labelRes
}
