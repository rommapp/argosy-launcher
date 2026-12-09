package com.nendo.argosy.ui.screens.gamedetail.modals

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.RetroArchCore
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.screens.gamedetail.components.OptionItem

@Composable
fun CorePickerModal(
    availableCores: List<RetroArchCore>,
    selectedCoreId: String?,
    focusIndex: Int,
    isBuiltIn: Boolean,
    onSelectCore: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    Modal(
        title = stringResource(R.string.gamedetail_core_picker_title),
        subtitle = if (isBuiltIn) null else stringResource(R.string.gamedetail_core_picker_subtitle),
        onDismiss = onDismiss
    ) {
        val listState = rememberLazyListState()
        FocusedScroll(listState = listState, focusedIndex = focusIndex)

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            item {
                OptionItem(
                    label = stringResource(R.string.gamedetail_core_picker_platform_default),
                    isFocused = focusIndex == 0,
                    isSelected = selectedCoreId == null,
                    onClick = { onSelectCore(null) }
                )
            }
            itemsIndexed(availableCores) { index, core ->
                OptionItem(
                    label = core.displayName,
                    value = core.id,
                    statusIcon = if (!isBuiltIn && !EmulatorRegistry.retroArchCoreSyncsSaves(core.id)) {
                        Icons.Default.CloudOff
                    } else {
                        null
                    },
                    statusDescription = stringResource(R.string.gamedetail_core_picker_no_save_sync_desc),
                    isFocused = focusIndex == index + 1,
                    isSelected = core.id == selectedCoreId,
                    onClick = { onSelectCore(core.id) }
                )
            }
        }
    }
}
