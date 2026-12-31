package com.nendo.argosy.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.paint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.nendo.argosy.ui.retro.pixelated
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A controller silhouette from [iconRes], tinted [ink]. With [disconnected] a [slashInk] slash
 * crosses it, cut out of the art by a gap; scripts/icons/pad-icons.mjs previews the same geometry.
 */
@Composable
fun PadArt(
    @DrawableRes iconRes: Int,
    ink: Color,
    modifier: Modifier = Modifier,
    disconnected: Boolean = false,
    slashInk: Color = ink
) {
    val painter = painterResource(iconRes)
    val intrinsic = painter.intrinsicSize
    Box(
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (disconnected) drawSlash(intrinsic.width / intrinsic.height, slashInk)
            }
            .then(
                if (PixelLook.isOn) Modifier.pixelated(painter, ink)
                else Modifier.paint(painter, contentScale = ContentScale.Fit, colorFilter = ColorFilter.tint(ink))
            )
    )
}

private fun DrawScope.drawSlash(aspect: Float, color: Color) {
    val artHeight = min(size.height, size.width / aspect)
    val half = artHeight * ComponentDefaults.PadIcon.lengthFraction / 2 / sqrt(2f)
    val start = Offset(center.x - half, center.y + half)
    val end = Offset(center.x + half, center.y - half)
    val stroke = artHeight * ComponentDefaults.PadIcon.strokeFraction
    val gap = stroke + 2 * artHeight * ComponentDefaults.PadIcon.gapFraction
    drawLine(Color.Black, start, end, strokeWidth = gap, cap = StrokeCap.Round, blendMode = BlendMode.Clear)
    drawLine(color, start, end, strokeWidth = stroke, cap = StrokeCap.Round)
}
