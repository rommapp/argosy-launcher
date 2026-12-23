package com.nendo.argosy.ui.screens.media.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.PageTab
import com.nendo.argosy.ui.components.PageTabStrip
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.screens.media.MediaLibraryTab
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * The media library's header: the screen title, the Search button, and the strip of tabs under
 * them. [focusedIndex] is the header stop that holds focus, counting the tabs and then Search, or
 * a negative number while focus is in the content.
 */
@Composable
fun MediaLibraryHeader(
    tabs: List<MediaLibraryTab>,
    selectedIndex: Int,
    focusedIndex: Int,
    onStop: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val frame = ComponentDefaults.GamesView
    Column(modifier = modifier.fillMaxWidth().padding(top = frame.headerInsetTopDp.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = frame.headerInsetStartDp.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            Text(
                text = stringResource(R.string.media_library_title),
                style = LocalArgosyType.current.screenTitle,
                color = LocalArgosyTheme.current.textPrimary,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            ActionButton(
                label = stringResource(R.string.media_library_header_search),
                onClick = { onStop(tabs.size) },
                focused = focusedIndex == tabs.size,
                icon = Icons.Default.Search,
                onArt = true
            )
        }
        if (tabs.isNotEmpty()) {
            PageTabStrip(
                tabs = tabs.map { tab ->
                    PageTab(
                        key = tab.key,
                        label = when (tab) {
                            MediaLibraryTab.UpNext -> stringResource(R.string.media_library_tab_up_next)
                            is MediaLibraryTab.Library -> tab.library.name
                        }
                    )
                },
                selectedIndex = selectedIndex,
                focused = focusedIndex == selectedIndex,
                onSelect = onStop
            )
        }
    }
}
