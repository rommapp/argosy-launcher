package com.nendo.argosy.ui.common.savechannel.snapshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.savechannel.SaveHistoryBend
import com.nendo.argosy.ui.common.savechannel.SaveHistoryNode
import com.nendo.argosy.ui.common.savechannel.SaveHistoryNodeLines
import com.nendo.argosy.ui.common.savechannel.saveHistoryNodeLines
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.rowLabelColor
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.scrollEdgeFade

private const val ROW_FORK = "fork"
private const val ROW_LOADING = "loading"

@Composable
internal fun SnapshotPastSavesModal(
    open: SnapshotPastSavesUi,
    isActive: Boolean,
    coverPath: String?,
    actions: SnapshotViewActions
) {
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(open.focusIndex, open.isLoading) {
        if (open.rowCount > 0) listState.animateScrollToItemCentered(open.focusIndex, reduced)
    }
    OlderSavesEffect(listState, open, actions)
    val count = pluralStringResource(R.plurals.save_versions_past_saves_count, open.saveCount, open.saveCount)
    Modal(
        centered = true,
        title = open.label,
        subtitle = open.versionName?.let { stringResource(R.string.save_channels_row_fact_joined, it, count) } ?: count,
        baseWidth = Dimens.modalWidthXl,
        onDismiss = actions::closeOverlay
    ) {
        when {
            open.isLoading -> SnapshotSkeleton()
            open.rowCount == 0 -> SnapshotMessage(stringResource(R.string.save_channels_cards_empty))
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false).scrollEdgeFade(listState)
            ) {
                itemsIndexed(open.cards, key = { _, card -> card.key }) { index, card ->
                    val hasRowBelow = open.hasMore || open.fork != null
                    PastSaveRow(
                        card = card,
                        lines = saveHistoryNodeLines(index, open.cards.size + if (hasRowBelow) 1 else 0),
                        coverPath = coverPath,
                        isFocused = isActive && open.focusIndex == index,
                        onClick = { actions.tapPastSave(index) }
                    )
                }
                if (open.isLoadingMore) {
                    item(key = ROW_LOADING) {
                        ArgosyRow(focused = false) {
                            SaveHistoryNode(lines = SaveHistoryNodeLines(above = true, below = false), hollow = true)
                            BusyIndicator(modifier = Modifier.size(Dimens.iconSm))
                        }
                    }
                }
                open.fork?.let { fork ->
                    item(key = ROW_FORK) {
                        ForkRow(
                            fork = fork,
                            coverPath = coverPath,
                            isFocused = isActive && open.isForkFocused,
                            onClick = { actions.tapPastSave(open.cards.size) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OlderSavesEffect(listState: LazyListState, open: SnapshotPastSavesUi, actions: SnapshotViewActions) {
    val isAtEnd by remember(listState) { derivedStateOf { !listState.canScrollForward && listState.layoutInfo.totalItemsCount > 0 } }
    LaunchedEffect(isAtEnd, open.canLoadOlder) {
        if (isAtEnd && open.canLoadOlder) actions.reachEndOfPastSaves()
    }
}

@Composable
private fun PastSaveRow(
    card: SnapshotCardUi,
    lines: SaveHistoryNodeLines,
    coverPath: String?,
    isFocused: Boolean,
    onClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    ArgosyRow(focused = isFocused, minHeight = Dimens.menuRowHeightLg, onClick = onClick) {
        SaveHistoryNode(lines = lines, hollow = !card.isActive, current = card.isActive)
        SnapshotThumb(card.thumbnailUrl, coverPath, Modifier.width(HISTORY_THUMB_WIDTH))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
            Text(
                text = snapshotSavedTime(card.savedAt).orEmpty(),
                style = type.row,
                color = rowLabelColor(isFocused),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = card.source(),
                style = type.fact,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            SnapshotCardBadges(card, theme.statusWarning, showCurrent = false)
        }
        if (card.isActive) SnapshotChip(stringResource(R.string.save_versions_past_saves_active_save), theme.accentInk)
    }
}

@Composable
private fun ForkRow(fork: SnapshotForkUi, coverPath: String?, isFocused: Boolean, onClick: () -> Unit) {
    val type = LocalArgosyType.current
    val time = snapshotSavedTime(fork.card.savedAt).orEmpty()
    ArgosyRow(focused = isFocused, minHeight = Dimens.menuRowHeightLg, onClick = onClick) {
        SaveHistoryBend()
        SnapshotThumb(
            fork.card.thumbnailUrl,
            coverPath,
            Modifier.width(HISTORY_THUMB_WIDTH).alpha(ColorTokens.Text.faintAlpha)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
            Text(
                text = stringResource(R.string.save_versions_past_saves_forked_from, fork.channelLabel),
                style = type.row,
                color = if (isFocused) rowLabelColor(focused = true) else LocalArgosyTheme.current.textFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.save_channels_row_fact_joined, time, fork.card.source()),
                style = type.fact,
                color = LocalArgosyTheme.current.textFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        RowChevron(focused = isFocused)
    }
}

@Composable
internal fun SnapshotCardUi.source(): String =
    if (isOlderClient) fileName.orEmpty() else (device ?: SnapshotDeviceUi.Unknown).label()
