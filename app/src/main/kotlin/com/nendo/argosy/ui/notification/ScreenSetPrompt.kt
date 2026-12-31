package com.nendo.argosy.core.notification

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Monitor
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.OverlayPlacement
import com.nendo.argosy.ui.common.edgeClearance
import com.nendo.argosy.ui.common.overlayAlignment
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

const val SCREEN_SET_PROMPT_MS = 5000L

private const val PROMPT_TICK_MS = 50L

/**
 * Offers the display setup screen for a set of panels the device has not seen before, for as long
 * as the countdown runs, at [placement]. The prompt never blocks: the layout it is offering to
 * change has already been applied, so ignoring it leaves the device on the built-in-primary
 * default. It leaves from its last placement when [placement] turns null with [visible].
 */
@Composable
fun ScreenSetPrompt(
    visible: Boolean,
    placement: OverlayPlacement?,
    modifier: Modifier = Modifier
) {
    var lastPlacement by remember { mutableStateOf(placement) }
    SideEffect { if (placement != null) lastPlacement = placement }
    val shownPlacement = placement ?: lastPlacement ?: return
    val corner = shownPlacement.corner
    val edgeSign = if (corner.isStart == (LocalLayoutDirection.current == LayoutDirection.Rtl)) 1 else -1
    var remaining by remember(visible) { mutableFloatStateOf(1f) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        val started = System.currentTimeMillis()
        while (remaining > 0f) {
            kotlinx.coroutines.delay(PROMPT_TICK_MS)
            val elapsed = System.currentTimeMillis() - started
            remaining = (1f - elapsed.toFloat() / SCREEN_SET_PROMPT_MS).coerceAtLeast(0f)
        }
    }

    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = visible

    Box(modifier = modifier.fillMaxSize().padding(shownPlacement.edgeClearance())) {
        AnimatedVisibility(
            visibleState = visibleState,
            enter = slideInHorizontally(initialOffsetX = { edgeSign * it }) +
                fadeIn(animationSpec = tween(Motion.durationSlide)) +
                scaleIn(
                    initialScale = 0.92f,
                    animationSpec = spring(dampingRatio = 0.7f, stiffness = 400f)
                ),
            exit = slideOutHorizontally(targetOffsetX = { edgeSign * it / 3 }) +
                fadeOut(animationSpec = tween(Motion.durationMicro)) +
                scaleOut(targetScale = 0.95f),
            modifier = Modifier
                .align(corner.overlayAlignment)
                .padding(Dimens.spacingMd)
        ) {
            PromptBar(remaining = remaining)
        }
    }
}

@Composable
private fun PromptBar(remaining: Float) {
    val theme = LocalArgosyTheme.current
    val accent = theme.accent
    val type = LocalArgosyType.current
    val baseColor = theme.surfaceOverlay.copy(alpha = ComponentDefaults.Notification.surfaceAlpha)
    val backgroundColor = accent.copy(alpha = ComponentDefaults.Notification.tintAlpha).compositeOver(baseColor)
    val fraction by animateFloatAsState(targetValue = remaining, label = "screenSetPromptCountdown")

    Column(
        modifier = Modifier
            .widthIn(max = Dimens.modalWidth - Dimens.headerHeight + Dimens.spacingSm)
            .clip(RoundedCornerShape(Dimens.radiusContainer))
            .background(backgroundColor)
            .padding(Dimens.spacingSm)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.Monitor,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(Dimens.iconMd)
            )

            Spacer(modifier = Modifier.width(Dimens.spacingSm))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.notif_new_display_title),
                    style = type.body,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.textPrimary,
                    maxLines = 1
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InputGlyph(button = InputButton.X, tint = accent)
                    Spacer(modifier = Modifier.width(Dimens.spacingXs))
                    Text(
                        text = stringResource(R.string.notif_new_display_action),
                        style = type.caption,
                        color = theme.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.size(Dimens.spacingXs))

        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.spacingXs)) {
            ArgosyProgressBar(progress = fraction, tint = accent)
        }
    }
}
