package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
        PlayTimeNumber(
            label = stringResource(R.string.settings_play_time_number_time_played),
            value = playTimeLabel(totalMs),
            modifier = Modifier.weight(1f)
        )
        PlayTimeNumber(
            label = stringResource(R.string.settings_play_time_number_days),
            value = stringResource(
                R.string.settings_play_time_facts_days_played_value,
                activeDays,
                state.days.size
            ),
            modifier = Modifier.weight(1f)
        )
        PlayTimeNumber(
            label = stringResource(R.string.settings_play_time_number_sessions),
            value = counted.size.toString(),
            modifier = Modifier.weight(1f)
        )
        PlayTimeNumber(
            label = stringResource(R.string.settings_play_time_number_streak),
            value = pluralStringResource(
                R.plurals.settings_play_time_streak_days,
                state.currentStreak,
                state.currentStreak
            ),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PlayTimeNumber(label: String, value: String, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        Text(text = label, style = type.caption, color = theme.textFaint, maxLines = 1)
        Text(
            text = value,
            style = type.sectionTitle.copy(
                fontFamily = type.fact.fontFamily,
                fontFeatureSettings = type.fact.fontFeatureSettings
            ),
            color = theme.textPrimary,
            maxLines = 1,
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
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        PlayTimeTab.entries.forEach { tab ->
            ChoiceChip(
                label = stringResource(tab.labelRes()),
                selected = tab == current,
                focused = focused && tab == current,
                onClick = { onSelect(tab) },
                modifier = Modifier.weight(1f).heightIn(min = Dimens.menuRowHeight)
            )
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
