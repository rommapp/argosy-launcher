package com.nendo.argosy.ui.screens.gamedetail.components

private const val DESCRIPTION_PAGE_FRACTION = 0.75f

internal fun descriptionScrollTarget(scroll: Int, viewport: Int, top: Int, height: Int, direction: Int): Int? {
    if (viewport <= 0 || height <= 0) return null
    val step = (viewport * DESCRIPTION_PAGE_FRACTION).toInt()
    return if (direction > 0) {
        val endInView = top + height - viewport
        if (scroll >= endInView) null else minOf(scroll + step, endInView)
    } else {
        if (scroll <= top) null else maxOf(scroll - step, top)
    }
}
