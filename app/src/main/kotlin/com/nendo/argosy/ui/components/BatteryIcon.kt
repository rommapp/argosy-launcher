package com.nendo.argosy.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.nendo.argosy.domain.model.BatteryThresholds
import com.nendo.argosy.ui.primitives.pixelBattery
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

@Composable
internal fun BatteryIcon(
    level: Int,
    isCharging: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    val fillColor = when {
        isCharging -> ColorTokens.Domain.Battery.charging
        level <= BatteryThresholds.LOW_PERCENT -> ColorTokens.Domain.Battery.low
        else -> color
    }
    Canvas(modifier = modifier) {
        if (PixelLook.isOn) {
            pixelBattery(level / 100f, outline = color, fill = fillColor)
        } else {
            roundBattery(level, isCharging, color, fillColor)
        }
    }
}

private fun DrawScope.roundBattery(level: Int, isCharging: Boolean, color: Color, fillColor: Color) {
    val bodyWidth = size.width - Dimens.spacingXs.toPx()
    val bodyHeight = size.height
    val cornerRadius = Dimens.borderMedium.toPx()
    val strokeWidth = 1.5f.dp.toPx()
    val padding = strokeWidth
    val terminalWidth = ComponentDefaults.BatteryIndicator.terminalWidthDp.dp.toPx()

    drawRoundRect(
        color = color,
        topLeft = Offset(0f, 0f),
        size = Size(bodyWidth, bodyHeight),
        cornerRadius = CornerRadius(cornerRadius, cornerRadius),
        style = Stroke(width = strokeWidth)
    )

    drawRect(
        color = color,
        topLeft = Offset(bodyWidth, bodyHeight * 0.3f),
        size = Size(terminalWidth, bodyHeight * 0.4f)
    )

    val fillWidth = ((bodyWidth - padding * 2) * (level / 100f)).coerceAtLeast(0f)
    if (fillWidth > 0) {
        drawRoundRect(
            color = fillColor,
            topLeft = Offset(padding, padding),
            size = Size(fillWidth, bodyHeight - padding * 2),
            cornerRadius = CornerRadius(cornerRadius / 2, cornerRadius / 2)
        )
    }
    if (isCharging) drawPath(boltPath(Offset(bodyWidth / 2, bodyHeight / 2), bodyHeight * 0.6f), Color.White)
}

private fun boltPath(center: Offset, size: Float): Path = Path().apply {
    moveTo(center.x + size * 0.1f, center.y - size * 0.4f)
    lineTo(center.x - size * 0.2f, center.y)
    lineTo(center.x + size * 0.05f, center.y)
    lineTo(center.x - size * 0.1f, center.y + size * 0.4f)
    lineTo(center.x + size * 0.2f, center.y)
    lineTo(center.x - size * 0.05f, center.y)
    close()
}
