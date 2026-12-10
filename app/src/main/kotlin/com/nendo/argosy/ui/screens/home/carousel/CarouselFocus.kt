package com.nendo.argosy.ui.screens.home.carousel

import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.ui.input.InputDispatcher

/**
 * The carousel's two focus rows, top to bottom.
 */
enum class CarouselFocusRow { SECTIONS, COVERS }

/**
 * Where a vertical press on the carousel lands. [DOCK] is the app dock under the covers, drawn only
 * on a dual-screen control screen; [NONE] is an edge with nothing past it.
 */
enum class CarouselRowTarget { SECTIONS, COVERS, DOCK, NONE }

private val ROW_ORDER = listOf(CarouselRowTarget.SECTIONS, CarouselRowTarget.COVERS, CarouselRowTarget.DOCK)

/**
 * The row [delta] steps from [from], over the section list, the covers and the dock when
 * [dockDrawn]. Past either end it wraps as [wrapMode] allows for the press being dispatched.
 */
fun carouselRowStep(
    from: CarouselRowTarget,
    delta: Int,
    dockDrawn: Boolean,
    wrapMode: MenuWrapMode
): CarouselRowTarget {
    val rows = if (dockDrawn) ROW_ORDER else ROW_ORDER - CarouselRowTarget.DOCK
    val current = rows.indexOf(from)
    if (current < 0 || delta == 0) return CarouselRowTarget.NONE
    val next = InputDispatcher.computeWrappedIndex(current, delta, rows.lastIndex, wrapMode)
    return if (next == current) CarouselRowTarget.NONE else rows[next]
}

fun CarouselFocusRow.asTarget(): CarouselRowTarget = when (this) {
    CarouselFocusRow.SECTIONS -> CarouselRowTarget.SECTIONS
    CarouselFocusRow.COVERS -> CarouselRowTarget.COVERS
}
