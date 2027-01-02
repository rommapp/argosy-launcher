package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.PlatformCores
import com.nendo.argosy.ui.common.reasonRes
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.RowChevronDirection
import com.nendo.argosy.ui.primitives.RowValue
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import com.nendo.argosy.ui.screens.settings.cores.CoreMissingMark
import com.nendo.argosy.ui.screens.settings.cores.CoreNote
import com.nendo.argosy.ui.screens.settings.cores.CoreRow
import com.nendo.argosy.ui.screens.settings.cores.CoreRowText
import com.nendo.argosy.ui.screens.settings.cores.CoresPage
import com.nendo.argosy.ui.screens.settings.cores.ManageCoresState
import com.nendo.argosy.ui.screens.settings.cores.joinedNames
import com.nendo.argosy.ui.screens.settings.cores.platformNoteText
import com.nendo.argosy.ui.screens.settings.cores.pressCoresRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.util.formatBytes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.FormatStyle
import java.util.Locale

private sealed class CoresItem(val key: String, val section: String) {
    data object Updates : CoresItem("updates", "all")
    data object Downloaded : CoresItem("downloaded", "all")
    data object Header : CoresItem("header", "platforms")
    data class Platform(val row: PlatformCores) : CoresItem(row.platform.slug, "platforms")
}

private fun coresLayout(state: ManageCoresState): SettingsLayout<CoresItem, Unit> = SettingsLayout(
    allItems = buildList {
        add(CoresItem.Updates)
        add(CoresItem.Downloaded)
        if (state.cores.platforms.isNotEmpty()) add(CoresItem.Header)
        state.cores.platforms.forEach { add(CoresItem.Platform(it)) }
    },
    isFocusable = { it !is CoresItem.Header },
    visibleWhen = { _, _ -> true },
    sectionOf = { it.section }
)

@Composable
fun CoreManagementSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val state by viewModel.manageCores.state.collectAsState()
    if (!state.isLoaded) return
    val layout = remember(state.cores.platforms) { coresLayout(state) }
    val items = remember(layout) { layout.visibleItems(Unit) }
    val indices = remember(layout) { layout.focusIndices(items) }

    SectionPaneLayout(
        items = items,
        sections = remember(layout) { layout.buildSections(Unit) },
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { layout.focusToListIndex(it, Unit) },
        itemKey = { it.key },
        isNavItem = { false },
        isHeader = { it is CoresItem.Header },
        onSectionTap = { viewModel.setFocusIndex(it.focusStartIndex) },
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) { item ->
        val index = indices[item] ?: -1
        val focused = uiState.focusedIndex == index
        val onClick = {
            viewModel.setFocusIndex(index)
            pressCoresRow(viewModel, CoresPage.PLATFORMS, index)
        }
        when (item) {
            CoresItem.Updates -> UpdatesRow(state, focused, onClick)
            CoresItem.Downloaded -> DownloadedCoresRow(state, focused, onClick)
            CoresItem.Header -> GroupHeader(
                title = stringResource(R.string.settings_cores_section_platforms),
                modifier = Modifier.padding(vertical = Dimens.spacingXs),
                inset = false
            )
            is CoresItem.Platform -> PlatformRow(state, item.row, focused, onClick)
        }
    }
}

@Composable
private fun UpdatesRow(state: ManageCoresState, focused: Boolean, onClick: () -> Unit) {
    val updateAll = state.queue.updateAll
    val running = state.queue.jobs.firstOrNull()?.takeIf { it.isInUpdateAll }
    val updates = state.cores.updates
    val label = when {
        updateAll != null && running != null ->
            stringResource(R.string.settings_cores_updating, ManageCoresState.nameOf(running.coreId))
        updateAll != null -> stringResource(R.string.settings_cores_update_waiting)
        updates.isNotEmpty() -> pluralStringResource(R.plurals.settings_cores_update_all, updates.size, updates.size)
        state.check.isRunning -> stringResource(R.string.settings_cores_checking)
        else -> stringResource(R.string.settings_cores_check)
    }
    val failed = state.failedUpdates
    val failure = failed.firstNotNullOfOrNull { state.queue.failures[it.info.coreId] }
        ?.let { CoreNote.Failed(joinedNames(failed.map { core -> core.info.displayName }), it) }
        ?.takeIf { updateAll == null }
    CoreRow(
        text = CoreRowText(label, updatesDetail(state, failure), failure),
        focused = focused,
        onClick = onClick,
        icon = Icons.Default.Sync,
        progress = updateAll?.let { (it.done + (running?.percent ?: 0) / FULL) / it.total }
    ) {}
}

@Composable
private fun updatesDetail(state: ManageCoresState, failure: CoreNote.Failed?): String {
    val updateAll = state.queue.updateAll
    val updates = state.cores.updates
    val downloaded = state.cores.downloaded.size
    return when {
        updateAll != null -> stringResource(R.string.settings_cores_update_position, updateAll.position, updateAll.total)
        failure != null -> stringResource(
            R.string.settings_cores_update_failed,
            failure.coreName,
            stringResource(failure.failure.reasonRes)
        )
        updates.isNotEmpty() -> joinedNames(updates.map { it.info.displayName })
        state.check.isRunning -> pluralStringResource(R.plurals.settings_cores_checking_detail, downloaded, downloaded)
        state.check.hasFailed -> stringResource(R.string.settings_cores_check_failed)
        downloaded == 0 -> stringResource(R.string.settings_cores_none_downloaded)
        else -> lastCheckedText(state.lastCheckedAt, isFresh = state.check.finishedAt != null)
    }
}

@Composable
private fun DownloadedCoresRow(state: ManageCoresState, focused: Boolean, onClick: () -> Unit) {
    val downloaded = state.cores.downloaded
    val size = formatBytes(state.downloadedBytes)
    val detail = when {
        downloaded.isEmpty() -> stringResource(R.string.settings_cores_downloaded_none_detail)
        downloaded.any { it.keptBytes > 0 } ->
            pluralStringResource(R.plurals.settings_cores_downloaded_detail_older, downloaded.size, downloaded.size, size)
        else -> pluralStringResource(R.plurals.settings_cores_downloaded_detail, downloaded.size, downloaded.size, size)
    }
    CoreRow(
        text = CoreRowText(stringResource(R.string.settings_cores_downloaded_title), detail),
        focused = focused,
        onClick = onClick,
        icon = Icons.Default.Inventory2
    ) {
        RowChevron(focused = focused)
    }
}

@Composable
private fun PlatformRow(state: ManageCoresState, row: PlatformCores, focused: Boolean, onClick: () -> Unit) {
    val note = state.noteOf(row)
    CoreRow(
        text = CoreRowText(row.name, note?.let { platformNoteText(it) }, note),
        focused = focused,
        onClick = onClick
    ) {
        if (!state.isDownloaded(row.inUseId)) CoreMissingMark(focused)
        RowValue(text = row.inUse?.displayName.orEmpty(), focused = focused)
        RowChevron(focused = focused, direction = RowChevronDirection.Down)
    }
}

@Composable
private fun lastCheckedText(at: Instant?, isFresh: Boolean): String {
    val locale = LocalConfiguration.current.locales[0]
    val day = at?.atZone(ZoneId.systemDefault())?.toLocalDate()
    return when {
        isFresh -> stringResource(R.string.settings_cores_checked_just_now)
        day == null -> stringResource(R.string.settings_cores_never_checked)
        day == LocalDate.now() -> stringResource(R.string.settings_cores_checked_today)
        else -> stringResource(R.string.settings_cores_checked_on, mediumDate(locale).format(day))
    }
}

private fun mediumDate(locale: Locale): DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)

internal fun coreBuildDate(raw: String, zone: ZoneId, locale: Locale): String? = try {
    ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME).withZoneSameInstant(zone).format(mediumDate(locale))
} catch (_: DateTimeParseException) {
    null
}

internal fun formatCoreBuildStamp(raw: String, zone: ZoneId, locale: Locale): String =
    try {
        ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME)
            .withZoneSameInstant(zone)
            .format(
                DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                    .withLocale(locale)
            )
    } catch (_: DateTimeParseException) {
        raw
    }

@Composable
internal fun CoreTag(
    text: String,
    color: Color
) {
    Box(
        modifier = Modifier
            .background(
                color = color.copy(alpha = 0.15f),
                shape = RoundedCornerShape(Dimens.radiusSmall)
            )
            .padding(horizontal = Dimens.spacingXs, vertical = 1.dp)
    ) {
        Text(
            text = text,
            style = LocalArgosyType.current.caption,
            color = color,
            fontSize = 9.sp
        )
    }
}

private const val FULL = 100f
