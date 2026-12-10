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
import androidx.compose.material.icons.filled.VideogameAsset
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.domain.usecase.storage.GameStorageBreakdown
import com.nendo.argosy.domain.usecase.storage.GameStorageBucket
import com.nendo.argosy.domain.usecase.storage.GameStorageBucketRow
import com.nendo.argosy.domain.usecase.storage.GameStorageFile
import com.nendo.argosy.domain.usecase.storage.GameStorageLocation
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.common.storageSourceLabelRes
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.LocalNavBarOverlayInset
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.RowActionButton
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rowPaddingHorizontal
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.util.scrollEdgeFade
import com.nendo.argosy.util.formatBytes
import com.nendo.argosy.util.formatPlayTime
import com.nendo.argosy.util.formatRelativeTime

private const val FACT_SEPARATOR = " · "

internal sealed interface StorageDetailEntry {
    val key: String

    data class Group(val stopIndex: Int, val row: GameStorageBucketRow) : StorageDetailEntry {
        override val key: String get() = "group_${row.bucket.name}"
    }

    data class File(val index: Int, val name: String, val file: GameStorageFile) : StorageDetailEntry {
        override val key: String get() = "file_$index"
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
        game.files.filter { it.bucket == row.bucket }.forEach { file ->
            val name = if (folder != null) file.path.removePrefix("$folder/") else file.path
            add(StorageDetailEntry.File(fileIndex++, name, file))
        }
    }
    add(StorageDetailEntry.DeleteGame(game.buckets.size))
}

@Composable
internal fun StoragePlatformGameDetail(
    game: GameStorageBreakdown,
    coverPath: String?,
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
        DetailHeader(game = game, coverPath = coverPath, folder = folder)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().weight(1f).scrollEdgeFade(listState),
            contentPadding = PaddingValues(bottom = LocalNavBarOverlayInset.current),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            items(entries, key = { it.key }) { entry ->
                when (entry) {
                    is StorageDetailEntry.Group -> GroupRow(
                        row = entry.row,
                        focused = focusedStop == entry.stopIndex,
                        onTap = { onStopTap(entry.stopIndex) },
                        onDelete = { onDeleteGroup(entry.row.bucket) }
                    )

                    is StorageDetailEntry.File -> FileRow(entry)

                    is StorageDetailEntry.DeleteGame -> Row(
                        modifier = Modifier.fillMaxWidth().padding(top = Dimens.spacingSm),
                        horizontalArrangement = Arrangement.End
                    ) {
                        ActionButton(
                            label = stringResource(R.string.settings_storage_detail_delete_game),
                            icon = Icons.Default.Delete,
                            glyph = InputButton.Y,
                            destructive = true,
                            focused = focusedStop == entry.stopIndex,
                            onClick = onDeleteGame
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailHeader(game: GameStorageBreakdown, coverPath: String?, folder: String?) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val context = LocalContext.current
    val facts = listOfNotNull(
        game.platformName,
        formatBytes(game.totalBytes),
        stringResource(game.location.labelRes),
        game.source.storageSourceLabelRes?.let { stringResource(it) }
    ).joinToString(FACT_SEPARATOR)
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
        ).joinToString(FACT_SEPARATOR)
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = rowPaddingHorizontal),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DetailCover(coverPath)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
            Text(text = game.title, style = type.sectionTitle, color = theme.textPrimary, maxLines = 2)
            Text(
                text = facts,
                style = type.fact,
                color = if (game.location == GameStorageLocation.UNKNOWN) theme.statusWarning else theme.textSecondary
            )
            Text(text = history, style = type.fact, color = theme.textSecondary)
            if (game.unsyncedSaves > 0) {
                Text(
                    text = pluralStringResource(
                        R.plurals.settings_storage_platform_games_unsynced_saves,
                        game.unsyncedSaves,
                        game.unsyncedSaves
                    ),
                    style = type.fact,
                    color = theme.statusWarning
                )
            }
            if (folder != null) {
                Text(
                    text = formatStoragePath(folder),
                    style = type.caption,
                    color = theme.textFaint
                )
            }
        }
    }
}

@Composable
private fun DetailCover(coverPath: String?) {
    val theme = LocalArgosyTheme.current
    val model = rememberFileImageModel(coverPath)
    val modifier = Modifier
        .size(width = Dimens.storageGameCoverWidth, height = Dimens.storageGameCoverHeight)
        .clip(RoundedCornerShape(Dimens.radiusSmall))
    if (model != null) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(modifier = modifier.background(theme.surfaceOverlay), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.VideogameAsset,
                contentDescription = null,
                tint = theme.textFaint,
                modifier = Modifier.size(Dimens.iconMd)
            )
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
    ArgosyRow(
        focused = focused,
        minHeight = Dimens.settingsItemMinHeight,
        onClick = onTap
    ) {
        RowText(
            label = stringResource(bucketDisplayLabelRes(row.bucket)),
            supporting = pluralStringResource(
                R.plurals.settings_storage_bucket_stats,
                row.fileCount,
                row.fileCount,
                formatBytes(row.totalBytes)
            ),
            focused = focused,
            supportingStyle = LocalArgosyType.current.fact,
            modifier = Modifier.weight(1f)
        )
        if (row.selectable) {
            RowActionButton(
                label = stringResource(R.string.settings_storage_detail_delete_group),
                icon = Icons.Default.Delete,
                focused = focused,
                onClick = onDelete,
                critical = groupTrashIsDanger(row.bucket)
            )
        }
    }
}

@Composable
private fun FileRow(entry: StorageDetailEntry.File) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = rowPaddingHorizontal + Dimens.spacingMd, end = rowPaddingHorizontal),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        Text(
            text = entry.name,
            style = type.body,
            color = if (entry.file.location == GameStorageLocation.UNKNOWN) theme.statusWarning else theme.textSecondary,
            modifier = Modifier.weight(1f)
        )
        Text(text = formatBytes(entry.file.bytes), style = type.fact, color = theme.textSecondary)
    }
}
