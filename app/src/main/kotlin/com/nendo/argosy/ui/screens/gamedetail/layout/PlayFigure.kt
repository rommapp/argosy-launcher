package com.nendo.argosy.ui.screens.gamedetail.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GamePlayHistory
import com.nendo.argosy.data.model.PlayBarUnit
import com.nendo.argosy.data.model.PlayBars
import com.nendo.argosy.ui.screens.gamedetail.GameDetailUi
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.util.formatClockTime
import com.nendo.argosy.util.formatMonthDay
import com.nendo.argosy.util.formatMonthYear
import com.nendo.argosy.util.formatPlayTime
import com.nendo.argosy.util.formatTimeToBeat
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

private const val MS_PER_MINUTE = 60_000L
private const val SECONDS_PER_MINUTE = 60
private val Tokens = ComponentDefaults.GameDetail

internal data class FinishTime(val labelRes: Int, val seconds: Int)

internal fun GameDetailUi.finishTimes(): List<FinishTime> = listOf(
    R.string.gamedetail_chip_main_story_label to timeToBeatMainSec,
    R.string.gamedetail_chip_main_extras_label to timeToBeatExtraSec,
    R.string.gamedetail_chip_completionist_label to timeToBeatCompletionistSec
).mapNotNull { (label, seconds) -> seconds?.takeIf { it > 0 }?.let { FinishTime(label, it) } }

internal fun playedMinutes(game: GameDetailUi, history: GamePlayHistory): Int =
    maxOf(game.playTimeMinutes, (history.totalMs / MS_PER_MINUTE).toInt())

internal fun barShares(values: List<Long>, peakMedians: Int): List<Float> {
    val played = values.filter { it > 0L }.sorted()
    if (played.isEmpty()) return values.map { 0f }
    val top = minOf(played.last(), played[played.size / 2] * peakMedians)
    return values.map { (it.toFloat() / top).coerceAtMost(1f) }
}

@Composable
internal fun PlayFigure(
    game: GameDetailUi,
    history: GamePlayHistory,
    modifier: Modifier = Modifier
) {
    val minutes = playedMinutes(game, history)
    val finishTimes = remember(game) { game.finishTimes() }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
        if (minutes > 0) PlayTotal(game = game, minutes = minutes, dayCount = history.days.size)
        history.bars?.takeIf { it.activeMs.size > 1 }?.let { PlayBarsChart(bars = it) }
        if (finishTimes.isNotEmpty()) FinishTimeRows(times = finishTimes, playedMinutes = minutes)
    }
}

@Composable
private fun PlayTotal(game: GameDetailUi, minutes: Int, dayCount: Int) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
        Text(
            text = formatPlayTime(LocalContext.current, minutes),
            style = type.sectionTitle,
            color = theme.textPrimary,
            maxLines = 1,
            modifier = Modifier.alignByBaseline()
        )
        val detail = when {
            dayCount > 0 -> pluralStringResource(R.plurals.gamedetail_play_days, dayCount, dayCount)
            game.playCount > 0 ->
                pluralStringResource(R.plurals.gamedetail_collapsed_header_play_count, game.playCount, game.playCount)
            else -> return@Row
        }
        Text(
            text = detail,
            style = type.body,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.alignByBaseline()
        )
    }
}

@Composable
private fun PlayBarsChart(bars: PlayBars) {
    val context = LocalContext.current
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shares = remember(bars) { barShares(bars.activeMs, Tokens.playBarPeakMedians) }
    val peak = remember(bars) { bars.activeMs.indices.maxBy { bars.activeMs[it] } }
    val track = theme.textPrimary.copy(alpha = Tokens.playTrackAlpha)
    val shape = RoundedCornerShape(topStart = Dimens.radiusSmall, topEnd = Dimens.radiusSmall)
    Column {
        Text(
            text = formatPlayTime(context, (bars.activeMs[peak] / MS_PER_MINUTE).toInt()),
            style = type.caption.copy(fontWeight = FontWeight.SemiBold),
            color = theme.textPrimary,
            maxLines = 1,
            modifier = Modifier.centeredOver(slot = peak, slots = bars.activeMs.size)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimens.spacingXs)
                .height(Tokens.playBarsHeightDp.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            shares.forEach { share ->
                Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        modifier = if (share > 0f) {
                            Modifier
                                .fillMaxWidth(Tokens.playBarWidthRatio)
                                .fillMaxHeight(share)
                                .heightIn(min = Tokens.playBarMinHeightDp.dp)
                                .clip(shape)
                                .background(theme.accent)
                        } else {
                            Modifier
                                .fillMaxWidth(Tokens.playBarWidthRatio)
                                .height(Tokens.playBarRestHeightDp.dp)
                                .background(track)
                        }
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Dimens.spacingXs),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val labels = listOf(
                barStartLabel(bars.unit, bars.startsAt, isFirst = true),
                stringResource(bars.unit.labelRes),
                barStartLabel(bars.unit, bars.endsAt, isFirst = false)
            )
            labels.forEach { label ->
                Text(text = label, style = type.caption, color = theme.textSecondary, maxLines = 1)
            }
        }
    }
}

private fun Modifier.centeredOver(slot: Int, slots: Int): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints())
    val center = constraints.maxWidth * (slot + 0.5f) / slots
    val start = (center - placeable.width / 2f).toInt()
        .coerceIn(0, (constraints.maxWidth - placeable.width).coerceAtLeast(0))
    layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(start, 0) }
}

private val PlayBarUnit.labelRes: Int
    get() = when (this) {
        PlayBarUnit.HOUR -> R.string.gamedetail_play_bars_hour
        PlayBarUnit.DAY -> R.string.gamedetail_play_bars_day
        PlayBarUnit.WEEK -> R.string.gamedetail_play_bars_week
        PlayBarUnit.MONTH -> R.string.gamedetail_play_bars_month
        PlayBarUnit.YEAR -> R.string.gamedetail_play_bars_year
    }

@Composable
private fun barStartLabel(unit: PlayBarUnit, at: Instant, isFirst: Boolean): String {
    val context = LocalContext.current
    return when (unit) {
        PlayBarUnit.HOUR -> {
            val time = formatClockTime(context, at.toEpochMilli())
            if (isFirst) stringResource(R.string.gamedetail_play_moment, formatMonthDay(at), time) else time
        }
        PlayBarUnit.DAY, PlayBarUnit.WEEK -> formatMonthDay(at)
        PlayBarUnit.MONTH, PlayBarUnit.YEAR -> formatMonthYear(YearMonth.from(at.atZone(ZoneId.systemDefault())))
    }
}

@Composable
private fun FinishTimeRows(times: List<FinishTime>, playedMinutes: Int) {
    val context = LocalContext.current
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val valueStyle = type.body.copy(fontWeight = FontWeight.SemiBold)
    val measurer = rememberTextMeasurer()
    val values = remember(times, context) { times.map { formatTimeToBeat(context, it.seconds).orEmpty() } }
    val longest = times.maxOf { it.seconds }.toFloat()
    val valueWidth = with(LocalDensity.current) {
        remember(values, valueStyle) { values.maxOf { measurer.measure(it, valueStyle).size.width } }.toDp()
    }
    val shape = RoundedCornerShape(Dimens.radiusSmall)
    val gap = Arrangement.spacedBy(Tokens.finishRowGapDp.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
        Column(verticalArrangement = gap) {
            times.forEach { time ->
                Text(text = stringResource(time.labelRes), style = type.body, color = theme.textSecondary, maxLines = 1)
            }
        }
        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            val fullWidth = maxWidth - valueWidth - Dimens.spacingSm
            Column(verticalArrangement = gap) {
                times.forEachIndexed { index, time ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
                    ) {
                        val own = (playedMinutes * SECONDS_PER_MINUTE / time.seconds.toFloat()).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .width((fullWidth * (time.seconds / longest)).coerceAtLeast(Tokens.finishBarMinWidthDp.dp))
                                .height(Tokens.finishBarHeightDp.dp)
                                .clip(shape)
                                .background(theme.textPrimary.copy(alpha = Tokens.playTrackAlpha))
                        ) {
                            Box(Modifier.fillMaxWidth(own).fillMaxHeight().background(theme.accent))
                        }
                        Text(text = values[index], style = valueStyle, color = theme.textPrimary, maxLines = 1)
                    }
                }
            }
        }
    }
}
