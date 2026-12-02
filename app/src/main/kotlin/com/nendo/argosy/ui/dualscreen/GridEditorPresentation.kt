package com.nendo.argosy.ui.dualscreen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.nendo.argosy.ui.components.EditorCardStrip
import com.nendo.argosy.ui.components.EditorLevel
import com.nendo.argosy.ui.components.EditorLevelPill
import com.nendo.argosy.ui.components.EditorPageThumbRow
import com.nendo.argosy.ui.components.EditorTilePreview
import com.nendo.argosy.ui.components.FullScreenPicker
import com.nendo.argosy.ui.components.frostedVisualChromeHeight
import com.nendo.argosy.ui.theme.Dimens

/**
 * The grid editor's controls on the screen not showing the edited grid. Draws [chrome] over the
 * presentation backdrop and reports every touch through [onCommand]; the gamepad stays with the
 * edited screen, and a picker's controller keyboard opens there.
 */
@Composable
fun GridEditorPresentation(
    chrome: GridEditorChrome,
    bottomInset: Dp,
    onCommand: (GridEditorCommand) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = bottomInset)
    ) {
        if (chrome.showsControls && chrome.picker == null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = Dimens.spacingLg + frostedVisualChromeHeight + Dimens.spacingSm, bottom = Dimens.spacingSm)
            ) {
                EditorLevelPill(
                    level = chrome.level,
                    focused = chrome.pillFocused,
                    scrolling = chrome.scrolling,
                    folderName = chrome.folderName,
                    onLevel = { onCommand(GridEditorCommand.SetLevel(it)) }
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.spacingLg, vertical = Dimens.spacingMd)
                ) {
                    chrome.tilePreview?.let { preview ->
                        EditorTilePreview(tile = preview.tile, content = preview.content, modifier = Modifier.fillMaxSize())
                    }
                }
                if (chrome.level == EditorLevel.ALL) {
                    EditorPageThumbRow(
                        thumbs = chrome.thumbs,
                        focusedIndex = chrome.thumbIndex,
                        focused = chrome.thumbsFocused,
                        currentPage = chrome.currentPage,
                        scrollAxis = chrome.scrollAxis,
                        onFocusThumb = { onCommand(GridEditorCommand.FocusThumb(it)) },
                        onActivateThumb = { onCommand(GridEditorCommand.ActivateThumb(it)) }
                    )
                }
                if (chrome.showsStrip) {
                    EditorCardStrip(
                        cards = chrome.cards,
                        focusedIndex = chrome.cardIndex,
                        focused = chrome.stripFocused,
                        solo = chrome.solo,
                        holdTracker = null,
                        mirroredHoldStartedAtMs = chrome.holdStartedAtMs,
                        onFocusCard = { onCommand(GridEditorCommand.FocusCard(it)) },
                        onStepCard = { index, delta -> onCommand(GridEditorCommand.StepCard(index, delta)) },
                        onActivateCard = { onCommand(GridEditorCommand.ActivateCard(it)) },
                        onSlide = { onCommand(GridEditorCommand.Slide(it)) },
                        onHoldConfirmed = { onCommand(GridEditorCommand.ConfirmDestructive(it)) }
                    )
                }
            }
        }
        chrome.picker?.let { picker ->
            FullScreenPicker(
                ui = picker.copy(search = picker.search?.copy(keyboardOpen = false)),
                onSelectTab = { onCommand(GridEditorCommand.SelectPickerTab(it)) },
                onSelectRow = { onCommand(GridEditorCommand.SelectPickerRow(it)) },
                onDismiss = { onCommand(GridEditorCommand.DismissPicker) },
                onQueryChange = { onCommand(GridEditorCommand.SetPickerQuery(it)) },
                onOpenKeyboard = { onCommand(GridEditorCommand.OpenPickerSearch) },
                onCloseKeyboard = { onCommand(GridEditorCommand.ClosePickerKeyboard) }
            )
        }
    }
}
