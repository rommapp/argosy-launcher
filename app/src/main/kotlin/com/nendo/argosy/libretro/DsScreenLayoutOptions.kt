package com.nendo.argosy.libretro

import android.content.res.Configuration
import com.nendo.argosy.data.preferences.DsScreenLayout
import com.nendo.argosy.data.preferences.DsScreenOrientation

object DsScreenLayoutOptions {
    const val MELONDS_DS_CORE_ID = "melondsds"
    const val MELONDS_CORE_ID = "melonds"

    const val MELONDS_DS_LAYOUT_COUNT_KEY = "melonds_number_of_screen_layouts"
    const val MELONDS_DS_FIRST_LAYOUT_KEY = "melonds_screen_layout1"
    const val MELONDS_LAYOUT_KEY = "melonds_screen_layout"

    private const val MELONDS_DS_SINGLE_LAYOUT = "1"
    private const val MELONDS_DS_LAYOUT_SLOTS = 8
    private const val MELONDS_DS_LAYOUT_KEY_PREFIX = "melonds_screen_layout"

    fun appliesTo(coreId: String?): Boolean = coreId == MELONDS_DS_CORE_ID || coreId == MELONDS_CORE_ID

    fun orientationOf(configurationOrientation: Int): DsScreenOrientation =
        if (configurationOrientation == Configuration.ORIENTATION_PORTRAIT) {
            DsScreenOrientation.UPRIGHT
        } else {
            DsScreenOrientation.SIDEWAYS
        }

    fun variablesFor(coreId: String?, layout: DsScreenLayout): Map<String, String> = when (coreId) {
        MELONDS_DS_CORE_ID -> mapOf(
            MELONDS_DS_LAYOUT_COUNT_KEY to MELONDS_DS_SINGLE_LAYOUT,
            MELONDS_DS_FIRST_LAYOUT_KEY to melondsDsValue(layout)
        )
        MELONDS_CORE_ID -> mapOf(MELONDS_LAYOUT_KEY to melondsValue(layout))
        else -> emptyMap()
    }

    fun hiddenKeys(coreId: String?): Set<String> = when (coreId) {
        MELONDS_DS_CORE_ID -> buildSet {
            add(MELONDS_DS_LAYOUT_COUNT_KEY)
            (1..MELONDS_DS_LAYOUT_SLOTS).forEach { add("$MELONDS_DS_LAYOUT_KEY_PREFIX$it") }
        }
        MELONDS_CORE_ID -> setOf(MELONDS_LAYOUT_KEY)
        else -> emptySet()
    }

    private fun melondsDsValue(layout: DsScreenLayout): String = when (layout) {
        DsScreenLayout.TOP_BOTTOM -> "top-bottom"
        DsScreenLayout.BOTTOM_TOP -> "bottom-top"
        DsScreenLayout.SIDE_BY_SIDE -> "left-right"
        DsScreenLayout.SIDE_BY_SIDE_SWAPPED -> "right-left"
        DsScreenLayout.TOP_ONLY -> "top"
        DsScreenLayout.BOTTOM_ONLY -> "bottom"
        DsScreenLayout.HYBRID_TOP -> "hybrid-top"
        DsScreenLayout.HYBRID_BOTTOM -> "hybrid-bottom"
    }

    private fun melondsValue(layout: DsScreenLayout): String = when (layout) {
        DsScreenLayout.TOP_BOTTOM -> "Top/Bottom"
        DsScreenLayout.BOTTOM_TOP -> "Bottom/Top"
        DsScreenLayout.SIDE_BY_SIDE -> "Left/Right"
        DsScreenLayout.SIDE_BY_SIDE_SWAPPED -> "Right/Left"
        DsScreenLayout.TOP_ONLY -> "Top Only"
        DsScreenLayout.BOTTOM_ONLY -> "Bottom Only"
        DsScreenLayout.HYBRID_TOP -> "Hybrid Top"
        DsScreenLayout.HYBRID_BOTTOM -> "Hybrid Bottom"
    }
}
