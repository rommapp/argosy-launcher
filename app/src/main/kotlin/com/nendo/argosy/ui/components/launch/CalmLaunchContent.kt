package com.nendo.argosy.ui.components.launch

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import coil.compose.AsyncImage
import com.nendo.argosy.data.preferences.BoxArtShape
import com.nendo.argosy.domain.model.LaunchProgress
import com.nendo.argosy.ui.common.nativeCover
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.common.rememberResolvedCoverPath
import com.nendo.argosy.ui.components.LaunchCancelButton
import com.nendo.argosy.ui.retro.RetroLaunchCard
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private val Defaults = ComponentDefaults.LaunchOverlay

/**
 * The quiet launch column: cover art, title and Cancel at equal spacing. A failure line fades in
 * once [LaunchOverlayState] reports one. Cancel's slot is always held, empty once the launch
 * cannot be cancelled. [coverPath] stands in for the game's art where no image cache resolves it.
 */
@Composable
fun CalmLaunchContent(
    progress: LaunchProgress,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    coverPath: String? = null
) {
    val ui = LaunchOverlayState.from(
        progress = progress,
        reducedMotion = reducedMotion(),
        reflowMs = Defaults.reflowMs,
        statusFadeMs = Defaults.statusFadeMs,
        statusFadeDelayMs = Defaults.statusFadeDelayMs
    )

    val resolvedCover = progress.gameId?.let { rememberResolvedCoverPath(it, coverPath) } ?: coverPath
    val cover = rememberFileImageModel(resolvedCover)
    val hasArt = cover != null
    val shownCover = rememberLastShown(cover, hasArt)
    val shownCoverPath = rememberLastShown(resolvedCover, hasArt)
    var artBitmap by remember(progress.gameId) { mutableStateOf<Bitmap?>(null) }
    val artColor = rememberArtGlowColor(artBitmap)
    val title = progress.gameTitle
    val hasLead = hasArt || title != null
    val gap = Dimens.spacingLg
    val enter = reflowEnter(ui)
    val exit = reflowExit(ui)
    val cancelAlpha by animateFloatAsState(
        targetValue = if (ui.cancellable) 1f else 0f,
        animationSpec = tween(durationMillis = ui.statusFadeMs, easing = Motion.argosyEase),
        label = "launchCancelFade"
    )
    if (PixelLook.isOn) {
        RetroLaunchCard(coverPath = resolvedCover, title = title, modifier = modifier) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(gap)) {
                ui.failureLine?.let { FailureLine(it) }
                Box(Modifier.alpha(cancelAlpha)) { LaunchCancelButton(onClick = { if (ui.cancellable) onCancel() }) }
            }
        }
        return
    }

    BoxWithConstraints(modifier = modifier) {
        val artHeight = min(Defaults.artHeightDp.dp, maxHeight * Defaults.artHeightRatio)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = Dimens.spacingXl)
        ) {
            AnimatedVisibility(visible = hasArt, enter = enter, exit = exit) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AsyncImage(
                        model = shownCover,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onSuccess = { state ->
                            artBitmap = (state.result.drawable as? BitmapDrawable)?.bitmap
                        },
                        modifier = Modifier
                            .height(artHeight)
                            .aspectRatio(BoxArtShape.TALL.aspectRatio, matchHeightConstraintsFirst = true)
                            .nativeCover(shownCoverPath, progress.gameId)
                            .launchBreathGlow(artColor, progress.gameId)
                            .clip(RoundedCornerShape(Dimens.radiusContainer))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                    if (title != null) Spacer(Modifier.height(gap))
                }
            }
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = Defaults.titleMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val failureShown = ui.failureLine != null
            val failureLine = rememberLastShown(ui.failureLine, failureShown)
            AnimatedVisibility(visible = failureShown, enter = enter, exit = exit) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (hasLead) Spacer(Modifier.height(gap))
                    failureLine?.let { FailureLine(it) }
                    if (!hasLead) Spacer(Modifier.height(gap))
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.alpha(cancelAlpha)
            ) {
                if (hasLead) Spacer(Modifier.height(gap))
                LaunchCancelButton(onClick = { if (ui.cancellable) onCancel() })
            }
        }
    }
}

@Composable
private fun FailureLine(@StringRes line: Int) {
    Text(
        text = stringResource(line),
        style = MaterialTheme.typography.bodyMedium,
        color = LocalArgosyTheme.current.statusWarning,
        textAlign = TextAlign.Center
    )
}

@Composable
internal fun <T> rememberLastShown(value: T, shown: Boolean): T {
    var last by remember { mutableStateOf(value) }
    SideEffect { if (shown) last = value }
    return if (shown) value else last
}

private fun reflowEnter(ui: CalmLaunchUi): EnterTransition =
    expandVertically(
        animationSpec = tween(durationMillis = ui.reflowMs, easing = Motion.argosyEase),
        expandFrom = Alignment.Top
    ) + fadeIn(
        animationSpec = tween(
            durationMillis = ui.statusFadeMs,
            delayMillis = ui.statusFadeDelayMs,
            easing = Motion.argosyEase
        )
    )

private fun reflowExit(ui: CalmLaunchUi): ExitTransition =
    fadeOut(
        animationSpec = tween(durationMillis = ui.statusFadeMs, easing = Motion.argosyEase)
    ) + shrinkVertically(
        animationSpec = tween(
            durationMillis = ui.reflowMs,
            delayMillis = (ui.statusFadeDelayMs + ui.statusFadeMs - ui.reflowMs).coerceAtLeast(0),
            easing = Motion.argosyEase
        ),
        shrinkTowards = Alignment.Top
    )
