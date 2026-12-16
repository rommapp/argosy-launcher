package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.ListSection
import com.nendo.argosy.ui.components.LocalNavBarOverlayInset
import com.nendo.argosy.ui.components.SectionFocusedScroll
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.scrollEdgeFade

@Composable
fun <Item> SectionPaneLayout(
    items: List<Item>,
    sections: List<ListSection>,
    focusedIndex: Int,
    focusToListIndex: (Int) -> Int,
    itemKey: (Item) -> Any,
    isNavItem: (Item) -> Boolean,
    onSectionTap: (ListSection) -> Unit,
    modifier: Modifier = Modifier,
    isHeader: (Item) -> Boolean = { false },
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    itemContent: @Composable (Item) -> Unit
) {
    val headerListIndices = remember(items) { items.indices.filter { isHeader(items[it]) }.toSet() }
    val touchFocus = LocalSettingsTouchFocus.current
    val focusIndexByKey = remember(items, sections) {
        focusIndexByItemKey(items, focusToListIndex, itemKey) { isHeader(it) || isNavItem(it) }
    }
    val frame = ComponentDefaults.SettingsFrame
    val bottomInset = LocalNavBarOverlayInset.current
    val listState = rememberLazyListState()
    val headerMask = rememberStickyHeaderMask(listState, headerListIndices)

    SectionFocusedScroll(
        listState = listState,
        focusedIndex = focusedIndex,
        focusToListIndex = focusToListIndex,
        sections = sections,
        isTouchMode = touchFocus.isTouchMode,
        bottomInset = bottomInset
    )

    Box(modifier = modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .scrollEdgeFade(listState, length = frame.fadeBottomDp.dp, start = false)
                .scrollEdgeFade(listState, length = frame.fadeTopDp.dp, start = headerMask == null, end = false)
                .stickyHeaderMaskList(headerMask),
            contentPadding = PaddingValues(bottom = bottomInset + frame.contentBottomDp.dp),
            verticalArrangement = verticalArrangement
        ) {
            items(items, key = { itemKey(it) }) { item ->
                if (isHeader(item)) {
                    Box(modifier = Modifier.fillParentMaxWidth()) { itemContent(item) }
                } else {
                    SettingsRowTapArea(focusIndexByKey[itemKey(item)] ?: -1) { itemContent(item) }
                }
            }
        }
        val pinnedHeader = headerMask?.pinnedHeaderListIndex?.let(items::getOrNull)
        if (headerMask != null && pinnedHeader != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .stickyHeaderMaskHeader(headerMask)
            ) {
                itemContent(pinnedHeader)
            }
        }
    }
}

internal fun <Item> focusIndexByItemKey(
    items: List<Item>,
    focusToListIndex: (Int) -> Int,
    itemKey: (Item) -> Any,
    isUnfocusable: (Item) -> Boolean
): Map<Any, Int> {
    val byKey = mutableMapOf<Any, Int>()
    for (focusIndex in items.indices) {
        val item = items.getOrNull(focusToListIndex(focusIndex)) ?: continue
        if (isUnfocusable(item)) continue
        byKey.getOrPut(itemKey(item)) { focusIndex }
    }
    return byKey
}
