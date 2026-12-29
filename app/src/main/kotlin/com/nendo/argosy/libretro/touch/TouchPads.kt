package com.nendo.argosy.libretro.touch

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.nendo.argosy.ui.theme.generated.ColorTokens.Domain.TouchControls as TouchColors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * What a d-pad or stick is holding in the game. [send] gets every change.
 */
class TouchPadHold(private val send: (x: Float, y: Float) -> Unit) {
    private var held = Offset.Zero

    fun move(x: Float, y: Float) {
        if (held == Offset(x, y)) return
        held = Offset(x, y)
        send(x, y)
    }

    fun release() = move(0f, 0f)
}

@Composable
private fun rememberPadHold(onMotion: (x: Float, y: Float) -> Unit): TouchPadHold {
    val currentOnMotion by rememberUpdatedState(onMotion)
    val hold = remember { TouchPadHold { x, y -> currentOnMotion(x, y) } }
    DisposableEffect(hold) { onDispose { hold.release() } }
    return hold
}

@Composable
internal fun TouchDpad(
    control: TouchControl,
    onMotion: (x: Float, y: Float) -> Unit,
    fireHaptic: () -> Unit
) {
    var pressedX by remember { mutableIntStateOf(0) }
    var pressedY by remember { mutableIntStateOf(0) }
    val hold = rememberPadHold(onMotion)
    val currentHaptic by rememberUpdatedState(fireHaptic)

    Box(
        modifier = Modifier
            .offset(control.offset.x, control.offset.y)
            .size(control.size)
            .drawBehind { drawDpad(pressedX, pressedY) }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val pressed = event.changes.firstOrNull { it.pressed }
                        val rel = pressed?.position?.minus(Offset(size.width / 2f, size.height / 2f)) ?: Offset.Zero
                        val dead = size.width * 0.18f
                        val dx = if (rel.x > dead) 1 else if (rel.x < -dead) -1 else 0
                        val dy = if (rel.y > dead) 1 else if (rel.y < -dead) -1 else 0
                        if (pressedX == 0 && pressedY == 0 && (dx != 0 || dy != 0)) currentHaptic()
                        pressedX = dx
                        pressedY = dy
                        hold.move(dx.toFloat(), dy.toFloat())
                    }
                }
            }
    )
}

private fun DrawScope.drawDpad(pressedX: Int, pressedY: Int) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val arm = size.width * 0.35f
    val armLen = arm * 1.4f
    val corner = CornerRadius(arm * 0.20f, arm * 0.20f)

    val horizTopLeft = Offset(center.x - armLen, center.y - arm / 2f)
    val horizSize = Size(armLen * 2f, arm)
    val vertTopLeft = Offset(center.x - arm / 2f, center.y - armLen)
    val vertSize = Size(arm, armLen * 2f)

    drawRoundRect(color = TouchColors.padEdge, topLeft = horizTopLeft, size = horizSize, cornerRadius = corner)
    drawRoundRect(color = TouchColors.padEdge, topLeft = vertTopLeft, size = vertSize, cornerRadius = corner)

    val innerInset = 3f
    drawRoundRect(
        color = TouchColors.padFace,
        topLeft = Offset(horizTopLeft.x + innerInset, horizTopLeft.y + innerInset),
        size = Size(horizSize.width - innerInset * 2, horizSize.height - innerInset * 2),
        cornerRadius = corner
    )
    drawRoundRect(
        color = TouchColors.padFace,
        topLeft = Offset(vertTopLeft.x + innerInset, vertTopLeft.y + innerInset),
        size = Size(vertSize.width - innerInset * 2, vertSize.height - innerInset * 2),
        cornerRadius = corner
    )

    drawPressedArms(center, arm, pressedX, pressedY)
    drawCircle(color = TouchColors.padEdge, radius = arm * 0.18f, center = center)
}

private fun DrawScope.drawPressedArms(center: Offset, arm: Float, pressedX: Int, pressedY: Int) {
    val armLen = arm * 1.4f
    val margin = arm * 0.14f
    val pillLong = armLen - margin * 2f
    val pillShort = arm - margin * 2f
    val corner = CornerRadius(arm * 0.15f, arm * 0.15f)
    if (pressedY != 0) {
        val top = if (pressedY < 0) center.y - armLen + margin else center.y + margin
        drawRoundRect(
            color = TouchColors.padPressed,
            topLeft = Offset(center.x - arm / 2f + margin, top),
            size = Size(pillShort, pillLong),
            cornerRadius = corner
        )
    }
    if (pressedX != 0) {
        val left = if (pressedX < 0) center.x - armLen + margin else center.x + margin
        drawRoundRect(
            color = TouchColors.padPressed,
            topLeft = Offset(left, center.y - arm / 2f + margin),
            size = Size(pillLong, pillShort),
            cornerRadius = corner
        )
    }
}

@Composable
internal fun TouchStick(control: TouchControl, onMotion: (x: Float, y: Float) -> Unit) {
    var thumbPos by remember { mutableStateOf(Offset.Zero) }
    val hold = rememberPadHold(onMotion)

    Box(
        modifier = Modifier
            .offset(control.offset.x, control.offset.y)
            .size(control.size)
            .drawBehind {
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(TouchColors.stickBase, size.width / 2f, center)
                drawCircle(TouchColors.stickRing, size.width / 2f - 4, center, style = Stroke(width = 4f))
                val thumb = Offset(
                    center.x + thumbPos.x * (size.width / 2f - 12f),
                    center.y + thumbPos.y * (size.height / 2f - 12f)
                )
                drawCircle(TouchColors.padFace, size.width * 0.18f, thumb)
            }
            .clip(CircleShape)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val radius = size.width / 2f
                        thumbPos = event.changes.firstOrNull { it.pressed }
                            ?.let { stickPosition(it.position - Offset(radius, size.height / 2f), radius) }
                            ?: Offset.Zero
                        hold.move(thumbPos.x, thumbPos.y)
                    }
                }
            }
    )
}

private fun stickPosition(fromCenter: Offset, radius: Float): Offset {
    if (hypot(fromCenter.x, fromCenter.y) <= radius) {
        return Offset((fromCenter.x / radius).coerceIn(-1f, 1f), (fromCenter.y / radius).coerceIn(-1f, 1f))
    }
    val angle = atan2(fromCenter.y, fromCenter.x)
    return Offset(cos(angle), sin(angle))
}
