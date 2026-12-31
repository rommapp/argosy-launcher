package com.nendo.argosy.ui.primitives

import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.InOverlayPortal
import com.nendo.argosy.ui.components.LocalBackdropShade
import com.nendo.argosy.ui.components.LocalOverlayDepth
import com.nendo.argosy.ui.components.PublishOverlayDim
import com.nendo.argosy.ui.components.Scrim
import com.nendo.argosy.ui.components.overlayPanel
import com.nendo.argosy.ui.components.rememberOverlayDepth
import com.nendo.argosy.ui.input.ModalPresenceEffect
import com.nendo.argosy.ui.retro.insidePixelFrame
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import com.nendo.argosy.ui.theme.motionDuration
import com.nendo.argosy.ui.theme.overlayDim
import com.nendo.argosy.ui.theme.overlayShadow
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * What an overlay holds, which sets its container. [List] is a list of choices or actions and
 * draws as a centred modal. [Rich] is mixed controls or media and draws as a drawer on an
 * [OverlayEdge], or full screen when it wants more than the drawer share of the width.
 * [Takeover] is always full screen. [Drawer] is a system overlay, a drawer at every width.
 */
enum class OverlayTier { List, Rich, Takeover, Drawer }

/**
 * The edge a drawer overlay sits on and enters from.
 */
enum class OverlayEdge { Start, End }

/**
 * How an overlay panel is set off from what lies under it. [Modal] sits on the dim: a drop
 * shadow all round and a hairline outline. [InnerEdgeLeft] and [InnerEdgeRight] are a drawer
 * against the opposite screen edge, shadowed on that inner side alone. [None] is a takeover, or
 * a panel that is no overlay's container.
 */
enum class OverlayLift { None, Modal, InnerEdgeLeft, InnerEdgeRight }

internal enum class OverlayPlacement { Modal, Drawer, Takeover }

internal fun drawerEnterDirection(edge: OverlayEdge, rtl: Boolean): Float =
    if ((edge == OverlayEdge.End) != rtl) 1f else -1f

internal fun overlayPlacement(tier: OverlayTier, wanted: Dp, available: Dp): OverlayPlacement = when (tier) {
    OverlayTier.List -> OverlayPlacement.Modal
    OverlayTier.Takeover -> OverlayPlacement.Takeover
    OverlayTier.Drawer -> OverlayPlacement.Drawer
    OverlayTier.Rich ->
        if (wanted <= available * ComponentDefaults.Overlay.drawerMaxWidthRatio) {
            OverlayPlacement.Drawer
        } else {
            OverlayPlacement.Takeover
        }
}

internal fun overlayModalWidth(wanted: Dp, available: Dp): Dp {
    val ceiling = available * ComponentDefaults.Overlay.modalMaxWidthRatio
    return wanted.coerceIn(minOf(DimensionTokens.Layout.modalWidthMin.dp, ceiling), ceiling)
}

internal fun overlayLift(placement: OverlayPlacement, enterDirection: Float): OverlayLift = when (placement) {
    OverlayPlacement.Modal -> OverlayLift.Modal
    OverlayPlacement.Takeover -> OverlayLift.None
    OverlayPlacement.Drawer -> if (enterDirection > 0f) OverlayLift.InnerEdgeLeft else OverlayLift.InnerEdgeRight
}

private const val SHADOW_REACH_IN_BLURS = 2f

private data class OverlayPanelContext(
    val shade: Color = Color.Unspecified,
    val lift: OverlayLift = OverlayLift.None
)

private val LocalOverlayPanelContext = compositionLocalOf { OverlayPanelContext() }

private data class OverlayBackdropArgs(
    val onDismiss: (() -> Unit)?,
    val modifier: Modifier,
    val dimOf: () -> Color,
    val dimLevelOf: () -> Float,
    val depth: Int,
    val outerShade: Color,
    val contentPadding: PaddingValues,
    val content: @Composable BoxWithConstraintsScope.() -> Unit,
)

/**
 * The dim and dismiss layer of an overlay: [dim] over the whole of its host, the overlays under
 * it included, [content] centred in the host less [contentPadding], and a tap outside the
 * content calling [onDismiss]. Inside an overlay glass host it draws above the host's content.
 * It joins the overlay stack while composed and captures no input.
 */
@Composable
fun OverlayBackdrop(
    onDismiss: (() -> Unit)?,
    modifier: Modifier = Modifier,
    dim: Color = Color.Unspecified,
    contentPadding: PaddingValues = PaddingValues(),
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    val depth = rememberOverlayDepth()
    val dimColor by rememberUpdatedState(
        dim.takeOrElse { overlayDim(LocalArgosyTheme.current.isDark, depth) }
    )
    OverlayBackdropLayer(
        onDismiss = onDismiss,
        modifier = modifier,
        dimOf = remember { { dimColor } },
        dimLevelOf = remember { { if (dimColor.alpha > 0f) 1f else 0f } },
        depth = depth,
        contentPadding = contentPadding,
        content = content,
    )
}

@Composable
private fun OverlayBackdropLayer(
    onDismiss: (() -> Unit)?,
    modifier: Modifier,
    dimOf: () -> Color,
    dimLevelOf: () -> Float,
    depth: Int,
    contentPadding: PaddingValues,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    val args = OverlayBackdropArgs(
        onDismiss = onDismiss,
        modifier = modifier,
        dimOf = dimOf,
        dimLevelOf = dimLevelOf,
        depth = depth,
        outerShade = LocalBackdropShade.current,
        contentPadding = contentPadding,
        content = content,
    )
    InOverlayPortal(args) { shown -> OverlayBackdropBody(shown) }
}

@Composable
private fun OverlayBackdropBody(args: OverlayBackdropArgs) {
    val dimColor = args.dimOf()
    PublishOverlayDim(if (dimColor.alpha > 0f) args.dimLevelOf() else 0f)
    Scrim(color = dimColor, modifier = args.modifier.fillMaxSize(), depth = args.depth) {
        CompositionLocalProvider(
            LocalOverlayPanelContext provides OverlayPanelContext(args.outerShade, OverlayLift.Modal)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(args.contentPadding)
                    .clickableNoFocus(onClick = args.onDismiss ?: {}),
                contentAlignment = Alignment.Center,
                content = args.content,
            )
        }
    }
}

/**
 * The one overlay surface: dark glass of [shape], or the opaque raised surface when its overlay
 * is stacked over another. Directly inside an [OverlayBackdrop] it is a modal and takes that
 * [lift]: a drop shadow and a hairline outline. Anywhere else it has neither unless [lift] says
 * so.
 */
@Composable
fun OverlayPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(Dimens.radiusContainer),
    lift: OverlayLift = LocalOverlayPanelContext.current.lift,
    content: @Composable BoxScope.() -> Unit,
) {
    val shadow = overlayShadow(LocalArgosyTheme.current.isDark, LocalOverlayDepth.current)
    OverlayPanelSurface(
        modifier = modifier.overlayLiftShadow(lift, shape, shadow),
        shape = shape,
        lifted = lift == OverlayLift.Modal,
        framed = lift != OverlayLift.None,
        content = content,
    )
}

@Composable
private fun OverlayPanelSurface(
    modifier: Modifier,
    shape: Shape,
    lifted: Boolean,
    framed: Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    val context = LocalOverlayPanelContext.current
    Box(
        modifier = modifier
            .clip(shape)
            .overlayPanel(
                shape = shape,
                lifted = lifted,
                framed = framed,
                shade = context.shade.takeOrElse { LocalBackdropShade.current },
            )
            .then(if (framed) Modifier.insidePixelFrame() else Modifier),
    ) {
        CompositionLocalProvider(
            LocalOverlayPanelContext provides context.copy(lift = OverlayLift.None)
        ) { content() }
    }
}

internal fun Modifier.overlayLiftShadow(
    lift: OverlayLift,
    shape: Shape,
    shadow: Color,
    shownShare: () -> Float = { 1f },
    travel: Density.() -> Offset = { Offset.Zero },
): Modifier {
    if (lift == OverlayLift.None || PixelLook.isOn) return this
    return drawWithCache {
        val blur = ComponentDefaults.Overlay.shadowBlurDp.dp.toPx()
        val drop = if (lift == OverlayLift.Modal) ComponentDefaults.Overlay.shadowOffsetYDp.dp.toPx() else 0f
        val reach = blur * SHADOW_REACH_IN_BLURS
        val outline = shape.createOutline(size, layoutDirection, this)
        val paint = Paint()
        paint.color = shadow
        paint.asFrameworkPaint().maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        val clipLeft = if (lift == OverlayLift.InnerEdgeRight) size.width else -reach
        val clipRight = if (lift == OverlayLift.InnerEdgeLeft) 0f else size.width + reach
        onDrawBehind {
            val shown = shownShare()
            if (shown > 0f) {
                paint.alpha = shadow.alpha * shown
                val moved = travel()
                translate(moved.x, moved.y) {
                    clipRect(clipLeft, -reach, clipRight, size.height + reach + drop) {
                        translate(top = drop) {
                            drawIntoCanvas { canvas -> canvas.drawOutline(outline, paint) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The container of every modal, drawer and takeover, picked by [tier]; [maxWidth] caps a modal
 * and sizes a drawer on [edge]. It joins the overlay stack while shown, which sets its paint and
 * dim. [marksModalPresence] gates the app-wide shortcuts only, and is off on the overlays those
 * shortcuts toggle. It captures no input and is paired with an input handler.
 */
@Composable
fun Overlay(
    onDismiss: (() -> Unit)?,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    tier: OverlayTier = OverlayTier.List,
    maxWidth: Dp = Dimens.modalWidthLg,
    fillHeight: Boolean = false,
    dim: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(),
    edge: OverlayEdge = OverlayEdge.End,
    marksModalPresence: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    if (visible && marksModalPresence) ModalPresenceEffect()
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(visible) { entered = visible }
    val shown = visible && entered
    val fadeState = animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(motionDuration(ComponentDefaults.Overlay.fadeMs), easing = LinearEasing),
        label = "overlay-fade",
    )
    val fade by fadeState
    val slideState = animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(motionDuration(ComponentDefaults.Overlay.slideMs), easing = Motion.argosyEase),
        label = "overlay-slide",
    )
    if (!visible && fade == 0f) return

    val wanted = if (PixelLook.isOn) maxWidth + Dimens.spacingMd else maxWidth
    val depth = rememberOverlayDepth()
    val isDark = LocalArgosyTheme.current.isDark
    val fullDim = overlayDim(isDark, depth)
    val shadow = overlayShadow(isDark, depth)
    val enterDirection = drawerEnterDirection(edge, LocalLayoutDirection.current == LayoutDirection.Rtl)
    OverlayBackdropLayer(
        onDismiss = onDismiss.takeIf { visible },
        modifier = modifier,
        dimOf = remember(dim, fullDim, fadeState) {
            { if (dim) fullDim.copy(alpha = fullDim.alpha * fadeState.value) else Color.Transparent }
        },
        dimLevelOf = remember(dim, fadeState) { { if (dim) fadeState.value else 0f } },
        depth = depth,
        contentPadding = contentPadding,
    ) {
        val availableWidth = this.maxWidth
        val availableHeight = this.maxHeight
        val placement = overlayPlacement(tier, wanted, availableWidth)
        val sizing = when (placement) {
            OverlayPlacement.Modal -> Modifier
                .widthIn(max = overlayModalWidth(wanted, availableWidth))
                .then(
                    if (fillHeight) {
                        Modifier.fillMaxHeight()
                    } else {
                        Modifier.heightIn(max = availableHeight * ComponentDefaults.Overlay.modalMaxHeightRatio)
                    }
                )
            OverlayPlacement.Drawer -> Modifier
                .align(if (edge == OverlayEdge.Start) Alignment.CenterStart else Alignment.CenterEnd)
                .width(wanted)
                .fillMaxHeight()
            OverlayPlacement.Takeover -> Modifier.fillMaxSize()
        }
        val shape = if (placement == OverlayPlacement.Modal) {
            RoundedCornerShape(Dimens.radiusContainer)
        } else {
            RectangleShape
        }
        val travel: Density.() -> Offset = remember(placement, enterDirection, slideState) {
            {
                val left = 1f - slideState.value
                when (placement) {
                    OverlayPlacement.Modal ->
                        Offset(0f, left * ComponentDefaults.Overlay.modalEnterOffsetDp.dp.toPx())
                    OverlayPlacement.Drawer ->
                        Offset(enterDirection * left * ComponentDefaults.Overlay.drawerEnterOffsetDp.dp.toPx(), 0f)
                    OverlayPlacement.Takeover -> Offset.Zero
                }
            }
        }
        Box(
            modifier = sizing.overlayLiftShadow(
                lift = overlayLift(placement, enterDirection),
                shape = shape,
                shadow = shadow,
                shownShare = { fadeState.value },
                travel = travel,
            ),
            propagateMinConstraints = true,
        ) {
            OverlayPanelSurface(
                modifier = Modifier
                    .graphicsLayer {
                        alpha = fadeState.value
                        val moved = travel()
                        translationX = moved.x
                        translationY = moved.y
                    }
                    .clickableNoFocus(enabled = visible) {},
                shape = shape,
                lifted = placement == OverlayPlacement.Modal,
                framed = placement != OverlayPlacement.Takeover,
                content = content,
            )
        }
    }
}
