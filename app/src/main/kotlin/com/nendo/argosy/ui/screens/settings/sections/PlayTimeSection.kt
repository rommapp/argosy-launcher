package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.resolve
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.InfoPreference
import com.nendo.argosy.ui.components.playtime.MosaicGame
import com.nendo.argosy.ui.components.playtime.MosaicTile
import com.nendo.argosy.ui.components.playtime.foldMosaic
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.screens.settings.ConnectionStatus
import com.nendo.argosy.ui.screens.settings.PlayTimeFigure
import com.nendo.argosy.ui.screens.settings.PlayTimeScrub
import com.nendo.argosy.ui.screens.settings.PlayTimeState
import com.nendo.argosy.ui.screens.settings.PlayTimeTab
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.util.formatClockDateTime
import com.nendo.argosy.util.formatPlayTime
import java.time.LocalDateTime

private const val MS_PER_MINUTE = 60_000L
private const val DAYS_IN_WEEK = 7
private const val HOURS_IN_DAY = 24

internal data class PlayTimeLayoutState(
    val isLoading: Boolean,
    val isEmpty: Boolean,
    val tab: PlayTimeTab = PlayTimeTab.CALENDAR
) {
    val hasData: Boolean get() = !isLoading && !isEmpty

    fun shows(figureTab: PlayTimeTab): Boolean = hasData && tab == figureTab

    companion object {
        fun from(state: SettingsUiState) = PlayTimeLayoutState(
            isLoading = state.playTime.isLoading && !state.playTime.hasLoaded,
            isEmpty = state.playTime.isEmpty,
            tab = state.playTime.tab
        )
    }
}

internal sealed class PlayTimeItem(
    val key: String,
    val section: String?,
    val visibleWhen: (PlayTimeLayoutState) -> Boolean = { it.hasData }
) {
    val isFocusable: Boolean get() = when (this) {
        is Header, is SectionSpacer, LoadingState, EmptyState -> false
        else -> true
    }

    class Header(key: String, section: String, val titleRes: Int) : PlayTimeItem(key, section, { !it.isLoading })
    class SectionSpacer(key: String, section: String) : PlayTimeItem(key, section, { !it.isLoading })

    data object TabRow : PlayTimeItem("tabRow", null)

    data object LoadingState : PlayTimeItem("loading", null, { it.isLoading })
    data object EmptyState : PlayTimeItem("empty", null, { it.isEmpty })

    data object CalendarCard : PlayTimeItem("calendarCard", "activity", { it.shows(PlayTimeTab.CALENDAR) })

    data object WaveformCard : PlayTimeItem("waveformCard", "when", { it.shows(PlayTimeTab.HOURS) })

    data object PlatformsCard : PlayTimeItem("platformsCard", "platforms", { it.shows(PlayTimeTab.PLATFORMS) })
    data object DevicesCard : PlayTimeItem("devicesCard", "where", { it.shows(PlayTimeTab.DEVICES) })

    data object MosaicCard : PlayTimeItem("mosaicCard", "what", { it.shows(PlayTimeTab.GAMES) })

    data object LastMonthRecap : PlayTimeItem("lastMonthRecap", "facts")

    data object RommOnServer : PlayTimeItem("rommOnServer", "romm", { !it.isLoading })
    data object RommPending : PlayTimeItem("rommPending", "romm", { !it.isLoading })
    data object RommUnlinked : PlayTimeItem("rommUnlinked", "romm", { !it.isLoading })
    data object RommLastUpload : PlayTimeItem("rommLastUpload", "romm", { !it.isLoading })
    data object RommPulled : PlayTimeItem("rommPulled", "romm", { !it.isLoading })
    data object RommLastRefresh : PlayTimeItem("rommLastRefresh", "romm", { !it.isLoading })
    data object UploadNow : PlayTimeItem("uploadNow", "romm", { !it.isLoading })
    data object RefreshFromRomm : PlayTimeItem("refreshFromRomm", "romm", { !it.isLoading })

    companion object {
        private val RommSpacer = SectionSpacer("rommSpacer", "romm")
        private val RommHeader = Header("rommHeader", "romm", R.string.settings_play_time_section_romm)

        val ALL: List<PlayTimeItem>
            get() = listOf(
                TabRow, LoadingState, EmptyState,
                CalendarCard, WaveformCard,
                PlatformsCard, DevicesCard, MosaicCard,
                LastMonthRecap,
                RommSpacer, RommHeader, RommOnServer, RommPending, RommUnlinked, RommLastUpload, RommPulled,
                RommLastRefresh, UploadNow, RefreshFromRomm
            )
    }
}

internal val playTimeLayout = SettingsLayout<PlayTimeItem, PlayTimeLayoutState>(
    allItems = PlayTimeItem.ALL,
    isFocusable = { it.isFocusable },
    visibleWhen = { item, state -> item.visibleWhen(state) },
    sectionOf = { it.section },
    sectionTitleRes = {
        when (it) {
            "activity" -> R.string.settings_play_time_section_activity
            "when" -> R.string.settings_play_time_section_when
            "platforms" -> R.string.settings_play_time_section_platforms
            "where" -> R.string.settings_play_time_section_where
            "what" -> R.string.settings_play_time_section_what
            "facts" -> R.string.settings_play_time_section_facts
            "romm" -> R.string.settings_play_time_section_romm
            else -> null
        }
    }
)

internal data class PlayTimeLayoutInfo(
    val layout: SettingsLayout<PlayTimeItem, PlayTimeLayoutState>,
    val state: PlayTimeLayoutState
)

internal fun createPlayTimeLayoutInfo(state: SettingsUiState): PlayTimeLayoutInfo =
    PlayTimeLayoutInfo(playTimeLayout, PlayTimeLayoutState.from(state))

internal fun playTimeItemAtFocusIndex(index: Int, info: PlayTimeLayoutInfo): PlayTimeItem? =
    info.layout.itemAtFocusIndex(index, info.state)

internal fun playTimeMaxFocusIndex(info: PlayTimeLayoutInfo): Int =
    info.layout.maxFocusIndex(info.state)

internal fun playTimeFigureOf(item: PlayTimeItem?): PlayTimeFigure? = when (item) {
    PlayTimeItem.CalendarCard -> PlayTimeFigure.CALENDAR
    PlayTimeItem.WaveformCard -> PlayTimeFigure.WAVEFORM
    else -> null
}

internal enum class PlayTimeConfirmAction { INSPECT, OPEN, RUN }

internal fun playTimeConfirmActionOf(item: PlayTimeItem?): PlayTimeConfirmAction? = when (item) {
    PlayTimeItem.CalendarCard, PlayTimeItem.WaveformCard -> PlayTimeConfirmAction.INSPECT
    PlayTimeItem.PlatformsCard, PlayTimeItem.DevicesCard, PlayTimeItem.MosaicCard,
    PlayTimeItem.LastMonthRecap -> PlayTimeConfirmAction.OPEN
    PlayTimeItem.UploadNow, PlayTimeItem.RefreshFromRomm -> PlayTimeConfirmAction.RUN
    else -> null
}

internal fun playTimeHorizontalScrubOf(item: PlayTimeItem?): PlayTimeScrub? = when (item) {
    PlayTimeItem.CalendarCard -> PlayTimeScrub.CALENDAR
    PlayTimeItem.WaveformCard -> PlayTimeScrub.HOUR
    else -> null
}

internal fun playTimeVerticalScrubOf(figure: PlayTimeFigure): PlayTimeScrub = when (figure) {
    PlayTimeFigure.CALENDAR -> PlayTimeScrub.CALENDAR
    PlayTimeFigure.WAVEFORM -> PlayTimeScrub.WEEKDAY
}

internal fun playTimeScrubStep(scrub: PlayTimeScrub, horizontal: Boolean): Int =
    if (scrub == PlayTimeScrub.CALENDAR && horizontal) DAYS_IN_WEEK else 1

internal fun playTimeFigureHeight(viewport: Float, foot: Float, min: Float): Float =
    (viewport - foot).coerceAtLeast(min)

private fun mosaicGames(state: PlayTimeState): List<MosaicGame> =
    state.games.mapNotNull { entry ->
        entry.key.toLongOrNull()?.let { gameId ->
            MosaicGame(
                gameId = gameId,
                title = entry.name,
                activeMs = entry.activeMs,
                lastPlayed = entry.lastPlayed,
                coverPath = state.coverPaths[gameId]
            )
        }
    }

internal fun playTimeMosaicTiles(state: PlayTimeState): List<MosaicTile> =
    foldMosaic(
        games = mosaicGames(state),
        maxTiles = ComponentDefaults.PlayTimeChart.mosaicMaxTiles,
        minShare = ComponentDefaults.PlayTimeChart.mosaicMinShareRatio
    )

internal fun playTimeScrubSize(scrub: PlayTimeScrub, state: PlayTimeState): Int = when (scrub) {
    PlayTimeScrub.CALENDAR -> state.days.size
    PlayTimeScrub.WEEKDAY -> DAYS_IN_WEEK
    PlayTimeScrub.HOUR -> HOURS_IN_DAY
}

internal fun playTimeScrubInitial(scrub: PlayTimeScrub, state: PlayTimeState): Int? = when (scrub) {
    PlayTimeScrub.CALENDAR -> state.days.indexOfLast { it.activeMs > 0L }
        .takeIf { it >= 0 } ?: state.days.lastIndex.takeIf { it >= 0 }
    PlayTimeScrub.WEEKDAY -> LocalDateTime.now().dayOfWeek.value - 1
    PlayTimeScrub.HOUR -> LocalDateTime.now().hour
}

internal fun playTimeScrubIndex(scrub: PlayTimeScrub, state: PlayTimeState): Int? {
    val size = playTimeScrubSize(scrub, state)
    return state.scrubs[scrub]?.takeIf { it in 0 until size } ?: playTimeScrubInitial(scrub, state)
}

@Composable
internal fun playTimeLabel(ms: Long): String =
    formatPlayTime(LocalContext.current, (ms / MS_PER_MINUTE).toInt())

@Composable
fun PlayTimeSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val playTime = uiState.playTime
    val context = LocalContext.current
    val layoutState = remember(playTime.isLoading, playTime.hasLoaded, playTime.isEmpty, playTime.tab) {
        PlayTimeLayoutState.from(uiState)
    }
    val visibleItems = remember(layoutState) { playTimeLayout.visibleItems(layoutState) }
    val sections = remember(layoutState, context) { playTimeLayout.buildSections(layoutState, context) }
    val chart = ComponentDefaults.PlayTimeChart

    PlayTimePresentation(uiState, visibleItems, layoutState)

    Column(
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        if (!layoutState.isLoading) {
            PlayTimeNumbers(state = playTime)
        }
        if (layoutState.hasData) {
            PlayTimeTabStrip(
                current = playTime.tab,
                focused = uiState.focusedIndex == playTimeLayout.focusIndexOf(PlayTimeItem.TabRow, layoutState),
                onSelect = { tab ->
                    viewModel.setPlayTimeEngagedFigure(null)
                    viewModel.setFocusIndex(playTimeLayout.focusIndexOf(PlayTimeItem.TabRow, layoutState))
                    viewModel.setPlayTimeTab(tab)
                }
            )
        }
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
            val figureHeight = playTimeFigureHeight(
                viewport = maxHeight.value,
                foot = chart.figureFoot.toFloat(),
                min = chart.figureMinHeight.toFloat()
            ).dp
            SectionPaneLayout(
                items = visibleItems,
                sections = sections,
                focusedIndex = uiState.focusedIndex,
                focusToListIndex = { playTimeLayout.focusToListIndex(it, layoutState) },
                itemKey = { it.key },
                isNavItem = { it is PlayTimeItem.SectionSpacer || it is PlayTimeItem.TabRow },
                isHeader = { it is PlayTimeItem.Header },
                onSectionTap = { viewModel.setFocusIndex(it.focusStartIndex) },
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) { item ->
                PlayTimeItemContent(
                    item = item,
                    uiState = uiState,
                    viewModel = viewModel,
                    layoutState = layoutState,
                    figureHeight = figureHeight
                )
            }
        }
    }
}

@Composable
private fun PlayTimeItemContent(
    item: PlayTimeItem,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    layoutState: PlayTimeLayoutState,
    figureHeight: Dp
) {
    val playTime = uiState.playTime
    val wide = playTimeIsWide()
    val focused = uiState.focusedIndex == playTimeLayout.focusIndexOf(item, layoutState)
    val engaged = playTime.engagedFigure != null && playTime.engagedFigure == playTimeFigureOf(item)
    val focus = {
        if (!engaged) viewModel.setPlayTimeEngagedFigure(null)
        viewModel.setFocusIndex(playTimeLayout.focusIndexOf(item, layoutState))
    }
    when (item) {
        is PlayTimeItem.Header -> GroupHeader(stringResource(item.titleRes), ruled = true)
        is PlayTimeItem.SectionSpacer -> Spacer(modifier = Modifier.height(Dimens.spacingMd))

        PlayTimeItem.TabRow -> Spacer(modifier = Modifier.height(0.dp))

        PlayTimeItem.LoadingState -> PlayTimeMessageCard(
            title = stringResource(R.string.settings_play_time_loading_title),
            message = stringResource(R.string.settings_play_time_loading_message),
            isWorking = true
        )

        PlayTimeItem.EmptyState -> PlayTimeMessageCard(
            title = stringResource(R.string.settings_play_time_empty_title),
            message = stringResource(R.string.settings_play_time_empty_message),
            isWorking = false
        )

        PlayTimeItem.CalendarCard -> PlayTimeCalendarCard(
            state = playTime,
            isFocused = focused,
            isEngaged = engaged,
            wide = wide,
            onFocus = focus,
            onCellTap = { index ->
                focus()
                viewModel.setPlayTimeEngagedFigure(PlayTimeFigure.CALENDAR)
                viewModel.setPlayTimeScrub(PlayTimeScrub.CALENDAR, index)
            },
            modifier = Modifier.height(figureHeight)
        )

        PlayTimeItem.WaveformCard -> PlayTimeWaveformCard(
            state = playTime,
            isFocused = focused,
            isEngaged = engaged,
            wide = wide,
            onFocus = focus,
            onCellTap = { weekday, hour ->
                focus()
                viewModel.setPlayTimeEngagedFigure(PlayTimeFigure.WAVEFORM)
                viewModel.setPlayTimeScrub(PlayTimeScrub.WEEKDAY, weekday)
                viewModel.setPlayTimeScrub(PlayTimeScrub.HOUR, hour)
            },
            modifier = Modifier.height(figureHeight)
        )

        PlayTimeItem.PlatformsCard -> PlayTimePlatformsCard(
            state = playTime,
            isFocused = focused,
            wide = wide,
            onOpen = {
                focus()
                viewModel.navigateToPlayTimePlatforms()
            },
            modifier = Modifier.heightIn(min = figureHeight)
        )

        PlayTimeItem.DevicesCard -> PlayTimeDevicesCard(
            state = playTime,
            isFocused = focused,
            wide = wide,
            onOpen = {
                focus()
                viewModel.navigateToPlayTimeDevices()
            },
            modifier = Modifier.heightIn(min = figureHeight)
        )

        PlayTimeItem.MosaicCard -> PlayTimeMosaicCard(
            state = playTime,
            isFocused = focused,
            wide = wide,
            onOpen = {
                focus()
                viewModel.navigateToPlayTimeGames()
            },
            modifier = Modifier.height(figureHeight)
        )

        PlayTimeItem.LastMonthRecap -> ActionPreference(
            icon = Icons.Default.CalendarMonth,
            title = stringResource(R.string.settings_play_time_last_month_title),
            subtitle = stringResource(R.string.settings_play_time_last_month_subtitle),
            isFocused = focused,
            trailingContent = { RowChevron(focused = focused) },
            onClick = {
                focus()
                viewModel.openLastMonthRecap()
            }
        )

        else -> PlayTimeRommRow(item = item, uiState = uiState, viewModel = viewModel, focused = focused)
    }
}

@Composable
private fun PlayTimeRommRow(
    item: PlayTimeItem,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    focused: Boolean
) {
    val playTime = uiState.playTime
    val context = LocalContext.current
    val isOnline = uiState.server.connectionStatus == ConnectionStatus.ONLINE
    when (item) {
        PlayTimeItem.RommOnServer -> InfoPreference(
            title = stringResource(R.string.settings_play_time_romm_on_server_title),
            value = playTime.sessionsOnRomm.toString(),
            isFocused = focused
        )

        PlayTimeItem.RommPending -> InfoPreference(
            title = stringResource(R.string.settings_play_time_romm_pending_title),
            value = playTime.sessionsPending.toString(),
            subtitle = stringResource(R.string.settings_play_time_romm_pending_subtitle),
            isFocused = focused
        )

        PlayTimeItem.RommUnlinked -> InfoPreference(
            title = stringResource(R.string.settings_play_time_romm_unlinked_title),
            value = playTime.sessionsUnlinked.toString(),
            subtitle = stringResource(R.string.settings_play_time_romm_unlinked_subtitle),
            isFocused = focused
        )

        PlayTimeItem.RommLastUpload -> InfoPreference(
            title = stringResource(R.string.settings_play_time_romm_last_upload_title),
            value = playTime.lastUploadAt?.let { formatClockDateTime(context, it.toEpochMilli()) }
                ?: stringResource(R.string.settings_play_time_romm_last_upload_never),
            isFocused = focused
        )

        PlayTimeItem.RommPulled -> InfoPreference(
            title = stringResource(R.string.settings_play_time_romm_pulled_title),
            value = playTime.sessionsFromOtherDevices.toString(),
            isFocused = focused
        )

        PlayTimeItem.RommLastRefresh -> InfoPreference(
            title = stringResource(R.string.settings_play_time_romm_last_refresh_title),
            value = playTime.lastPullAt?.let { formatClockDateTime(context, it.toEpochMilli()) }
                ?: stringResource(R.string.settings_play_time_romm_last_refresh_never),
            isFocused = focused
        )

        PlayTimeItem.UploadNow -> ActionPreference(
            icon = Icons.Default.CloudUpload,
            title = stringResource(R.string.settings_play_time_romm_upload_title),
            subtitle = when {
                playTime.isUploading -> stringResource(R.string.settings_play_time_romm_upload_busy)
                !isOnline -> stringResource(R.string.settings_play_time_romm_upload_offline)
                playTime.uploadNotice != null -> playTime.uploadNotice.resolve()
                else -> stringResource(R.string.settings_play_time_romm_upload_subtitle)
            },
            isFocused = focused,
            isEnabled = isOnline && !playTime.isUploading,
            spinIcon = playTime.isUploading,
            onClick = { viewModel.uploadPlaySessionsNow() }
        )

        PlayTimeItem.RefreshFromRomm -> ActionPreference(
            icon = Icons.Default.Refresh,
            title = stringResource(R.string.settings_play_time_romm_refresh_title),
            subtitle = when {
                playTime.isPulling -> stringResource(R.string.settings_play_time_romm_refresh_busy)
                !isOnline -> stringResource(R.string.settings_play_time_romm_refresh_offline)
                playTime.pullNotice != null -> playTime.pullNotice.resolve()
                else -> stringResource(R.string.settings_play_time_romm_refresh_subtitle)
            },
            isFocused = focused,
            isEnabled = isOnline && !playTime.isPulling,
            spinIcon = playTime.isPulling,
            onClick = { viewModel.refreshPlaySessionsFromRomm() }
        )

        else -> Unit
    }
}
