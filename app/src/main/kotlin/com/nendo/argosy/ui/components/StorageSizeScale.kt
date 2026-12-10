package com.nendo.argosy.ui.components

private const val MEGABYTE = 1024L * 1024L
private const val GIGABYTE = 1024L * MEGABYTE
private val SIZE_BREAK_POINTS = listOf(100L * MEGABYTE, GIGABYTE, 10L * GIGABYTE)

/**
 * The Games Storage bar scale: equal steps that end at 100 MB, 1 GB, 10 GB and the largest
 * platform. A break point the largest platform does not pass is left out, so the last entry of
 * [stepEnds] is always the largest platform.
 */
data class StorageSizeScale(val stepEnds: List<Long>) {

    val breakPoints: List<Long> get() = stepEnds.dropLast(1)

    fun tickFractions(): List<Float> =
        breakPoints.indices.map { (it + 1).toFloat() / stepEnds.size }

    fun fractionOf(bytes: Long, minFill: Float): Float {
        if (bytes <= 0L || stepEnds.isEmpty()) return 0f
        val step = stepEnds.indexOfFirst { bytes <= it }.takeIf { it >= 0 } ?: stepEnds.lastIndex
        val lower = if (step == 0) 0L else stepEnds[step - 1]
        val span = (stepEnds[step] - lower).coerceAtLeast(1L)
        val within = ((bytes - lower).toDouble() / span).coerceIn(0.0, 1.0)
        val fraction = ((step + within) / stepEnds.size).toFloat()
        return fraction.coerceIn(minFill.coerceIn(0f, 1f), 1f)
    }

    companion object {
        fun forLargest(largestBytes: Long): StorageSizeScale {
            if (largestBytes <= 0L) return StorageSizeScale(emptyList())
            return StorageSizeScale(SIZE_BREAK_POINTS.filter { it < largestBytes } + largestBytes)
        }
    }
}
