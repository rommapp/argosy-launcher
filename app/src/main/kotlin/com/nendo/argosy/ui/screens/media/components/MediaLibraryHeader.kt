package com.nendo.argosy.ui.screens.media.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.ModalSearchField
import com.nendo.argosy.ui.components.PageTab
import com.nendo.argosy.ui.components.PageTabStrip
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.screens.media.MediaHeaderButton
import com.nendo.argosy.ui.screens.media.MediaLibraryTab
import com.nendo.argosy.ui.screens.media.MediaLibraryUiState
import com.nendo.argosy.ui.screens.media.MediaLibraryZone
import com.nendo.argosy.ui.screens.media.MediaSearchUi
import com.nendo.argosy.ui.screens.media.delegates.MediaSearchDelegate
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

@Composable
private fun HeaderRow(content: @Composable RowScope.() -> Unit) {
    val frame = ComponentDefaults.GamesView
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = frame.headerInsetStartDp.dp,
                end = frame.headerInsetStartDp.dp,
                top = frame.headerInsetTopDp.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        content = content
    )
}

/**
 * The media library's header: the screen title, the Filter and Search buttons, and the strip of
 * tabs under them. [onStop] receives the header stop that was tapped, counting the tabs and then
 * the buttons.
 */
@Composable
fun MediaLibraryHeader(state: MediaLibraryUiState, onStop: (Int) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val tabs = remember(state.shelves, state.libraries) { state.tabs }
    val selectedTabIndex = remember(tabs, state.selectedTabKey) { state.selectedTabIndex }
    val headerButtons = remember(tabs, state.selectedTabKey) { state.headerButtons }
    val focusedStop = state.headerIndex.takeIf { state.zone == MediaLibraryZone.HEADER }
    val pageTabs = remember(tabs, context) {
        tabs.map { tab ->
            PageTab(
                key = tab.key,
                label = when (tab) {
                    MediaLibraryTab.UpNext -> context.getString(R.string.media_library_tab_up_next)
                    is MediaLibraryTab.Library -> tab.library.name
                }
            )
        }
    }
    Column(modifier = modifier.fillMaxWidth()) {
        HeaderRow {
            Text(
                text = stringResource(R.string.media_library_title),
                style = LocalArgosyType.current.screenTitle,
                color = LocalArgosyTheme.current.textPrimary,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            headerButtons.forEachIndexed { index, button ->
                ActionButton(
                    label = headerButtonLabel(button, state.filters.activeCount),
                    onClick = { onStop(tabs.size + index) },
                    focused = focusedStop == tabs.size + index,
                    icon = when (button) {
                        MediaHeaderButton.FILTER -> Icons.Default.FilterList
                        MediaHeaderButton.SEARCH -> Icons.Default.Search
                    },
                    onArt = true
                )
            }
        }
        if (tabs.isNotEmpty()) {
            PageTabStrip(
                tabs = pageTabs,
                selectedIndex = selectedTabIndex,
                focused = focusedStop == selectedTabIndex,
                onSelect = onStop
            )
        }
    }
}

@Composable
private fun headerButtonLabel(button: MediaHeaderButton, activeFilters: Int): String = when (button) {
    MediaHeaderButton.SEARCH -> stringResource(R.string.media_library_header_search)
    MediaHeaderButton.FILTER -> if (activeFilters > 0) {
        stringResource(R.string.media_library_header_filter_active, activeFilters)
    } else {
        stringResource(R.string.media_library_header_filter)
    }
}

@Composable
fun MediaSearchHeader(search: MediaSearchUi, delegate: MediaSearchDelegate) {
    HeaderRow {
        IconActionButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.media_library_search_back_desc),
            onClick = delegate::close
        )
        ModalSearchField(
            query = search.draft,
            onQueryChange = delegate::setDraft,
            keyboardOpen = search.keyboardOpen,
            onOpenKeyboard = delegate::openKeyboard,
            onCloseKeyboard = delegate::closeKeyboard,
            focused = search.onField,
            modifier = Modifier.width(ComponentDefaults.MediaLibrary.searchFieldWidthDp.dp),
            placeholder = stringResource(R.string.media_library_search_placeholder),
            onSearch = delegate::submit
        )
    }
}
