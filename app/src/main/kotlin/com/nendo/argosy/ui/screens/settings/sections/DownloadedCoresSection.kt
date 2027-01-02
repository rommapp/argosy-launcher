package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.DownloadedCore
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.RowValue
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import com.nendo.argosy.ui.screens.settings.cores.CoreRow
import com.nendo.argosy.ui.screens.settings.cores.CoreRowAction
import com.nendo.argosy.ui.screens.settings.cores.CoreRowText
import com.nendo.argosy.ui.screens.settings.cores.CoresPage
import com.nendo.argosy.ui.screens.settings.cores.ManageCoresState
import com.nendo.argosy.ui.screens.settings.cores.downloadedNoteText
import com.nendo.argosy.ui.screens.settings.cores.joinedNames
import com.nendo.argosy.ui.screens.settings.cores.pressCoresRow
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.util.formatBytes

@Composable
fun DownloadedCoresSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val state by viewModel.manageCores.state.collectAsState()
    val cores = state.cores.downloaded
    val lastIndex = state.lastIndex(CoresPage.DOWNLOADED)
    LaunchedEffect(lastIndex) {
        if (uiState.focusedIndex > lastIndex) viewModel.setFocusIndex(lastIndex)
    }
    if (cores.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.settings_cores_downloaded_empty),
                style = LocalArgosyType.current.body,
                color = LocalArgosyTheme.current.textSecondary
            )
        }
        return
    }
    SectionPaneLayout(
        items = cores,
        sections = emptyList(),
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { it },
        itemKey = { it.info.coreId },
        isNavItem = { false },
        onSectionTap = {},
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) { core ->
        val index = cores.indexOf(core)
        DownloadedCoreRow(
            state = state,
            core = core,
            focused = uiState.focusedIndex == index,
            onClick = {
                viewModel.setFocusIndex(index)
                pressCoresRow(viewModel, CoresPage.DOWNLOADED, index)
            }
        )
    }
}

@Composable
private fun DownloadedCoreRow(state: ManageCoresState, core: DownloadedCore, focused: Boolean, onClick: () -> Unit) {
    val note = state.noteOf(core)
    val platforms = state.cores.platformsUsing(core.info.coreId).map { it.name }
    val detail = when {
        note != null -> downloadedNoteText(note)
        platforms.isEmpty() -> stringResource(R.string.settings_cores_downloaded_unused)
        else -> joinedNames(platforms)
    }
    CoreRow(text = CoreRowText(core.info.displayName, detail, note), focused = focused, onClick = onClick) {
        if (core.newer != null && state.queue.jobOf(core.info.coreId) == null) {
            CoreRowAction(stringResource(R.string.settings_cores_downloaded_update_ready), focused)
        }
        RowValue(text = formatBytes(core.sizeBytes), focused = focused)
        RowChevron(focused = focused)
    }
}
