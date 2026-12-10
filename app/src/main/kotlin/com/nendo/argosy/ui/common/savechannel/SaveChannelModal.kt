package com.nendo.argosy.ui.common.savechannel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.repository.SaveSyncApiClient
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.nendo.argosy.ui.common.StateScreenshotViewer
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.common.displayName
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotChannelView
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotEntryOverlays
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotFocusPanel
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotOverlays
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotViewActions
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotViewState
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.TextEntryFocus
import com.nendo.argosy.ui.components.TextEntryModal
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.Overlay
import com.nendo.argosy.ui.primitives.OverlayTier
import com.nendo.argosy.ui.primitives.ProgressBarStyle
import com.nendo.argosy.ui.primitives.RowChosenMark
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rowLabelColor
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.util.formatSaveSize
import com.nendo.argosy.util.formatSaveTimestamp

private val SLOT_PICKER_LIST_MAX_HEIGHT = DimensionTokens.Layout.slotPickerListMaxHeight.dp
private val SAVES_DRAWER_WIDTH = DimensionTokens.Layout.savesDrawerWidth.dp
private const val SLOT_COLUMN_WEIGHT = 0.4f
private const val HISTORY_COLUMN_WEIGHT = 0.6f
private const val SAVE_LIST_WEIGHT = 0.59f
private const val SAVE_PANEL_WEIGHT = 0.41f

private fun isWiderThanSavesDrawer(contentWidth: Dp): Boolean = contentWidth > SAVES_DRAWER_WIDTH

private data class SaveDrawerAction(
    val button: InputButton,
    val label: String,
    val icon: ImageVector,
    val destructive: Boolean = false
)

/**
 * The saves view for a game: a drawer at 16:9 and a takeover at 4:3. [onSync] is drawn as the
 * Sync button while the shoulder button syncs, which is when the States tab is absent.
 */
@Composable
fun SaveChannelModal(
    state: SaveChannelState,
    savePath: String? = null,
    onRenameTextChange: (String) -> Unit,
    onRenameConfirm: () -> Unit = {},
    onRenameCancel: () -> Unit = {},
    onSlotClick: (Int) -> Unit = {},
    onHistoryClick: (Int) -> Unit = {},
    onTabSwitch: (SaveTab) -> Unit = {},
    onStateClick: (Int) -> Unit = {},
    onDismissScreenshotPreview: () -> Unit = {},
    onSlotPickerClick: (Int) -> Unit = {},
    onHintClick: (InputButton) -> Unit = {},
    onDismiss: () -> Unit = {},
    coverPath: String? = null,
    snapshotActions: SnapshotViewActions? = null,
    onSync: (() -> Unit)? = null
) {
    if (!state.isVisible) return
    val snapshotView = state.snapshot?.takeIf { snapshotActions != null }
    val sidePadding = ComponentDefaults.Overlay.modalPaddingDp.dp

    Overlay(onDismiss = onDismiss, tier = OverlayTier.Rich, maxWidth = SAVES_DRAWER_WIDTH) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = sidePadding,
                    end = sidePadding,
                    top = ComponentDefaults.Overlay.modalPaddingTopDp.dp,
                    bottom = sidePadding
                )
        ) {
        val panelView = snapshotView?.takeIf {
            snapshotActions != null && state.selectedTab == SaveTab.SAVES &&
                !it.isLoading && !it.loadFailed && isWiderThanSavesDrawer(maxWidth)
        }
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)
        ) {
        Column(modifier = Modifier.weight(SAVE_LIST_WEIGHT).fillMaxHeight()) {
            DrawerHeader(
                coverPath = coverPath,
                activeChannel = state.activeChannel,
                showActiveChannel = state.snapshot == null,
                isSyncing = state.isSyncing,
                onSync = onSync?.takeIf { state.snapshot == null && !state.supportsStates }
            )

            if (state.showsStatesTab) {
                Spacer(modifier = Modifier.height(Dimens.spacingMd))
                TabRow(selectedTab = state.selectedTab, onTabSwitch = onTabSwitch)
            }
            Spacer(modifier = Modifier.height(Dimens.spacingSm))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dimens.borderThin)
                    .background(LocalArgosyTheme.current.hairlineHigh)
            )
            Spacer(modifier = Modifier.height(Dimens.spacingSm))

            if (state.isLoadingServer) {
                ArgosyProgressBar(progress = null, style = ProgressBarStyle.Working)
                Spacer(modifier = Modifier.height(Dimens.spacingSm))
            }

            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                when {
                    state.isLoading -> BusyIndicator(modifier = Modifier.align(Alignment.Center))
                    state.selectedTab == SaveTab.STATES -> StatesTabContent(state = state, onStateClick = onStateClick)
                    snapshotView != null && snapshotActions != null -> SnapshotChannelView(
                        state = snapshotView,
                        coverPath = coverPath,
                        actions = snapshotActions
                    )
                    else -> SavesTabContent(
                        state = state,
                        onSlotClick = onSlotClick,
                        onHistoryClick = onHistoryClick
                    )
                }
            }

            val actions = if (snapshotView != null && state.selectedTab == SaveTab.SAVES) {
                snapshotDrawerActions(snapshotView)
            } else {
                legacyDrawerActions(state)
            }
            DrawerActions(actions = actions, onHintClick = onHintClick)
        }
        if (panelView != null && snapshotActions != null) {
            SnapshotFocusPanel(
                state = panelView,
                coverPath = coverPath,
                actions = snapshotActions,
                modifier = Modifier.weight(SAVE_PANEL_WEIGHT)
            )
        }
        }
        }
    }

    if (snapshotView != null && snapshotActions != null && state.selectedTab == SaveTab.SAVES) {
        SnapshotOverlays(state = snapshotView, coverPath = coverPath, actions = snapshotActions)
        SnapshotEntryOverlays(state = snapshotView, actions = snapshotActions)
    }

    if (state.showRestoreConfirmation && state.restoreSelectedEntry != null) {
        RestoreConfirmationOverlay(onHintClick = onHintClick)
    }

    if (state.showRenameDialog) {
        RenameChannelOverlay(
            mode = state.renameMode,
            text = state.renameText,
            focus = state.renameFocus,
            onTextChange = onRenameTextChange,
            onConfirm = onRenameConfirm,
            onCancel = onRenameCancel
        )
    }

    if (state.showDeleteConfirmation && state.deleteTarget != null) {
        DeleteConfirmationOverlay(target = state.deleteTarget, onHintClick = onHintClick)
    }

    if (state.showVersionMismatchDialog && state.versionMismatchState != null) {
        VersionMismatchOverlay(
            savedCoreId = state.versionMismatchState.coreId,
            savedVersion = state.versionMismatchState.coreVersion,
            currentCoreId = state.currentCoreId,
            currentVersion = state.currentCoreVersion,
            onHintClick = onHintClick
        )
    }

    if (state.showStateDeleteConfirmation && state.stateDeleteTarget != null) {
        StateDeleteConfirmationOverlay(
            slotNumber = state.stateDeleteTarget.slotNumber,
            onHintClick = onHintClick
        )
    }

    if (state.showStateReplaceAutoConfirmation && state.stateReplaceAutoTarget != null) {
        StateReplaceAutoConfirmationOverlay(
            slotNumber = state.stateReplaceAutoTarget.slotNumber,
            onHintClick = onHintClick
        )
    }

    if (state.showMigrateConfirmation && state.migrateChannelName != null) {
        MigrateConfirmationOverlay(channelName = state.migrateChannelName, onHintClick = onHintClick)
    }

    if (state.showSlotPicker) {
        SlotPickerOverlay(
            items = state.slotPickerItems,
            selectedIndex = state.slotPickerIndex,
            onItemClick = onSlotPickerClick,
            onHintClick = onHintClick
        )
    }

    if (state.showScreenshotPreview && state.screenshotPreviewEntry != null) {
        StateScreenshotViewer(
            screenshotPath = state.screenshotPreviewEntry.screenshotPath ?: "",
            slotLabel = state.screenshotPreviewEntry.displayName(LocalContext.current),
            timestampFormatted = state.screenshotPreviewEntry.timestampFormatted,
            onDismiss = onDismissScreenshotPreview
        )
    }

    if (state.showDeleteLegacyConfirmation && state.deleteLegacyChannelName != null) {
        DeleteLegacyConfirmationOverlay(
            channelName = state.deleteLegacyChannelName,
            saveCount = state.saveSlots.firstOrNull {
                it.channelName == state.deleteLegacyChannelName
            }?.saveCount ?: 0,
            onHintClick = onHintClick
        )
    }
}

@Composable
private fun DrawerHeader(
    coverPath: String?,
    activeChannel: String?,
    showActiveChannel: Boolean,
    isSyncing: Boolean,
    onSync: (() -> Unit)?
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        val cover = rememberFileImageModel(coverPath)
        if (cover != null) {
            AsyncImage(
                model = cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(DimensionTokens.Layout.saveOverviewCoverWidth.dp)
                    .aspectRatio(LocalBoxArtStyle.current.aspectRatio)
                    .clip(RoundedCornerShape(Dimens.radiusSmall))
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            Text(
                text = stringResource(R.string.save_channels_drawer_title),
                style = type.screenTitle,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isSyncing) {
                Text(
                    text = stringResource(R.string.save_channels_drawer_status_syncing),
                    style = type.body,
                    color = theme.textSecondary,
                    maxLines = 1
                )
            }
        }
        if (showActiveChannel) ActiveSaveIndicator(activeChannel = activeChannel)
        if (onSync != null) {
            ActionButton(
                label = stringResource(
                    if (isSyncing) R.string.save_channels_drawer_status_syncing
                    else R.string.save_channels_drawer_action_sync
                ),
                onClick = onSync,
                enabled = !isSyncing,
                icon = Icons.Default.Sync
            )
        }
    }
}

@Composable
private fun TabRow(selectedTab: SaveTab, onTabSwitch: (SaveTab) -> Unit) {
    val theme = LocalArgosyTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)
    ) {
        SaveTab.entries.forEach { tab ->
            val isActive = tab == selectedTab
            Text(
                text = stringResource(
                    when (tab) {
                        SaveTab.SAVES -> R.string.ui_save_channel_tab_saves
                        SaveTab.STATES -> R.string.ui_save_channel_tab_states
                    }
                ),
                style = LocalArgosyType.current.row,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                color = if (isActive) theme.textPrimary else theme.textFaint,
                maxLines = 1,
                modifier = Modifier.clickableNoFocus { onTabSwitch(tab) }
            )
        }
    }
}

@Composable
private fun ActiveSaveIndicator(activeChannel: String?) {
    val theme = LocalArgosyTheme.current
    Text(
        text = SaveSyncApiClient.syncKeyOf(activeChannel),
        style = LocalArgosyType.current.caption,
        color = theme.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .background(
                theme.textPrimary.copy(alpha = ComponentDefaults.RowFrame.restFillAlpha),
                RoundedCornerShape(Dimens.radiusSmall)
            )
            .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs)
    )
}

@Composable
private fun DrawerActions(actions: List<SaveDrawerAction>, onHintClick: (InputButton) -> Unit) {
    if (actions.isEmpty()) return
    Spacer(modifier = Modifier.height(Dimens.spacingSm))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.End),
        verticalAlignment = Alignment.CenterVertically
    ) {
        actions.forEach { action ->
            ActionButton(
                label = action.label,
                onClick = { onHintClick(action.button) },
                glyph = action.button,
                icon = action.icon,
                destructive = action.destructive
            )
        }
    }
}

@Composable
private fun snapshotDrawerActions(snapshot: SnapshotViewState): List<SaveDrawerAction> {
    if (snapshot.hasOverlay) return emptyList()
    val timeline = SaveDrawerAction(
        InputButton.Y,
        stringResource(R.string.save_channels_footer_timeline),
        Icons.Default.AccountTree
    )
    val channelActions = SaveDrawerAction(
        InputButton.X,
        stringResource(R.string.save_channels_footer_channel_actions),
        Icons.Default.MoreHoriz
    )
    return listOfNotNull(
        timeline.takeIf { !snapshot.showsTimeline },
        channelActions.takeIf { snapshot.focusedTile != null }
    )
}

@Composable
private fun legacyDrawerActions(state: SaveChannelState): List<SaveDrawerAction> {
    if (state.showSlotPicker) return emptyList()
    val delete = Icons.Default.Delete
    val migrate = SaveDrawerAction(
        InputButton.A,
        stringResource(R.string.ui_save_channel_footer_migrate),
        Icons.AutoMirrored.Filled.ArrowForward
    )
    val deleteLegacy = SaveDrawerAction(
        InputButton.Y,
        stringResource(R.string.ui_save_channel_footer_delete_legacy_slot),
        delete,
        destructive = true
    )
    val activate = SaveDrawerAction(
        InputButton.A,
        stringResource(R.string.ui_save_channel_footer_activate),
        Icons.Default.Check
    )
    val rename = SaveDrawerAction(
        InputButton.X,
        stringResource(R.string.ui_save_channel_footer_rename),
        Icons.Default.Edit
    )
    val deleteSlot = SaveDrawerAction(
        InputButton.Y,
        stringResource(R.string.ui_save_channel_footer_delete_slot),
        delete,
        destructive = true
    )
    val deleteArchived = SaveDrawerAction(
        InputButton.Y,
        stringResource(R.string.ui_save_channel_footer_delete_archived),
        delete,
        destructive = true
    )
    val restoreSave = SaveDrawerAction(
        InputButton.A,
        stringResource(R.string.ui_save_channel_footer_restore_save),
        Icons.Default.Restore
    )
    val deleteVersion = SaveDrawerAction(
        InputButton.Y,
        stringResource(R.string.ui_save_channel_footer_delete_version),
        delete,
        destructive = true
    )
    val saveAs = SaveDrawerAction(
        InputButton.X,
        stringResource(R.string.ui_save_channel_footer_save_as),
        Icons.Default.SaveAs
    )
    val restoreState = SaveDrawerAction(
        InputButton.A,
        stringResource(R.string.ui_save_channel_footer_restore_state),
        Icons.Default.Restore
    )
    val previewState = SaveDrawerAction(
        InputButton.X,
        stringResource(R.string.ui_save_channel_footer_preview_state),
        Icons.Default.Visibility
    )
    val deleteState = SaveDrawerAction(
        InputButton.Y,
        stringResource(R.string.ui_save_channel_footer_delete_state),
        delete,
        destructive = true
    )
    val downloadState = SaveDrawerAction(
        InputButton.A,
        stringResource(R.string.ui_save_channel_footer_download_state),
        Icons.Default.CloudDownload
    )
    val focusedState = state.focusedStateEntry
    return when {
        state.selectedTab == SaveTab.STATES && focusedState != null && focusedState.localCacheId != null ->
            listOfNotNull(deleteState, previewState.takeIf { focusedState.screenshotPath != null }, restoreState)
        state.selectedTab == SaveTab.STATES ->
            listOfNotNull(downloadState.takeIf { focusedState?.serverStateId != null })
        state.saveFocusColumn == SaveFocusColumn.HISTORY -> listOfNotNull(
            deleteVersion.takeIf { state.canDeleteVersion },
            saveAs.takeIf { state.canLockAsSlot },
            restoreSave
        )
        state.focusedSlot?.isMigrationCandidate == true -> listOf(deleteLegacy, migrate)
        else -> listOfNotNull(
            deleteSlot.takeIf { state.canDeleteSlot },
            deleteArchived.takeIf { state.canDeleteArchived },
            rename.takeIf { state.canRenameSlot },
            activate
        )
    }
}

@Composable
private fun SavesTabContent(
    state: SaveChannelState,
    onSlotClick: (Int) -> Unit,
    onHistoryClick: (Int) -> Unit
) {
    val slotListState = rememberLazyListState()
    val historyListState = rememberLazyListState()

    if (state.saveFocusColumn == SaveFocusColumn.SLOTS) {
        FocusedScroll(listState = slotListState, focusedIndex = state.selectedSlotIndex)
    }

    if (state.saveFocusColumn == SaveFocusColumn.HISTORY) {
        FocusedScroll(listState = historyListState, focusedIndex = state.selectedHistoryIndex)
    }

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Column(modifier = Modifier.weight(SLOT_COLUMN_WEIGHT).fillMaxHeight()) {
            GroupHeader(title = stringResource(R.string.ui_save_channel_slots_heading), ruled = true)
            Spacer(modifier = Modifier.height(Dimens.spacingXs))
            LazyColumn(state = slotListState) {
                itemsIndexed(state.saveSlots, key = { _, slot -> slot.slotKey }) { index, slot ->
                    val isSelected = index == state.selectedSlotIndex &&
                        state.saveFocusColumn == SaveFocusColumn.SLOTS
                    when {
                        slot.isCreateAction -> NewSlotRow(isSelected = isSelected, onClick = { onSlotClick(index) })
                        slot.isMigrationCandidate -> MigrationSlotRow(
                            slot = slot,
                            isSelected = isSelected,
                            onClick = { onSlotClick(index) }
                        )
                        else -> SlotRow(slot = slot, isSelected = isSelected, onClick = { onSlotClick(index) })
                    }
                }
            }
        }

        Column(modifier = Modifier.weight(HISTORY_COLUMN_WEIGHT).fillMaxHeight()) {
            val slotName = state.saveSlots.getOrNull(state.selectedSlotIndex)
                ?.let { if (it.isCreateAction) null else it.displayName }
            GroupHeader(
                title = if (slotName != null) {
                    stringResource(R.string.ui_save_channel_history_heading_named, slotName)
                } else {
                    stringResource(R.string.ui_save_channel_history_heading)
                },
                ruled = true
            )
            Spacer(modifier = Modifier.height(Dimens.spacingXs))

            if (state.saveHistory.isEmpty()) {
                EmptyMessage(stringResource(R.string.ui_save_channel_history_empty))
            } else {
                LazyColumn(state = historyListState) {
                    itemsIndexed(state.saveHistory, key = { _, item -> item.historyKey }) { index, item ->
                        HistoryRow(
                            item = item,
                            lines = saveHistoryNodeLines(index, state.saveHistory.size),
                            isSelected = index == state.selectedHistoryIndex &&
                                state.saveFocusColumn == SaveFocusColumn.HISTORY,
                            onClick = { onHistoryClick(index) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyMessage(text: String) {
    Box(
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingLg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = LocalArgosyType.current.body,
            color = LocalArgosyTheme.current.textSecondary
        )
    }
}

@Composable
private fun StatesTabContent(state: SaveChannelState, onStateClick: (Int) -> Unit) {
    val listState = rememberLazyListState()

    FocusedScroll(listState = listState, focusedIndex = state.focusIndex)

    if (state.statesEntries.isEmpty()) {
        EmptyMessage(stringResource(R.string.ui_save_channel_states_empty))
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        GroupHeader(
            title = stringResource(
                R.string.ui_save_channel_states_heading_named,
                SaveSyncApiClient.syncKeyOf(state.activeChannel)
            ),
            ruled = true
        )
        Spacer(modifier = Modifier.height(Dimens.spacingXs))
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth()) {
            itemsIndexed(
                state.statesEntries,
                key = { _, entry -> "state_${entry.slotNumber}" }
            ) { index, entry ->
                StateSlotRow(
                    entry = entry,
                    isSelected = index == state.focusIndex,
                    onClick = { onStateClick(index) },
                    clickModifier = Modifier.clickableNoFocus {
                        onStateClick(index)
                    }
                )
            }
        }
    }
}

@Composable
private fun SlotRow(slot: SaveSlotItem, isSelected: Boolean, onClick: () -> Unit) {
    ArgosyRow(focused = isSelected, onClick = onClick) {
        RowText(
            label = slot.displayName,
            focused = isSelected,
            chosen = slot.isActive,
            labelMaxLines = 1,
            modifier = Modifier.weight(1f)
        )
        if (slot.saveCount > 0) {
            Text(
                text = "${slot.saveCount}",
                style = LocalArgosyType.current.fact,
                color = LocalArgosyTheme.current.textSecondary
            )
        }
        if (slot.isActive) RowChosenMark()
    }
}

@Composable
private fun NewSlotRow(isSelected: Boolean, onClick: () -> Unit) {
    ArgosyRow(focused = isSelected, onClick = onClick) {
        RowIcon(icon = Icons.Filled.Add, focused = isSelected, size = Dimens.iconSm)
        RowText(
            label = stringResource(R.string.ui_save_channel_slot_new),
            focused = isSelected,
            labelMaxLines = 1,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun MigrationSlotRow(slot: SaveSlotItem, isSelected: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    ArgosyRow(focused = isSelected, onClick = onClick) {
        RowIcon(icon = Icons.Filled.Save, focused = isSelected, tint = theme.textFaint, size = Dimens.iconSm)
        Text(
            text = slot.displayName,
            style = LocalArgosyType.current.row,
            color = if (isSelected) rowLabelColor(focused = true) else theme.textFaint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(R.string.ui_save_channel_slot_legacy_tag),
            style = LocalArgosyType.current.caption,
            color = theme.textFaint
        )
    }
}

@Composable
private fun HistoryRow(
    item: SaveHistoryItem,
    lines: SaveHistoryNodeLines,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    ArgosyRow(focused = isSelected, minHeight = Dimens.menuRowHeightLg, onClick = onClick) {
        SaveHistoryNode(lines = lines, current = item.isActiveRestorePoint)
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                Text(
                    text = formatSaveTimestamp(LocalContext.current, item.timestamp),
                    style = type.row,
                    color = rowLabelColor(isSelected),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (item.isActiveRestorePoint) {
                    RowChosenMark(
                        contentDescription = stringResource(R.string.ui_save_channel_history_active_point)
                    )
                }
                if (item.isLatest) {
                    Text(
                        text = stringResource(R.string.ui_save_channel_history_latest),
                        style = type.caption,
                        color = theme.textSecondary,
                        maxLines = 1
                    )
                }
            }
            Text(text = formatSaveSize(item.size), style = type.fact, color = theme.textSecondary, maxLines = 1)
        }
        Text(
            text = stringResource(
                if (item.isSynced) R.string.ui_save_channel_history_tag_synced
                else R.string.ui_save_channel_history_tag_local
            ),
            style = type.caption,
            color = if (item.isSynced) theme.statusGood else theme.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun SaveConfirmPanel(
    title: String,
    confirmLabel: String,
    cancelLabel: String,
    onHintClick: (InputButton) -> Unit,
    confirmIcon: ImageVector = Icons.Default.Check,
    destructive: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Modal(
        title = title,
        actions = {
            ActionButton(
                label = cancelLabel,
                onClick = { onHintClick(InputButton.B) },
                glyph = InputButton.B,
                icon = Icons.Default.Close
            )
            ActionButton(
                label = confirmLabel,
                onClick = { onHintClick(InputButton.A) },
                primary = !destructive,
                glyph = InputButton.A,
                icon = confirmIcon,
                destructive = destructive
            )
        },
        content = content
    )
}

@Composable
private fun ConfirmMessage(text: String) {
    Text(
        text = text,
        style = LocalArgosyType.current.body,
        color = LocalArgosyTheme.current.textSecondary,
        modifier = Modifier.padding(horizontal = ComponentDefaults.Overlay.modalTitleInsetDp.dp)
    )
}

@Composable
private fun ConfirmNote(text: String, warning: Boolean = false) {
    val theme = LocalArgosyTheme.current
    Text(
        text = text,
        style = LocalArgosyType.current.caption,
        color = if (warning) theme.statusWarning else theme.textFaint,
        modifier = Modifier.padding(
            start = ComponentDefaults.Overlay.modalTitleInsetDp.dp,
            end = ComponentDefaults.Overlay.modalTitleInsetDp.dp,
            top = Dimens.spacingSm
        )
    )
}

@Composable
private fun RestoreConfirmationOverlay(onHintClick: (InputButton) -> Unit) {
    SaveConfirmPanel(
        title = stringResource(R.string.ui_save_channel_restore_title),
        confirmLabel = stringResource(R.string.ui_save_channel_restore_confirm),
        cancelLabel = stringResource(R.string.ui_save_channel_restore_cancel),
        onHintClick = onHintClick,
        confirmIcon = Icons.Default.Restore
    ) {
        ConfirmMessage(stringResource(R.string.ui_save_channel_restore_message))
    }
}

@Composable
internal fun RenameChannelOverlay(
    mode: RenameMode,
    text: String,
    focus: TextEntryFocus,
    onTextChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val title = when (mode) {
        RenameMode.SAVE_AS -> stringResource(R.string.ui_save_channel_rename_title_save_as)
        RenameMode.NEW_SLOT -> stringResource(R.string.ui_save_channel_rename_title_new_slot)
        RenameMode.RENAME -> stringResource(R.string.ui_save_channel_rename_title_rename)
    }
    val confirmLabel = when (mode) {
        RenameMode.SAVE_AS -> stringResource(R.string.ui_save_channel_rename_confirm_save_as)
        RenameMode.NEW_SLOT -> stringResource(R.string.ui_save_channel_rename_confirm_new_slot)
        RenameMode.RENAME -> stringResource(R.string.ui_save_channel_rename_confirm_rename)
    }
    val prompt = when (mode) {
        RenameMode.SAVE_AS -> stringResource(R.string.ui_save_channel_rename_prompt_save_as)
        RenameMode.NEW_SLOT -> stringResource(R.string.ui_save_channel_rename_prompt_new_slot)
        RenameMode.RENAME -> stringResource(R.string.ui_save_channel_rename_prompt_rename)
    }
    TextEntryModal(
        title = title,
        label = title,
        confirmLabel = confirmLabel,
        cancelLabel = stringResource(R.string.ui_save_channel_rename_cancel_button),
        text = text,
        onTextChange = onTextChange,
        onDismiss = onCancel,
        onSubmit = onConfirm,
        focus = focus,
        placeholder = stringResource(R.string.ui_save_channel_rename_placeholder),
        message = prompt
    )
}

@Composable
private fun SlotPickerOverlay(
    items: List<SlotPickerItem>,
    selectedIndex: Int,
    onItemClick: (Int) -> Unit,
    onHintClick: (InputButton) -> Unit
) {
    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = selectedIndex)

    SaveConfirmPanel(
        title = stringResource(R.string.ui_save_channel_slot_picker_title),
        confirmLabel = stringResource(R.string.ui_save_channel_slot_picker_confirm),
        cancelLabel = stringResource(R.string.ui_save_channel_slot_picker_cancel),
        onHintClick = onHintClick
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.heightIn(max = SLOT_PICKER_LIST_MAX_HEIGHT)
        ) {
            itemsIndexed(items, key = { _, item -> item.pickerKey }) { index, item ->
                SlotPickerRow(
                    item = item,
                    isSelected = index == selectedIndex,
                    onClick = { onItemClick(index) }
                )
            }
        }
    }
}

@Composable
private fun SlotPickerRow(item: SlotPickerItem, isSelected: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    ArgosyRow(focused = isSelected, onClick = onClick) {
        RowIcon(
            icon = if (item.isNewSave) Icons.Filled.Add else Icons.Filled.Save,
            focused = isSelected,
            tint = if (item.isBlocked) theme.textDisabled else null,
            size = Dimens.iconSm
        )
        Text(
            text = item.displayName,
            style = LocalArgosyType.current.row,
            color = if (item.isBlocked) theme.textDisabled else rowLabelColor(isSelected),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (item.isBlocked) {
            Text(
                text = stringResource(R.string.ui_save_channel_slot_picker_has_save_tag),
                style = LocalArgosyType.current.caption,
                color = theme.textFaint
            )
        }
    }
}

@Composable
private fun MigrateConfirmationOverlay(channelName: String, onHintClick: (InputButton) -> Unit) {
    SaveConfirmPanel(
        title = stringResource(R.string.ui_save_channel_migrate_title),
        confirmLabel = stringResource(R.string.ui_save_channel_migrate_confirm),
        cancelLabel = stringResource(R.string.ui_save_channel_migrate_cancel),
        onHintClick = onHintClick,
        confirmIcon = Icons.AutoMirrored.Filled.ArrowForward
    ) {
        ConfirmMessage(stringResource(R.string.ui_save_channel_migrate_message, channelName))
        ConfirmNote(stringResource(R.string.ui_save_channel_migrate_note))
    }
}

@Composable
private fun DeleteLegacyConfirmationOverlay(
    channelName: String,
    saveCount: Int,
    onHintClick: (InputButton) -> Unit
) {
    SaveConfirmPanel(
        title = stringResource(R.string.ui_save_channel_delete_legacy_title),
        confirmLabel = stringResource(R.string.ui_save_channel_delete_legacy_confirm),
        cancelLabel = stringResource(R.string.ui_save_channel_delete_legacy_cancel),
        onHintClick = onHintClick,
        confirmIcon = Icons.Default.Delete,
        destructive = true
    ) {
        ConfirmMessage(
            pluralStringResource(
                R.plurals.ui_save_channel_delete_legacy_message,
                saveCount,
                channelName,
                saveCount
            )
        )
        ConfirmNote(stringResource(R.string.ui_save_channel_delete_legacy_note))
    }
}

@Composable
private fun localDeleteNote(onServer: Boolean): String = stringResource(
    if (onServer) R.string.ui_save_channel_delete_local_note else R.string.ui_save_channel_delete_only_copy_note
)

@Composable
private fun DeleteConfirmationOverlay(target: SaveDeleteTarget, onHintClick: (InputButton) -> Unit) {
    val title = when (target) {
        is SaveDeleteTarget.Channel -> stringResource(R.string.ui_save_channel_delete_slot_title)
        is SaveDeleteTarget.Version -> stringResource(R.string.ui_save_channel_delete_version_title)
        is SaveDeleteTarget.Archived -> stringResource(R.string.ui_save_channel_delete_archived_title)
    }
    val message = when (target) {
        is SaveDeleteTarget.Channel ->
            stringResource(R.string.ui_save_channel_delete_slot_message, target.channelName)
        is SaveDeleteTarget.Version -> stringResource(
            R.string.ui_save_channel_delete_version_message,
            formatSaveTimestamp(LocalContext.current, target.timestamp)
        )
        is SaveDeleteTarget.Archived -> pluralStringResource(
            R.plurals.ui_save_channel_delete_archived_message,
            target.cacheIds.size,
            target.cacheIds.size
        )
    }
    val note = when (target) {
        is SaveDeleteTarget.Channel -> stringResource(R.string.ui_save_channel_delete_slot_note)
        is SaveDeleteTarget.Version -> localDeleteNote(target.onServer)
        is SaveDeleteTarget.Archived -> localDeleteNote(target.allOnServer)
    }
    SaveConfirmPanel(
        title = title,
        confirmLabel = stringResource(R.string.ui_save_channel_delete_slot_confirm),
        cancelLabel = stringResource(R.string.ui_save_channel_delete_slot_cancel),
        onHintClick = onHintClick,
        confirmIcon = Icons.Default.Delete,
        destructive = true
    ) {
        ConfirmMessage(message)
        ConfirmNote(note)
    }
}

@Composable
fun VersionMismatchOverlay(
    savedCoreId: String?,
    savedVersion: String?,
    currentCoreId: String?,
    currentVersion: String?,
    onHintClick: (InputButton) -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val inset = Modifier.padding(horizontal = ComponentDefaults.Overlay.modalTitleInsetDp.dp)
    SaveConfirmPanel(
        title = stringResource(R.string.ui_save_channel_version_mismatch_title),
        confirmLabel = stringResource(R.string.ui_save_channel_version_mismatch_confirm),
        cancelLabel = stringResource(R.string.ui_save_channel_version_mismatch_cancel),
        onHintClick = onHintClick,
        confirmIcon = Icons.Default.Restore
    ) {
        Text(
            text = stringResource(R.string.ui_save_channel_version_mismatch_saved_with),
            style = type.caption,
            color = theme.textFaint,
            modifier = inset
        )
        Text(
            text = "${
                savedCoreId ?: stringResource(R.string.ui_save_channel_version_mismatch_saved_core_unknown)
            } ${savedVersion ?: ""}".trim(),
            style = type.body,
            color = theme.textPrimary,
            modifier = inset
        )

        Spacer(modifier = Modifier.height(Dimens.spacingSm))

        Text(
            text = stringResource(R.string.ui_save_channel_version_mismatch_current),
            style = type.caption,
            color = theme.textFaint,
            modifier = inset
        )
        Text(
            text = "${
                currentCoreId ?: stringResource(R.string.ui_save_channel_version_mismatch_current_core_unknown)
            } ${currentVersion ?: ""}".trim(),
            style = type.body,
            color = theme.textPrimary,
            modifier = inset
        )

        ConfirmNote(stringResource(R.string.ui_save_channel_version_mismatch_warning), warning = true)
    }
}

@Composable
private fun StateDeleteConfirmationOverlay(slotNumber: Int, onHintClick: (InputButton) -> Unit) {
    val slotLabel = if (slotNumber == -1) {
        stringResource(R.string.ui_save_channel_delete_state_target_auto)
    } else {
        stringResource(R.string.ui_save_channel_delete_state_target_slot, slotNumber)
    }
    SaveConfirmPanel(
        title = stringResource(R.string.ui_save_channel_delete_state_title),
        confirmLabel = stringResource(R.string.ui_save_channel_delete_state_confirm),
        cancelLabel = stringResource(R.string.ui_save_channel_delete_state_cancel),
        onHintClick = onHintClick,
        confirmIcon = Icons.Default.Delete,
        destructive = true
    ) {
        ConfirmMessage(stringResource(R.string.ui_save_channel_delete_state_message, slotLabel))
        ConfirmNote(stringResource(R.string.ui_save_channel_delete_state_note))
    }
}

@Composable
private fun StateReplaceAutoConfirmationOverlay(slotNumber: Int, onHintClick: (InputButton) -> Unit) {
    SaveConfirmPanel(
        title = stringResource(R.string.ui_save_channel_replace_auto_title),
        confirmLabel = stringResource(R.string.ui_save_channel_replace_auto_confirm),
        cancelLabel = stringResource(R.string.ui_save_channel_replace_auto_cancel),
        onHintClick = onHintClick
    ) {
        ConfirmMessage(stringResource(R.string.ui_save_channel_replace_auto_message, slotNumber))
        ConfirmNote(stringResource(R.string.ui_save_channel_replace_auto_note))
    }
}
