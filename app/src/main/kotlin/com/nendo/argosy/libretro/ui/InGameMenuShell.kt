package com.nendo.argosy.libretro.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.Scrim
import com.nendo.argosy.ui.components.overlayPanel
import com.nendo.argosy.ui.components.rememberOverlayDepth
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.retro.insidePixelFrame
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.primitives.OverlayLift
import com.nendo.argosy.ui.primitives.overlayLiftShadow
import com.nendo.argosy.ui.theme.overlayDim
import com.nendo.argosy.ui.theme.overlayShadow
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import com.nendo.argosy.ui.theme.gripReserveBottomInset
import com.nendo.argosy.ui.theme.motionSpec
import com.nendo.argosy.ui.util.clickableNoFocus

internal val LocalInGameLiveScrim = compositionLocalOf<MutableState<Boolean>?> { null }

internal val LocalInGameMenuAtEnd = compositionLocalOf<MutableState<Boolean>?> { null }

internal val LocalInGameMenuUnderlay = compositionLocalOf<(@Composable () -> Unit)?> { null }

private class SectionHandlerSlot {
    var handler: InputHandler? = null
}

internal fun inGameMenuRailWidth(panelWidth: Dp): Dp {
    val rail = DimensionTokens.Layout.inGameMenuRailWidth.dp
    return if (panelWidth - rail >= DimensionTokens.Layout.inGameMenuSectionMinWidth.dp) rail else 0.dp
}

@Composable
internal fun InGameMenuPanel(
    menuItems: List<Pair<Int, InGameMenuAction>>,
    openSection: InGameMenuSection?,
    condensedWidth: Dp,
    listHandler: InputHandler,
    onFocusChange: (Int) -> Unit,
    onAction: (InGameMenuAction) -> Unit,
    onCloseSection: () -> Unit,
    list: @Composable (collapsed: Boolean) -> Unit,
    sectionContent: @Composable (InGameMenuSection) -> InputHandler
): InputHandler {
    val currentOpenSection = rememberUpdatedState(openSection)
    val currentOnFocusChange = rememberUpdatedState(onFocusChange)
    val currentOnAction = rememberUpdatedState(onAction)
    val currentOnCloseSection = rememberUpdatedState(onCloseSection)

    LaunchedEffect(openSection, menuItems) {
        val action = openSection?.action ?: return@LaunchedEffect
        val index = menuItems.indexOfFirst { it.second == action }
        if (index >= 0) currentOnFocusChange.value(index)
    }

    val uiScale = LocalUiScale.current
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val broadWidthPct = if (uiScale.aspectRatioClass.isWide) {
        DimensionTokens.Layout.inGameMenuBroadWidthPctWide
    } else {
        DimensionTokens.Layout.inGameMenuBroadWidthPct
    }
    val collapsed = openSection != null
    val broadWidth = screenWidth * (broadWidthPct / 100f)
    val panelWidth by animateDpAsState(
        targetValue = if (collapsed) broadWidth else condensedWidth,
        animationSpec = motionSpec(tween(Motion.durationSlide, easing = Motion.argosyEase)),
        label = "inGameMenuPanelWidth"
    )
    val listWidth by animateDpAsState(
        targetValue = if (collapsed) inGameMenuRailWidth(broadWidth) else condensedWidth,
        animationSpec = motionSpec(tween(Motion.durationSlide, easing = Motion.argosyEase)),
        label = "inGameMenuListWidth"
    )

    val theme = LocalArgosyTheme.current
    val depth = rememberOverlayDepth()
    val overlayColor = overlayDim(theme.isDark, depth)
    val panelShape = RoundedCornerShape(topEnd = Dimens.radiusContainer, bottomEnd = Dimens.radiusContainer)

    val sectionSlot = remember { SectionHandlerSlot() }
    if (openSection == null) sectionSlot.handler = null
    val liveScrim = remember { mutableStateOf(false) }
    val menuAtEndRequest = remember { mutableStateOf(false) }
    val atEnd = collapsed && menuAtEndRequest.value
    val currentAtEnd = rememberUpdatedState(atEnd)
    val outerDirection = LocalLayoutDirection.current
    val panelDirection = when {
        !atEnd -> outerDirection
        outerDirection == LayoutDirection.Ltr -> LayoutDirection.Rtl
        else -> LayoutDirection.Ltr
    }
    val scrimAlpha by animateFloatAsState(
        targetValue = if (collapsed && liveScrim.value) ComponentDefaults.Overlay.liveDimAlpha else overlayColor.alpha,
        animationSpec = motionSpec(tween(Motion.durationContent)),
        label = "inGameMenuScrim"
    )

    Scrim(
        color = overlayColor.copy(alpha = scrimAlpha),
        depth = depth,
        modifier = Modifier
            .fillMaxSize()
            .clickableNoFocus {
                if (currentOpenSection.value != null) {
                    currentOnCloseSection.value()
                } else {
                    currentOnAction.value(InGameMenuAction.Resume)
                }
            },
        contentAlignment = if (atEnd) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        LocalInGameMenuUnderlay.current?.let { underlay ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val covered = panelWidth.toPx()
                        val left = if (atEnd) 0f else covered
                        val right = if (atEnd) size.width - covered else size.width
                        clipRect(left = left, right = right) { this@drawWithContent.drawContent() }
                    }
            ) { underlay() }
        }
        CompositionLocalProvider(LocalLayoutDirection provides panelDirection) {
            Row(
                modifier = Modifier
                    .padding(bottom = gripReserveBottomInset())
                    .width(panelWidth)
                    .fillMaxHeight()
                    .overlayLiftShadow(
                        if (atEnd) OverlayLift.InnerEdgeLeft else OverlayLift.InnerEdgeRight,
                        panelShape,
                        overlayShadow(theme.isDark, depth)
                    )
                    .clip(panelShape)
                    .overlayPanel(shape = panelShape, framed = true)
                    .insidePixelFrame()
                    .clickableNoFocus {}
                    .focusProperties { canFocus = false }
            ) {
                Box(
                    modifier = Modifier
                        .width(listWidth)
                        .fillMaxHeight()
                        .clipToBounds()
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides outerDirection) {
                        list(collapsed)
                    }
                }
                if (openSection != null) {
                    if (listWidth > 0.dp) VerticalDivider(color = theme.hairlineLow)
                    val contentAlpha = remember(openSection) { Animatable(0f) }
                    val contentFade = motionSpec(tween<Float>(Motion.durationContent))
                    LaunchedEffect(openSection) {
                        contentAlpha.animateTo(1f, contentFade)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer { alpha = contentAlpha.value }
                    ) {
                        CompositionLocalProvider(
                            LocalLayoutDirection provides outerDirection,
                            LocalInGameLiveScrim provides liveScrim,
                            LocalInGameMenuAtEnd provides menuAtEndRequest
                        ) {
                            sectionSlot.handler = key(openSection) { sectionContent(openSection) }
                        }
                    }
                }
            }
        }
    }

    val shellHandler = remember {
        object : InputHandler {
            private fun forward(block: (InputHandler) -> InputResult): InputResult =
                sectionSlot.handler?.let(block) ?: InputResult.HANDLED

            private fun forwardOrClose(block: (InputHandler) -> InputResult): InputResult {
                if (!forward(block).handled) currentOnCloseSection.value()
                return InputResult.HANDLED
            }

            override fun onUp(): InputResult = forward { it.onUp() }
            override fun onDown(): InputResult = forward { it.onDown() }
            override fun onLeft(): InputResult =
                if (currentAtEnd.value) forward { it.onLeft() } else forwardOrClose { it.onLeft() }
            override fun onRight(): InputResult =
                if (currentAtEnd.value) forwardOrClose { it.onRight() } else forward { it.onRight() }
            override fun onConfirm(): InputResult = forward { it.onConfirm() }
            override fun onBack(): InputResult = forwardOrClose { it.onBack() }
            override fun onMenu(): InputResult = forward { it.onMenu() }
            override fun onSecondaryAction(): InputResult = forward { it.onSecondaryAction() }
            override fun onContextMenu(): InputResult = forward { it.onContextMenu() }
            override fun onPrevSection(): InputResult = forward { it.onPrevSection() }
            override fun onNextSection(): InputResult = forward { it.onNextSection() }
            override fun onPrevTrigger(): InputResult = forward { it.onPrevTrigger() }
            override fun onNextTrigger(): InputResult = forward { it.onNextTrigger() }
            override fun onSelect(): InputResult = forward { it.onSelect() }
            override fun onLeftStickClick(): InputResult = forward { it.onLeftStickClick() }
            override fun onRightStickClick(): InputResult = forward { it.onRightStickClick() }
            override fun onLongConfirm(): InputResult = forward { it.onLongConfirm() }
            override fun onLongSelect(): InputResult = forward { it.onLongSelect() }
        }
    }

    return if (openSection == null) listHandler else shellHandler
}
