package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.nendo.argosy.ui.common.groupedPluralResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.nendo.argosy.R
import com.nendo.argosy.domain.usecase.storage.GameStorageBreakdown
import com.nendo.argosy.domain.usecase.storage.GameStorageBucket
import com.nendo.argosy.domain.usecase.storage.GameStorageBucketRow
import com.nendo.argosy.domain.usecase.storage.GameStorageFile
import com.nendo.argosy.domain.usecase.storage.GameStorageLocation
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.storageSourceLabelRes
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.LocalNavBarOverlayInset
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.primitives.actionButtonLabelColor
import com.nendo.argosy.ui.primitives.rowPaddingHorizontal
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade
import com.nendo.argosy.util.formatBytes
import com.nendo.argosy.util.formatPlayTime
import com.nendo.argosy.util.formatRelativeTime

private const val MAX_GROUP_FILES = 3

internal sealed interface StorageDetailEntry {
    val key: String

    data class Group(val stopIndex: Int, val row: GameStorageBucketRow) : StorageDetailEntry {
        override val key: String get() = "group_${row.bucket.name}"
    }

    data class File(val index: Int, val name: String, val file: GameStorageFile) : StorageDetailEntry {
        override val key: String get() = "file_$index"
    }

    data class More(val bucket: GameStorageBucket, val count: Int, val bytes: Long) : StorageDetailEntry {
        override val key: String get() = "more_${bucket.name}"
    }

    data class DeleteGame(val stopIndex: Int) : StorageDetailEntry {
        override val key: String get() = "deleteGame"
    }
}

internal fun storageCommonFolder(paths: List<String>): String? {
    if (paths.isEmpty()) return null
    val parents = paths.map { it.substringBeforeLast('/', "") }
    var prefix = parents.first()
    parents.drop(1).forEach { parent ->
        while (prefix.isNotEmpty() && parent != prefix && !parent.startsWith("$prefix/")) {
            prefix = prefix.substringBeforeLast('/', "")
        }
    }
    return prefix.ifEmpty { null }
}

internal fun storageDetailEntries(game: GameStorageBreakdown, folder: String?): List<StorageDetailEntry> = buildList {
    var fileIndex = 0
    game.buckets.forEachIndexed { stopIndex, row ->
        add(StorageDetailEntry.Group(stopIndex, row))
        val files = game.files.filter { it.bucket == row.bucket }
        val shown = if (files.size > MAX_GROUP_FILES) files.take(MAX_GROUP_FILES - 1) else files
        shown.forEach { file ->
            val name = if (folder != null) file.path.removePrefix("$folder/") else file.path
            add(StorageDetailEntry.File(fileIndex++, name, file))
        }
        val hidden = files.drop(shown.size)
        if (hidden.isNotEmpty()) {
            add(StorageDetailEntry.More(row.bucket, hidden.size, hidden.sumOf { it.bytes }))
        }
    }
    add(StorageDetailEntry.DeleteGame(game.buckets.size))
}

@Composable
internal fun StoragePlatformGameDetail(
    game: GameStorageBreakdown,
    focusedStop: Int?,
    onStopTap: (Int) -> Unit,
    onDeleteGroup: (GameStorageBucket) -> Unit,
    onDeleteGame: () -> Unit,
    modifier: Modifier = Modifier
) {
    val folder = remember(game.files) { storageCommonFolder(game.files.map { it.path }) }
    val entries = remember(game, folder) { storageDetailEntries(game, folder) }
    val listState = rememberLazyListState()
    val focusedEntry = remember(entries, focusedStop) {
        if (focusedStop == null) {
            -1
        } else {
            entries.indexOfFirst {
                (it is StorageDetailEntry.Group && it.stopIndex == focusedStop) ||
                    (it is StorageDetailEntry.DeleteGame && it.stopIndex == focusedStop)
            }
        }
    }
    FocusedScroll(listState = listState, focusedIndex = focusedEntry)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        DetailHeader(game = game, folder = folder)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().weight(1f).scrollEdgeFade(listState),
            contentPadding = PaddingValues(bottom = LocalNavBarOverlayInset.current),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            items(entries, key = { it.key }) { entry ->
                when (entry) {
                    is StorageDetailEntry.Group -> GroupRow(
                        row = entry.row,
                        focused = focusedStop == entry.stopIndex,
                        onTap = { onStopTap(entry.stopIndex) },
                        onDelete = { onDeleteGroup(entry.row.bucket) }
                    )

                    is StorageDetailEntry.File -> FileRow(
                        name = entry.name,
                        bytes = entry.file.bytes,
                        warn = entry.file.location == GameStorageLocation.UNKNOWN
                    )

                    is StorageDetailEntry.More -> FileRow(
                        name = groupedPluralResource(
                            R.plurals.settings_storage_detail_more_files,
                            entry.count,
                            entry.count
                        ),
                        bytes = entry.bytes,
                        warn = false
                    )

                    is StorageDetailEntry.DeleteGame -> DeleteGameButton(
                        totalBytes = game.totalBytes,
                        focused = focusedStop == entry.stopIndex,
                        onClick = onDeleteGame
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailHeader(game: GameStorageBreakdown, folder: String?) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val context = LocalContext.current
    val fileCount = game.buckets.sumOf { it.fileCount }
    val facts = listOfNotNull(
        game.platformName,
        groupedPluralResource(
            R.plurals.settings_storage_bucket_stats,
            fileCount,
            fileCount,
            formatBytes(game.totalBytes)
        ),
        stringResource(game.location.labelRes),
        game.source.storageSourceLabelRes?.let { stringResource(it) }
    ).joinToString(STORAGE_FACT_SEPARATOR)
    val lastPlayed = game.lastPlayed
    val history = if (lastPlayed == null) {
        stringResource(R.string.settings_storage_platform_games_never_played)
    } else {
        listOfNotNull(
            stringResource(
                R.string.settings_storage_platform_games_last_played,
                formatRelativeTime(context, lastPlayed)
            ),
            if (game.playTimeMinutes > 0) {
                stringResource(
                    R.string.settings_storage_platform_games_play_time,
                    formatPlayTime(context, game.playTimeMinutes)
                )
            } else {
                null
            }
        ).joinToString(STORAGE_FACT_SEPARATOR)
    }
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        Text(
            text = game.title,
            style = type.sectionTitle,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = facts,
            style = type.fact,
            color = if (game.location == GameStorageLocation.UNKNOWN) theme.statusWarning else theme.textFaint
        )
        Text(text = history, style = type.fact, color = theme.textFaint)
        if (game.unsyncedSaves > 0) {
            Text(
                text = groupedPluralResource(
                    R.plurals.settings_storage_platform_games_unsynced_saves,
                    game.unsyncedSaves,
                    game.unsyncedSaves
                ),
                style = type.fact,
                color = theme.statusWarning
            )
        }
        if (folder != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Dimens.spacingSm)
                    .background(theme.surfaceSunken, RoundedCornerShape(Dimens.radiusSmall))
                    .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = theme.textFaint,
                    modifier = Modifier.size(Dimens.iconSm)
                )
                Text(
                    text = formatStoragePath(folder),
                    style = type.fact,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun GroupRow(
    row: GameStorageBucketRow,
    focused: Boolean,
    onTap: () -> Unit,
    onDelete: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    ArgosyRow(
        focused = focused,
        restFill = true,
        minHeight = Dimens.settingsItemMinHeight,
        onClick = onTap
    ) {
        GroupHeader(title = stringResource(bucketDisplayLabelRes(row.bucket)), inset = false)
        Text(
            text = groupedPluralResource(
                R.plurals.settings_storage_bucket_stats,
                row.fileCount,
                row.fileCount,
                formatBytes(row.totalBytes)
            ),
            style = LocalArgosyType.current.fact,
            color = if (focused) theme.textSecondary else theme.textFaint,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        if (row.selectable) {
            StorageTrashChip(
                focused = focused,
                danger = groupTrashIsDanger(row.bucket),
                description = stringResource(R.string.settings_storage_detail_delete_group),
                onClick = onDelete
            )
        }
    }
}

@Composable
internal fun StorageTrashChip(
    focused: Boolean,
    danger: Boolean,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    val theme = LocalArgosyTheme.current
    Box(
        modifier = Modifier
            .size(Dimens.iconLg)
            .background(
                if (focused) theme.surfaceOverlay else Color.Transparent,
                RoundedCornerShape(Dimens.radiusControl)
            )
            .clickableNoFocus(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Delete,
            contentDescription = description,
            tint = if (danger) theme.statusCritical else theme.textSecondary,
            modifier = Modifier.size(Dimens.iconSm)
        )
    }
}

@Composable
private fun FileRow(name: String, bytes: Long, warn: Boolean) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = rowPaddingHorizontal),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        Text(
            text = name,
            style = type.fact,
            color = if (warn) theme.statusWarning else theme.textSecondary,
            modifier = Modifier.weight(1f)
        )
        Text(text = formatBytes(bytes), style = type.fact, color = theme.textSecondary)
    }
}

@Composable
private fun DeleteGameButton(totalBytes: Long, focused: Boolean, onClick: () -> Unit) {
    val type = LocalArgosyType.current
    val labelColor = actionButtonLabelColor(focused = focused, destructive = true)
    Row(modifier = Modifier.fillMaxWidth().padding(top = Dimens.spacingSm)) {
        ActionButton(onClick = onClick, focused = focused, destructive = true) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = labelColor,
                    modifier = Modifier.size(Dimens.iconSm)
                )
                Text(
                    text = stringResource(R.string.settings_storage_detail_delete_game),
                    style = type.body.copy(fontWeight = FontWeight.Bold),
                    color = labelColor,
                    maxLines = 1
                )
                Text(text = formatBytes(totalBytes), style = type.fact, color = labelColor, maxLines = 1)
                InputGlyph(button = InputButton.Y, size = Dimens.iconSm, tint = labelColor)
            }
        }
    }
}
