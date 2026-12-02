package com.nendo.argosy.ui.dualscreen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.nendo.argosy.ui.components.EditorCardStrip
import com.nendo.argosy.ui.components.EditorLevel
import com.nendo.argosy.ui.components.EditorLevelPill
import com.nendo.argosy.ui.components.EditorPageThumbRow
import com.nendo.argosy.ui.components.FullScreenPicker
import com.nendo.argosy.ui.components.InputButton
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
        if (chrome.showsControls) {
            EditorLevelPill(
                level = chrome.level,
                focused = chrome.pillFocused,
                scrolling = chrome.scrolling,
                folderName = chrome.folderName,
                onLevel = { onCommand(GridEditorCommand.SetLevel(it)) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = Dimens.spacingLg)
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = Dimens.spacingSm)
            ) {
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
        chrome.picker?.let { picker ->
            FullScreenPicker(
                ui = picker.copy(search = picker.search?.copy(keyboardOpen = false)),
                onSelectTab = { onCommand(GridEditorCommand.SelectPickerTab(it)) },
                onSelectRow = { onCommand(GridEditorCommand.SelectPickerRow(it)) },
                onDismiss = { onCommand(GridEditorCommand.DismissPicker) },
                onQueryChange = { onCommand(GridEditorCommand.SetPickerQuery(it)) },
                onOpenKeyboard = { onCommand(GridEditorCommand.OpenPickerSearch) },
                onCloseKeyboard = { onCommand(GridEditorCommand.ClosePickerKeyboard) },
                onHintClick = { button ->
                    when (button) {
                        InputButton.LB_RB -> onCommand(GridEditorCommand.CyclePickerTab(1))
                        InputButton.Y -> onCommand(GridEditorCommand.OpenPickerSearch)
                        else -> Unit
                    }
                }
            )
        }
    }
}
