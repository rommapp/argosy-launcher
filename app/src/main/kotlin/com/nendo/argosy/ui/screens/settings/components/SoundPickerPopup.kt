package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.ModalPresenceEffect
import com.nendo.argosy.ui.input.SoundPreset
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.theme.Dimens

@Composable
fun SoundPickerPopup(
    soundType: SoundType,
    presets: List<SoundPreset>,
    focusIndex: Int,
    currentPreset: SoundPreset?,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val listState = rememberLazyListState()

    FocusedScroll(
        listState = listState,
        focusedIndex = focusIndex
    )

    ModalPresenceEffect()
    Modal(
        centered = true,
        title = stringResource(soundType.labelRes),
        baseWidth = Dimens.modalWidthLg,
        onDismiss = onDismiss,
        footerHints = listOf(
            InputButton.A to stringResource(R.string.settings_sound_picker_hint_select),
            InputButton.B to stringResource(R.string.settings_sound_picker_hint_close)
        ),
        onHintClick = { button ->
            when (button) {
                InputButton.A -> onConfirm(focusIndex)
                InputButton.B -> onDismiss()
                else -> Unit
            }
        }
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            itemsIndexed(presets, key = { _, preset -> preset.name }) { index, preset ->
                OptionItem(
                    label = preset.displayName,
                    isFocused = focusIndex == index,
                    isSelected = preset == currentPreset,
                    onClick = { onConfirm(index) }
                )
            }
        }
    }
}
