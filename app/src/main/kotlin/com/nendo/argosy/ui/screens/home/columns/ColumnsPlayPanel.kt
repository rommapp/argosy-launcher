package com.nendo.argosy.ui.screens.home.columns

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Schedule
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.repository.GamePlayActivityCalculator
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.screens.home.ColumnsGameProgress
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.motionDuration
import com.nendo.argosy.util.formatPlayTime
import com.nendo.argosy.util.formatRelativeTimeShort
import com.nendo.argosy.util.formatRelativeTimeVerbose
import com.nendo.argosy.util.formatTimeToBeat
import java.time.Instant

private val Tokens = ComponentDefaults.HomeColumns

private const val SECONDS_PER_MINUTE = 60

@Composable
internal fun ColumnsPlayPanel(
    game: HomeGameUi,
    progress: ColumnsGameProgress?,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier) {
        val iconLabels = maxWidth < Tokens.progressLabelMinPanelWidthDp.dp
        val enter = fadeIn(tween(motionDuration(Tokens.moveMs), easing = Motion.argosyEase))
        val activity = progress?.let { activityLine(game, it) } ?: ActivityLine.NONE
        DropColumn(gap = Tokens.playRowGapDp.dp) {
            StoryRow(game = game, iconLabels = iconLabels)
            TrophiesRow(game = game, iconLabels = iconLabels, modifier = Modifier.dropRank(DROP_THIRD))
            AnimatedVisibility(
                visible = activity != ActivityLine.NONE,
                enter = enter,
                exit = ExitTransition.None,
                modifier = Modifier.dropRank(DROP_FIRST)
            ) {
                progress?.let { ActivityContent(line = activity, progress = it) }
            }
            AnimatedVisibility(
                visible = progress?.lastPlayedAt != null,
                enter = enter,
                exit = ExitTransition.None,
                modifier = Modifier.dropRank(DROP_SECOND)
            ) {
                progress?.let { LastPlayedLine(progress = it) }
            }
        }
    }
}

@Composable
private fun StoryRow(game: HomeGameUi, iconLabels: Boolean) {
    val context = LocalContext.current
    val played = game.playTimeMinutes.takeIf { it > 0 }?.let { formatPlayTime(context, it) }
    val lengthSec = game.timeToBeatMainSec?.takeIf { it > 0 }
    val length = formatTimeToBeat(context, lengthSec)
    val value = when {
        played != null && length != null ->
            stringResource(R.string.home_columns_progress_story_of, played, length)
        played != null -> played
        length != null -> stringResource(R.string.home_columns_progress_story_length, length)
        else -> return
    }
    val fraction = lengthSec?.let { (game.playTimeMinutes * SECONDS_PER_MINUTE / it.toFloat()).coerceIn(0f, 1f) }
    ProgressRow(
        label = stringResource(R.string.home_columns_progress_story),
        icon = Icons.Default.Schedule,
        value = value,
        fraction = fraction,
        tint = null,
        iconLabels = iconLabels
    )
}

@Composable
private fun TrophiesRow(game: HomeGameUi, iconLabels: Boolean, modifier: Modifier = Modifier) {
    val total = game.achievementCount.takeIf { it > 0 } ?: return
    val earned = game.earnedAchievementCount.coerceIn(0, total)
    ProgressRow(
        label = stringResource(R.string.home_columns_progress_trophies),
        icon = Icons.Filled.EmojiEvents,
        value = stringResource(R.string.home_columns_progress_trophies_count, earned, total),
        fraction = earned / total.toFloat(),
        tint = ColorTokens.Domain.trophyAmber,
        iconLabels = iconLabels,
        modifier = modifier
    )
}

@Composable
private fun ProgressRow(
    label: String,
    icon: ImageVector,
    value: String,
    fraction: Float?,
    tint: Color?,
    iconLabels: Boolean,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Tokens.playLabelGapDp.dp)
    ) {
        if (iconLabels) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint ?: theme.textSecondary,
                modifier = Modifier.size(Dimens.iconXs)
            )
        } else {
            Text(
                text = label.uppercase(),
                style = type.groupHeader,
                color = theme.textSecondary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.width(Tokens.playLabelWidthDp.dp)
            )
        }
        if (fraction != null) {
            ArgosyProgressBar(progress = fraction, tint = tint, modifier = Modifier.weight(1f))
        }
        Text(
            text = value,
            style = type.body,
            fontWeight = FontWeight.SemiBold,
            color = theme.textPrimary,
            maxLines = 1
        )
    }
}

private enum class ActivityLine { STRIP, UNPLAYED, IDLE, NONE }

private fun activityLine(game: HomeGameUi, progress: ColumnsGameProgress): ActivityLine = when {
    progress.playedInWindow -> ActivityLine.STRIP
    progress.playedUncounted -> ActivityLine.NONE
    game.lastPlayedAt == null && progress.lastPlayedAt == null -> ActivityLine.UNPLAYED
    else -> ActivityLine.IDLE
}

@Composable
private fun ActivityContent(line: ActivityLine, progress: ColumnsGameProgress) {
    val weeks = GamePlayActivityCalculator.WEEKS
    val style = LocalArgosyType.current.fact
    val muted = LocalArgosyTheme.current.textSecondary
    when (line) {
        ActivityLine.STRIP -> ActivityStripRow(
            strip = { ActivityStrip(shares = progress.weeks) },
            label = {
                Text(
                    text = pluralStringResource(R.plurals.home_columns_activity_window, weeks, weeks),
                    style = style,
                    color = muted,
                    maxLines = 1,
                    softWrap = false
                )
            }
        )
        ActivityLine.UNPLAYED -> Text(
            text = stringResource(R.string.home_columns_activity_unplayed),
            style = style,
            color = muted,
            maxLines = 1
        )
        ActivityLine.IDLE -> Text(
            text = pluralStringResource(R.plurals.home_columns_activity_idle, weeks, weeks),
            style = style,
            color = muted,
            maxLines = 1
        )
        ActivityLine.NONE -> Unit
    }
}

@Composable
private fun ActivityStripRow(strip: @Composable () -> Unit, label: @Composable () -> Unit) {
    Layout(content = { strip(); label() }) { measurables, constraints ->
        val gapPx = Tokens.playLabelGapDp.dp.roundToPx()
        val stripMaxPx = Tokens.activityStripMaxWidthDp.dp.roundToPx()
        val labelPlaceable = measurables[1].measure(constraints.copy(minWidth = 0, minHeight = 0))
        val rowWidth = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            labelPlaceable.width + gapPx + stripMaxPx
        }
        val stripWidth = minOf(rowWidth - labelPlaceable.width - gapPx, stripMaxPx)
        if (stripWidth < Tokens.activityStripMinWidthDp.dp.roundToPx()) {
            return@Layout layout(rowWidth, 0) {}
        }
        val stripPlaceable = measurables[0].measure(Constraints.fixedWidth(stripWidth))
        val height = maxOf(labelPlaceable.height, stripPlaceable.height)
        layout(rowWidth, height) {
            stripPlaceable.placeRelative(0, (height - stripPlaceable.height) / 2)
            labelPlaceable.placeRelative(rowWidth - labelPlaceable.width, (height - labelPlaceable.height) / 2)
        }
    }
}

@Composable
private fun ActivityStrip(shares: List<Float>, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val fill = theme.accent
    val track = theme.textPrimary.copy(alpha = Tokens.activityTrackAlpha)
    val barWidth = Tokens.activityBarWidthRatio
    Row(
        modifier = modifier.height(Tokens.activityStripHeightDp.dp),
        horizontalArrangement = Arrangement.spacedBy(Tokens.activityBarGapDp.dp)
    ) {
        shares.forEach { share ->
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(Modifier.fillMaxWidth(barWidth).fillMaxHeight().background(track))
                if (share > 0f) {
                    Box(Modifier.fillMaxWidth(barWidth).fillMaxHeight(share).background(fill))
                }
            }
        }
    }
}

@Composable
private fun LastPlayedLine(progress: ColumnsGameProgress) {
    val at = progress.lastPlayedAt ?: return
    val context = LocalContext.current
    val instant = Instant.ofEpochMilli(at)
    val ago = formatRelativeTimeVerbose(context, instant)
    val withDevice = progress.lastPlayedDevice?.let { stringResource(R.string.home_columns_last_played_on, ago, it) }
    val verbose = stringResource(R.string.home_columns_last_played, ago)
    val short = stringResource(R.string.home_columns_last_played_short, formatRelativeTimeShort(context, instant))
    val style = LocalArgosyType.current.fact
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.padding(end = Tokens.lastPlayedHintRoomDp.dp)) {
        val maxPx = constraints.maxWidth
        val bounded = constraints.hasBoundedWidth
        val text = remember(measurer, style, maxPx, withDevice, verbose, short) {
            firstFitting(listOfNotNull(withDevice, verbose), short) {
                !bounded || measurer.measure(it, style, maxLines = 1, softWrap = false).size.width <= maxPx
            }
        }
        Text(
            text = text,
            style = style,
            color = LocalArgosyTheme.current.textSecondary,
            maxLines = 1
        )
    }
}
