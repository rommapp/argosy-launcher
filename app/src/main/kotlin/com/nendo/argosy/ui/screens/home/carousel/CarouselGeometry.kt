package com.nendo.argosy.ui.screens.home.carousel

import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private val Tokens = ComponentDefaults.HomeCarousel

/**
 * Whether a Home surface [width] by [height] units gives the focused game's title its room ahead of
 * every other detail. No screen that offers every UI scale does at Default.
 */
fun homeTitleComesFirst(width: Float, height: Float): Boolean =
    minOf(width, height) < ComponentDefaults.HomeLayout.titleFirstMaxSideDp

/**
 * Where the carousel's parts sit on a surface, in canvas units from its top left. Heights are the
 * same at 16:9 and 4:3; only widths follow the surface. [dataWidth] is zero when the data column
 * is not drawn, and [nameLineBottom] is zero when the single-line name is not.
 */
data class CarouselGeometry(
    val edge: Float,
    val sectionTop: Float,
    val sectionHeight: Float,
    val sectionWidth: Float,
    val coverFloor: Float,
    val focusedCoverHeight: Float,
    val restingCoverHeight: Float,
    val coverGap: Float,
    val dataLeft: Float,
    val dataTop: Float,
    val dataWidth: Float,
    val nameLineBottom: Float
) {
    val showsData: Boolean get() = dataWidth > 0f

    val coverRowTop: Float get() = coverFloor - focusedCoverHeight

    /**
     * The resting height as a share of the focused one, which is the scale a resting cover draws at.
     */
    val restingScale: Float
        get() = if (focusedCoverHeight > 0f) restingCoverHeight / focusedCoverHeight else 1f
}

/**
 * The carousel on a surface [width] by [height] units with [bottomInset] units kept clear at its
 * foot and [overlayInset] units covered by a bar that rises over it. [showsData] false is the
 * dual-screen control screen, with taller covers over a one-line name. Where [homeTitleComesFirst],
 * the data column reaches the focused cover and the covers under it shrink.
 */
fun carouselGeometry(
    width: Float,
    height: Float,
    bottomInset: Float,
    showsData: Boolean,
    coverAspect: Float,
    overlayInset: Float = 0f
): CarouselGeometry {
    val titleFirst = showsData && homeTitleComesFirst(width, height)
    val edge = Tokens.edgeDp.toFloat()
    val sectionTop = Tokens.sectionTopDp.toFloat()
    val sectionHeight = Tokens.sectionHeightDp.toFloat()
    val usable = (height - bottomInset).coerceAtLeast(0f)
    val restingMargin = if (showsData) Tokens.coverFloorDp.toFloat() else height * Tokens.controlFloorRatio
    val overlayMargin = if (overlayInset > 0f) overlayInset + Tokens.coverNavBarClearDp else 0f
    val floorMargin = maxOf(restingMargin, overlayMargin)
    val floor = (usable - floorMargin).coerceAtLeast(0f)
    val headerBottom = sectionTop + sectionHeight + Tokens.coverHeaderClearDp
    val room = (floor - headerBottom).coerceAtLeast(0f)
    val wanted = if (showsData) {
        Tokens.coverFocusedHeightDp.toFloat()
    } else {
        height * Tokens.controlCoverHeightRatio
    }
    val widest = if (titleFirst) width * Tokens.titleFirstCoverMaxWidthRatio / coverAspect else wanted
    val focused = minOf(wanted, room, widest)
    val restingHeight = if (titleFirst) Tokens.titleFirstRestingHeightDp else Tokens.coverRestingHeightDp
    val resting = focused * restingHeight / Tokens.coverFocusedHeightDp
    val dataWidth = when {
        !showsData -> 0f
        titleFirst -> (width - edge * 2 - focused * coverAspect - Tokens.titleFirstDataGapDp)
            .coerceIn(0f, Tokens.titleFirstDataMaxWidthDp.toFloat())
        else -> (width * Tokens.dataWidthRatio - edge).coerceAtLeast(0f)
    }
    return CarouselGeometry(
        edge = edge,
        sectionTop = sectionTop,
        sectionHeight = sectionHeight,
        sectionWidth = (width * Tokens.sectionWidthRatio).coerceAtMost((width - edge).coerceAtLeast(0f)),
        coverFloor = floor,
        focusedCoverHeight = focused,
        restingCoverHeight = resting,
        coverGap = Tokens.coverGapDp.toFloat(),
        dataLeft = (width - edge - dataWidth).coerceAtLeast(0f),
        dataTop = if (titleFirst) headerBottom else Tokens.dataTopDp.toFloat(),
        dataWidth = dataWidth,
        nameLineBottom = if (showsData) 0f else bottomInset + Tokens.controlNameBottomDp
    )
}

/**
 * The section list's width when it starts at [sectionLeft] and must end [gap] short of chrome whose
 * left edge is [obstacleLeft], all in surface units. Never wider than [sectionWidth]; no obstacle
 * leaves it whole.
 */
fun carouselSectionWidth(sectionWidth: Float, sectionLeft: Float, obstacleLeft: Float?, gap: Float): Float {
    if (obstacleLeft == null) return sectionWidth
    return (obstacleLeft - gap - sectionLeft).coerceIn(0f, sectionWidth.coerceAtLeast(0f))
}

/**
 * The left edge of the cover at [index] while [focusedIndex] holds the left slot. The focused cover
 * sits on [edge]; later covers start past its focused width, and earlier ones run off to the left
 * at the resting pitch.
 */
fun carouselCoverLeft(
    index: Int,
    focusedIndex: Int,
    edge: Float,
    focusedWidth: Float,
    restingWidth: Float,
    gap: Float
): Float {
    val pitch = restingWidth + gap
    return when {
        index == focusedIndex -> edge
        index > focusedIndex -> edge + focusedWidth + gap + (index - focusedIndex - 1) * pitch
        else -> edge - (focusedIndex - index) * pitch
    }
}

/**
 * How far the cover at [index] is drawn from its resting slot in a row scrolled to put
 * [focusedIndex] on the left edge: later covers step aside by what the focused cover gains.
 */
fun carouselNeighbourPush(
    index: Int,
    focusedIndex: Int,
    focusedWidth: Float,
    restingWidth: Float
): Float = if (index > focusedIndex) (focusedWidth - restingWidth).coerceAtLeast(0f) else 0f

/**
 * A cover's opacity as a share of full: the focused one is whole, later ones rest dimmed, and
 * earlier ones are gone past the left edge.
 */
fun carouselCoverAlpha(index: Int, focusedIndex: Int): Float = when {
    index == focusedIndex -> 1f
    index > focusedIndex -> Tokens.coverRestingAlpha
    else -> 0f
}

/**
 * The scroll distance, in resting pitches, from the row's current first cover to [target]. Null when
 * the move is too far to animate and the row jumps.
 */
fun carouselScrollSteps(firstVisibleIndex: Int, target: Int): Int? {
    val steps = target - firstVisibleIndex
    return steps.takeIf { kotlin.math.abs(it) <= Tokens.coverMaxAnimatedSteps }
}

/**
 * How many covers a drag of [dragged] units along a row of [pitch] steps focus by. A drag to the
 * left moves to later covers.
 */
fun carouselDragSteps(dragged: Float, pitch: Float): Int {
    if (pitch <= 0f) return 0
    return -(dragged / pitch).toInt()
}
