package com.nendo.argosy.ui.screens.home.carousel

/**
 * The signed number of steps from [from] to [to] the short way round a loop of [count]. A tie
 * between the two ways goes forward.
 */
fun loopDelta(from: Int, to: Int, count: Int): Int {
    if (count <= 0) return 0
    val forward = (to - from).mod(count)
    val backward = forward - count
    return if (forward <= -backward) forward else backward
}

/**
 * One drawn label of the section list: the section at [index], [offset] places from the centre.
 */
data class SectionSlot(val offset: Int, val index: Int)

/**
 * The labels drawn around [current] in a looping list of [count] sections. The centred section has
 * the same number of neighbours on each side, at most [maxReach], and the last section sits to the
 * left of the first. A list too short to fill both sides repeats a section, never leaves a side
 * empty.
 */
fun sectionWindow(count: Int, current: Int, maxReach: Int): List<SectionSlot> {
    if (count <= 0) return emptyList()
    val centre = current.mod(count)
    if (count == 1) return listOf(SectionSlot(0, centre))
    val reach = minOf(maxReach, maxOf(1, (count - 1) / 2)).coerceAtLeast(0)
    return (-reach..reach).map { offset -> SectionSlot(offset, (centre + offset).mod(count)) }
}

/**
 * The left edge of each label, [widths] wide and [gap] apart, laid out so the label at [centre] is
 * centred in [containerWidth].
 */
fun sectionLefts(widths: List<Float>, centre: Int, containerWidth: Float, gap: Float): List<Float> {
    if (widths.isEmpty() || centre !in widths.indices) return emptyList()
    val lefts = FloatArray(widths.size)
    lefts[centre] = (containerWidth - widths[centre]) / 2f
    for (i in centre + 1..widths.lastIndex) lefts[i] = lefts[i - 1] + widths[i - 1] + gap
    for (i in centre - 1 downTo 0) lefts[i] = lefts[i + 1] - gap - widths[i]
    return lefts.toList()
}

/**
 * The carousel's cursor: the section at [rowIndex] of [rowCount] and the cover at [itemIndex].
 */
data class CarouselPosition(val rowIndex: Int, val rowCount: Int, val itemIndex: Int)

/**
 * The direction the last move travelled, each axis -1, 0 or 1. [x] is along the covers and [y]
 * between sections, where 1 is toward later ones.
 */
data class CarouselTravel(val x: Int = 0, val y: Int = 0)

/**
 * The travel from [previous] to [current]. A section change travels on [CarouselTravel.y] the short
 * way round the loop and a move along the covers on [CarouselTravel.x]; no move travels nowhere.
 */
fun carouselTravel(previous: CarouselPosition?, current: CarouselPosition): CarouselTravel = when {
    previous == null -> CarouselTravel()
    previous.rowIndex != current.rowIndex ->
        CarouselTravel(y = loopDelta(previous.rowIndex, current.rowIndex, current.rowCount).coerceIn(-1, 1))
    else -> CarouselTravel(x = (current.itemIndex - previous.itemIndex).coerceIn(-1, 1))
}
