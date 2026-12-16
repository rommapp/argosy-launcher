package com.nendo.argosy.ui.components.launch

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import com.nendo.argosy.ui.common.expandingRect
import com.nendo.argosy.ui.theme.Dimens
import kotlin.math.roundToInt

/**
 * A box laid out at [bounds] (root coordinates) at [expansion] 0 that grows to fill this layout at
 * 1, its corners squaring as it grows. [content] is measured at the box's size on every frame.
 */
@Composable
fun LaunchHeroBackdrop(
    bounds: Rect,
    expansion: () -> Float,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val radiusPx = with(LocalDensity.current) { Dimens.radiusContainer.toPx() }
    var rootOffset by remember { mutableStateOf(Offset.Zero) }
    Box(modifier.fillMaxSize().onGloballyPositioned { rootOffset = it.positionInRoot() }) {
        Box(
            modifier = Modifier
                .layout { measurable, constraints ->
                    val rect = expandingRect(
                        bounds.translate(-rootOffset),
                        Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()),
                        expansion()
                    )
                    val placeable = measurable.measure(
                        Constraints.fixed(
                            rect.width.roundToInt().coerceAtLeast(0),
                            rect.height.roundToInt().coerceAtLeast(0)
                        )
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.place(rect.left.roundToInt(), rect.top.roundToInt())
                    }
                }
                .graphicsLayer {
                    shape = RoundedCornerShape(radiusPx * (1f - expansion()))
                    clip = true
                },
            content = content
        )
    }
}
