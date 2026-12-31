package com.nendo.argosy.libretro.touch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SettingsBackupRestore
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.touchButtonIcon
import com.nendo.argosy.ui.components.EnumPickerModal
import com.nendo.argosy.ui.components.InFullWindowLayer
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost
import com.nendo.argosy.ui.primitives.OverlayPanel
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme

/**
 * What the buttons on the editor's panel do beyond changing the draft. The panel shows a rotate button
 * only with [onRotate].
 */
class TouchEditorPanelActions(
    val onSave: () -> Unit,
    val onClose: () -> Unit,
    val onRotate: (() -> Unit)? = null
)

/**
 * The buttons beside a [TouchLayoutEditor], its list of buttons to add, and the question before
 * unsaved changes are lost. It takes the Back button while it is shown. [leading] draws ahead of the
 * buttons.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TouchEditorPanel(
    state: TouchEditorState,
    draft: TouchLayoutDraft,
    actions: TouchEditorPanelActions,
    modifier: Modifier = Modifier,
    leading: @Composable RowScope.() -> Unit = {}
) {
    var listOpen by remember { mutableStateOf(false) }
    var listed by remember { mutableStateOf(emptyList<HotkeyAction>()) }
    val addable = state.spec.hotkeys.filterNot { it in draft.layout.hotkeys }

    TouchEditorBackEffect { state.leave(actions.onClose) }

    OverlayPanel(modifier = modifier) {
        FlowRow(
            modifier = Modifier.padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            leading()
            ActionButton(
                label = stringResource(R.string.ingame_touch_editor_toolbar_save),
                icon = Icons.Default.Check,
                onClick = actions.onSave,
                primary = true,
                enabled = state.hasUnsavedChanges
            )
            ActionButton(
                label = stringResource(R.string.ingame_touch_editor_toolbar_add),
                icon = Icons.Default.Add,
                onClick = {
                    listed = addable
                    listOpen = true
                },
                enabled = addable.isNotEmpty()
            )
            if (draft.selectedHotkey != null) {
                ActionButton(
                    label = stringResource(R.string.ingame_touch_editor_toolbar_remove),
                    icon = Icons.Default.Delete,
                    onClick = draft::removeSelectedHotkey
                )
            }
            actions.onRotate?.let {
                ActionButton(
                    label = stringResource(R.string.ingame_touch_editor_toolbar_rotate),
                    icon = Icons.Default.ScreenRotation,
                    onClick = it
                )
            }
            ActionButton(
                label = stringResource(R.string.ingame_touch_editor_toolbar_reset),
                icon = Icons.Default.SettingsBackupRestore,
                onClick = draft::restoreDefaults
            )
            ActionButton(
                label = stringResource(R.string.ingame_touch_editor_toolbar_close),
                icon = Icons.Default.Close,
                onClick = { state.leave(actions.onClose) }
            )
        }
    }

    if (listed.isNotEmpty()) {
        EnumPickerModal(
            title = stringResource(R.string.ingame_touch_editor_add_title),
            options = listed.map { stringResource(it.labelRes) },
            selectedIndex = NO_SELECTION,
            onSelect = { index ->
                if (listOpen) draft.addHotkey(listed[index], state.spec)
                listOpen = false
            },
            onDismiss = { listOpen = false },
            visible = listOpen,
            optionLeading = { index ->
                Icon(
                    imageVector = listed[index].touchButtonIcon,
                    contentDescription = null,
                    tint = LocalArgosyTheme.current.textSecondary,
                    modifier = Modifier.size(Dimens.iconSm)
                )
            }
        )
    }
    InFullWindowLayer {
        ArgosyConfirmModalHost(
            visible = state.asksToDiscard,
            title = stringResource(R.string.ingame_touch_editor_discard_title),
            message = stringResource(R.string.ingame_touch_editor_discard_message),
            confirmLabel = stringResource(R.string.ingame_touch_editor_discard_confirm),
            cancelLabel = stringResource(R.string.ingame_touch_editor_discard_keep),
            destructive = true,
            confirmIcon = Icons.Default.Delete,
            onConfirm = state::discardAndLeave,
            onDismiss = state::keepEditing
        )
    }
}

private const val NO_SELECTION = -1

@Composable
private fun TouchEditorBackEffect(onBack: () -> Unit) {
    val currentOnBack by rememberUpdatedState(onBack)
    val handler = remember {
        object : InputHandler {
            override fun onBack(): InputResult {
                currentOnBack()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }

            override fun onUp(): InputResult = InputResult.HANDLED
            override fun onDown(): InputResult = InputResult.HANDLED
            override fun onLeft(): InputResult = InputResult.HANDLED
            override fun onRight(): InputResult = InputResult.HANDLED
            override fun onConfirm(): InputResult = InputResult.HANDLED
            override fun onMenu(): InputResult = InputResult.HANDLED
            override fun onSecondaryAction(): InputResult = InputResult.HANDLED
            override fun onContextMenu(): InputResult = InputResult.HANDLED
            override fun onPrevSection(): InputResult = InputResult.HANDLED
            override fun onNextSection(): InputResult = InputResult.HANDLED
            override fun onPrevTrigger(): InputResult = InputResult.HANDLED
            override fun onNextTrigger(): InputResult = InputResult.HANDLED
            override fun onSelect(): InputResult = InputResult.HANDLED
            override fun onLeftStickClick(): InputResult = InputResult.HANDLED
            override fun onRightStickClick(): InputResult = InputResult.HANDLED
            override fun onLongConfirm(): InputResult = InputResult.HANDLED
        }
    }
    ModalInputEffect(active = true, handler = handler)
}
