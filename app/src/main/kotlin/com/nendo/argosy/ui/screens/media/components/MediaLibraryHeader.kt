package com.nendo.argosy.ui.screens.media.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.groupedPluralResource
import com.nendo.argosy.ui.components.EnumPickerModal
import com.nendo.argosy.ui.components.ModalSearchField
import com.nendo.argosy.ui.gamesview.GamesViewHeaderUi
import com.nendo.argosy.ui.gamesview.GamesViewSetTitle
import com.nendo.argosy.ui.gamesview.GamesViewTopTitle
import com.nendo.argosy.ui.gamesview.gamesViewSetTitleRoom
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.screens.media.MediaFilterCategory
import com.nendo.argosy.ui.screens.media.MediaHeaderButton
import com.nendo.argosy.ui.screens.media.MediaLibraryTab
import com.nendo.argosy.ui.screens.media.MediaLibraryUiState
import com.nendo.argosy.ui.screens.media.MediaSearchUi
import com.nendo.argosy.ui.screens.media.delegates.MediaSearchDelegate
import com.nendo.argosy.ui.screens.media.modals.mediaFilterValue
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private val Frame = ComponentDefaults.GamesView

@Composable
private fun HeaderRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = Frame.headerInsetStartDp.dp,
                end = Frame.headerInsetStartDp.dp,
                top = Frame.headerInsetTopDp.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        content = content
    )
}

@Composable
private fun tabLabels(tabs: List<MediaLibraryTab>): List<String> {
    val upNext = stringResource(R.string.media_library_tab_up_next)
    return remember(tabs, upNext) {
        tabs.map { if (it is MediaLibraryTab.Library) it.library.name else upNext }
    }
}

/**
 * The media library's header on a page [pageWidth] wide: the library in view, the focused title,
 * and the Filter and Search buttons.
 */
@Composable
fun MediaLibraryHeader(state: MediaLibraryUiState, pageWidth: Dp, onPress: (MediaHeaderButton) -> Unit) {
    val tabs = remember(state.shelves, state.libraries) { state.tabs }
    val labels = tabLabels(tabs)
    val focusedItem = state.focusedItem
    val setTitleRoom = gamesViewSetTitleRoom(pageWidth).takeIf { focusedItem != null }
    if (setTitleRoom != null && focusedItem != null) {
        GamesViewTopTitle(
            title = focusedItem.title,
            facts = listOfNotNull(
                focusedItem.seriesName.takeIf { focusedItem.seriesId != null },
                mediaItemFacts(focusedItem).takeIf { it.isNotEmpty() }
            ).joinToString(stringResource(R.string.gamesview_fact_separator)),
            modifier = Modifier
                .padding(
                    start = pageWidth * Frame.topTitleInsetStartRatio,
                    end = pageWidth * Frame.topTitleInsetEndRatio,
                    top = Frame.headerInsetTopDp.dp
                )
                .fillMaxWidth()
        )
    }
    val focused = state.focusedHeaderButton
    HeaderRow {
        GamesViewSetTitle(
            header = GamesViewHeaderUi(
                title = labels.getOrNull(state.selectedTabIndex) ?: stringResource(R.string.media_library_title),
                facts = libraryFacts(state),
                hasSwitcher = tabs.size > 1
            ),
            focused = focused == MediaHeaderButton.SWITCHER,
            maxWidth = setTitleRoom ?: Dp.Unspecified,
            onSwitcherClick = { onPress(MediaHeaderButton.SWITCHER) },
            modifier = Modifier.weight(1f)
        )
        if (state.selectedLibrary != null) {
            val filterCount = state.filters.activeCount
            IconActionButton(
                icon = Icons.Default.FilterList,
                contentDescription = if (filterCount > 0) {
                    stringResource(R.string.media_library_header_filter_active, filterCount)
                } else {
                    stringResource(R.string.media_library_header_filter)
                },
                onClick = { onPress(MediaHeaderButton.FILTER) },
                focused = focused == MediaHeaderButton.FILTER,
                onArt = true,
                tint = LocalArgosyTheme.current.accent.takeIf { filterCount > 0 }
            )
        }
        IconActionButton(
            icon = Icons.Default.Search,
            contentDescription = stringResource(R.string.media_library_header_search),
            onClick = { onPress(MediaHeaderButton.SEARCH) },
            focused = focused == MediaHeaderButton.SEARCH,
            onArt = true
        )
    }
}

@Composable
private fun libraryFacts(state: MediaLibraryUiState): String {
    if (state.selectedLibrary == null || state.isLoading) return ""
    val context = LocalContext.current
    val count = groupedPluralResource(R.plurals.media_library_title_count, state.items.size, state.items.size)
    val separator = stringResource(R.string.gamesview_fact_separator)
    return remember(count, state.filters, separator, context) {
        val choices = MediaFilterCategory.entries
            .filter { it == MediaFilterCategory.SORT || state.filters.isActive(it) }
            .map { mediaFilterValue(context, state.filters, it) }
        (listOf(count) + choices).joinToString(separator)
    }
}

/**
 * The list of libraries the header's name opens.
 */
@Composable
fun MediaLibrarySwitcher(state: MediaLibraryUiState, onChoose: (String) -> Unit, onDismiss: () -> Unit) {
    val tabs = remember(state.shelves, state.libraries) { state.tabs }
    if (tabs.isEmpty()) return
    key(tabs.map { it.key }) {
        EnumPickerModal(
            title = stringResource(R.string.media_library_title),
            options = tabLabels(tabs),
            selectedIndex = state.selectedTabIndex,
            onSelect = { onChoose(tabs[it].key) },
            onDismiss = onDismiss,
            visible = state.isSwitcherOpen
        )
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
