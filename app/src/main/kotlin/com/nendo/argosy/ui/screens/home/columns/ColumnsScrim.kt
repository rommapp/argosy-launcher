package com.nendo.argosy.ui.screens.home.columns

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.screens.home.carousel.scrimRamp
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private val Tokens = ComponentDefaults.HomeColumns

@Composable
internal fun ColumnsScrim(
    shown: () -> Float,
    modifier: Modifier = Modifier,
    labelSpot: Boolean = false,
    bottomInset: Dp = 0.dp,
    playSpot: Boolean = false
) {
    val base = LocalArgosyTheme.current.surfaceBase
    Box(
        modifier = modifier
            .graphicsLayer { alpha = shown() }
            .drawBehind {
                val textOnLeft = layoutDirection == LayoutDirection.Ltr
                drawVignette(base, textOnLeft)
                drawRect(
                    Brush.horizontalGradient(
                        *scrimRamp(Tokens.scrimSideStops, Tokens.scrimSideAlphas, base, fromEnd = !textOnLeft)
                    )
                )
                drawRect(
                    Brush.verticalGradient(
                        *scrimRamp(Tokens.scrimBottomStops, Tokens.scrimBottomAlphas, base, fromEnd = true),
                        startY = -bottomInset.toPx(),
                        endY = size.height - bottomInset.toPx()
                    )
                )
                if (labelSpot) drawLabelSpot(base, textOnLeft)
                if (playSpot) drawPlaySpot(base, textOnLeft, bottomInset)
            }
    )
}

private fun DrawScope.drawLabelSpot(base: Color, textOnLeft: Boolean) {
    val centerX = Tokens.scrimLabelCenterXDp.dp.toPx()
    val center = Offset(
        x = if (textOnLeft) centerX else size.width - centerX,
        y = (CarouselTokens.sectionTopDp + Tokens.sectionStripHeightDp / 2f).dp.toPx()
    )
    drawSpot(
        ramp = scrimRamp(Tokens.scrimLabelStops, Tokens.scrimLabelAlphas, base, fromEnd = false),
        center = center,
        radiusX = Tokens.scrimLabelRadiusXDp.dp.toPx(),
        radiusY = Tokens.scrimLabelRadiusYDp.dp.toPx()
    )
}

private fun DrawScope.drawPlaySpot(base: Color, textOnLeft: Boolean, bottomInset: Dp) {
    val playWidth = size.width * Tokens.playWidthRatio
    val inset = (Tokens.edgeDp + Tokens.bandPadHDp).dp.toPx() + playWidth / 2f
    val center = Offset(
        x = if (textOnLeft) size.width - inset else inset,
        y = size.height - (bottomInset + (Tokens.bandBottomDp + Tokens.bandHeightDp / 2f).dp).toPx()
    )
    drawSpot(
        ramp = scrimRamp(Tokens.scrimLabelStops, Tokens.scrimPlayAlphas, base, fromEnd = false),
        center = center,
        radiusX = playWidth * Tokens.scrimPlayRadiusXRatio,
        radiusY = Tokens.scrimPlayRadiusYDp.dp.toPx()
    )
}

private fun DrawScope.drawSpot(
    ramp: Array<Pair<Float, Color>>,
    center: Offset,
    radiusX: Float,
    radiusY: Float
) {
    val brush = Brush.radialGradient(*ramp, center = center, radius = radiusY)
    scale(scaleX = radiusX / radiusY, scaleY = 1f, pivot = center) {
        drawRect(
            brush = brush,
            topLeft = Offset(center.x - radiusY, center.y - radiusY),
            size = Size(radiusY * 2f, radiusY * 2f)
        )
    }
}

private val CarouselTokens = ComponentDefaults.HomeCarousel

private fun DrawScope.drawVignette(base: Color, textOnLeft: Boolean) {
    val centerRatio = Tokens.scrimVignetteCenterXRatio
    val center = Offset(
        x = size.width * if (textOnLeft) centerRatio else 1f - centerRatio,
        y = size.height * Tokens.scrimVignetteCenterYRatio
    )
    val radiusX = size.width * Tokens.scrimVignetteWidthRatio
    val radiusY = size.height * Tokens.scrimVignetteHeightRatio
    if (radiusX <= 0f || radiusY <= 0f) return
    val brush = Brush.radialGradient(
        *scrimRamp(Tokens.scrimVignetteStops, Tokens.scrimVignetteAlphas, base, fromEnd = false),
        center = center,
        radius = radiusY
    )
    scale(scaleX = radiusX / radiusY, scaleY = 1f, pivot = center) {
        drawRect(
            brush = brush,
            topLeft = Offset(-size.width, -size.height),
            size = Size(size.width * 3f, size.height * 3f)
        )
    }
}
