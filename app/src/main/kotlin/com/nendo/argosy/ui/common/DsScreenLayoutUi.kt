package com.nendo.argosy.ui.common

import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.DsScreenLayout

@get:androidx.annotation.StringRes
val DsScreenLayout.labelRes: Int
    get() = when (this) {
        DsScreenLayout.TOP_BOTTOM -> R.string.settings_ds_screen_layout_top_bottom
        DsScreenLayout.BOTTOM_TOP -> R.string.settings_ds_screen_layout_bottom_top
        DsScreenLayout.SIDE_BY_SIDE -> R.string.settings_ds_screen_layout_side_by_side
        DsScreenLayout.SIDE_BY_SIDE_SWAPPED -> R.string.settings_ds_screen_layout_side_by_side_swapped
        DsScreenLayout.TOP_ONLY -> R.string.settings_ds_screen_layout_top_only
        DsScreenLayout.BOTTOM_ONLY -> R.string.settings_ds_screen_layout_bottom_only
        DsScreenLayout.HYBRID_TOP -> R.string.settings_ds_screen_layout_hybrid_top
        DsScreenLayout.HYBRID_BOTTOM -> R.string.settings_ds_screen_layout_hybrid_bottom
    }
