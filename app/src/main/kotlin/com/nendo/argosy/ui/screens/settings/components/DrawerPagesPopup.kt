package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.navigation.NavRing
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.util.scrollEdgeFade

@Composable
fun DrawerPagesPopup(
    hiddenPages: Set<String>,
    focusIndex: Int,
    onFocus: (Int) -> Unit,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val listState = rememberLazyListState()

    FocusedScroll(
        listState = listState,
        focusedIndex = focusIndex
    )

    RegionPopupFrame(
        title = stringResource(R.string.settings_drawer_pages_modal_title),
        subtitle = stringResource(R.string.settings_drawer_pages_modal_subtitle),
        onDismiss = onDismiss
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .heightIn(max = Dimens.headerHeightLg + Dimens.headerHeightLg + Dimens.iconSm)
                .scrollEdgeFade(listState, length = Dimens.spacingLg),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            itemsIndexed(NavRing.PAGES, key = { _, page -> NavRing.token(page.route) }) { index, page ->
                val pageToken = NavRing.token(page.route)
                val hideable = NavRing.isHideable(pageToken)
                RegionPickerItem(
                    name = stringResource(page.labelRes),
                    rank = null,
                    isFocused = focusIndex == index,
                    isSelected = pageToken !in hiddenPages,
                    isHeld = false,
                    trailingLabel = if (hideable) null else stringResource(R.string.settings_drawer_pages_fixed),
                    onClick = {
                        onFocus(index)
                        onToggle(pageToken)
                    }
                )
            }
        }
    }
}
