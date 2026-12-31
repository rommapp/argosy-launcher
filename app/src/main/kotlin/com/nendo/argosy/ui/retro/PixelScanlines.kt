package com.nendo.argosy.ui.retro

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import com.nendo.argosy.ui.theme.PixelLook
import kotlin.math.roundToInt

private const val LINE_ALPHA = 0.22f

/**
 * Dark lines over every other pixel row of the screen, while the 16-bit look is on and the player
 * turned them on. It lets every touch through.
 */
@Composable
fun PixelScanlines() {
    if (!PixelLook.isOn || !PixelLook.config.scanlines) return
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val row = pixelStep(size.width.roundToInt(), size.height.roundToInt()).toFloat()
            val line = Color.Black.copy(alpha = LINE_ALPHA)
            val rows = Brush.verticalGradient(
                0f to line,
                0.5f to line,
                0.5f to Color.Transparent,
                1f to Color.Transparent,
                startY = 0f,
                endY = row * 2,
                tileMode = TileMode.Repeated
            )
            onDrawBehind { drawRect(rows, topLeft = Offset.Zero) }
        }
    )
}
