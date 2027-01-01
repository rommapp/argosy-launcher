package com.nendo.argosy.libretro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Warning
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationDuration
import com.nendo.argosy.ui.notification.noticeAlphaSpec
import com.nendo.argosy.ui.theme.ArgosyDarkTheme
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.MotionTokens
import com.nendo.argosy.ui.theme.reducedMotion
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * [connected] false means no session counts for this launch, and [isVersionSupported] false that
 * RetroAchievements knows the game but not this version of its ROM.
 */
data class RAConnectionInfo(
    val isHardcore: Boolean,
    val earnedCount: Int,
    val totalCount: Int,
    val connected: Boolean = true,
    val isVersionSupported: Boolean = true
)

private val RA_NOTICE_MS = NotificationDuration.MEDIUM.ms
private val RA_NOTICE_EXIT_MS = maxOf(MotionTokens.Tween.noticeRevealMs, Motion.durationContent).toLong()

/**
 * The RetroAchievements notices of a running game, stacked at the caller's anchor: the connection
 * banner over the unlock in the same form. Each shows for [NotificationDuration.MEDIUM] and calls
 * its dismiss callback once its exit has finished.
 */
@Composable
fun RANoticeStack(
    connectionInfo: RAConnectionInfo?,
    onConnectionDismissed: () -> Unit,
    unlock: AchievementUnlock?,
    onUnlockDismissed: () -> Unit,
    modifier: Modifier = Modifier,
    isSecondaryDisplay: Boolean = false
) {
    if (connectionInfo == null && unlock == null) return
    ArgosyDarkTheme(isSecondaryDisplay = isSecondaryDisplay) {
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            connectionInfo?.let { RAConnectionNotice(info = it, onDismissed = onConnectionDismissed) }
            unlock?.let { RAUnlockNotice(unlock = it, onDismissed = onUnlockDismissed) }
        }
    }
}

@Composable
private fun rememberNoticeVisibility(key: Any, onDismissed: () -> Unit): Boolean {
    val dismissed by rememberUpdatedState(onDismissed)
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(key) {
        visible = true
        delay(RA_NOTICE_MS)
        visible = false
        delay(RA_NOTICE_EXIT_MS)
        dismissed()
    }
    return visible
}

@Composable
private fun RAConnectionNotice(info: RAConnectionInfo, onDismissed: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val tint = when {
        !info.connected -> theme.statusWarning
        info.isHardcore -> ColorTokens.Domain.AchievementTier.hardcore
        else -> theme.statusGood
    }
    RANoticeBanner(
        visible = rememberNoticeVisibility(info, onDismissed),
        tint = tint,
        countdownKey = null,
        text = RANoticeText(
            title = stringResource(
                if (info.connected) R.string.ingame_raconnect_title else R.string.ingame_raconnect_unavailable_title
            ),
            statusWord = stringResource(
                when {
                    !info.isVersionSupported -> R.string.ingame_raconnect_version_unsupported
                    info.isHardcore -> R.string.ingame_raconnect_hardcore
                    else -> R.string.ingame_raconnect_casual
                }
            ),
            fact = if (info.totalCount > 0) {
                stringResource(R.string.ingame_raconnect_earned, info.earnedCount, info.totalCount)
            } else {
                null
            }
        ),
        picture = RANoticePicture(if (info.connected) Icons.Filled.Check else Icons.Filled.Warning)
    ) {
        Icon(
            imageVector = if (info.connected) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(Dimens.iconMd)
        )
    }
}

@Composable
private fun RAUnlockNotice(unlock: AchievementUnlock, onDismissed: () -> Unit) {
    val tint = if (unlock.isHardcore) {
        ColorTokens.Domain.AchievementTier.hardcore
    } else {
        ColorTokens.Domain.AchievementTier.softcore
    }
    RANoticeBanner(
        visible = rememberNoticeVisibility(unlock.id, onDismissed),
        tint = tint,
        countdownKey = unlock.id,
        text = RANoticeText(
            title = unlock.title,
            statusWord = stringResource(
                if (unlock.isHardcore) R.string.ingame_ra_unlock_hardcore else R.string.ingame_ra_unlock_unlocked
            ),
            fact = pluralStringResource(R.plurals.ingame_ra_unlock_points, unlock.points, unlock.points)
        ),
        picture = RANoticePicture(Icons.Filled.EmojiEvents, unlock.badgeUrl)
    ) {
        RAUnlockBadge(badgeUrl = unlock.badgeUrl, tint = tint)
    }
}

@Composable
private fun RAUnlockBadge(badgeUrl: String?, tint: Color) {
    val shape = RoundedCornerShape(Dimens.radiusSmall)
    val frame = Modifier
        .size(ComponentDefaults.RaNotice.badgeSizeDp.dp)
        .border(ComponentDefaults.RaNotice.badgeFrameDp.dp, tint, shape)
        .padding(ComponentDefaults.RaNotice.badgeFrameDp.dp)
        .clip(shape)
    if (badgeUrl == null) {
        Box(modifier = frame, contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.EmojiEvents,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(Dimens.iconMd)
            )
        }
        return
    }
    AsyncImage(
        model = badgeUrl,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = frame
    )
}

@Composable
private fun RANoticeBanner(
    visible: Boolean,
    tint: Color,
    countdownKey: Any?,
    text: RANoticeText,
    picture: RANoticePicture,
    leading: @Composable () -> Unit
) {
    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = visible
    val reduced = reducedMotion()
    val remaining = remember { Animatable(1f) }
    LaunchedEffect(countdownKey, reduced) {
        if (countdownKey == null || reduced) return@LaunchedEffect
        remaining.snapTo(1f)
        remaining.animateTo(0f, tween(RA_NOTICE_MS.toInt(), easing = LinearEasing))
    }
    if (PixelLook.isOn) {
        PixelRANotice(visibleState, tint, text, picture, if (countdownKey == null) null else ({ remaining.value }))
        return
    }

    AnimatedVisibility(
        visibleState = visibleState,
        enter = EnterTransition.None,
        exit = ExitTransition.None
    ) {
        val alpha by transition.animateFloat(
            transitionSpec = {
                noticeAlphaSpec(entering = targetState == EnterExitState.Visible, reduced = reduced)
            },
            label = "raNoticeAlpha"
        ) { state -> if (state == EnterExitState.Visible) 1f else 0f }
        val reveal by transition.animateFloat(
            transitionSpec = { tween(MotionTokens.Tween.noticeRevealMs, easing = Motion.argosyEase) },
            label = "raNoticeReveal"
        ) { state -> if (reduced || state == EnterExitState.Visible) 1f else 0f }

        RANoticeContainer(
            tint = tint,
            alpha = { alpha },
            reveal = { reveal },
            edgeFraction = { remaining.value }
        ) {
            RANoticeContent(tint, text.title, text.statusWord, text.fact, leading)
        }
    }
}

@Composable
private fun RANoticeContainer(
    tint: Color,
    alpha: () -> Float,
    reveal: () -> Float,
    edgeFraction: () -> Float,
    content: @Composable () -> Unit
) {
    val surface = LocalArgosyTheme.current.surfaceOverlay
        .copy(alpha = ComponentDefaults.Notification.surfaceAlpha)
    val edgeWidth = ComponentDefaults.RaNotice.countdownDp.dp

    Box(
        modifier = Modifier
            .graphicsLayer { this.alpha = alpha() }
            .clip(RoundedCornerShape(Dimens.radiusContainer))
            .drawWithContent {
                drawRect(tint.copy(alpha = ComponentDefaults.Notification.tintAlpha).compositeOver(surface))
                drawContent()
                val edgePx = edgeWidth.toPx()
                drawRect(
                    color = tint,
                    topLeft = Offset(0f, size.height - edgePx),
                    size = Size(size.width * edgeFraction().coerceIn(0f, 1f), edgePx)
                )
            }
            .revealFromTop(reveal)
    ) {
        content()
    }
}

private fun Modifier.revealFromTop(fraction: () -> Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val visibleHeight = constraints.constrainHeight((placeable.height * fraction()).roundToInt())
    layout(placeable.width, visibleHeight) {
        placeable.place(0, 0)
    }
}

@Composable
private fun RANoticeContent(
    tint: Color,
    title: String,
    statusWord: String,
    fact: String?,
    leading: @Composable () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val verticalPadding = Dimens.spacingSm + Dimens.spacingXs

    Row(
        modifier = Modifier
            .width(ComponentDefaults.RaNotice.widthDp.dp)
            .padding(
                start = Dimens.spacingMd,
                top = verticalPadding,
                end = Dimens.spacingMd,
                bottom = verticalPadding + ComponentDefaults.RaNotice.countdownDp.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm + Dimens.spacingXs)
    ) {
        leading()
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = type.body,
                fontWeight = FontWeight.Bold,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                Text(
                    text = statusWord,
                    style = type.fact,
                    fontWeight = FontWeight.Bold,
                    color = tint,
                    maxLines = 1
                )
                if (fact != null) {
                    Text(text = FACT_SEPARATOR, style = type.fact, color = theme.textSecondary)
                    Text(
                        text = fact,
                        style = type.fact,
                        color = theme.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private const val FACT_SEPARATOR = "·"
