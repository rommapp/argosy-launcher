package com.nendo.argosy.ui.screens.settings.components

import com.nendo.argosy.ui.util.scrollEdgeFade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.components.dragReorderContainer
import com.nendo.argosy.ui.components.dragReorderItem
import com.nendo.argosy.ui.components.liftedReorderHints
import com.nendo.argosy.ui.components.rememberDragReorderState
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.RowChosenMark
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.RowValue
import com.nendo.argosy.ui.theme.Dimens

@Composable
fun RegionPickerPopup(
    regions: List<String>,
    enabledRegions: List<String>,
    focusIndex: Int,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val listState = rememberLazyListState()

    FocusedScroll(
        listState = listState,
        focusedIndex = focusIndex
    )

    RegionPopupFrame(
        title = stringResource(R.string.settings_region_picker_title),
        subtitle = stringResource(R.string.settings_region_picker_subtitle_toggle),
        onDismiss = onDismiss,
        footerHints = listOf(
            InputButton.DPAD to stringResource(R.string.settings_region_picker_hint_navigate),
            InputButton.A to stringResource(R.string.settings_region_picker_hint_toggle),
            InputButton.B to stringResource(R.string.settings_region_picker_hint_close)
        ),
        onHintClick = { button ->
            when (button) {
                InputButton.A -> regions.getOrNull(focusIndex)?.let(onToggle) ?: Unit
                InputButton.B -> onDismiss()
                else -> Unit
            }
        }
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .heightIn(max = Dimens.headerHeightLg + Dimens.headerHeightLg + Dimens.iconSm)
                .scrollEdgeFade(listState, length =Dimens.spacingLg),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            itemsIndexed(regions, key = { _, region -> region }) { index, region ->
                RegionPickerItem(
                    name = region,
                    rank = null,
                    isFocused = focusIndex == index,
                    isSelected = region in enabledRegions,
                    isHeld = false,
                    onClick = { onToggle(region) }
                )
            }
        }
    }
}

@Composable
fun RegionPriorityPopup(
    order: List<String>,
    focusIndex: Int,
    heldRegion: String?,
    onFocus: (Int) -> Unit,
    onLift: () -> Unit,
    onLiftAt: (String) -> Unit,
    onMoveTo: (String, Int) -> Unit,
    onDrop: () -> Unit,
    onBack: () -> Unit
) {
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current

    val dragState = rememberDragReorderState(
        listState = listState,
        canDrag = { key -> key is String && key in order },
        onLift = { key ->
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onLiftAt(key as String)
        },
        onMove = { key, index -> onMoveTo(key as String, index) },
        onDrop = onDrop
    )

    val reduced = reducedMotion()
    LaunchedEffect(focusIndex) {
        if (dragState.draggingKey == null) listState.animateScrollToItemCentered(focusIndex, reduced)
    }

    RegionPopupFrame(
        title = stringResource(R.string.settings_region_priority_title),
        subtitle = stringResource(R.string.settings_region_priority_subtitle),
        onDismiss = onBack
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .heightIn(max = Dimens.headerHeightLg + Dimens.headerHeightLg + Dimens.iconSm)
                .scrollEdgeFade(listState, length =Dimens.spacingLg)
                .dragReorderContainer(dragState),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            itemsIndexed(order, key = { _, region -> region }) { index, region ->
                RegionPickerItem(
                    name = region,
                    rank = index,
                    isFocused = focusIndex == index,
                    isSelected = true,
                    isHeld = heldRegion == region,
                    modifier = Modifier
                        .then(
                            if (dragState.draggingKey == null || dragState.draggingKey == region) {
                                Modifier
                            } else {
                                Modifier.animateItem()
                            }
                        )
                        .dragReorderItem(dragState, region),
                    onClick = { if (heldRegion == null) onFocus(index) }
                )
            }
        }
    }

    FooterHints(
        forced = heldRegion != null,
        hints = if (heldRegion != null) {
            liftedReorderHints(
                move = stringResource(R.string.settings_region_priority_hint_move),
                cancel = stringResource(R.string.settings_region_priority_hint_cancel)
            )
        } else {
            listOf(
                InputButton.Y to stringResource(R.string.settings_region_priority_hint_reorder),
                InputButton.B to stringResource(R.string.settings_region_priority_hint_close)
            )
        },
        onHintClick = { button ->
            when (button) {
                InputButton.Y -> if (heldRegion == null) onLift() else Unit
                InputButton.A -> if (heldRegion != null) onDrop() else Unit
                InputButton.B -> onBack()
                else -> Unit
            }
        }
    )
}

@Composable
internal fun RegionPopupFrame(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    footerHints: List<Pair<InputButton, String>>? = null,
    onHintClick: ((InputButton) -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Modal(
        centered = true,
        title = title,
        subtitle = subtitle,
        baseWidth = Dimens.modalWidthLg,
        onDismiss = onDismiss,
        footerHints = footerHints,
        onHintClick = onHintClick
    ) {
        content()
    }
}

@Composable
internal fun RegionPickerItem(
    name: String,
    rank: Int?,
    isFocused: Boolean,
    isSelected: Boolean,
    isHeld: Boolean,
    modifier: Modifier = Modifier,
    trailingLabel: String? = null,
    onClick: () -> Unit
) {
    val emphasized = isFocused || isHeld
    ArgosyRow(
        focused = emphasized,
        modifier = modifier,
        onClick = onClick
    ) {
        RowText(
            label = name,
            focused = emphasized,
            chosen = isSelected && rank == null && trailingLabel == null,
            modifier = Modifier.weight(1f)
        )
        when {
            trailingLabel != null -> RowValue(text = trailingLabel, focused = emphasized)
            rank != null -> RowValue(text = "${rank + 1}", focused = emphasized, chosen = true)
            isSelected -> RowChosenMark()
        }
        if (isHeld) {
            RowIcon(icon = Icons.Default.DragHandle, focused = true, size = Dimens.iconSm)
        }
    }
}
