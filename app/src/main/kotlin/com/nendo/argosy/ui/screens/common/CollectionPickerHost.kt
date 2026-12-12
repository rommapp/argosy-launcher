package com.nendo.argosy.ui.screens.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.nendo.argosy.ui.components.AddToCollectionModal
import com.nendo.argosy.ui.components.CollectionItem
import com.nendo.argosy.ui.screens.collections.dialogs.CreateCollectionDialog

/**
 * Draws the Add to Collection picker [picker] holds, with its create dialog. Gamepad input is the
 * caller's to route to [CollectionPicker.input].
 */
@Composable
fun CollectionPickerHost(picker: CollectionPicker) {
    val state by picker.state.collectAsState()

    AnimatedVisibility(visible = state?.isVisible == true, enter = fadeIn(), exit = fadeOut()) {
        AddToCollectionModal(
            collections = state?.collections.orEmpty().map { collection ->
                CollectionItem(
                    id = collection.id,
                    name = collection.name,
                    isInCollection = collection.isInCollection
                )
            },
            focusIndex = state?.focusIndex ?: 0,
            onToggleCollection = picker::toggle,
            onCreate = picker::showCreate,
            onDismiss = picker::dismiss
        )
    }

    if (state?.showCreateDialog == true) {
        CreateCollectionDialog(onDismiss = picker::hideCreate, onCreate = picker::create)
    }
}
