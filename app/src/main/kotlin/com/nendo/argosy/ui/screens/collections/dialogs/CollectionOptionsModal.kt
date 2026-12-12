package com.nendo.argosy.ui.screens.collections.dialogs

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.primitives.OptionItem

enum class CollectionOption {
    DOWNLOAD_ALL,
    PIN,
    RENAME,
    DELETE
}

/**
 * The options of a whole collection or category, in order. Download All needs a game to
 * download, Pin needs a [pinned] state to flip, and Rename and Delete need an [editable] set.
 */
fun collectionOptionRows(
    downloadableCount: Int = 0,
    pinned: Boolean? = null,
    editable: Boolean = true
): List<CollectionOption> = buildList {
    if (downloadableCount > 0) add(CollectionOption.DOWNLOAD_ALL)
    if (pinned != null) add(CollectionOption.PIN)
    if (editable) {
        add(CollectionOption.RENAME)
        add(CollectionOption.DELETE)
    }
}

@Composable
fun CollectionOptionsModal(
    collectionName: String,
    focusIndex: Int,
    onOptionSelect: (CollectionOption) -> Unit,
    onDismiss: () -> Unit,
    rows: List<CollectionOption> = collectionOptionRows(),
    downloadableCount: Int = 0,
    isPinned: Boolean = false
) {
    Modal(title = collectionName, onDismiss = onDismiss) {
        rows.forEachIndexed { index, option ->
            val isFocused = focusIndex == index
            when (option) {
                CollectionOption.DOWNLOAD_ALL -> OptionItem(
                    icon = Icons.Default.Download,
                    label = stringResource(R.string.collections_options_download_all, downloadableCount),
                    isFocused = isFocused,
                    onClick = { onOptionSelect(option) }
                )
                CollectionOption.PIN -> OptionItem(
                    icon = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    label = stringResource(
                        if (isPinned) R.string.collections_options_unpin else R.string.collections_options_pin
                    ),
                    isFocused = isFocused,
                    onClick = { onOptionSelect(option) }
                )
                CollectionOption.RENAME -> OptionItem(
                    icon = Icons.Default.Edit,
                    label = stringResource(R.string.collections_options_rename),
                    isFocused = isFocused,
                    onClick = { onOptionSelect(option) }
                )
                CollectionOption.DELETE -> OptionItem(
                    icon = Icons.Default.DeleteOutline,
                    label = stringResource(R.string.collections_options_delete),
                    isFocused = isFocused,
                    isDangerous = true,
                    onClick = { onOptionSelect(option) }
                )
            }
        }
    }
}
