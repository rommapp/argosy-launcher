package com.nendo.argosy.ui.common.savechannel

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.RowChosenMark
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rowValueColor
import com.nendo.argosy.ui.theme.LocalArgosyType

@Composable
internal fun SaveVersionRow(versionName: String, isFocused: Boolean, onClick: () -> Unit) {
    ArgosyRow(focused = isFocused, onClick = onClick) {
        RowText(
            label = stringResource(R.string.save_versions_row_label),
            focused = isFocused,
            labelMaxLines = 1,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = versionName,
            style = LocalArgosyType.current.body,
            color = rowValueColor(isFocused),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
        RowChevron(focused = isFocused)
    }
}

@Composable
internal fun SaveVersionPicker(
    versions: List<SaveVersionUi>,
    focusIndex: Int,
    onChoose: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = focusIndex)
    Modal(
        centered = true,
        title = stringResource(R.string.save_versions_picker_title),
        subtitle = stringResource(R.string.save_versions_picker_subtitle),
        onDismiss = onDismiss
    ) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().weight(1f, fill = false)) {
            itemsIndexed(versions, key = { _, version -> version.variantFileId ?: 0L }) { index, version ->
                val isFocused = index == focusIndex
                ArgosyRow(focused = isFocused, onClick = { onChoose(index) }) {
                    RowText(
                        label = version.name,
                        supporting = version.fileName.takeIf { it != version.name },
                        focused = isFocused,
                        chosen = version.isActive,
                        labelMaxLines = 1,
                        supportingMaxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    if (version.isActive) RowChosenMark()
                }
            }
        }
    }
}
