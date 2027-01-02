package com.nendo.argosy.ui.screens.music.retro

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.MusicGrouping
import com.nendo.argosy.ui.retro.PixelMark
import com.nendo.argosy.ui.screens.music.MusicHeaderButton
import com.nendo.argosy.ui.screens.music.MusicUiState
import com.nendo.argosy.ui.screens.music.MusicZone
import com.nendo.argosy.ui.screens.music.labelRes

@Composable
internal fun RetroMusicHeader(
    state: MusicUiState,
    onGrouping: (MusicGrouping) -> Unit,
    onButton: (MusicHeaderButton) -> Unit,
    modifier: Modifier = Modifier
) = RetroTabsHeader(
    tabs = RetroTabs(
        names = MusicGrouping.entries.map { stringResource(it.labelRes) },
        current = state.grouping.ordinal,
        tabsFocused = state.zone == MusicZone.TABS,
        buttons = MusicHeaderButton.entries.map { RetroTabButton(it.mark, stringResource(it.nameRes)) },
        focusedButton = state.headerButton.ordinal.takeIf { state.zone == MusicZone.HEADER }
    ),
    onTab = { onGrouping(MusicGrouping.entries[it]) },
    onButton = { onButton(MusicHeaderButton.entries[it]) },
    modifier = modifier
)

private val MusicHeaderButton.mark: PixelMark
    get() = when (this) {
        MusicHeaderButton.SEARCH -> PixelMark.LENS
        MusicHeaderButton.LISTENING -> PixelMark.LEVELS
    }

private val MusicHeaderButton.nameRes: Int
    get() = when (this) {
        MusicHeaderButton.SEARCH -> R.string.music_library_search_button
        MusicHeaderButton.LISTENING -> R.string.music_stats_entry_header
    }
