package com.nendo.argosy.ui.screens.social

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.scrollToItemCentered
import com.nendo.argosy.ui.primitives.ArgosyTextField
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.screens.doodle.GamePickerItem
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.scrollEdgeFade

/**
 * The game search modal shared by Create Post, the doodle editor and the community search.
 * With [clearLabel] set, the list opens on a row that picks no game and holds index 0, and the
 * results follow from index 1.
 */
@Composable
fun GamePickerModal(
    title: String,
    placeholder: String,
    query: String,
    results: List<GamePickerItem>,
    focusIndex: Int,
    searchFocused: Boolean,
    onQueryChange: (String) -> Unit,
    onSelectIndex: (Int) -> Unit,
    onDismiss: () -> Unit,
    clearLabel: String? = null,
    emptyLabel: String? = null,
    valueFor: (GamePickerItem) -> String? = { null }
) {
    val searchFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    val offset = if (clearLabel != null) 1 else 0
    val reduced = reducedMotion()

    LaunchedEffect(searchFocused) {
        if (searchFocused) searchFocusRequester.requestFocus() else focusManager.clearFocus()
    }
    LaunchedEffect(focusIndex, searchFocused) {
        if (!searchFocused && focusIndex in 0 until results.size + offset) {
            listState.scrollToItemCentered(focusIndex, animate = !reduced)
        }
    }

    Modal(title = title, onDismiss = onDismiss) {
        ArgosyTextField(
            value = query,
            onValueChange = onQueryChange,
            focused = searchFocused,
            placeholder = placeholder,
            focusRequester = searchFocusRequester
        )
        Spacer(modifier = Modifier.height(Dimens.spacingSm))
        LazyColumn(state = listState, modifier = Modifier.weight(1f, fill = false).scrollEdgeFade(listState)) {
            if (clearLabel != null) {
                item(key = "picker_clear") {
                    OptionItem(
                        label = clearLabel,
                        icon = Icons.Default.Close,
                        isFocused = !searchFocused && focusIndex == 0,
                        onClick = { onSelectIndex(0) }
                    )
                }
            }
            itemsIndexed(results, key = { _, item -> item.id }) { index, item ->
                OptionItem(
                    label = item.title,
                    subtext = item.platform,
                    value = valueFor(item),
                    isFocused = !searchFocused && focusIndex == index + offset,
                    labelMaxLines = 1,
                    leading = {
                        GameCover(thumb = null, path = item.coverPath, modifier = Modifier.height(Dimens.iconLg))
                    },
                    onClick = { onSelectIndex(index + offset) }
                )
            }
            if (results.isEmpty() && emptyLabel != null && query.isNotBlank()) {
                item(key = "picker_empty") { OptionItem(label = emptyLabel, isEnabled = false) }
            }
        }
    }
}
