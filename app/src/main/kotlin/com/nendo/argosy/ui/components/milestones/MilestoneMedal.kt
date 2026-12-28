package com.nendo.argosy.ui.components.milestones

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.ArgosyThemeTokens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.accentSafe
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private val Tokens = ComponentDefaults.Milestone

private const val RING_GRID = 72f
private const val RING_RADIUS = 33.75f
private const val RING_WIDTH = 4f
private const val RING_GAP_DEGREES = 6.796f
private const val TOP_DEGREES = -90f
private const val FULL_TURN = 360f
private const val TILE_INSET = 2f
private const val TILE_CORNER = 19f
private const val RING_ROOM = DRAWING_GRID / RING_GRID

/**
 * The two colours of a milestone drawing: [ink] for its body and [accent] for the one idea it
 * marks, visible on every ground the theme puts it on.
 */
data class MilestoneColors(val ink: Color, val accent: Color)

internal fun noticeGround(theme: ArgosyThemeTokens): Color =
    (if (theme.isDark) ColorTokens.Domain.ArtScrim.dark else ColorTokens.Domain.ArtScrim.light).copy(alpha = 1f)

@Composable
fun rememberMilestoneColors(): MilestoneColors {
    val theme = LocalArgosyTheme.current
    return remember(theme) {
        val glass = noticeGround(theme)
        val behindGlass = if (theme.isDark) Color.White else Color.Black
        val grounds = listOf(
            glass,
            glass.copy(alpha = Tokens.glassAlpha).compositeOver(behindGlass),
            theme.surfaceOverlay,
            theme.surfaceRaised,
            theme.surfaceBase
        )
        MilestoneColors(ink = theme.textPrimary, accent = accentSafe(theme.accent, theme.textPrimary, grounds))
    }
}

internal fun DrawScope.drawMilestone(key: String, side: Float, colors: MilestoneColors, alpha: Float = 1f) {
    val canvas = drawContext.canvas
    val isFaded = alpha < 1f
    if (isFaded) canvas.saveLayer(Rect(Offset.Zero, Size(side, side)), Paint().also { it.alpha = alpha })
    scale(side / DRAWING_GRID, pivot = Offset.Zero) {
        milestoneDrawing(key).forEach { part ->
            val color = if (part.isAccent) colors.accent else colors.ink
            drawPath(part.path, color, style = part.strokeWidth?.let { Stroke(it, cap = StrokeCap.Round) } ?: Fill)
        }
    }
    if (isFaded) canvas.restore()
}

internal fun DrawScope.drawStepRing(total: Int, reached: Int, side: Float, colors: MilestoneColors) {
    val toCome = colors.ink.copy(alpha = Tokens.stepToComeAlpha)
    repeat(total) { index -> drawStepSegment(total, index, side, if (index < reached) colors.accent else toCome) }
}

internal fun DrawScope.drawStepSegment(total: Int, index: Int, side: Float, color: Color, alpha: Float = 1f) {
    val unit = side / RING_GRID
    val inset = (RING_GRID / 2 - RING_RADIUS) * unit
    val diameter = 2 * RING_RADIUS * unit
    val segment = FULL_TURN / total
    val gap = if (total == 1) 0f else RING_GAP_DEGREES
    drawArc(
        color = color,
        startAngle = TOP_DEGREES + index * segment + gap,
        sweepAngle = segment - 2 * gap,
        useCenter = false,
        topLeft = Offset(inset, inset),
        size = Size(diameter, diameter),
        alpha = alpha,
        style = Stroke(RING_WIDTH * unit, cap = if (total == 1) StrokeCap.Butt else StrokeCap.Round)
    )
}

internal fun DrawScope.drawInRing(side: Float, content: DrawScope.() -> Unit) {
    val inset = side * (1 - RING_ROOM) / 2
    translate(inset, inset, content)
}

/**
 * A milestone at [size] with the steps [reached] of [total] in a ring around it. Below
 * [ComponentDefaults.Milestone.ringMinDp] the drawing takes the whole size and has no ring.
 */
@Composable
fun MilestoneMedal(key: String, total: Int, reached: Int, size: Dp, modifier: Modifier = Modifier) {
    val colors = rememberMilestoneColors()
    Canvas(modifier.size(size)) {
        val side = this.size.minDimension
        if (size < Tokens.ringMinDp.dp || total < 1) {
            drawMilestone(key, side, colors)
        } else {
            drawStepRing(total, reached, side, colors)
            drawInRing(side) { drawMilestone(key, side * RING_ROOM, colors) }
        }
    }
}

/**
 * A milestone nobody has earned here: a plain ring, which gives away no steps, and a quiet drawing.
 */
@Composable
fun LockedMilestoneMedal(key: String, size: Dp, modifier: Modifier = Modifier) {
    val colors = rememberMilestoneColors()
    Canvas(modifier.size(size)) {
        val side = this.size.minDimension
        drawStepRing(total = 1, reached = 0, side = side, colors = colors)
        drawInRing(side) {
            drawMilestone(key, side * RING_ROOM, colors.copy(accent = colors.ink), Tokens.lockedAlpha)
        }
    }
}

/**
 * Something that can be done again and again, drawn on a tile in place of a ring. [ground] is what
 * the tile sits on. Too small for a tile, the drawing stands alone.
 */
@Composable
fun MilestoneTile(key: String, size: Dp, ground: Color, modifier: Modifier = Modifier) {
    val colors = rememberMilestoneColors()
    Canvas(modifier.size(size)) {
        val side = this.size.minDimension
        if (size < Tokens.ringMinDp.dp) {
            drawMilestone(key, side, colors)
            return@Canvas
        }
        val unit = side / RING_GRID
        drawRoundRect(
            color = colors.accent,
            topLeft = Offset(TILE_INSET * unit, TILE_INSET * unit),
            size = Size(side - 2 * TILE_INSET * unit, side - 2 * TILE_INSET * unit),
            cornerRadius = CornerRadius(TILE_CORNER * unit)
        )
        drawInRing(side) { drawMilestone(key, side * RING_ROOM, MilestoneColors(ink = ground, accent = ground)) }
    }
}
