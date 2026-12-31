package com.nendo.argosy.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.nendo.argosy.ui.retro.textStep
import kotlin.math.floor
import kotlin.math.sqrt
import androidx.compose.ui.draw.blur as composeBlur

private val smoothCircle = RoundedCornerShape(percent = 50)

/**
 * The app's circle, or a pill on a wide element. Its edge is a staircase of whole pixels in the
 * 16-bit look.
 */
object CircleShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        if (!PixelLook.isOn) return smoothCircle.createOutline(size, layoutDirection, density)
        return Outline.Generic(steppedPill(size, textStep(density.density).toFloat()))
    }
}

internal fun steppedPill(size: Size, step: Float): Path {
    val radius = size.minDimension / 2f
    val rows = generateSequence(0f) { it + step }.takeWhile { it < size.height }.map { top ->
        val bottom = minOf(top + step, size.height)
        val inset = pillInset((top + bottom) / 2f, size.height, radius, step)
        Rect(inset, top, size.width - inset, bottom)
    }.toList()
    val path = Path()
    if (rows.isEmpty()) return path
    path.moveTo(rows.first().left, rows.first().top)
    rows.forEach { row ->
        path.lineTo(row.right, row.top)
        path.lineTo(row.right, row.bottom)
    }
    rows.asReversed().forEach { row ->
        path.lineTo(row.left, row.bottom)
        path.lineTo(row.left, row.top)
    }
    path.close()
    return path
}

private fun pillInset(y: Float, height: Float, radius: Float, step: Float): Float {
    val away = when {
        y < radius -> radius - y
        y > height - radius -> y - (height - radius)
        else -> 0f
    }
    val exact = radius - sqrt((radius * radius - away * away).coerceAtLeast(0f))
    return floor(exact / step + HALF) * step
}

private const val HALF = 0.5f

/**
 * Compose's blur, which the 16-bit look leaves out.
 */
fun Modifier.blur(radius: Dp, edgeTreatment: BlurredEdgeTreatment = BlurredEdgeTreatment.Rectangle): Modifier =
    if (PixelLook.isOn) this else composeBlur(radius, edgeTreatment)
