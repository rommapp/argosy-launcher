package com.nendo.argosy.ui.components.playtime

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import com.nendo.argosy.ui.theme.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.data.model.PlayDay
import com.nendo.argosy.ui.common.ChartPalette
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus
import java.time.DayOfWeek
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

private const val DAYS_IN_WEEK = 7
private const val LABELLED_ROW_STEP = 2
private const val MIN_MONTH_LABEL_WEEKS = 2
private const val MARK_FRACTION = 0.4f
private const val CELL_RADIUS_DIVISOR = 4

data class CalendarGrid(
    val weeks: Int,
    val rows: List<List<Int?>>,
    val monthStarts: Map<Int, YearMonth>
)

fun buildCalendarGrid(days: List<PlayDay>): CalendarGrid {
    if (days.isEmpty()) return CalendarGrid(0, List(DAYS_IN_WEEK) { emptyList() }, emptyMap())
    val first = days.first().date
    val last = days.last().date
    val gridStart = first.minusDays((first.dayOfWeek.value - 1).toLong())
    val span = ChronoUnit.DAYS.between(gridStart, last).toInt()
    val weeks = span / DAYS_IN_WEEK + 1
    val indexByOffset = days.indices.associateBy { index ->
        ChronoUnit.DAYS.between(gridStart, days[index].date).toInt()
    }
    val rows = (0 until DAYS_IN_WEEK).map { row ->
        (0 until weeks).map { week -> indexByOffset[week * DAYS_IN_WEEK + row] }
    }
    val monthStarts = buildMap {
        var seen: YearMonth? = null
        (0 until weeks).forEach { week ->
            val date = gridStart.plusDays((week * DAYS_IN_WEEK).toLong())
            val weekEnd = date.plusDays((DAYS_IN_WEEK - 1).toLong())
            val month = YearMonth.from(if (weekEnd.isAfter(last)) last else weekEnd)
            if (month != seen) {
                seen = month
                put(week, month)
            }
        }
    }
    return CalendarGrid(weeks = weeks, rows = rows, monthStarts = withoutCrowdedMonths(monthStarts))
}

private fun withoutCrowdedMonths(monthStarts: Map<Int, YearMonth>): Map<Int, YearMonth> =
    monthStarts.filterKeys { week ->
        (week + 1 until week + MIN_MONTH_LABEL_WEEKS).none { it in monthStarts }
    }

/**
 * The side of a square calendar cell that fits [columns] across [width] and a week down
 * [height], each cell separated by [gap], held between [min] and [max].
 */
fun calendarCellSide(width: Float, height: Float, columns: Int, gap: Float, min: Float, max: Float): Float {
    val byWidth = (width + gap) / columns.coerceAtLeast(1) - gap
    val byHeight = (height + gap) / DAYS_IN_WEEK - gap
    return minOf(byWidth, byHeight).coerceIn(min, max)
}

fun calendarShades(activeMs: List<Long>): List<Float> {
    val tokens = ComponentDefaults.PlayTimeChart
    val levels = tokens.calendarLevels
    val busiest = activeMs.maxOrNull() ?: 0L
    val span = tokens.calendarShadeHigh - tokens.calendarShadeLow
    return activeMs.map { ms ->
        val level = ChartPalette.levelOf(ms, busiest, levels)
        when {
            level <= 0 -> 0f
            levels <= 1 -> tokens.calendarShadeHigh
            else -> tokens.calendarShadeLow + span * (level - 1) / (levels - 1)
        }
    }
}

@Composable
fun PlayCalendar(
    days: List<PlayDay>,
    daySlots: List<Int?>,
    seriesColors: List<Color>,
    othersColor: Color,
    selectedIndex: Int?,
    showSelection: Boolean,
    onCellTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
    markedIndices: Set<Int> = emptySet(),
    cellSize: Dp = ComponentDefaults.PlayTimeChart.calendarCell.dp,
    gap: Dp = ComponentDefaults.PlayTimeChart.surfaceGap.dp,
    labelWidth: Dp = ComponentDefaults.PlayTimeChart.calendarLabelWidth.dp
) {
    val theme = LocalArgosyTheme.current
    val emptyFill = theme.surfaceRaised
    val shape = RoundedCornerShape(minOf(Dimens.radiusSmall, cellSize / CELL_RADIUS_DIVISOR))
    val grid = remember(days) { buildCalendarGrid(days) }
    val shades = remember(days) { calendarShades(days.map { it.activeMs }) }
    fun cellColor(index: Int): Color {
        val shade = shades.getOrNull(index) ?: 0f
        if (shade <= 0f) return emptyFill
        return lerp(emptyFill, ChartPalette.slotColor(seriesColors, daySlots.getOrNull(index), othersColor), shade)
    }
    val locale = Locale.getDefault()
    val weekdayLabels = remember(locale) {
        DayOfWeek.entries.map { it.getDisplayName(TextStyle.SHORT, locale) }
    }

    val labelStyle = LocalArgosyType.current.caption
    Row(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            Spacer(modifier = Modifier.height(labelRowHeight(labelStyle) + gap))
            grid.rows.indices.forEach { row ->
                Box(modifier = Modifier.width(labelWidth).height(cellSize), contentAlignment = Alignment.CenterStart) {
                    if (row % LABELLED_ROW_STEP == 0) {
                        Text(
                            text = weekdayLabels[row],
                            style = labelStyle,
                            color = theme.textFaint,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        Box(modifier = Modifier.weight(1f).clipToBounds()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(gap),
                modifier = Modifier.wrapContentWidth(align = Alignment.End, unbounded = true)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    (0 until grid.weeks).forEach { week ->
                        Box(modifier = Modifier.width(cellSize).height(labelRowHeight(labelStyle))) {
                            grid.monthStarts[week]?.let { month ->
                                Text(
                                    text = month.month.getDisplayName(TextStyle.SHORT, locale),
                                    style = labelStyle,
                                    color = theme.textSecondary,
                                    maxLines = 1,
                                    modifier = Modifier.wrapContentWidth(
                                        align = if (week == grid.weeks - 1) Alignment.End else Alignment.Start,
                                        unbounded = true
                                    )
                                )
                            }
                        }
                    }
                }
                grid.rows.forEach { cells ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        cells.forEach { index ->
                            val selected = showSelection && index != null && index == selectedIndex
                            Box(
                                modifier = Modifier
                                    .size(cellSize)
                                    .clip(shape)
                                    .background(if (index == null) Color.Transparent else cellColor(index))
                                    .then(
                                        if (selected) Modifier.border(Dimens.borderMedium, theme.textPrimary, shape) else Modifier
                                    )
                                    .then(
                                        if (index != null) Modifier.clickableNoFocus { onCellTap(index) } else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (index != null && index in markedIndices) {
                                    Box(
                                        modifier = Modifier
                                            .size(cellSize * MARK_FRACTION)
                                            .clip(CircleShape)
                                            .background(theme.textPrimary)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun labelRowHeight(style: androidx.compose.ui.text.TextStyle): Dp =
    with(LocalDensity.current) { style.lineHeight.toDp() }
