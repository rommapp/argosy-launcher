package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

data class CollectionItem(
    val id: Long,
    val name: String,
    val isInCollection: Boolean
)

@Composable
fun AddToCollectionModal(
    collections: List<CollectionItem>,
    focusIndex: Int,
    showCreateOption: Boolean = true,
    onToggleCollection: (Long) -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit
) {
    val filteredCollections = collections.filter { it.name.isNotBlank() }
    val listState = rememberLazyListState()

    FocusedScroll(listState = listState, focusedIndex = focusIndex)

    Modal(
        centered = true,
        title = stringResource(R.string.ui_add_to_collection_title),
        onDismiss = onDismiss,
        footerHints = listOf(InputButton.B to stringResource(R.string.ui_add_to_collection_close))
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            itemsIndexed(filteredCollections, key = { _, c -> c.id }) { index, collection ->
                OptionItem(
                    label = collection.name,
                    icon = Icons.Default.Folder,
                    isFocused = focusIndex == index,
                    isSelected = collection.isInCollection,
                    onClick = { onToggleCollection(collection.id) }
                )
            }

            if (filteredCollections.isEmpty() && !showCreateOption) {
                item {
                    Text(
                        text = stringResource(R.string.ui_add_to_collection_empty),
                        style = LocalArgosyType.current.body,
                        color = LocalArgosyTheme.current.textSecondary,
                        modifier = Modifier.padding(vertical = Dimens.spacingMd)
                    )
                }
            }

            if (showCreateOption) {
                item(key = "create") {
                    OptionItem(
                        label = stringResource(R.string.ui_add_to_collection_create),
                        icon = Icons.Default.Add,
                        isFocused = focusIndex == filteredCollections.size,
                        onClick = onCreate
                    )
                }
            }
        }
    }
}
