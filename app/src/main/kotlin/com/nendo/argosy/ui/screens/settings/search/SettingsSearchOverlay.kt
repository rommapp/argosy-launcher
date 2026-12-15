package com.nendo.argosy.ui.screens.settings.search

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.DisplayText
import com.nendo.argosy.ui.common.OverlayPageFocus
import com.nendo.argosy.ui.common.OverlayPageRow
import com.nendo.argosy.ui.common.OverlayPageUi
import com.nendo.argosy.ui.common.nameRes
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.sections.BuiltinEmulatorItem
import com.nendo.argosy.ui.screens.settings.sections.BuiltinEmulatorLayoutState
import com.nendo.argosy.ui.screens.settings.sections.InterfaceItem
import com.nendo.argosy.ui.screens.settings.sections.InterfaceLayoutState
import com.nendo.argosy.ui.screens.settings.sections.builtinEmulatorLayout
import com.nendo.argosy.ui.screens.settings.sections.interfaceFocusIndexOf

private const val CHIP_SEPARATOR = ":"

internal val overlayEditorHosts: List<SettingsSection> =
    listOf(SettingsSection.INTERFACE, SettingsSection.BUILTIN_EMULATOR)

@StringRes
private fun hostCrumb(host: SettingsSection): Int =
    if (host == SettingsSection.BUILTIN_EMULATOR) {
        R.string.settings_search_crumb_builtin_emulator
    } else {
        R.string.settings_search_crumb_interface
    }

private fun editorRowFocusIndex(host: SettingsSection, ui: SettingsUiState): Int =
    if (host == SettingsSection.BUILTIN_EMULATOR) {
        builtinEmulatorLayout.focusIndexOf(BuiltinEmulatorItem.OVERLAY_EDITOR, BuiltinEmulatorLayoutState.from(ui))
    } else {
        interfaceFocusIndexOf(InterfaceItem.GameOverlayEditor, InterfaceLayoutState.from(ui))
    }

@StringRes
private fun rowLabel(row: OverlayPageRow): Int? = when (row) {
    OverlayPageRow.Detail -> R.string.overlay_setting_detail
    OverlayPageRow.Style -> R.string.overlay_setting_style
    is OverlayPageRow.Position -> row.group.nameRes
    OverlayPageRow.Drag -> R.string.overlay_setting_draggable
    is OverlayPageRow.Readouts, OverlayPageRow.Scope, OverlayPageRow.SaveChanges, OverlayPageRow.ClearPerGame -> null
}

private fun editorKeys(page: OverlayPageUi): List<Pair<String, Int>> = page.rows.flatMap { row ->
    if (row is OverlayPageRow.Readouts) {
        page.readouts(row.group).map { "${row.key}$CHIP_SEPARATOR${it.name}" to it.labelRes }
    } else {
        listOfNotNull(rowLabel(row)?.let { row.key to it })
    }
}

internal fun overlayEditorEntries(ui: SettingsUiState): List<SettingsSearchEntry> {
    val keys = editorKeys(ui.overlay.page)
    return overlayEditorHosts.filter { editorRowFocusIndex(it, ui) >= 0 }.flatMap { host ->
        val crumbs = listOf(
            DisplayText.Res(hostCrumb(host)),
            DisplayText.Res(R.string.settings_search_crumb_overlay_editor)
        )
        keys.map { (key, label) ->
            SettingsSearchEntry(
                target = SettingsSearchTarget.OverlayRow(host, key),
                label = DisplayText.Res(label),
                keywords = null,
                path = crumbs
            )
        }
    }
}

internal fun overlayEditorFocusOf(key: String, page: OverlayPageUi): OverlayPageFocus? {
    val rowKey = key.substringBefore(CHIP_SEPARATOR)
    val row = page.rows.indexOfFirst { it.key == rowKey }
    if (row < 0) return null
    val readout = key.substringAfter(CHIP_SEPARATOR, missingDelimiterValue = "")
    if (readout.isEmpty()) return OverlayPageFocus(row)
    val readouts = (page.rows[row] as? OverlayPageRow.Readouts)?.let { page.readouts(it.group) } ?: return null
    val chip = readouts.indexOfFirst { it.name == readout }
    return if (chip < 0) null else OverlayPageFocus(row, chip)
}

internal fun openOverlayEditorRow(vm: SettingsViewModel, target: SettingsSearchTarget.OverlayRow) {
    vm.navigateToSection(target.host)
    val editorRow = editorRowFocusIndex(target.host, vm.uiState.value)
    if (editorRow < 0) return
    vm.setFocusIndex(editorRow)
    vm.navigateToGameOverlay()
    overlayEditorFocusOf(target.key, vm.uiState.value.overlay.page)?.let { vm.focusOverlayEditor(it) }
}
