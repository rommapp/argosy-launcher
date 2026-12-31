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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.retro.PixelFocusLook
import com.nendo.argosy.ui.retro.pixelFocus
import com.nendo.argosy.ui.theme.CircleShape
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

enum class FocusDirection { Up, Down, Left, Right }

/**
 * The focus visuals a control takes. [fill] is the look of rows, menu items and buttons. [ring] is
 * an outline on the control's own edge, for covers, cards and tiles. [gappedBorder] is the accent
 * border drawn outside an accent-filled control, separated from it by a gap.
 */
data class FocusIndicators(
    val halo: Boolean = false,
    val lift: Boolean = false,
    val ring: Boolean = false,
    val fill: Boolean = false,
    val gappedBorder: Boolean = false,
) {
    companion object {
        val Tile = FocusIndicators(halo = true, lift = true)
        val NavRow = FocusIndicators(fill = true)
        val TabRow = FocusIndicators(fill = true)
        val ListRow = FocusIndicators(fill = true)
        val Button = FocusIndicators(fill = true)
        val Pill = FocusIndicators(fill = true)
        val Subtle = FocusIndicators(fill = true)
        val Ring = FocusIndicators(ring = true)
        val AccentControl = FocusIndicators(gappedBorder = true)
        val None = FocusIndicators()
        val Default = ListRow
    }
}

/**
 * The distance the gapped accent border reaches past the control it surrounds: the gap plus the
 * border's own thickness. A host reserves this much room on every side of the control.
 */
val gappedBorderOutset: Dp get() = GappedBorderGap + GappedBorderThickness

/**
 * Draws the focus visuals [indicators] names, in the theme accent unless [tint] is given. Only
 * the focused control draws anything. [onArt] asks for the stronger fill of a control that sits
 * directly on game art. The gapped border is drawn outside the bounds by [gappedBorderOutset], and
 * a clip applied ahead of this modifier removes it.
 */
fun Modifier.argosyFocusIndicators(
    focused: Boolean,
    indicators: FocusIndicators = FocusIndicators.Default,
    tint: Color? = null,
    liftDp: Dp = ComponentDefaults.Focus.liftDp.dp,
    ringColor: Color? = null,
    ringThickness: Dp = Dimens.borderMedium,
    onArt: Boolean = false,
    shape: Shape = RectangleShape,
    alphaSpec: AnimationSpec<Float>? = null,
): Modifier = composed {
    if (PixelLook.isOn) {
        val critical = LocalArgosyTheme.current.statusCritical
        return@composed pixelFocus(
            focused = focused && indicators != FocusIndicators.None,
            look = PixelFocusLook(
                fills = indicators.fill,
                alert = tint == critical,
                round = shape === CircleShape,
                ringColor = ringColor ?: tint,
                room = if (indicators.gappedBorder) gappedBorderOutset else null,
            ),
        )
    }
    val theme = LocalArgosyTheme.current
    val effectiveTint = tint ?: theme.accent
    val effectiveRingColor = ringColor ?: effectiveTint
    val fillAlpha = if (onArt) ComponentDefaults.Focus.fillAlphaOnArt else ComponentDefaults.Focus.fillAlpha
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
    val gappedBorderAlpha by animateFloatAsState(
        targetValue = if (focused && indicators.gappedBorder) 1f else 0f,
        animationSpec = tierSpringFloat,
        label = "argosy-gapped-border-alpha",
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
    if (indicators.gappedBorder && gappedBorderAlpha > 0f) {
        m = m.drawBehind {
            drawGappedBorder(
                outline = shape.createOutline(size, layoutDirection, this),
                color = effectiveRingColor.copy(alpha = gappedBorderAlpha),
                gap = GappedBorderGap.toPx(),
                thickness = GappedBorderThickness.toPx(),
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

private val GappedBorderGap: Dp get() = Dimens.spacingXs
private val GappedBorderThickness: Dp get() = Dimens.borderMedium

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

private fun DrawScope.drawGappedBorder(outline: Outline, color: Color, gap: Float, thickness: Float) {
    val outset = gap + thickness / 2f
    val stroke = Stroke(width = thickness)
    when (outline) {
        is Outline.Rectangle -> drawRect(
            color = color,
            topLeft = Offset(outline.rect.left - outset, outline.rect.top - outset),
            size = Size(outline.rect.width + outset * 2f, outline.rect.height + outset * 2f),
            style = stroke,
        )
        is Outline.Rounded -> {
            val corner = outline.roundRect.topLeftCornerRadius
            drawRoundRect(
                color = color,
                topLeft = Offset(outline.roundRect.left - outset, outline.roundRect.top - outset),
                size = Size(outline.roundRect.width + outset * 2f, outline.roundRect.height + outset * 2f),
                cornerRadius = CornerRadius(corner.x + outset, corner.y + outset),
                style = stroke,
            )
        }
        is Outline.Generic -> {
            if (size.minDimension <= 0f) return
            scale(
                scaleX = (size.width + outset * 2f) / size.width,
                scaleY = (size.height + outset * 2f) / size.height,
            ) {
                drawPath(path = outline.path, color = color, style = stroke)
            }
        }
    }
}
