package com.nendo.argosy.ui.primitives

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.InOverlayPortal
import com.nendo.argosy.ui.components.LocalBackdropShade
import com.nendo.argosy.ui.components.PublishOverlayDim
import com.nendo.argosy.ui.components.Scrim
import com.nendo.argosy.ui.components.opensOverModal
import com.nendo.argosy.ui.components.overlayPanel
import com.nendo.argosy.ui.input.ModalPresenceEffect
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import com.nendo.argosy.ui.theme.motionDuration
import com.nendo.argosy.ui.theme.overlayDim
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

private data class OverlayPanelContext(val shade: Color, val opensOverModal: Boolean)

private val LocalOverlayPanelContext = compositionLocalOf<OverlayPanelContext?> { null }

private data class OverlayBackdropArgs(
    val onDismiss: (() -> Unit)?,
    val modifier: Modifier,
    val dimOf: () -> Color,
    val dimLevelOf: () -> Float,
    val overModal: Boolean,
    val outerShade: Color,
    val contentPadding: PaddingValues,
    val content: @Composable BoxWithConstraintsScope.() -> Unit,
)

/**
 * The dim and dismiss layer of an overlay: [dim] over the whole screen, [content] centred in the
 * screen less [contentPadding], and a tap outside the content calling [onDismiss]. Inside an
 * overlay glass host it draws above the host's content. It captures no input.
 */
@Composable
fun OverlayBackdrop(
    onDismiss: (() -> Unit)?,
    modifier: Modifier = Modifier,
    dim: Color = Color.Unspecified,
    contentPadding: PaddingValues = PaddingValues(),
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    val overModal = opensOverModal()
    val dimColor by rememberUpdatedState(
        dim.takeOrElse { overlayDim(LocalArgosyTheme.current.isDark, overModal) }
    )
    OverlayBackdropLayer(
        onDismiss = onDismiss,
        modifier = modifier,
        dimOf = remember { { dimColor } },
        dimLevelOf = remember { { if (dimColor.alpha > 0f) 1f else 0f } },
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
    contentPadding: PaddingValues,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    val args = OverlayBackdropArgs(
        onDismiss = onDismiss,
        modifier = modifier,
        dimOf = dimOf,
        dimLevelOf = dimLevelOf,
        overModal = opensOverModal(),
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
    Scrim(color = dimColor, modifier = args.modifier.fillMaxSize(), overModal = args.overModal) {
        CompositionLocalProvider(
            LocalOverlayPanelContext provides OverlayPanelContext(args.outerShade, args.overModal)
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
 * The one overlay surface: dark glass of [shape] with no outline. Inside an [OverlayBackdrop] it
 * takes that overlay's fallbacks (opaque when opened over a modal).
 */
@Composable
fun OverlayPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(Dimens.radiusContainer),
    content: @Composable BoxScope.() -> Unit,
) {
    val context = LocalOverlayPanelContext.current
    Box(
        modifier = modifier
            .clip(shape)
            .overlayPanel(
                shape = shape,
                opensOverModal = context?.opensOverModal == true,
                shade = context?.shade ?: LocalBackdropShade.current,
            ),
        content = content,
    )
}

/**
 * The overlay container every modal, drawer panel and takeover draws in. [tier] picks the
 * container and [maxWidth] is the width the content wants: the cap of a modal, the width of a
 * drawer, which sits on [edge]. A modal is capped at a share of the screen height unless
 * [fillHeight]. It marks modal presence while [visible] unless [marksModalPresence] is off, and
 * captures no input; the caller pairs it with an input handler.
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
    val slide by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(motionDuration(ComponentDefaults.Overlay.slideMs), easing = Motion.argosyEase),
        label = "overlay-slide",
    )
    if (!visible && fade == 0f) return

    val wanted = maxWidth
    val overModal = opensOverModal()
    val fullDim = overlayDim(LocalArgosyTheme.current.isDark, overModal)
    val enterDirection = drawerEnterDirection(edge, LocalLayoutDirection.current == LayoutDirection.Rtl)
    OverlayBackdropLayer(
        onDismiss = onDismiss.takeIf { visible },
        modifier = modifier,
        dimOf = remember(dim, fullDim, fadeState) {
            { if (dim) fullDim.copy(alpha = fullDim.alpha * fadeState.value) else Color.Transparent }
        },
        dimLevelOf = remember(dim, fadeState) { { if (dim) fadeState.value else 0f } },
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
        OverlayPanel(
            modifier = sizing
                .graphicsLayer {
                    alpha = fade
                    val travel = 1f - slide
                    when (placement) {
                        OverlayPlacement.Modal ->
                            translationY = travel * ComponentDefaults.Overlay.modalEnterOffsetDp.dp.toPx()
                        OverlayPlacement.Drawer ->
                            translationX = enterDirection * travel *
                                ComponentDefaults.Overlay.drawerEnterOffsetDp.dp.toPx()
                        OverlayPlacement.Takeover -> Unit
                    }
                }
                .clickableNoFocus(enabled = visible) {},
            shape = if (placement == OverlayPlacement.Modal) {
                RoundedCornerShape(Dimens.radiusContainer)
            } else {
                RectangleShape
            },
            content = content,
        )
    }
}
