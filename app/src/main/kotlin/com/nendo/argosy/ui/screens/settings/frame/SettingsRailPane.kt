package com.nendo.argosy.ui.screens.settings.frame

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.LocalNavBarOverlayInset
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.rowFrameModifier
import com.nendo.argosy.ui.primitives.rowGap
import com.nendo.argosy.ui.screens.settings.SettingsRailEntry
import com.nendo.argosy.ui.screens.settings.SettingsRailGroup
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.settingsRailEntries
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.scrollEdgeFade

internal sealed interface SettingsRailRow {
    val key: String

    data class Header(val group: SettingsRailGroup) : SettingsRailRow {
        override val key: String get() = "group-${group.name}"
    }

    data class Entry(val entry: SettingsRailEntry) : SettingsRailRow {
        override val key: String get() = entry.name
    }
}

internal fun settingsRailRows(entries: List<SettingsRailEntry>): List<SettingsRailRow> = buildList {
    var group: SettingsRailGroup? = null
    entries.forEach { entry ->
        val entryGroup = entry.group
        if (entryGroup != null && entryGroup != group) add(SettingsRailRow.Header(entryGroup))
        group = entryGroup
        add(SettingsRailRow.Entry(entry))
    }
}

internal fun settingsRailBadgeCount(entry: SettingsRailEntry, state: SettingsUiState): Int = when (entry) {
    SettingsRailEntry.BUILTIN_EMULATOR -> state.emulators.coreUpdatesAvailable
    SettingsRailEntry.MANAGED_INSTALLERS -> state.managedInstallers.rows.count { it.updateAvailable }
    else -> 0
}

@Composable
internal fun SettingsRailPane(
    uiState: SettingsUiState,
    onSelect: (SettingsRailEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val frame = ComponentDefaults.SettingsFrame
    val entries = settingsRailEntries(uiState)
    val rows = remember(entries) { settingsRailRows(entries) }
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    val currentRow = rows.indexOfFirst { it is SettingsRailRow.Entry && it.entry == uiState.railEntry }

    LaunchedEffect(currentRow) {
        if (currentRow >= 0) listState.animateScrollToItemCentered(currentRow, reduced)
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .scrollEdgeFade(listState, length = frame.fadeBottomDp.dp, start = false)
            .scrollEdgeFade(listState, length = frame.fadeTopDp.dp, end = false),
        contentPadding = PaddingValues(bottom = LocalNavBarOverlayInset.current + frame.contentBottomDp.dp)
    ) {
        items(rows, key = { it.key }) { row ->
            when (row) {
                is SettingsRailRow.Header -> GroupHeader(
                    title = stringResource(row.group.titleRes),
                    modifier = Modifier.padding(top = frame.railHeaderTopDp.dp, bottom = frame.railHeaderBottomDp.dp)
                )
                is SettingsRailRow.Entry -> {
                    val current = row.entry == uiState.railEntry
                    val focused = current && uiState.railFocused
                    if (row.entry == SettingsRailEntry.SEARCH) {
                        RailSearchEntry(focused = focused, onClick = { onSelect(row.entry) })
                    } else {
                        RailEntry(
                            title = stringResource(row.entry.titleRes),
                            current = current,
                            focused = focused,
                            badgeCount = settingsRailBadgeCount(row.entry, uiState),
                            onClick = { onSelect(row.entry) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RailEntry(
    title: String,
    current: Boolean,
    focused: Boolean,
    badgeCount: Int,
    onClick: () -> Unit
) {
    val frame = ComponentDefaults.SettingsFrame
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = rowFrameModifier(focused = focused, minHeight = frame.railRowHeightDp.dp, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (current && !focused) {
            Box(
                modifier = Modifier
                    .size(frame.railCurrentDotDp.dp)
                    .background(theme.accent, CircleShape)
            )
            Spacer(modifier = Modifier.width(frame.railCurrentDotGapDp.dp))
        }
        Text(
            text = title,
            style = if (current) type.row.copy(fontWeight = FontWeight.Bold) else type.row,
            color = when {
                focused -> theme.focusLabel
                current -> theme.textPrimary
                else -> theme.textSecondary
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (badgeCount > 0) {
            Spacer(modifier = Modifier.width(rowGap))
            Text(
                text = badgeCount.toString(),
                style = type.fact,
                color = theme.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .widthIn(min = frame.railBadgeMinWidthDp.dp)
                    .background(
                        theme.textPrimary.copy(alpha = frame.railBadgeFillAlpha),
                        RoundedCornerShape(Dimens.radiusSmall)
                    )
                    .padding(horizontal = frame.railBadgePaddingDp.dp)
            )
        }
    }
}

@Composable
private fun RailSearchEntry(focused: Boolean, onClick: () -> Unit) {
    val frame = ComponentDefaults.SettingsFrame
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val ink = if (focused) theme.focusLabel else theme.textSecondary
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = frame.searchBottomDp.dp)
            .clip(shape)
            .background(theme.textPrimary.copy(alpha = frame.searchFillAlpha), shape)
    ) {
        Row(
            modifier = rowFrameModifier(focused = focused, minHeight = frame.railRowHeightDp.dp, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = ink,
                modifier = Modifier.size(frame.searchIconDp.dp)
            )
            Spacer(modifier = Modifier.width(rowGap))
            Text(
                text = stringResource(SettingsRailEntry.SEARCH.titleRes),
                style = LocalArgosyType.current.row,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
