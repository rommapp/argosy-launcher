package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.ApkAssetMatcher
import com.nendo.argosy.util.formatBytes
import com.nendo.argosy.ui.common.variantLabelText
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.primitives.ProgressBarStyle
import com.nendo.argosy.ui.screens.settings.UpdateModalState
import com.nendo.argosy.ui.screens.settings.VariantOption
import com.nendo.argosy.ui.screens.settings.VariantPickerInfo
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

@Composable
fun VariantPickerModal(
    info: VariantPickerInfo,
    focusIndex: Int,
    onItemTap: (Int) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val listState = rememberLazyListState()

    FocusedScroll(
        listState = listState,
        focusedIndex = focusIndex
    )

    Modal(
        centered = true,
        title = stringResource(R.string.settings_variant_picker_title),
        subtitle = info.emulatorName,
        baseWidth = Dimens.modalWidthLg,
        onDismiss = onDismiss,
        footerHints = listOf(
            InputButton.DPAD to stringResource(R.string.settings_variant_picker_hint_navigate),
            InputButton.A to stringResource(R.string.settings_variant_picker_hint_select),
            InputButton.B to stringResource(R.string.settings_variant_picker_hint_cancel)
        ),
        onHintClick = { button ->
            when (button) {
                InputButton.A -> onConfirm()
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
            itemsIndexed(info.variants, key = { _, v -> v.assetName }) { index, variant ->
                VariantPickerItem(
                    variant = variant,
                    isFocused = index == focusIndex,
                    onClick = { onItemTap(index) }
                )
            }
        }
    }
}

@Composable
private fun VariantPickerItem(
    variant: VariantOption,
    isFocused: Boolean,
    onClick: () -> Unit
) {
    OptionItem(
        label = ApkAssetMatcher.extractVariantFromAssetName(variant.assetName)
            ?.let { variantLabelText(it) }
            ?: variant.assetName,
        subtext = formatBytes(variant.fileSize),
        isFocused = isFocused,
        onClick = onClick
    )
}

@Composable
fun EmulatorUpdateModal(
    modal: com.nendo.argosy.ui.screens.settings.EmulatorUpdateModal,
    focusIndex: Int,
    onVariantTap: (Int) -> Unit,
    onConfirmVariant: () -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val listState = rememberLazyListState()

    if (modal.state is UpdateModalState.SelectVariant) {
        FocusedScroll(listState = listState, focusedIndex = focusIndex)
    }

    val dismissable = modal.state is UpdateModalState.SelectVariant ||
        modal.state is UpdateModalState.Installed ||
        modal.state is UpdateModalState.Failed
    Modal(
        centered = true,
        title = stringResource(R.string.settings_emulator_update_title, modal.emulatorName),
        baseWidth = Dimens.modalWidthLg,
        onDismiss = { if (dismissable) onDismiss() }
    ) {
        when (val state = modal.state) {
            is UpdateModalState.Fetching -> {
                Text(
                    text = stringResource(R.string.settings_emulator_update_checking),
                    style = type.body,
                    color = theme.textSecondary
                )
            }
            is UpdateModalState.SelectVariant -> {
                GroupHeader(title = stringResource(R.string.settings_emulator_update_select_version))
                Spacer(modifier = Modifier.height(Dimens.spacingXs))
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
                ) {
                    itemsIndexed(state.variants, key = { _, v -> v.assetName }) { index, variant ->
                        VariantPickerItem(
                            variant = variant,
                            isFocused = index == focusIndex,
                            onClick = { onVariantTap(index) }
                        )
                    }
                }
            }
            is UpdateModalState.Downloading -> {
                val percent = (state.progress * 100).toInt()
                Text(
                    text = stringResource(R.string.settings_emulator_update_downloading, percent),
                    style = type.body,
                    color = theme.textPrimary
                )
                Spacer(modifier = Modifier.height(Dimens.spacingSm))
                ArgosyProgressBar(progress = state.progress)
            }
            is UpdateModalState.WaitingForInstall -> {
                Text(
                    text = stringResource(R.string.settings_emulator_update_installing),
                    style = type.body,
                    color = theme.textPrimary
                )
                Spacer(modifier = Modifier.height(Dimens.spacingSm))
                ArgosyProgressBar(progress = null, style = ProgressBarStyle.Working)
            }
            is UpdateModalState.Installed -> {
                Text(
                    text = stringResource(R.string.settings_emulator_update_installed),
                    style = type.body,
                    color = theme.accentInk
                )
            }
            is UpdateModalState.Failed -> {
                Text(
                    text = stringResource(R.string.settings_emulator_update_failed, state.message),
                    style = type.body,
                    color = theme.statusCritical
                )
            }
        }
    }
}
