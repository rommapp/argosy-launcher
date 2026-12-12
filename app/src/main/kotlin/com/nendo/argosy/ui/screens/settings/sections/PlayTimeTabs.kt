package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle as TypeStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.R
import com.nendo.argosy.data.repository.MIN_DISPLAY_MS
import com.nendo.argosy.ui.components.playtime.SummaryFact
import com.nendo.argosy.ui.components.playtime.playHourLabel
import com.nendo.argosy.ui.primitives.ChoiceChip
import com.nendo.argosy.ui.screens.settings.PlayTimeSessionUi
import com.nendo.argosy.ui.screens.settings.PlayTimeState
import com.nendo.argosy.ui.screens.settings.PlayTimeTab
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.util.formatMonthDay
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

@StringRes
internal fun PlayTimeTab.labelRes(): Int = when (this) {
    PlayTimeTab.CALENDAR -> R.string.settings_play_time_tab_calendar
    PlayTimeTab.HOURS -> R.string.settings_play_time_tab_hours
    PlayTimeTab.PLATFORMS -> R.string.settings_play_time_tab_platforms
    PlayTimeTab.DEVICES -> R.string.settings_play_time_tab_devices
    PlayTimeTab.GAMES -> R.string.settings_play_time_tab_games
}

internal fun playTimeCountedSessions(sessions: List<PlayTimeSessionUi>): List<Long> =
    sessions.map { it.activeMs }.filter { it >= MIN_DISPLAY_MS }

internal fun playTimeMedian(values: List<Long>): Long {
    if (values.isEmpty()) return 0L
    val sorted = values.sorted()
    val middle = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[middle] else (sorted[middle - 1] + sorted[middle]) / 2
}

internal fun playTimeSteppedTab(current: PlayTimeTab, delta: Int, wrap: Boolean): PlayTimeTab? {
    val tabs = PlayTimeTab.entries
    val target = current.ordinal + delta
    return when {
        wrap -> tabs[target.mod(tabs.size)]
        target in tabs.indices -> tabs[target]
        else -> null
    }
}

@Composable
internal fun PlayTimeNumbers(state: PlayTimeState, modifier: Modifier = Modifier) {
    val counted = remember(state.sessions) { playTimeCountedSessions(state.sessions) }
    val activeDays = remember(state.days) { state.days.count { it.activeMs > 0L } }
    val totalMs = remember(state.days) { state.days.sumOf { it.activeMs } }
    val numbers = listOf(
        stringResource(R.string.settings_play_time_number_time_played) to playTimeLabel(totalMs),
        stringResource(R.string.settings_play_time_number_days) to stringResource(
            R.string.settings_play_time_facts_days_played_value,
            activeDays,
            state.days.size
        ),
        stringResource(R.string.settings_play_time_number_sessions) to counted.size.toString(),
        stringResource(R.string.settings_play_time_number_streak) to pluralStringResource(
            R.plurals.settings_play_time_streak_days,
            state.currentStreak,
            state.currentStreak
        )
    )
    val gap = Dimens.spacingMd
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val widest = widestText(numbers.map { it.second }, playTimeNumberStyle())
        val perRow = if (widest * numbers.size + gap * (numbers.size - 1) <= maxWidth) numbers.size else 2
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            numbers.chunked(perRow).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { (label, value) ->
                        PlayTimeNumber(label = label, value = value, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun playTimeNumberStyle(): TypeStyle {
    val type = LocalArgosyType.current
    return type.sectionTitle.copy(fontFamily = type.fact.fontFamily, fontFeatureSettings = type.fact.fontFeatureSettings)
}

@Composable
private fun widestText(texts: List<String>, style: TypeStyle): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(texts, style, density) {
        with(density) { (texts.maxOfOrNull { measurer.measure(it, style).size.width } ?: 0).toDp() }
    }
}

@Composable
private fun PlayTimeNumber(label: String, value: String, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        Text(
            text = label,
            style = type.caption,
            color = theme.textFaint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = playTimeNumberStyle(),
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun PlayTimeTabStrip(
    current: PlayTimeTab,
    focused: Boolean,
    onSelect: (PlayTimeTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = PlayTimeTab.entries
    val labels = tabs.map { stringResource(it.labelRes()) }
    val gap = Dimens.spacingSm
    val chipPadding = ComponentDefaults.ChoiceChip.paddingHorizontalDp.dp * 2
    val labelStyle = LocalArgosyType.current.body.copy(fontWeight = FontWeight.Bold)
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val share = (maxWidth - gap * (tabs.size - 1)) / tabs.size
        val fitsEqually = widestText(labels, labelStyle) + chipPadding <= share
        if (fitsEqually) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                tabs.forEachIndexed { index, tab ->
                    ChoiceChip(
                        label = labels[index],
                        selected = tab == current,
                        focused = focused && tab == current,
                        onClick = { onSelect(tab) },
                        modifier = Modifier.weight(1f).heightIn(min = Dimens.menuRowHeight)
                    )
                }
            }
        } else {
            val listState = rememberLazyListState()
            val reduced = reducedMotion()
            LaunchedEffect(current) { listState.animateScrollToItemCentered(tabs.indexOf(current), reduced) }
            LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(gap)) {
                items(count = tabs.size, key = { tabs[it].name }) { index ->
                    val tab = tabs[index]
                    ChoiceChip(
                        label = labels[index],
                        selected = tab == current,
                        focused = focused && tab == current,
                        onClick = { onSelect(tab) },
                        modifier = Modifier.heightIn(min = Dimens.menuRowHeight)
                    )
                }
            }
        }
    }
}

@Composable
internal fun PlayTimeTabFacts(state: PlayTimeState, modifier: Modifier = Modifier, stacked: Boolean = false) {
    val facts = playTimeTabFacts(state)
    val chart = ComponentDefaults.PlayTimeChart
    if (stacked) {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(chart.figurePaddingHorizontal.dp)) {
            facts.forEach { fact -> SummaryFact(label = fact.label, value = fact.value, detail = null) }
        }
    } else {
        Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(chart.factGap.dp)) {
            facts.forEach { fact -> SummaryFact(label = fact.label, value = fact.value, detail = null) }
        }
    }
}

private data class PlayTimeTabFact(val label: String, val value: String)

@Composable
private fun playTimeTabFacts(state: PlayTimeState): List<PlayTimeTabFact> {
    val context = LocalContext.current
    val zone = remember { ZoneId.systemDefault() }
    val none = stringResource(R.string.settings_play_time_facts_none)
    val summary = state.summary
    return when (state.tab) {
        PlayTimeTab.CALENDAR -> {
            val busiest = state.days.maxByOrNull { it.activeMs }?.takeIf { it.activeMs > 0L }
            listOf(
                PlayTimeTabFact(
                    label = stringResource(R.string.settings_play_time_fact_busiest_day),
                    value = busiest?.let { formatMonthDay(it.date.atStartOfDay(zone).toInstant()) } ?: none
                ),
                PlayTimeTabFact(
                    label = stringResource(R.string.settings_play_time_fact_longest_streak),
                    value = pluralStringResource(
                        R.plurals.settings_play_time_streak_days,
                        state.longestStreak,
                        state.longestStreak
                    )
                )
            )
        }
        PlayTimeTab.HOURS -> listOf(
            PlayTimeTabFact(
                label = stringResource(R.string.settings_play_time_fact_busiest_hour),
                value = summary?.let {
                    stringResource(
                        R.string.settings_play_time_summary_peak_value,
                        it.weekday.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                        playHourLabel(context, it.hour)
                    )
                } ?: none
            )
        )
        PlayTimeTab.PLATFORMS, PlayTimeTab.DEVICES -> emptyList()
        PlayTimeTab.GAMES -> {
            val counted = playTimeCountedSessions(state.sessions)
            listOf(
                PlayTimeTabFact(
                    label = stringResource(R.string.settings_play_time_fact_typical_session),
                    value = playTimeLabel(playTimeMedian(counted))
                ),
                PlayTimeTabFact(
                    label = stringResource(R.string.settings_play_time_fact_longest_session),
                    value = playTimeLabel(counted.maxOrNull() ?: 0L)
                )
            )
        }
    }
}
