package com.nendo.argosy.ui.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.input.ControllerPosition
import com.nendo.argosy.ui.input.FaceIcons
import com.nendo.argosy.ui.input.FaceMark
import com.nendo.argosy.ui.input.LocalButtonGlyphs
import com.nendo.argosy.ui.input.positionUnder
import com.nendo.argosy.ui.input.printedMark

private const val DOT = 3
private const val ICON_SIDE = 3 * DOT
private const val REST_ALPHA = 0.4f

private enum class PadArm(val x: Int, val y: Int) { UP(3, 0), LEFT(0, 3), RIGHT(6, 3), DOWN(3, 6) }

/**
 * [button] in the player's Button Icons style, drawn on the pixel grid.
 */
@Composable
fun PixelButtonIcon(button: InputButton, color: Color, modifier: Modifier = Modifier) {
    val glyphs = LocalButtonGlyphs.current
    val position = button.positionUnder(glyphs.swaps)
    val mark = button.printedMark(glyphs)
    when {
        mark != null && glyphs.icons == FaceIcons.POSITION -> PadDots(setOf(position.toArm()), color, modifier)
        mark != null -> FaceMarkIcon(mark, color, modifier)
        button.padArms().isNotEmpty() -> PadCross(button.padArms(), color, modifier)
        else -> PixelText(button.shortName(), PixelFont.LABEL, color, modifier)
    }
}

private fun ControllerPosition?.toArm(): PadArm = when (this) {
    ControllerPosition.TOP -> PadArm.UP
    ControllerPosition.LEFT -> PadArm.LEFT
    ControllerPosition.RIGHT -> PadArm.RIGHT
    else -> PadArm.DOWN
}

private fun InputButton.padArms(): Set<PadArm> = when (this) {
    InputButton.DPAD -> PadArm.entries.toSet()
    InputButton.DPAD_UP -> setOf(PadArm.UP)
    InputButton.DPAD_DOWN -> setOf(PadArm.DOWN)
    InputButton.DPAD_LEFT -> setOf(PadArm.LEFT)
    InputButton.DPAD_RIGHT -> setOf(PadArm.RIGHT)
    InputButton.DPAD_HORIZONTAL -> setOf(PadArm.LEFT, PadArm.RIGHT)
    InputButton.DPAD_VERTICAL -> setOf(PadArm.UP, PadArm.DOWN)
    else -> emptySet()
}

private fun InputButton.shortName(): String = when (this) {
    InputButton.LEFT_STICK_CLICK -> "L3"
    InputButton.RIGHT_STICK_CLICK, InputButton.RIGHT_STICK_VERTICAL -> "R3"
    InputButton.SYSTEM_BACK -> "BACK"
    else -> name
}

@Composable
private fun PadDots(lit: Set<PadArm>, color: Color, modifier: Modifier) {
    Canvas(modifier.size(ICON_SIDE.dp)) {
        PadArm.entries.forEach { arm -> arm(arm, if (arm in lit) color else color.copy(alpha = REST_ALPHA)) }
    }
}

@Composable
private fun PadCross(lit: Set<PadArm>, color: Color, modifier: Modifier) {
    Canvas(modifier.size(ICON_SIDE.dp)) {
        pixelRect(DOT, DOT, DOT, DOT, color.copy(alpha = REST_ALPHA))
        PadArm.entries.forEach { arm -> arm(arm, if (arm in lit) color else color.copy(alpha = REST_ALPHA)) }
    }
}

private fun DrawScope.arm(arm: PadArm, color: Color) = pixelRect(arm.x, arm.y, DOT, DOT, color)

@Composable
private fun FaceMarkIcon(mark: FaceMark, color: Color, modifier: Modifier) {
    val shape = when (mark) {
        FaceMark.CROSS -> PixelMark.CROSS
        FaceMark.CIRCLE -> PixelMark.CIRCLE
        FaceMark.SQUARE -> PixelMark.SQUARE
        FaceMark.TRIANGLE -> PixelMark.TRIANGLE
        FaceMark.A, FaceMark.B, FaceMark.X, FaceMark.Y -> null
    }
    if (shape == null) {
        PixelText(mark.name, PixelFont.LABEL, color, modifier)
    } else {
        Canvas(modifier.size(shape.width.dp, shape.rows.size.dp)) { pixelMark(shape, 0, 0, color, shadow = false) }
    }
}
