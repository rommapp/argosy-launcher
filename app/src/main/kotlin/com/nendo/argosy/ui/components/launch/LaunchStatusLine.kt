package com.nendo.argosy.ui.components.launch

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nendo.argosy.ui.common.OverlayPlacement
import com.nendo.argosy.ui.common.edgeClearance
import com.nendo.argosy.ui.common.overlayAlignment
import com.nendo.argosy.ui.components.chromeTextStyle
import com.nendo.argosy.ui.components.frostedSurface
import com.nendo.argosy.ui.components.frostedVisualChromeHeight
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.TypographyTokens
import com.nendo.argosy.ui.theme.reducedMotion
import kotlin.math.roundToInt

private val Spec = ComponentDefaults.LaunchStatus
private val Chrome = ComponentDefaults.FrostedSurface

/**
 * One line of launch status in a status-capsule pill at [placement]: a spinner and the [phase]'s
 * text, rewritten in place as the phase changes. Shows while [phase] is non-null; the pill leaves
 * from its last placement when [placement] turns null with it.
 */
@Composable
fun LaunchStatusLine(
    phase: LaunchStatusPhase?,
    placement: OverlayPlacement?,
    modifier: Modifier = Modifier
) {
    var lastPhase by remember { mutableStateOf(phase) }
    var lastPlacement by remember { mutableStateOf(placement) }
    SideEffect {
        if (phase != null) lastPhase = phase
        if (placement != null) lastPlacement = placement
    }
    val shownPhase = phase ?: lastPhase ?: return
    val shownPlacement = placement ?: lastPlacement ?: return
    val corner = shownPlacement.corner
    val reduced = reducedMotion()
    val density = LocalDensity.current
    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = phase != null

    Box(modifier = modifier.fillMaxSize().padding(shownPlacement.edgeClearance())) {
        AnimatedVisibility(
            visibleState = visibleState,
            enter = statusEnter(reduced, corner.isTop, density),
            exit = statusExit(reduced, corner.isTop, density),
            modifier = Modifier
                .align(corner.overlayAlignment)
                .padding(Dimens.spacingMd)
        ) {
            StatusPill(phase = shownPhase, reduced = reduced)
        }
    }
}

@Composable
private fun StatusPill(phase: LaunchStatusPhase, reduced: Boolean) {
    val scale = LocalUiScale.current.scale
    val color = MaterialTheme.colorScheme.onSurface
    val textStyle = chromeTextStyle(
        MaterialTheme.typography.titleMedium,
        TypographyTokens.titleMedium,
        Chrome.chromeFontSizeSp.sp
    )
    Row(
        modifier = Modifier
            .heightIn(min = frostedVisualChromeHeight)
            .frostedSurface()
            .padding(horizontal = Chrome.statusPaddingHorizontalDp.dp * scale, vertical = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(Dimens.iconSm),
            color = color,
            strokeWidth = Spec.spinnerStrokeDp.dp
        )
        AnimatedContent(
            targetState = phase,
            transitionSpec = {
                val swap = tween<Float>(Spec.textSwapMs, easing = Motion.standardEase)
                (fadeIn(swap) togetherWith fadeOut(swap)).using(
                    SizeTransform(clip = false) { _, _ ->
                        if (reduced) snap() else tween(Spec.textSwapMs, easing = Motion.standardEase)
                    }
                )
            },
            contentAlignment = Alignment.CenterStart,
            label = "launchStatusText"
        ) { shown ->
            Text(
                text = stringResource(shown.labelRes),
                style = textStyle,
                color = color,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun statusEnter(reduced: Boolean, fromTop: Boolean, density: Density): EnterTransition {
    if (reduced) return fadeIn(tween(Spec.fadeMs))
    val offset = edgeOffsetPx(fromTop, density)
    return fadeIn(tween(Spec.fadeMs, easing = Motion.emphasizedDecelerate)) +
        slideInVertically(tween(Spec.fadeMs, easing = Motion.emphasizedDecelerate)) { offset }
}

private fun statusExit(reduced: Boolean, fromTop: Boolean, density: Density): ExitTransition {
    if (reduced) return fadeOut(tween(Spec.fadeMs))
    val offset = edgeOffsetPx(fromTop, density)
    return fadeOut(tween(Spec.fadeMs, easing = Motion.emphasizedAccelerate)) +
        slideOutVertically(tween(Spec.fadeMs, easing = Motion.emphasizedAccelerate)) { offset }
}

private fun edgeOffsetPx(fromTop: Boolean, density: Density): Int {
    val px = with(density) { Spec.enterOffsetDp.dp.toPx() }.roundToInt()
    return if (fromTop) -px else px
}
