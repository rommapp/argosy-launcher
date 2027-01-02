package com.nendo.argosy.ui.screens.settings.cores

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.routePushSection
import com.nendo.argosy.ui.screens.settings.sections.BiosItem
import com.nendo.argosy.ui.screens.settings.sections.biosItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.biosMaxFocusIndex

internal fun pressCoresRow(vm: SettingsViewModel, page: CoresPage, index: Int) {
    val manage = vm.manageCores
    val state = manage.state.value
    when {
        page == CoresPage.DOWNLOADED -> state.cores.downloaded.getOrNull(index)?.let { manage.openCore(it.info.coreId) }
        index == ManageCoresState.UPDATES_ROW -> manage.updateAllOrCheck()
        index == ManageCoresState.DOWNLOADED_ROW -> routePushSection(vm, SettingsSection.DOWNLOADED_CORES)
        else -> state.platformAt(index)?.let(manage::openPlatform)
    }
}

internal fun pressCorePopupRow(vm: SettingsViewModel, popup: CorePopup, key: String) {
    val manage = vm.manageCores
    when (popup) {
        is CorePopup.Platform -> if (key == ManageCoresState.KEY_BIOS) {
            manage.closeAllPopups()
            openBiosPage(vm, popup.slug)
        } else {
            manage.pick(popup.slug, key)
        }
        is CorePopup.Core -> when (key) {
            ManageCoresState.KEY_DOWNLOAD -> manage.download(popup.coreId)
            ManageCoresState.KEY_OLDER -> manage.openOlderVersions(popup.coreId)
            ManageCoresState.KEY_DELETE -> manage.askToDelete(popup.coreId)
        }
        is CorePopup.OlderVersions -> manage.state.value.cores.downloadedCore(popup.coreId)?.older
            ?.find { it.id.toString() == key }
            ?.let { manage.goBackTo(popup.coreId, it) }
    }
}

internal fun ManageCoresState.outdatedOrDamagedCoreAt(index: Int) = cores.downloaded.getOrNull(index)
    ?.takeIf { (it.newer != null || it.isDamaged) && queue.jobOf(it.info.coreId) == null }

@Composable
internal fun coresFooterHints(uiState: SettingsUiState, manage: ManageCores): List<Pair<InputButton, String>> {
    val state by manage.state.collectAsState()
    if (state.popups.isNotEmpty()) return emptyList()
    return when (uiState.currentSection) {
        SettingsSection.CORE_MANAGEMENT -> state.platformAt(uiState.focusedIndex)?.takeIf(state::canReset)?.let {
            listOf(InputButton.Y to stringResource(R.string.settings_cores_hint_reset))
        }
        SettingsSection.DOWNLOADED_CORES -> state.outdatedOrDamagedCoreAt(uiState.focusedIndex)?.let { core ->
            val label = if (core.newer != null) R.string.settings_cores_hint_update else R.string.settings_cores_hint_download_again
            listOf(InputButton.X to stringResource(label))
        }
        else -> null
    }.orEmpty()
}

private fun openBiosPage(vm: SettingsViewModel, platformSlug: String) {
    vm.navigateToSection(SettingsSection.BIOS)
    val groups = vm.uiState.value.bios.platformGroups
    val canonical = PlatformDefinitions.getCanonicalSlug(platformSlug)
    val index = groups.indexOfFirst { PlatformDefinitions.getCanonicalSlug(it.platformSlug) == canonical }
    if (index < 0) return
    if (vm.uiState.value.bios.expandedPlatformIndex != index) vm.toggleBiosPlatformExpanded(index)
    val row = (0..biosMaxFocusIndex(groups, index)).firstOrNull {
        (biosItemAtFocusIndex(it, groups, index) as? BiosItem.Platform)?.index == index
    }
    if (row != null) vm.setFocusIndex(row)
}

internal class ManageCoresInput(private val vm: SettingsViewModel, private val page: CoresPage) : InputHandler {
    private val index: Int get() = vm.uiState.value.focusedIndex

    override fun onConfirm(): InputResult {
        pressCoresRow(vm, page, index)
        return InputResult.HANDLED
    }

    override fun onContextMenu(): InputResult {
        val core = vm.manageCores.state.value.takeIf { page == CoresPage.DOWNLOADED }?.outdatedOrDamagedCoreAt(index)
            ?: return InputResult.handled(SoundType.SILENT)
        vm.manageCores.download(core.info.coreId)
        return InputResult.HANDLED
    }

    override fun onSecondaryAction(): InputResult {
        val row = vm.manageCores.state.value.takeIf { page == CoresPage.PLATFORMS }?.platformAt(index)
        return if (row != null && vm.manageCores.resetToDefault(row)) {
            InputResult.HANDLED
        } else {
            InputResult.handled(SoundType.SILENT)
        }
    }
}

internal class CorePopupInput(private val vm: SettingsViewModel) : InputHandler {
    private val manage get() = vm.manageCores

    override fun onUp(): InputResult = move(-1)

    override fun onDown(): InputResult = move(1)

    private fun move(delta: Int): InputResult =
        if (manage.movePopupFocus(delta)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

    override fun onConfirm(): InputResult {
        val state = manage.state.value
        val open = state.popups.lastOrNull() ?: return InputResult.HANDLED
        state.focusedKeyOf(open)?.let { pressCorePopupRow(vm, open.popup, it) }
        return InputResult.HANDLED
    }

    override fun onBack(): InputResult {
        manage.closePopup()
        return InputResult.handled(SoundType.CLOSE_MODAL)
    }

    override fun onLeft(): InputResult = InputResult.HANDLED
    override fun onRight(): InputResult = InputResult.HANDLED
    override fun onMenu(): InputResult = InputResult.HANDLED
    override fun onSecondaryAction(): InputResult = InputResult.HANDLED
    override fun onContextMenu(): InputResult = InputResult.HANDLED
    override fun onPrevSection(): InputResult = InputResult.HANDLED
    override fun onNextSection(): InputResult = InputResult.HANDLED
    override fun onPrevTrigger(): InputResult = InputResult.HANDLED
    override fun onNextTrigger(): InputResult = InputResult.HANDLED
    override fun onSelect(): InputResult = InputResult.HANDLED
    override fun onLeftStickClick(): InputResult = InputResult.HANDLED
    override fun onRightStickClick(): InputResult = InputResult.HANDLED
    override fun onLongConfirm(): InputResult = InputResult.HANDLED
}
