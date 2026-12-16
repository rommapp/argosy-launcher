package com.nendo.argosy.ui.util

import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val HEX_CORNERS = 6

/**
 * A closed regular hexagon centred on the origin with a corner pointing up and down, [radius]
 * being the distance from the centre to a corner.
 */
fun hexagonPath(radius: Float): Path = Path().apply {
    for (corner in 0 until HEX_CORNERS) {
        val angle = (PI / 3.0 * corner - PI / 6.0).toFloat()
        val x = radius * cos(angle)
        val y = radius * sin(angle)
        if (corner == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}
