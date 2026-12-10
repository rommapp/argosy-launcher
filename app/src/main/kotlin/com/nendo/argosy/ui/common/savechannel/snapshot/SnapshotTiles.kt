package com.nendo.argosy.ui.common.savechannel.snapshot

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.ScreenshotImage
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.util.formatRelativeTime

internal const val THUMB_ASPECT = 4f / 3f
private const val CHIP_FILL_ALPHA = 0.18f
private const val MUTED_ALPHA = 0.7f
private const val BADGE_SCRIM_ALPHA = 0.85f
private val TileFocus = FocusIndicators(ring = true, fill = true)

@Composable
internal fun snapshotRelativeTime(iso: String?): String? {
    val context = LocalContext.current
    return remember(iso) { iso?.let { formatRelativeTime(context, it) }?.takeIf { it.isNotEmpty() } }
}

@Composable
internal fun SnapshotDeviceUi.label(): String = when (this) {
    SnapshotDeviceUi.Unknown -> stringResource(R.string.save_channels_device_unknown)
    SnapshotDeviceUi.OtherUser -> stringResource(R.string.save_channels_device_other_user)
    is SnapshotDeviceUi.Named -> name
}

@Composable
internal fun SnapshotThumb(
    url: String?,
    fallbackPath: String?,
    modifier: Modifier = Modifier,
    shape: Shape? = null
) {
    val theme = LocalArgosyTheme.current
    var serverFailed by remember(url) { mutableStateOf(false) }
    val screenshotUrl = url?.takeUnless { serverFailed }
    val model = rememberFileImageModel(screenshotUrl ?: fallbackPath)
    Box(
        modifier = modifier
            .aspectRatio(THUMB_ASPECT)
            .clip(shape ?: RoundedCornerShape(Dimens.radiusControl))
            .background(theme.surfaceRaised),
        contentAlignment = Alignment.Center
    ) {
        if (model != null && screenshotUrl != null) {
            ScreenshotImage(
                model = model,
                contentDescription = null,
                onError = { serverFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        } else if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Save,
                contentDescription = null,
                tint = theme.textFaint,
                modifier = Modifier.size(Dimens.iconMd)
            )
        }
    }
}

@Composable
internal fun SnapshotChip(text: String, color: Color, outlined: Boolean = false) {
    val shape = RoundedCornerShape(Dimens.radiusSmall)
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .then(
                if (outlined) Modifier.border(Dimens.borderThin, color, shape)
                else Modifier.background(color.copy(alpha = CHIP_FILL_ALPHA))
            )
            .padding(horizontal = Dimens.spacingXs)
    )
}

@Composable
internal fun SnapshotOverlayBadge(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(Dimens.radiusSmall))
            .background(LocalArgosyTheme.current.surfaceBase.copy(alpha = BADGE_SCRIM_ALPHA))
            .padding(horizontal = Dimens.spacingXs)
    )
}

@Composable
internal fun SnapshotEyebrow(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = LocalArgosyTheme.current.textSecondary,
        maxLines = 1,
        modifier = modifier
    )
}

@Composable
internal fun SnapshotChannelTile(
    tile: SnapshotTileUi,
    coverPath: String?,
    isFocused: Boolean,
    isExpanded: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    val time = snapshotRelativeTime(tile.savedAt)
    val device = tile.device?.takeIf { time != null }?.label()
    Column(
        modifier = Modifier
            .width(Dimens.saveChannelTileWidth)
            .fillMaxHeight()
            .argosyFocusIndicators(focused = isFocused, indicators = TileFocus, shape = shape)
            .clip(shape)
            .clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
            .padding(Dimens.spacingXs),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        StackedThumb(tile, coverPath)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = tile.label,
                style = MaterialTheme.typography.titleSmall,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isExpanded) {
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = theme.textSecondary,
                    modifier = Modifier.size(Dimens.iconSm)
                )
            }
        }
        Column {
            Text(
                text = time ?: stringResource(R.string.save_channels_tile_subtitle_empty),
                style = MaterialTheme.typography.bodySmall,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (device != null) {
                Text(
                    text = device,
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.textFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        TileChips(tile)
    }
}

@Composable
internal fun SnapshotNewSaveTile(isFocused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    val sheetShape = RoundedCornerShape(Dimens.radiusControl)
    Column(
        modifier = Modifier
            .width(Dimens.saveChannelTileWidth)
            .fillMaxHeight()
            .argosyFocusIndicators(focused = isFocused, indicators = TileFocus, shape = shape)
            .clip(shape)
            .clickableNoFocus(onClick = onClick)
            .padding(Dimens.spacingXs),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimens.spacingXs, end = Dimens.spacingXs)
                .aspectRatio(THUMB_ASPECT)
                .clip(sheetShape)
                .background(theme.surfaceOverlay)
                .border(Dimens.borderThin, theme.hairlineHigh, sheetShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                tint = if (isFocused) theme.accentInk else theme.textSecondary,
                modifier = Modifier.size(Dimens.iconXl)
            )
        }
        Text(
            text = stringResource(R.string.save_channels_section_mine_new),
            style = MaterialTheme.typography.titleSmall,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StackedThumb(tile: SnapshotTileUi, coverPath: String?) {
    val theme = LocalArgosyTheme.current
    val offset = Dimens.spacingXs
    val sheetShape = RoundedCornerShape(Dimens.radiusControl)
    Box(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(start = offset, bottom = offset)
                .clip(sheetShape)
                .background(theme.surfaceOverlay)
                .border(Dimens.borderThin, theme.hairlineHigh, sheetShape)
        )
        SnapshotThumb(
            url = tile.thumbnailUrl,
            fallbackPath = coverPath,
            modifier = Modifier.fillMaxWidth().padding(top = offset, end = offset)
        )
        if (tile.isDeviceChannel) {
            SnapshotOverlayBadge(
                text = stringResource(R.string.save_channels_tile_chip_this_device),
                color = theme.accentInk,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = offset + Dimens.spacingXs, start = Dimens.spacingXs)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TileChips(tile: SnapshotTileUi) {
    if (!tile.isHardcore && !tile.isShared && !tile.hasOnlyOlderSaves) return
    val theme = LocalArgosyTheme.current
    val semantic = LocalArgosyTheme.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        if (tile.isHardcore) {
            SnapshotChip(stringResource(R.string.save_channels_tile_chip_hardcore), semantic.statusWarning)
        }
        if (tile.isShared) {
            val shared = if (tile.isOwn || tile.ownerName == null) {
                stringResource(R.string.save_channels_tile_chip_shared)
            } else {
                stringResource(R.string.save_channels_tile_chip_by_owner, tile.ownerName)
            }
            SnapshotChip(shared, semantic.statusGood)
        }
        if (tile.hasOnlyOlderSaves) {
            SnapshotChip(stringResource(R.string.save_channels_tile_chip_no_snapshots), theme.textSecondary, outlined = true)
        }
    }
}

@Composable
internal fun SnapshotCard(
    card: SnapshotCardUi,
    coverPath: String?,
    isFocused: Boolean,
    onClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val semantic = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    val muted = card.isBranch || card.isOlderClient
    val subtitle = if (card.isOlderClient) card.fileName.orEmpty() else (card.device ?: SnapshotDeviceUi.Unknown).label()
    Column(
        modifier = Modifier
            .width(Dimens.saveChannelCardWidth)
            .fillMaxHeight()
            .clip(shape)
            .background(theme.surfaceOverlay)
            .argosyFocusIndicators(focused = isFocused, indicators = TileFocus, shape = shape)
            .border(Dimens.borderThin, theme.hairlineLow, shape)
            .clickableNoFocus(onClick = onClick)
    ) {
        Box {
            SnapshotThumb(
                url = card.thumbnailUrl,
                fallbackPath = coverPath,
                modifier = Modifier.fillMaxWidth().alpha(if (muted) MUTED_ALPHA else 1f),
                shape = RectangleShape
            )
            if (card.isCurrent) {
                SnapshotOverlayBadge(
                    text = stringResource(R.string.save_channels_card_badge_current),
                    color = theme.accentInk,
                    modifier = Modifier.align(Alignment.TopStart).padding(Dimens.spacingXs)
                )
            }
        }
        Column(
            modifier = Modifier.padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = snapshotRelativeTime(card.savedAt).orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (muted) theme.textSecondary else theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                card.snapshotId?.let {
                    Text(
                        text = stringResource(R.string.save_channels_card_caption_id, it),
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.textFaint,
                        maxLines = 1
                    )
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = theme.textSecondary.copy(alpha = if (muted) MUTED_ALPHA else 1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            SnapshotCardBadges(card, semantic.statusWarning, showCurrent = false)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SnapshotCardBadges(card: SnapshotCardUi, hardcoreColor: Color, showCurrent: Boolean = true) {
    val current = showCurrent && card.isCurrent
    if (!card.isOlderClient && !current && !card.isBranch && !card.isPinned && !card.isHardcore) return
    val theme = LocalArgosyTheme.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        if (card.isOlderClient) {
            SnapshotChip(stringResource(R.string.save_channels_card_badge_older_client), theme.textSecondary, outlined = true)
        }
        if (current) {
            SnapshotChip(stringResource(R.string.save_channels_card_badge_current), theme.accentInk)
        }
        if (card.isBranch) {
            SnapshotChip(stringResource(R.string.save_channels_card_badge_branch), theme.textSecondary, outlined = true)
        }
        if (card.isPinned) {
            SnapshotChip(stringResource(R.string.save_channels_card_badge_pinned), theme.textPrimary)
        }
        if (card.isHardcore) {
            SnapshotChip(stringResource(R.string.save_channels_card_badge_hardcore), hardcoreColor)
        }
    }
}

@Composable
internal fun SnapshotLoadMoreCard(isFocused: Boolean, isLoading: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    Box(
        modifier = Modifier
            .width(Dimens.saveChannelCardWidth)
            .fillMaxHeight()
            .clip(shape)
            .background(theme.surfaceOverlay)
            .argosyFocusIndicators(focused = isFocused, indicators = TileFocus, shape = shape)
            .border(Dimens.borderThin, theme.hairlineLow, shape)
            .clickableNoFocus(enabled = !isLoading, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(Dimens.iconSm), strokeWidth = Dimens.borderMedium)
        } else {
            Text(
                text = stringResource(R.string.save_channels_card_load_more),
                style = MaterialTheme.typography.labelLarge,
                color = theme.textPrimary
            )
        }
    }
}

@Composable
internal fun SnapshotBackupRow(
    backup: SnapshotBackupUi,
    coverPath: String?,
    isFocused: Boolean,
    onClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .argosyFocusIndicators(focused = isFocused, indicators = FocusIndicators.ListRow, shape = shape)
            .clip(shape)
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        SnapshotThumb(backup.thumbnailUrl, coverPath, Modifier.width(Dimens.saveSyncRowCover))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = backup.fileName,
                style = MaterialTheme.typography.bodyMedium,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            snapshotRelativeTime(backup.savedAt)?.let {
                Text(text = it, style = MaterialTheme.typography.bodySmall, color = theme.textSecondary)
            }
        }
        Text(
            text = stringResource(R.string.save_channels_backup_action_copy_to),
            style = MaterialTheme.typography.labelMedium,
            color = if (isFocused) theme.accentInk else theme.textSecondary
        )
    }
}
