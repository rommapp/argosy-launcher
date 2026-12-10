package com.nendo.argosy.ui.common.savechannel.snapshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.util.formatAbsoluteTimestamp
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.OffsetDateTime

private val PICKER_MAX_HEIGHT = DimensionTokens.Layout.slotPickerListMaxHeight.dp
private const val PICKER_NEW_CHANNEL_KEY = "new_channel"

@Composable
internal fun SnapshotOverlays(state: SnapshotViewState, coverPath: String?, actions: SnapshotViewActions) {
    state.detail?.let { detail ->
        SnapshotDetailOverlay(
            detail = detail,
            coverPath = coverPath,
            isActive = state.copyPicker == null && state.labelEntry == null && state.confirm == null,
            actions = actions
        )
    }
    state.channelMenu?.let { menu ->
        Modal(centered = true, title = menu.label, onDismiss = actions::closeOverlay) {
            menu.actions.forEachIndexed { index, action ->
                SnapshotOverlayRow(
                    label = action.label(),
                    isFocused = state.labelEntry == null && state.confirm == null && menu.focusIndex == index,
                    isDestructive = action == SnapshotChannelAction.DELETE,
                    onClick = { actions.tapOverlayRow(index) }
                )
            }
        }
    }
    state.copyPicker?.let { picker ->
        Modal(centered = true, title = stringResource(R.string.save_channels_copy_picker_title), onDismiss = actions::closeOverlay) {
            LazyColumn(
                modifier = Modifier.heightIn(max = PICKER_MAX_HEIGHT),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                val offset = if (picker.offersNewChannel) 1 else 0
                if (picker.offersNewChannel) {
                    item(key = PICKER_NEW_CHANNEL_KEY) {
                        SnapshotOverlayRow(
                            label = stringResource(R.string.save_channels_copy_picker_new_channel),
                            isFocused = state.confirm == null && picker.isNewChannelFocused,
                            onClick = { actions.tapOverlayRow(0) },
                            icon = Icons.Filled.Add
                        )
                    }
                }
                itemsIndexed(picker.targets, key = { _, target -> target.channelId }) { index, target ->
                    SnapshotOverlayRow(
                        label = target.label,
                        isFocused = state.confirm == null && picker.focusIndex == index + offset,
                        onClick = { actions.tapOverlayRow(index + offset) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SnapshotDetailOverlay(
    detail: SnapshotDetailUi,
    coverPath: String?,
    isActive: Boolean,
    actions: SnapshotViewActions
) {
    val theme = LocalArgosyTheme.current
    val card = detail.card
    val time = snapshotRelativeTime(card.savedAt).orEmpty()
    val title = card.snapshotId?.let { stringResource(R.string.save_channels_detail_title, time, it) } ?: time
    Modal(centered = true, title = title, baseWidth = Dimens.modalWidthXl, onDismiss = actions::closeOverlay) {
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
                SnapshotThumb(
                    url = card.thumbnailUrl,
                    fallbackPath = coverPath,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(Dimens.radiusContainer)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
                ) {
                    SnapshotCardBadges(card, LocalArgosyTheme.current.statusWarning)
                    DetailRow(stringResource(R.string.save_channels_detail_row_channel), detail.channelLabel)
                    if (card.isOlderClient) {
                        DetailRow(stringResource(R.string.save_channels_detail_row_file), card.fileName.orEmpty())
                    } else {
                        DetailRow(
                            stringResource(R.string.save_channels_detail_row_device),
                            (card.device ?: SnapshotDeviceUi.Unknown).label()
                        )
                        DetailRow(
                            stringResource(R.string.save_channels_detail_row_parent),
                            detail.parentId?.let { stringResource(R.string.save_channels_detail_parent_id, it) }
                                ?: stringResource(R.string.save_channels_detail_parent_none)
                        )
                    }
                    absoluteTime(card.savedAt)?.let {
                        DetailRow(stringResource(R.string.save_channels_detail_row_saved), it)
                    }
                }
            }
            if (!card.isOlderClient) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Dimens.radiusContainer))
                        .background(theme.surfaceRaised)
                        .padding(Dimens.spacingSm),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
                ) {
                    SnapshotEyebrow(stringResource(R.string.save_channels_detail_states_title))
                    when {
                        detail.states.isNotEmpty() -> detail.states.forEach { core -> CoreStates(core) }
                        card.isHardcore -> StatesNote(stringResource(R.string.save_channels_detail_states_hardcore))
                        else -> StatesNote(stringResource(R.string.save_channels_detail_states_none))
                    }
                }
            }
            HorizontalDivider(color = theme.hairlineLow)
            val actionRows: @Composable (Int) -> Unit = { from ->
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
                    detail.actions.forEachIndexed { index, action ->
                        if (index >= from) {
                            SnapshotOverlayRow(
                                label = action.label(),
                                isFocused = isActive && detail.focusIndex == index,
                                onClick = { actions.tapOverlayRow(index) },
                                icon = action.icon
                            )
                        }
                    }
                }
            }
            if (detail.hasActivate && detail.actions.size > 1) {
                Row(
                    modifier = Modifier.height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
                ) {
                    ActivateButton(
                        isFocused = isActive && detail.focusIndex == 0,
                        onClick = { actions.tapOverlayRow(0) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    Box(modifier = Modifier.weight(1f)) { actionRows(1) }
                }
            } else {
                actionRows(0)
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        SnapshotEyebrow(label)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = LocalArgosyTheme.current.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoreStates(core: SnapshotCoreStatesUi) {
    val theme = LocalArgosyTheme.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Text(
            text = core.core,
            style = MaterialTheme.typography.bodyMedium,
            color = theme.textPrimary,
            maxLines = 1
        )
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            core.slots.forEach { slot ->
                SnapshotChip(
                    text = if (slot == AUTO_SLOT) stringResource(R.string.save_channels_detail_state_slot_auto)
                    else stringResource(R.string.save_channels_detail_state_slot_numbered, slot),
                    color = theme.textSecondary,
                    outlined = true
                )
            }
        }
    }
}

@Composable
private fun StatesNote(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = LocalArgosyTheme.current.textSecondary)
}

@Composable
internal fun SnapshotOverlayRow(
    label: String,
    isFocused: Boolean,
    onClick: () -> Unit,
    isDestructive: Boolean = false,
    icon: ImageVector? = null
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val labelColor = if (isDestructive) theme.statusCritical else theme.textPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.menuRowHeight)
            .argosyFocusIndicators(focused = isFocused, indicators = FocusIndicators.ListRow, shape = shape)
            .clip(shape)
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isDestructive) labelColor else theme.textSecondary,
                modifier = Modifier.size(Dimens.iconSm)
            )
        }
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = labelColor)
    }
}

@Composable
private fun ActivateButton(isFocused: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    Column(
        modifier = modifier
            .clip(shape)
            .background(theme.surfaceRaised)
            .argosyFocusIndicators(focused = isFocused, indicators = FocusIndicators.ListRow, shape = shape)
            .clickableNoFocus(onClick = onClick)
            .padding(Dimens.spacingMd),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs, Alignment.CenterVertically)
    ) {
        Icon(
            imageVector = SnapshotDetailAction.ACTIVATE.icon,
            contentDescription = null,
            tint = theme.accentInk,
            modifier = Modifier.size(Dimens.iconLg)
        )
        Text(
            text = SnapshotDetailAction.ACTIVATE.label(),
            style = MaterialTheme.typography.titleSmall,
            color = theme.textPrimary
        )
    }
}

private val SnapshotDetailAction.icon: ImageVector
    get() = when (this) {
        SnapshotDetailAction.ACTIVATE -> Icons.Filled.PlayArrow
        SnapshotDetailAction.FORK -> Icons.AutoMirrored.Filled.CallSplit
        SnapshotDetailAction.COPY_OVER -> Icons.Filled.ContentCopy
        SnapshotDetailAction.PIN -> Icons.Filled.PushPin
        SnapshotDetailAction.UNPIN -> Icons.Outlined.PushPin
        SnapshotDetailAction.SHARE -> Icons.Filled.Share
        SnapshotDetailAction.UNSHARE -> Icons.Outlined.Share
        SnapshotDetailAction.MAKE_SNAPSHOT -> Icons.Filled.Layers
    }

@Composable
private fun SnapshotDetailAction.label(): String = stringResource(
    when (this) {
        SnapshotDetailAction.ACTIVATE -> R.string.save_channels_detail_action_activate
        SnapshotDetailAction.FORK -> R.string.save_channels_detail_action_fork
        SnapshotDetailAction.COPY_OVER -> R.string.save_channels_detail_action_copy_over
        SnapshotDetailAction.PIN -> R.string.save_channels_detail_action_pin
        SnapshotDetailAction.UNPIN -> R.string.save_channels_detail_action_unpin
        SnapshotDetailAction.SHARE -> R.string.save_channels_detail_action_share
        SnapshotDetailAction.UNSHARE -> R.string.save_channels_detail_action_unshare
        SnapshotDetailAction.MAKE_SNAPSHOT -> R.string.save_channels_detail_action_make_snapshot
    }
)

@Composable
private fun SnapshotChannelAction.label(): String = stringResource(
    when (this) {
        SnapshotChannelAction.USE_ON_DEVICE -> R.string.save_channels_menu_action_use_on_device
        SnapshotChannelAction.RENAME -> R.string.save_channels_menu_action_rename
        SnapshotChannelAction.SHARE -> R.string.save_channels_menu_action_share
        SnapshotChannelAction.STOP_SHARING -> R.string.save_channels_menu_action_stop_sharing
        SnapshotChannelAction.DELETE -> R.string.save_channels_menu_action_delete
    }
)

@Composable
private fun absoluteTime(iso: String?): String? {
    val context = LocalContext.current
    return remember(iso) {
        iso?.let { raw ->
            val instant = runCatching { OffsetDateTime.parse(raw).toInstant() }.getOrNull()
                ?: runCatching { Instant.parse(raw) }.getOrNull()
            instant?.let { formatAbsoluteTimestamp(context, it) }
        }
    }
}

private const val AUTO_SLOT = "auto"
