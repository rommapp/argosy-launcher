package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme

/**
 * What can be done to the item under the cursor. The caller supplies only the entries that would
 * actually succeed, so nothing here is greyed out or silently refused.
 *
 * [dangerFromIndex] marks where the destructive tail begins: those entries are tinted and fenced off
 * by a rule, so a press that lands on one reads differently from the rest before it is made.
 */
@Composable
fun CustomTileMenuModal(
    title: String?,
    entries: List<String>,
    focusIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    dangerFromIndex: Int? = null,
    header: String = stringResource(R.string.ui_custom_tile_menu_header)
) {
    val theme = LocalArgosyTheme.current
    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = focusIndex)
    Modal(
        centered = true,
        title = header,
        subtitle = title?.takeIf { it.isNotBlank() },
        onDismiss = onDismiss,
        footerHints = listOf(InputButton.B to stringResource(R.string.ui_custom_tile_menu_close))
    ) {
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            itemsIndexed(entries, key = { index, _ -> index }) { index, label ->
                Column {
                    if (index == dangerFromIndex && index > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = Dimens.spacingXs),
                            color = theme.hairlineLow
                        )
                    }
                    OptionItem(
                        label = label,
                        isFocused = index == focusIndex,
                        isDangerous = dangerFromIndex != null && index >= dangerFromIndex,
                        onClick = { onSelect(index) }
                    )
                }
            }
        }
    }
}
