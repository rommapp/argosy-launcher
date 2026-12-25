package com.nendo.argosy.ui.screens.gamedetail.layout

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GamePlayDay
import com.nendo.argosy.data.model.GamePlayHistory
import com.nendo.argosy.data.model.PlayDay
import com.nendo.argosy.data.repository.PlayWeekHourMatrix
import com.nendo.argosy.data.social.FriendPlayTime
import com.nendo.argosy.ui.components.playtime.PlayCalendar
import com.nendo.argosy.ui.components.playtime.PlayWaveform
import com.nendo.argosy.ui.components.playtime.SummaryFact
import com.nendo.argosy.ui.components.playtime.calendarCellSide
import com.nendo.argosy.ui.components.playtime.playHourLabel
import com.nendo.argosy.ui.primitives.ChoiceChip
import com.nendo.argosy.ui.screens.gamedetail.GameDetailUi
import com.nendo.argosy.ui.screens.gamedetail.PLAY_TIME_TAB_STOPS
import com.nendo.argosy.ui.screens.gamedetail.PlayTimeStops
import com.nendo.argosy.ui.screens.gamedetail.PlayTimeTab
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.scrollEdgeFade
import com.nendo.argosy.util.formatClockTime
import com.nendo.argosy.util.formatMonthDay
import com.nendo.argosy.util.formatPlayTime
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private const val MS_PER_MINUTE = 60_000L
private const val HOUR_LABEL_STEP = 6
private const val MIN_WEEKS_BESIDE_PANEL = 14
private const val MIN_WEEKS = 4
private val Tokens = ComponentDefaults.GameDetail
private val Chart = ComponentDefaults.PlayTimeChart

@Composable
private fun playLabel(ms: Long): String = formatPlayTime(LocalContext.current, (ms / MS_PER_MINUTE).toInt())

internal fun calendarWindow(selected: LocalDate, today: LocalDate, weeks: Int): ClosedRange<LocalDate> {
    var last = maxOf(today, selected)
    var first = last.firstOfWeeks(weeks)
    while (selected < first) {
        last = first.minusDays(1)
        first = last.firstOfWeeks(weeks)
    }
    return first..last
}

private fun LocalDate.firstOfWeeks(weeks: Int): LocalDate =
    with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(weeks - 1L)

@Composable
internal fun PlayTimeSection(
    game: GameDetailUi,
    history: GamePlayHistory,
    friends: List<FriendPlayTime>,
    stops: PlayTimeStops,
    focusedIndex: Int,
    scroll: ScrollState,
    onTap: (Int) -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val tab = stops.tab
    val isOnChart = focusedIndex >= PLAY_TIME_TAB_STOPS
    val shownCell = (if (isOnChart) focusedIndex else stops.chartEntry) - PLAY_TIME_TAB_STOPS
    Column(modifier = Modifier.fillMaxSize()) {
        SectionHeader(game = game) {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatPlayTime(LocalContext.current, playedMinutes(game, history)),
                    style = type.row.copy(fontWeight = FontWeight.Bold),
                    color = theme.textPrimary,
                    maxLines = 1
                )
                Text(
                    text = pluralStringResource(
                        R.plurals.gamedetail_play_time_section_days,
                        history.days.size,
                        history.days.size
                    ),
                    style = type.fact,
                    color = theme.textSecondary,
                    maxLines = 1
                )
            }
        }
        Row(
            modifier = Modifier.padding(top = Tokens.miniHeaderGapDp.dp, bottom = Dimens.spacingMd),
            horizontalArrangement = Arrangement.spacedBy(Tokens.chipGapDp.dp)
        ) {
            PlayTimeTab.entries.forEach { entry ->
                ChoiceChip(
                    label = stringResource(entry.labelRes),
                    selected = entry == tab,
                    focused = focusedIndex == entry.ordinal,
                    onClick = { onTap(entry.ordinal) }
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .scrollEdgeFade(scroll)
                .verticalScroll(scroll)
                .padding(bottom = Tokens.stackedEndDp.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXl)
        ) {
            val onCell = { cell: Int -> onTap(cell + PLAY_TIME_TAB_STOPS) }
            when (tab) {
                PlayTimeTab.CALENDAR -> CalendarView(history, shownCell, isOnChart, onCell)
                PlayTimeTab.HOURS -> HoursView(history, shownCell, isOnChart, onCell)
            }
            PlayFacts(history = history)
            if (friends.isNotEmpty()) {
                PlayTimeRanking(
                    ownMinutes = playedMinutes(game, history),
                    friends = friends,
                    finishTimes = remember(game) { game.finishTimes() }
                )
            }
        }
    }
}

private val PlayTimeTab.labelRes: Int
    get() = when (this) {
        PlayTimeTab.CALENDAR -> R.string.gamedetail_play_tab_calendar
        PlayTimeTab.HOURS -> R.string.gamedetail_play_tab_hours
    }

@Composable
private fun ChartWithPanel(
    minChartWidth: Dp,
    label: String,
    value: String,
    chart: @Composable (width: Dp) -> Unit,
    panel: @Composable () -> Unit = {}
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val panelWidth = Tokens.playDayPanelWidthDp.dp
        val beside = maxWidth - panelWidth - Dimens.spacingXl
        if (beside >= minChartWidth) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXl)) {
                Column(modifier = Modifier.weight(1f)) { chart(beside) }
                Column(modifier = Modifier.width(panelWidth)) {
                    PanelLabel(label)
                    PanelValue(value)
                    panel()
                }
            }
        } else {
            val full = maxWidth
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
                    PanelValue(value, Modifier.alignByBaseline())
                    PanelLabel(label, Modifier.alignByBaseline())
                }
                chart(full)
                Column { panel() }
            }
        }
    }
}

@Composable
private fun CalendarView(history: GamePlayHistory, shownDay: Int, isSelecting: Boolean, onDay: (Int) -> Unit) {
    val day = history.days.getOrNull(shownDay) ?: history.days.last()
    val gap = Chart.calendarGap.dp
    val labelWidth = Chart.calendarLabelWidthWide.dp
    val roundingRoom = with(LocalDensity.current) { 1.toDp() }
    val slot = Chart.calendarCell.dp + gap + roundingRoom
    ChartWithPanel(
        minChartWidth = labelWidth + slot * MIN_WEEKS_BESIDE_PANEL,
        label = formatMonthDay(day.date.atStartOfDay(ZoneId.systemDefault()).toInstant()),
        value = playLabel(day.activeMs),
        chart = { width ->
            val weeks = ((width - labelWidth) / slot).toInt().coerceIn(MIN_WEEKS, Chart.calendarWeeks)
            val today = remember { LocalDate.now(ZoneId.systemDefault()) }
            val window = calendarWindow(day.date, today, weeks)
            val days = remember(history, window) {
                val playedMs = history.days.associate { it.date to it.activeMs }
                generateSequence(window.start) { it.plusDays(1) }
                    .takeWhile { it <= window.endInclusive }
                    .map { PlayDay(it, playedMs[it] ?: 0L) }
                    .toList()
            }
            PlayCalendar(
                days = days,
                daySlots = remember(days) { days.map { 0 } },
                seriesColors = listOf(LocalArgosyTheme.current.accent),
                othersColor = LocalArgosyTheme.current.accent,
                selectedIndex = days.indexOfFirst { it.date == day.date },
                showSelection = isSelecting,
                onCellTap = { cell ->
                    val index = history.days.indexOfFirst { it.date == days[cell].date }
                    if (index >= 0) onDay(index)
                },
                cellSize = calendarCellSide(
                    width = (width - labelWidth - roundingRoom * weeks).value,
                    height = Float.MAX_VALUE,
                    columns = weeks,
                    gap = gap.value,
                    min = Chart.calendarCell.toFloat(),
                    max = Tokens.playCalendarCellMaxDp.toFloat()
                ).dp,
                gap = gap,
                labelWidth = labelWidth
            )
        },
        panel = { DaySessions(day = day) }
    )
}

@Composable
private fun PanelLabel(text: String, modifier: Modifier = Modifier) = Text(
    text = text,
    style = LocalArgosyType.current.body,
    color = LocalArgosyTheme.current.textSecondary,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier
)

@Composable
private fun PanelValue(text: String, modifier: Modifier = Modifier) = Text(
    text = text,
    style = LocalArgosyType.current.sectionTitle,
    color = LocalArgosyTheme.current.textPrimary,
    maxLines = 1,
    modifier = modifier
)

@Composable
private fun DaySessions(day: GamePlayDay) {
    val context = LocalContext.current
    val type = LocalArgosyType.current
    val theme = LocalArgosyTheme.current
    val rest = day.sessions.size - Tokens.playDaySessions
    day.sessions.take(Tokens.playDaySessions).forEach { session ->
        Spacer(modifier = Modifier.height(Dimens.spacingSm))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = formatClockTime(context, session.startedAt.toEpochMilli()),
                style = type.body,
                color = theme.textPrimary,
                maxLines = 1
            )
            Text(text = playLabel(session.activeMs), style = type.body, color = theme.textPrimary, maxLines = 1)
        }
        session.device?.let { device ->
            Text(
                text = device,
                style = type.caption,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
    if (rest > 0) {
        Text(
            text = pluralStringResource(R.plurals.gamedetail_play_day_more, rest, rest),
            style = type.body,
            color = theme.textSecondary,
            modifier = Modifier.padding(top = Dimens.spacingSm)
        )
    }
}

@Composable
private fun HoursView(history: GamePlayHistory, shownCell: Int, isSelecting: Boolean, onCell: (Int) -> Unit) {
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val weekday = (shownCell / PlayWeekHourMatrix.HOURS).coerceIn(0, PlayWeekHourMatrix.DAYS - 1)
    val hour = shownCell.mod(PlayWeekHourMatrix.HOURS)
    ChartWithPanel(
        minChartWidth = Tokens.playFigureWidthNarrowDp.dp,
        label = stringResource(
            R.string.gamedetail_play_time_section_weekday_hour,
            DayOfWeek.entries[weekday].getDisplayName(TextStyle.FULL, locale),
            playHourLabel(context, hour)
        ),
        value = playLabel(history.weekHourMs.getOrNull(weekday)?.getOrNull(hour) ?: 0L),
        chart = {
            PlayWaveform(
                weekHourMs = history.weekHourMs,
                weekdayLabels = remember(locale) {
                    DayOfWeek.entries.map { it.getDisplayName(TextStyle.SHORT, locale) }
                },
                hourLabels = remember(context) {
                    (0 until PlayWeekHourMatrix.HOURS step HOUR_LABEL_STEP).map { playHourLabel(context, it) }
                },
                selectedWeekday = weekday.takeIf { isSelecting },
                selectedHour = hour.takeIf { isSelecting },
                onCellTap = { row, column -> onCell(row * PlayWeekHourMatrix.HOURS + column) },
                labelWidth = Chart.waveLabelWidthWide.dp
            )
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayFacts(history: GamePlayHistory) {
    val first = history.days.first().sessions.first().startedAt
    val facts = listOf(
        R.string.gamedetail_play_fact_first to formatMonthDay(first),
        R.string.gamedetail_play_fact_sessions to history.sessionCount.toString(),
        R.string.gamedetail_play_fact_average to playLabel(history.totalMs / history.sessionCount),
        R.string.gamedetail_play_fact_longest to playLabel(history.longestSessionMs)
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Chart.factGap.dp),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        facts.forEach { (label, value) -> SummaryFact(label = stringResource(label), value = value, detail = null) }
    }
}
