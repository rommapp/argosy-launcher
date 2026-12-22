package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.config.binding.BindingClass
import com.nendo.argosy.hardware.vpad.VirtualPadLayout
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.screens.settings.delegates.BindingsListItem
import com.nendo.argosy.ui.screens.settings.delegates.EmulatorBindingRow
import com.nendo.argosy.ui.screens.settings.delegates.EnableParagraph
import com.nendo.argosy.ui.screens.settings.delegates.VirtualControllersBindingsList
import com.nendo.argosy.ui.screens.settings.delegates.VirtualControllersDelegate
import com.nendo.argosy.ui.screens.settings.delegates.VirtualControllersEnableDialog
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme

private const val NAME_SEPARATOR = ", "

/**
 * The turn-on dialog and the emulator bindings list of the virtual controllers group. Each holds
 * the input stack while open.
 */
@Composable
fun VirtualControllersOverlays(controllers: VirtualControllersDelegate) {
    val state by controllers.state.collectAsState()
    EnableDialog(dialog = state.enableDialog, controllers = controllers)
    BindingsList(list = state.bindingsList, controllers = controllers)
}

@Composable
private fun EnableDialog(dialog: VirtualControllersEnableDialog?, controllers: VirtualControllersDelegate) {
    ModalInputEffect(
        active = dialog != null,
        handler = controllers.enableDialogInput,
        onInputLost = controllers::dismissEnableDialog
    )
    if (dialog == null) return
    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = dialog.scrollIndex)
    Modal(
        title = stringResource(R.string.settings_vpad_enable_title),
        baseWidth = Dimens.modalWidthLg,
        onDismiss = controllers::dismissEnableDialog,
        actions = {
            ActionButton(
                label = stringResource(R.string.settings_vpad_enable_cancel),
                focused = dialog.buttonFocus == VirtualControllersEnableDialog.CANCEL_BUTTON,
                enabled = !dialog.working,
                onClick = controllers::dismissEnableDialog
            )
            ActionButton(
                label = stringResource(R.string.settings_vpad_enable_confirm),
                focused = dialog.buttonFocus == VirtualControllersEnableDialog.CONFIRM_BUTTON,
                primary = true,
                enabled = !dialog.working && !dialog.loading,
                onClick = controllers::confirmEnableDialog
            )
        }
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            itemsIndexed(dialog.paragraphs, key = { index, _ -> index }) { _, paragraph ->
                Paragraph(paragraphText(paragraph))
            }
            if (dialog.loading) {
                item(key = "loading") { Paragraph(stringResource(R.string.settings_vpad_enable_loading), dim = true) }
            }
        }
    }
}

@Composable
private fun paragraphText(paragraph: EnableParagraph): String {
    val first = VirtualPadLayout.padName(1)
    return when (paragraph) {
        EnableParagraph.Intro -> stringResource(R.string.settings_vpad_enable_intro)
        is EnableParagraph.Written ->
            stringResource(R.string.settings_vpad_enable_written, paragraph.emulators.joinToString(NAME_SEPARATOR))
        EnableParagraph.RetroArchDetail -> stringResource(R.string.settings_vpad_enable_retroarch_detail)
        is EnableParagraph.Neutralised ->
            stringResource(R.string.settings_vpad_enable_neutralised, paragraph.files.joinToString(NAME_SEPARATOR))
        is EnableParagraph.KeycodeOnly ->
            stringResource(R.string.settings_vpad_enable_keycode_only, paragraph.emulators.joinToString(NAME_SEPARATOR))
        is EnableParagraph.PressOrder -> stringResource(
            R.string.settings_vpad_enable_press_order,
            paragraph.emulators.joinToString(NAME_SEPARATOR),
            stringResource(R.string.settings_vpad_instruction_press_order, first, VirtualPadLayout.padName(2))
        )
        is EnableParagraph.Manual -> stringResource(
            R.string.settings_vpad_enable_manual,
            paragraph.emulators.joinToString(NAME_SEPARATOR),
            first,
            VirtualPadLayout.padName(VirtualPadLayout.PAD_COUNT)
        )
        EnableParagraph.Uninstall -> stringResource(R.string.settings_vpad_enable_uninstall)
        EnableParagraph.TouchOverlay -> stringResource(R.string.settings_vpad_enable_touch_overlay)
        EnableParagraph.Accessibility -> stringResource(R.string.settings_vpad_enable_accessibility)
    }
}

@Composable
private fun Paragraph(text: String, dim: Boolean = false) {
    val theme = LocalArgosyTheme.current
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (dim) theme.textSecondary else theme.textPrimary,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun BindingsList(list: VirtualControllersBindingsList?, controllers: VirtualControllersDelegate) {
    ModalInputEffect(
        active = list != null,
        handler = controllers.bindingsListInput,
        onInputLost = controllers::closeBindingsList
    )
    if (list == null) return
    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = list.focusIndex)
    Modal(
        title = stringResource(R.string.settings_vpad_bindings_modal_title),
        baseWidth = Dimens.modalWidthLg,
        onDismiss = controllers::closeBindingsList
    ) {
        when {
            list.loading -> Paragraph(stringResource(R.string.settings_vpad_bindings_loading), dim = true)
            list.items.isEmpty() -> Paragraph(stringResource(R.string.settings_vpad_bindings_empty), dim = true)
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                itemsIndexed(list.items, key = { _, item -> item.key }) { index, item ->
                    val focused = index == list.focusIndex
                    val onClick = {
                        controllers.focusBindingsItem(index)
                        controllers.activateBindingsItem(index)
                    }
                    when (item) {
                        is BindingsListItem.Emulator -> EmulatorRow(item.row, focused, list.working, onClick)
                        BindingsListItem.Rebind -> ActionPreference(
                            title = stringResource(R.string.settings_vpad_bindings_rebind_title),
                            isFocused = focused,
                            isEnabled = !list.working,
                            onClick = onClick
                        )
                        BindingsListItem.Restore -> ActionPreference(
                            title = stringResource(R.string.settings_vpad_bindings_restore_title),
                            isFocused = focused,
                            isEnabled = !list.working,
                            onClick = onClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmulatorRow(row: EmulatorBindingRow, focused: Boolean, working: Boolean, onClick: () -> Unit) {
    val lines = buildList {
        row.failure?.let { add(stringResource(it.labelRes)) }
        when (row.bindingClass) {
            BindingClass.MANUAL -> add(
                stringResource(
                    R.string.settings_vpad_instruction_manual,
                    VirtualPadLayout.padName(1),
                    VirtualPadLayout.padName(VirtualPadLayout.PAD_COUNT)
                )
            )
            BindingClass.PRESS_ORDER -> add(
                stringResource(
                    R.string.settings_vpad_instruction_press_order,
                    VirtualPadLayout.padName(1),
                    VirtualPadLayout.padName(2)
                )
            )
            else -> Unit
        }
        if (row.neutralisedFiles.isNotEmpty()) {
            add(stringResource(R.string.settings_vpad_binding_neutralised, row.neutralisedFiles.joinToString(NAME_SEPARATOR)))
        }
    }
    ActionPreference(
        title = row.displayName,
        subtitle = lines.joinToString("\n").ifEmpty { null },
        isFocused = focused,
        isEnabled = !working || row.bindingClass != BindingClass.WRITTEN,
        trailingText = row.state?.let { stringResource(it.labelRes) },
        onClick = onClick
    )
}
