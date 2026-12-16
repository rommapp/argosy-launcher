package com.nendo.argosy.ui.screens.library

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.util.scrollEdgeFade

@Composable
internal fun LibrarySetSwitcher(
    visible: Boolean,
    platformNames: List<String>,
    currentIndex: Int,
    focusIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = if (visible) focusIndex else -1)
    Modal(
        title = stringResource(R.string.library_switcher_title),
        visible = visible,
        onDismiss = onDismiss
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f, fill = false)
                .scrollEdgeFade(listState)
        ) {
            item(key = "all-games") {
                OptionItem(
                    label = stringResource(R.string.library_switcher_all_games),
                    isFocused = focusIndex == 0,
                    isSelected = currentIndex == 0,
                    onClick = { onSelect(0) }
                )
            }
            items(count = platformNames.size, key = { "platform-$it" }) { index ->
                val setIndex = index + 1
                OptionItem(
                    label = platformNames[index],
                    isFocused = focusIndex == setIndex,
                    isSelected = currentIndex == setIndex,
                    labelMaxLines = 1,
                    onClick = { onSelect(setIndex) }
                )
            }
        }
    }
}
