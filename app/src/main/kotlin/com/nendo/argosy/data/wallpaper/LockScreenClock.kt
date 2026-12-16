package com.nendo.argosy.data.wallpaper

private const val WIDE_MIN_ASPECT = 1.6f
private const val HALF_WIDTH_WIDE = 0.09f
private const val HALF_WIDTH_NARROW = 0.27f

internal object LockScreenClock {
    const val TOP = 0.1f
    const val BOTTOM = 0.78f
    const val ONE_LINE_BOTTOM = 0.47f

    fun isWide(width: Int, height: Int): Boolean = width >= height * WIDE_MIN_ASPECT

    fun halfWidth(width: Int, height: Int): Float =
        width * if (isWide(width, height)) HALF_WIDTH_WIDE else HALF_WIDTH_NARROW
}
