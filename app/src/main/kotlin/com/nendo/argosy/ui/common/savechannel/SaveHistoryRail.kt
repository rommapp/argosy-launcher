package com.nendo.argosy.ui.common.savechannel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.DimensionTokens

data class SaveHistoryNodeLines(val above: Boolean, val below: Boolean)

internal fun saveHistoryNodeLines(index: Int, count: Int): SaveHistoryNodeLines =
    SaveHistoryNodeLines(above = index > 0, below = index < count - 1)

/**
 * The end of a save history timeline that goes on in another channel: the line from the node above
 * turns towards the row's content.
 */
@Composable
fun SaveHistoryBend(modifier: Modifier = Modifier) {
    val lineColor = LocalArgosyTheme.current.hairlineHigh
    val lineWidth = DimensionTokens.Layout.saveHistoryLine.dp
    Box(
        modifier = modifier
            .width(DimensionTokens.Layout.saveHistoryRailWidth.dp)
            .height(Dimens.menuRowHeight)
            .drawBehind {
                val centerX = size.width / 2f
                val centerY = size.height / 2f
                val turn = minOf(size.width / 2f, centerY)
                val path = Path().apply {
                    moveTo(centerX, -size.height * 2f)
                    lineTo(centerX, centerY - turn)
                    arcTo(Rect(centerX, centerY - turn * 2f, centerX + turn * 2f, centerY), 180f, -90f, forceMoveTo = false)
                    lineTo(size.width, centerY)
                }
                drawPath(path, lineColor, style = Stroke(lineWidth.toPx()))
            }
    )
}

/**
 * One node of the save history timeline, with the line to its neighbours. The line runs past
 * the node's own bounds to the edge of the row that clips it. [hollow] marks a save that was
 * saved over, and [current] the save in use.
 */
@Composable
fun SaveHistoryNode(
    lines: SaveHistoryNodeLines,
    modifier: Modifier = Modifier,
    hollow: Boolean = false,
    current: Boolean = false
) {
    val theme = LocalArgosyTheme.current
    val lineColor = theme.hairlineHigh
    val nodeColor = if (current) theme.accent else theme.textFaint
    val nodeSize = if (current) {
        DimensionTokens.Layout.saveHistoryNodeCurrent.dp
    } else {
        DimensionTokens.Layout.saveHistoryNode.dp
    }
    val lineWidth = DimensionTokens.Layout.saveHistoryLine.dp
    Box(
        modifier = modifier
            .width(DimensionTokens.Layout.saveHistoryRailWidth.dp)
            .height(Dimens.menuRowHeight)
            .drawBehind {
                val centerX = size.width / 2f
                val centerY = size.height / 2f
                val stroke = lineWidth.toPx()
                val radius = nodeSize.toPx() / 2f
                val overshoot = size.height * 2f
                if (lines.above) {
                    drawLine(lineColor, Offset(centerX, -overshoot), Offset(centerX, centerY - radius), stroke)
                }
                if (lines.below) {
                    drawLine(
                        lineColor,
                        Offset(centerX, centerY + radius),
                        Offset(centerX, size.height + overshoot),
                        stroke
                    )
                }
                if (hollow) {
                    drawCircle(nodeColor, radius - stroke / 2f, Offset(centerX, centerY), style = Stroke(stroke))
                } else {
                    drawCircle(nodeColor, radius, Offset(centerX, centerY))
                }
            }
    )
}
