package com.nendo.argosy.ui.common.savechannel.snapshot

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Save
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.ScreenshotImage
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rowLabelColor
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import com.nendo.argosy.util.formatAbsoluteTimestamp
import com.nendo.argosy.util.formatRelativeTime
import com.nendo.argosy.util.formatSaveTimestamp
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

internal const val THUMB_ASPECT = 4f / 3f
internal val HISTORY_THUMB_WIDTH = DimensionTokens.Layout.saveHistoryThumbWidth.dp

@Composable
internal fun snapshotSavedTime(iso: String?): String? {
    val context = LocalContext.current
    return remember(iso) { iso?.let(::instantOf)?.let { savedTime(context, it) } }
}

private fun savedTime(context: Context, instant: Instant): String {
    val isToday = instant.atZone(ZoneId.systemDefault()).toLocalDate() == LocalDate.now()
    return if (isToday) formatSaveTimestamp(context, instant.toEpochMilli()) else formatAbsoluteTimestamp(context, instant)
}

internal fun instantOf(iso: String): Instant? =
    runCatching { OffsetDateTime.parse(iso).toInstant() }.getOrNull() ?: runCatching { Instant.parse(iso) }.getOrNull()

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
            .clip(shape ?: RoundedCornerShape(Dimens.radiusSmall))
            .background(theme.surfaceSunken),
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
        style = LocalArgosyType.current.caption,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .then(
                if (outlined) {
                    Modifier.border(Dimens.borderThin, color, shape)
                } else {
                    Modifier.background(
                        LocalArgosyTheme.current.textPrimary.copy(alpha = ComponentDefaults.RowFrame.restFillAlpha)
                    )
                }
            )
            .padding(horizontal = Dimens.spacingXs)
    )
}

@Composable
internal fun SnapshotEyebrow(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = LocalArgosyType.current.caption,
        color = LocalArgosyTheme.current.textFaint,
        maxLines = 1,
        modifier = modifier
    )
}

@Composable
internal fun SnapshotChannelRow(
    tile: SnapshotTileUi,
    coverPath: String?,
    isFocused: Boolean,
    isInPanel: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val time = snapshotSavedTime(tile.savedAt)
    val device = tile.device?.takeIf { time != null }?.label()
    val fact = when {
        time == null -> stringResource(R.string.save_channels_tile_subtitle_empty)
        device == null -> time
        else -> stringResource(R.string.save_channels_row_fact_joined, time, device)
    }
    ArgosyRow(
        focused = isFocused,
        restFill = isInPanel,
        minHeight = Dimens.menuRowHeightLg,
        onClick = onClick,
        onLongClick = onLongClick
    ) {
        SnapshotThumb(
            url = tile.thumbnailUrl,
            fallbackPath = coverPath,
            modifier = Modifier.width(HISTORY_THUMB_WIDTH)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            Text(
                text = tile.label,
                style = type.row,
                color = rowLabelColor(isFocused),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = fact,
                style = type.fact,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            TileChips(tile)
        }
        if (tile.saveCount > 0) {
            Text(
                text = pluralStringResource(R.plurals.save_versions_channel_save_count, tile.saveCount, tile.saveCount),
                style = type.fact,
                color = theme.textSecondary,
                maxLines = 1
            )
        }
        RowChevron(focused = isFocused)
    }
}

@Composable
internal fun SnapshotNewChannelRow(isFocused: Boolean, onClick: () -> Unit) {
    ArgosyRow(focused = isFocused, onClick = onClick) {
        RowIcon(icon = Icons.Filled.Add, focused = isFocused, size = Dimens.iconSm)
        RowText(
            label = stringResource(R.string.save_channels_section_mine_new),
            focused = isFocused,
            labelMaxLines = 1,
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TileChips(tile: SnapshotTileUi) {
    if (!tile.holdsActiveSave && !tile.isHardcore && !tile.isShared && !tile.hasOnlyOlderSaves) return
    val theme = LocalArgosyTheme.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        if (tile.holdsActiveSave) {
            SnapshotChip(stringResource(R.string.save_versions_channel_active_save), theme.accentInk)
        }
        if (tile.isHardcore) {
            SnapshotChip(stringResource(R.string.save_channels_tile_chip_hardcore), theme.statusWarning)
        }
        if (tile.isShared) {
            val shared = if (tile.isOwn || tile.ownerName == null) {
                stringResource(R.string.save_channels_tile_chip_shared)
            } else {
                stringResource(R.string.save_channels_tile_chip_by_owner, tile.ownerName)
            }
            SnapshotChip(shared, theme.statusGood)
        }
        if (tile.hasOnlyOlderSaves) {
            SnapshotChip(stringResource(R.string.save_channels_tile_chip_no_snapshots), theme.textSecondary, outlined = true)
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
            SnapshotChip(stringResource(R.string.save_channels_card_badge_current), theme.textPrimary)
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
internal fun SnapshotBackupRow(
    backup: SnapshotBackupUi,
    coverPath: String?,
    isFocused: Boolean,
    onClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    ArgosyRow(focused = isFocused, restFill = true, minHeight = Dimens.menuRowHeightLg, onClick = onClick) {
        SnapshotThumb(backup.thumbnailUrl, coverPath, Modifier.width(HISTORY_THUMB_WIDTH))
        RowText(
            label = backup.fileName,
            supporting = snapshotBackupLine(backup),
            focused = isFocused,
            labelMaxLines = 1,
            supportingMaxLines = 1,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(R.string.save_channels_backup_action_copy_to),
            style = LocalArgosyType.current.body,
            color = if (isFocused) theme.textPrimary else theme.textSecondary,
            maxLines = 1
        )
    }
}
