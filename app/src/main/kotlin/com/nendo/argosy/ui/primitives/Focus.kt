package com.nendo.argosy.ui.primitives

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.LocalActiveGamePalette
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.Motion

enum class FocusDirection { Up, Down, Left, Right }

data class FocusIndicators(
    val halo: Boolean = false,
    val lift: Boolean = false,
    val ring: Boolean = false,
    val stripe: Boolean = false,
    val fill: Boolean = false,
) {
    companion object {
        val Tile = FocusIndicators(halo = true, lift = true)
        val NavRow = FocusIndicators(stripe = true, fill = true)
        val TabRow = FocusIndicators(stripe = true, fill = true)
        val ListRow = FocusIndicators(fill = true)
        val Button = FocusIndicators(fill = true)
        val Pill = FocusIndicators(fill = true)
        val Subtle = FocusIndicators(fill = true)
        val Ring = FocusIndicators(ring = true)
        val None = FocusIndicators()
        val Default = ListRow
    }
}

/**
 * Draws the focus visuals [indicators] names. Focus is the only state that fills: [selected] marks
 * the current item with the stripe alone, and draws nothing when [indicators] has no stripe.
 */
fun Modifier.argosyFocusIndicators(
    focused: Boolean,
    indicators: FocusIndicators = FocusIndicators.Default,
    selected: Boolean = false,
    tint: Color? = null,
    liftDp: Dp = 6.dp,
    ringColor: Color? = null,
    ringThickness: Dp = 2.dp,
    stripeColor: Color? = null,
    stripeWidth: Dp = 4.dp,
    fillAlpha: Float = 0.18f,
    shape: Shape = RectangleShape,
    alphaSpec: AnimationSpec<Float>? = null,
): Modifier = composed {
    val theme = LocalArgosyTheme.current
    val palette = LocalActiveGamePalette.current
    val effectiveTint = tint ?: palette.firstOrNull() ?: theme.focusAccent
    val effectiveStripeColor = stripeColor ?: effectiveTint
    val effectiveRingColor = ringColor ?: effectiveTint
    val tierSpringFloat = alphaSpec ?: Motion.focusSpring
    val tierSpringDp = Motion.focusSpringDp

    val translationY by animateDpAsState(
        targetValue = if (focused && indicators.lift) -liftDp else 0.dp,
        animationSpec = tierSpringDp,
        label = "argosy-lift",
    )
    val scale by animateFloatAsState(
        targetValue = if (focused && indicators.lift) 1.04f else 1f,
        animationSpec = tierSpringFloat,
        label = "argosy-scale",
    )
    val haloAlpha by animateFloatAsState(
        targetValue = if (focused && indicators.halo) 1f else 0f,
        animationSpec = tierSpringFloat,
        label = "argosy-halo-alpha",
    )
    val ringAlpha by animateFloatAsState(
        targetValue = if (focused && indicators.ring) 1f else 0f,
        animationSpec = tierSpringFloat,
        label = "argosy-ring-alpha",
    )
    val fillAlphaAnim by animateFloatAsState(
        targetValue = if (focused && indicators.fill) fillAlpha else 0f,
        animationSpec = tierSpringFloat,
        label = "argosy-fill-alpha",
    )
    val stripeAlphaAnim by animateFloatAsState(
        targetValue = if ((focused || selected) && indicators.stripe) 1f else 0f,
        animationSpec = tierSpringFloat,
        label = "argosy-stripe-alpha",
    )

    var m: Modifier = this
    if (indicators.halo && haloAlpha > 0f) {
        m = m.drawBehind {
            val centerY = size.height / 2f
            val centerX = size.width / 2f
            val maxRadius = maxOf(size.width, size.height) * 0.9f
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to effectiveTint.copy(alpha = 0.55f * haloAlpha),
                        0.45f to effectiveTint.copy(alpha = 0.14f * haloAlpha),
                        0.85f to Color.Transparent,
                    ),
                    center = Offset(centerX, centerY),
                    radius = maxRadius,
                ),
                radius = maxRadius,
                center = Offset(centerX, centerY),
            )
        }
    }
    if (indicators.lift) {
        m = m.graphicsLayer {
            this.translationY = translationY.toPx()
            this.scaleX = scale
            this.scaleY = scale
        }
    }
    if (indicators.fill && fillAlphaAnim > 0f) {
        m = m.drawBehind {
            val outline = shape.createOutline(size, layoutDirection, this)
            drawFocusOutline(outline, effectiveTint.copy(alpha = fillAlphaAnim))
        }
    }
    if (indicators.ring && ringAlpha > 0f) {
        m = m.border(width = ringThickness, color = effectiveRingColor.copy(alpha = ringAlpha), shape = shape)
    }
    if (indicators.stripe && stripeAlphaAnim > 0f) {
        m = m.drawBehind {
            val w = stripeWidth.toPx()
            drawRoundRect(
                color = effectiveStripeColor.copy(alpha = stripeAlphaAnim),
                topLeft = Offset(0f, size.height * 0.18f),
                size = Size(w, size.height * 0.64f),
                cornerRadius = CornerRadius(w / 2f, w / 2f),
            )
        }
    }
    m
}

/**
 * The underline that marks the current tab of a tab row: a [thickness] bar along the bottom edge,
 * inset by [inset] on each side and by no more than a quarter of the width.
 */
fun Modifier.currentTabUnderline(visible: Boolean, color: Color, thickness: Dp, inset: Dp): Modifier {
    if (!visible) return this
    return drawBehind {
        val h = thickness.toPx()
        val side = inset.toPx().coerceAtMost(size.width / 4f)
        drawRoundRect(
            color = color,
            topLeft = Offset(side, size.height - h),
            size = Size(size.width - side * 2f, h),
            cornerRadius = CornerRadius(h / 2f, h / 2f),
        )
    }
}

private fun DrawScope.drawFocusOutline(outline: Outline, color: Color) {
    when (outline) {
        is Outline.Rectangle -> drawRect(
            color = color,
            topLeft = Offset(outline.rect.left, outline.rect.top),
            size = Size(outline.rect.width, outline.rect.height),
        )
        is Outline.Rounded -> drawRoundRect(
            color = color,
            topLeft = Offset(outline.roundRect.left, outline.roundRect.top),
            size = Size(outline.roundRect.width, outline.roundRect.height),
            cornerRadius = CornerRadius(outline.roundRect.topLeftCornerRadius.x, outline.roundRect.topLeftCornerRadius.y),
        )
        is Outline.Generic -> drawPath(path = outline.path, color = color)
    }
}
