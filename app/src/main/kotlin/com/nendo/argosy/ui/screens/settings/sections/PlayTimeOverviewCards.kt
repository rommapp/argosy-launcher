package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.data.repository.MIN_DISPLAY_MS
import com.nendo.argosy.ui.common.ChartPalette
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.playtime.PlayCalendar
import com.nendo.argosy.ui.components.playtime.PlayCoverMosaic
import com.nendo.argosy.ui.components.playtime.PlayFigureCard
import com.nendo.argosy.ui.components.playtime.PlayFigureHeader
import com.nendo.argosy.ui.components.playtime.PlayShareBand
import com.nendo.argosy.ui.components.playtime.PlayWaveform
import com.nendo.argosy.ui.components.playtime.ShareEntry
import com.nendo.argosy.ui.components.playtime.ShareSegment
import com.nendo.argosy.ui.components.playtime.buildShareSegments
import com.nendo.argosy.ui.components.playtime.calendarCellSide
import com.nendo.argosy.ui.components.playtime.playHourLabel
import com.nendo.argosy.ui.components.playtime.shareEntryDetail
import com.nendo.argosy.ui.components.playtime.waveRowHeightFit
import com.nendo.argosy.ui.components.playtime.waveformPeak
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.screens.settings.PlayTimeEntryUi
import com.nendo.argosy.ui.screens.settings.PlayTimeScrub
import com.nendo.argosy.ui.screens.settings.PlayTimeSessionUi
import com.nendo.argosy.ui.screens.settings.PlayTimeState
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.util.formatMonthDay
import com.nendo.argosy.util.formatPlayTime
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

private const val HOURS_IN_DAY = 24
private const val HOUR_LABEL_STEP = 6
private const val COVER_ASPECT = 1.4f

private fun weekdayNames(style: TextStyle): List<String> =
    DayOfWeek.entries.map { it.getDisplayName(style, Locale.getDefault()) }

@Composable
internal fun playTimeIsWide(): Boolean = LocalUiScale.current.aspectRatioClass.isWide

@Composable
internal fun PlayTimeMessageCard(title: String, message: String, isWorking: Boolean) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingLg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            Text(text = title, style = type.row, color = theme.textPrimary)
            Text(text = message, style = type.body, color = theme.textSecondary)
        }
        if (isWorking) {
            BusyIndicator(
                modifier = Modifier.size(Dimens.iconSm),
                tint = theme.textFaint
            )
        }
    }
}

internal fun PlayTimeState.sessionsByDate(zone: ZoneId): Map<java.time.LocalDate, List<PlayTimeSessionUi>> =
    sessions.groupBy { it.startTime.atZone(zone).toLocalDate() }

internal fun PlayTimeState.dayPlatformSlots(
    sessionsByDate: Map<java.time.LocalDate, List<PlayTimeSessionUi>>,
    slotOfSlug: Map<String, Int>
): List<Int?> = days.map { day ->
    sessionsByDate[day.date]
        ?.groupBy { it.platformSlug }
        ?.maxByOrNull { (_, rows) -> rows.sumOf { it.activeMs } }
        ?.key
        ?.let { slotOfSlug[it] }
}

internal data class DayGame(
    val title: String,
    val platformName: String,
    val activeMs: Long,
    val sessionCount: Int,
    val coverPath: String?
)

@Composable
internal fun PlayTimeCalendarCard(
    state: PlayTimeState,
    isFocused: Boolean,
    isEngaged: Boolean,
    wide: Boolean,
    onFocus: () -> Unit,
    onCellTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val zone = remember { ZoneId.systemDefault() }
    val theme = LocalArgosyTheme.current
    val chart = ComponentDefaults.PlayTimeChart
    val series = remember(theme.isDark) { ChartPalette.series(theme.isDark) }
    val othersColor = theme.textFaint
    val slots = chart.seriesSlots
    val slotOfSlug = remember(state.platforms, slots) {
        state.platforms.take(slots).withIndex().associate { (index, entry) -> entry.key to index }
    }
    val sessionsByDate = remember(state.sessions) { state.sessionsByDate(zone) }
    val daySlots = remember(state.days, sessionsByDate, slotOfSlug) {
        state.dayPlatformSlots(sessionsByDate, slotOfSlug)
    }
    val othersLabel = stringResource(R.string.settings_play_time_platform_others)
    val legend = remember(daySlots, state.platforms, state.days, series, othersColor, othersLabel) {
        val present = daySlots.filterNotNull().toSet()
        val named = state.platforms.take(slots).mapIndexedNotNull { index, entry ->
            if (index in present) entry.name to series[index] else null
        }
        val hasOthers = state.days.indices.any { daySlots[it] == null && state.days[it].activeMs > 0L }
        if (hasOthers) named + (othersLabel to othersColor) else named
    }
    val selected = playTimeScrubIndex(PlayTimeScrub.CALENDAR, state)
    val selectedDay = selected?.let { state.days.getOrNull(it) }
    val dayGames = remember(sessionsByDate, state.coverPaths, selectedDay?.date) {
        val date = selectedDay?.date ?: return@remember emptyList()
        sessionsByDate[date].orEmpty()
            .groupBy { it.gameId }
            .map { (gameId, rows) ->
                DayGame(
                    title = rows.first().gameTitle,
                    platformName = rows.first().platformName,
                    activeMs = rows.sumOf { it.activeMs },
                    sessionCount = rows.size,
                    coverPath = state.coverPaths[gameId]
                )
            }
            .filter { it.activeMs >= MIN_DISPLAY_MS }
            .sortedByDescending { it.activeMs }
    }
    val presentedElsewhere = DualScreenManagerHolder.instance
        ?.isCompanionActive?.collectAsState()?.value == true
    val panelShown = isEngaged && !presentedElsewhere
    val gap = chart.calendarGap.dp
    val labelWidth = if (wide) chart.calendarLabelWidthWide.dp else chart.calendarLabelWidthNarrow.dp
    val monthRow = with(LocalDensity.current) { LocalArgosyType.current.caption.lineHeight.toDp() } + gap
    PlayFigureCard(
        isFocused = isFocused,
        isEngaged = isEngaged,
        narrow = !wide,
        onFocus = onFocus,
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        PlayFigureHeader(
            title = selectedDay?.let {
                formatMonthDay(it.date.atStartOfDay(zone).toInstant())
            } ?: stringResource(R.string.settings_play_time_activity_empty),
            value = selectedDay?.let { playTimeLabel(it.activeMs) },
            subtitle = if (isEngaged) {
                pluralStringResource(
                    R.plurals.settings_play_time_day_game_count,
                    dayGames.size,
                    dayGames.size
                )
            } else {
                null
            }
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = Dimens.spacingSm)
        ) {
            val panelWidth = if (panelShown) chart.calendarPanelWidth.dp + Dimens.spacingLg else 0.dp
            val side = calendarCellSide(
                width = (maxWidth - panelWidth - labelWidth).value,
                height = (maxHeight - monthRow).value,
                columns = chart.calendarWeeks + 1,
                gap = gap.value,
                min = chart.calendarCell.toFloat(),
                max = chart.calendarCellMax.toFloat()
            ).dp
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayCalendar(
                    days = state.days,
                    daySlots = daySlots,
                    seriesColors = series,
                    othersColor = othersColor,
                    selectedIndex = selected,
                    showSelection = isEngaged,
                    onCellTap = onCellTap,
                    modifier = Modifier.weight(1f),
                    cellSize = side,
                    gap = gap,
                    labelWidth = labelWidth
                )
                if (panelShown) {
                    DayBreakdown(games = dayGames, modifier = Modifier.width(chart.calendarPanelWidth.dp))
                }
            }
        }
        if (wide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXl),
                verticalAlignment = Alignment.Top
            ) {
                PlatformLegend(entries = legend, modifier = Modifier.weight(1f))
                PlayTimeTabFacts(state = state)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                PlatformLegend(entries = legend, modifier = Modifier.fillMaxWidth())
                PlayTimeTabFacts(state = state)
            }
        }
    }
}

@Composable
private fun DayBreakdown(games: List<DayGame>, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val maxRows = ComponentDefaults.PlayTimeChart.calendarDetailRows
    val cover = ComponentDefaults.PlayTimeChart.calendarDetailCover.dp
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        if (games.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_play_time_day_empty),
                style = type.body,
                color = theme.textFaint
            )
            return@Column
        }
        games.take(maxRows).forEach { game ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                DayGameCover(coverPath = game.coverPath, size = cover)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = game.title.ifBlank { stringResource(R.string.settings_play_time_unknown_game) },
                        style = type.body,
                        color = theme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = game.platformName,
                        style = type.fact,
                        color = theme.textFaint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = playTimeLabel(game.activeMs),
                        style = type.fact,
                        color = theme.textPrimary,
                        maxLines = 1
                    )
                    if (game.sessionCount > 1) {
                        Text(
                            text = stringResource(
                                R.string.settings_play_time_day_session_count,
                                game.sessionCount
                            ),
                            style = type.fact,
                            color = theme.textFaint,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        if (games.size > maxRows) {
            Text(
                text = pluralStringResource(
                    R.plurals.settings_play_time_day_more,
                    games.size - maxRows,
                    games.size - maxRows
                ),
                style = type.fact,
                color = theme.textFaint
            )
        }
    }
}

@Composable
private fun DayGameCover(coverPath: String?, size: Dp) {
    val theme = LocalArgosyTheme.current
    val model = coverPath?.let { rememberFileImageModel(it) }
    Box(
        modifier = Modifier
            .size(width = size, height = size * COVER_ASPECT)
            .clip(RoundedCornerShape(Dimens.radiusSmall))
            .background(theme.surfaceSunken)
    ) {
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
internal fun PlayTimeWaveformCard(
    state: PlayTimeState,
    isFocused: Boolean,
    isEngaged: Boolean,
    wide: Boolean,
    onFocus: () -> Unit,
    onCellTap: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val chart = ComponentDefaults.PlayTimeChart
    val weekday = playTimeScrubIndex(PlayTimeScrub.WEEKDAY, state)
    val hour = playTimeScrubIndex(PlayTimeScrub.HOUR, state)
    val cellMs = if (weekday != null && hour != null) {
        state.weekHourMs.getOrNull(weekday)?.getOrNull(hour) ?: 0L
    } else {
        null
    }
    val peak = remember(state.weekHourMs) { waveformPeak(state.weekHourMs) }
    val shortNames = remember { weekdayNames(TextStyle.SHORT) }
    val fullNames = remember { weekdayNames(TextStyle.FULL) }
    val hourLabels = remember(context) {
        (0 until HOURS_IN_DAY step HOUR_LABEL_STEP).map { playHourLabel(context, it) }
    }
    val hourRow = with(LocalDensity.current) { LocalArgosyType.current.fact.lineHeight.toDp() } + Dimens.spacingXs
    PlayFigureCard(
        isFocused = isFocused,
        isEngaged = isEngaged,
        narrow = !wide,
        onFocus = onFocus,
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        PlayFigureHeader(
            title = if (weekday != null && hour != null && peak != null) {
                stringResource(R.string.settings_play_time_wave_header, fullNames[weekday], playHourLabel(context, hour))
            } else {
                stringResource(R.string.settings_play_time_wave_empty)
            },
            value = cellMs?.takeIf { peak != null }?.let { playTimeLabel(it) }
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = Dimens.spacingSm),
            contentAlignment = Alignment.CenterStart
        ) {
            val rowHeight = waveRowHeightFit(
                height = (maxHeight - hourRow).value,
                gap = chart.waveRowGap.toFloat(),
                min = chart.waveRowHeight.toFloat(),
                max = chart.waveRowHeightMax.toFloat()
            ).dp
            PlayWaveform(
                weekHourMs = state.weekHourMs,
                weekdayLabels = shortNames,
                hourLabels = hourLabels,
                peakLabel = null,
                selectedWeekday = weekday.takeIf { peak != null && isEngaged },
                selectedHour = hour.takeIf { peak != null && isEngaged },
                onCellTap = onCellTap,
                rowHeight = rowHeight,
                labelWidth = if (wide) chart.waveLabelWidthWide.dp else chart.waveLabelWidth.dp
            )
        }
        PlayTimeTabFacts(state = state)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlatformLegend(entries: List<Pair<String, Color>>, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val chart = ComponentDefaults.PlayTimeChart
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(chart.legendGap.dp),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        entries.forEach { (name, color) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                Box(modifier = Modifier.size(chart.legendSwatch.dp).clip(CircleShape).background(color))
                Text(
                    text = name,
                    style = type.caption,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun shareSegments(
    entries: List<PlayTimeEntryUi>,
    othersLabel: String,
    devices: Boolean
): List<ShareSegment> {
    val theme = LocalArgosyTheme.current
    val context = LocalContext.current
    val series = remember(theme.isDark) { ChartPalette.series(theme.isDark) }
    val othersColor = theme.textFaint
    return remember(entries, othersLabel, devices, series, othersColor, context) {
        val duplicates = if (devices) playTimeDuplicateNames(entries) else emptySet()
        buildShareSegments(
            entries = entries.map { entry ->
                ShareEntry(
                    label = entry.nameRes?.let(context::getString) ?: entry.name,
                    activeMs = entry.activeMs,
                    detail = shareEntryDetail(
                        thisDevice = context.getString(R.string.settings_play_time_this_device)
                            .takeIf { entry.isThisDevice },
                        lastPlayed = context.getString(
                            R.string.settings_play_time_share_last_played,
                            formatMonthDay(entry.lastPlayed)
                        ).takeIf { entry.name in duplicates },
                        both = { first, second ->
                            context.getString(R.string.settings_play_time_share_detail_both, first, second)
                        }
                    )
                )
            },
            limit = ComponentDefaults.PlayTimeChart.seriesSlots,
            series = series,
            othersLabel = othersLabel,
            othersColor = othersColor,
            valueLabel = { ms -> formatPlayTime(context, Duration.ofMillis(ms).toMinutes().toInt()) },
            shareLabel = { percent -> context.getString(R.string.settings_play_time_share_percent, percent) }
        )
    }
}

@Composable
internal fun PlayTimePlatformsCard(
    state: PlayTimeState,
    isFocused: Boolean,
    wide: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    PlayFigureCard(isFocused = isFocused, narrow = !wide, onFocus = onOpen, modifier = modifier) {
        PlayFigureHeader(
            title = pluralStringResource(
                R.plurals.settings_play_time_platforms_card_title,
                state.platforms.size,
                state.platforms.size
            ),
            value = null,
            opens = true,
            focused = isFocused
        )
        PlayShareBand(
            segments = shareSegments(
                entries = state.platforms,
                othersLabel = stringResource(R.string.settings_play_time_platform_others),
                devices = false
            )
        )
    }
}

@Composable
internal fun PlayTimeDevicesCard(
    state: PlayTimeState,
    isFocused: Boolean,
    wide: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    PlayFigureCard(isFocused = isFocused, narrow = !wide, onFocus = onOpen, modifier = modifier) {
        PlayFigureHeader(
            title = pluralStringResource(
                R.plurals.settings_play_time_devices_card_title,
                state.devices.size,
                state.devices.size
            ),
            value = null,
            opens = true,
            focused = isFocused
        )
        PlayShareBand(
            segments = shareSegments(
                entries = state.devices,
                othersLabel = stringResource(R.string.settings_play_time_device_others),
                devices = true
            )
        )
    }
}

@Composable
internal fun PlayTimeMosaicCard(
    state: PlayTimeState,
    isFocused: Boolean,
    wide: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val chart = ComponentDefaults.PlayTimeChart
    val tiles = remember(state.games, state.coverPaths) { playTimeMosaicTiles(state) }
    val othersLabel = stringResource(R.string.settings_play_time_mosaic_others)
    val othersCountLabel = tiles.firstOrNull { it.gameId == null }?.let {
        pluralStringResource(R.plurals.settings_play_time_mosaic_others_count, it.foldedCount, it.foldedCount)
    }
    val valueLabel = remember(context) {
        { ms: Long -> formatPlayTime(context, Duration.ofMillis(ms).toMinutes().toInt()) }
    }
    PlayFigureCard(
        isFocused = isFocused,
        narrow = !wide,
        onFocus = onOpen,
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        if (tiles.isEmpty()) {
            PlayFigureHeader(
                title = stringResource(R.string.settings_play_time_mosaic_empty),
                value = null
            )
            return@PlayFigureCard
        }
        if (wide) {
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(chart.figurePaddingHorizontal.dp)
            ) {
                PlayCoverMosaic(
                    tiles = tiles,
                    othersLabel = othersLabel,
                    othersCountLabel = othersCountLabel,
                    valueLabel = valueLabel,
                    onOpen = onOpen,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                PlayTimeTabFacts(
                    state = state,
                    modifier = Modifier.width(chart.mosaicFactsWidth.dp),
                    stacked = true
                )
            }
        } else {
            PlayCoverMosaic(
                tiles = tiles,
                othersLabel = othersLabel,
                othersCountLabel = othersCountLabel,
                valueLabel = valueLabel,
                onOpen = onOpen,
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
            PlayTimeTabFacts(state = state)
        }
    }
}
