package com.nendo.argosy.ui.home.grid

import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.CustomGridTileContent
import com.nendo.argosy.ui.components.EditorCardId
import com.nendo.argosy.ui.dualscreen.GridEditorChromeRelay
import com.nendo.argosy.ui.dualscreen.GridEditorCommand
import com.nendo.argosy.ui.dualscreen.GridEditorHold
import com.nendo.argosy.ui.dualscreen.SlotOwner
import com.nendo.argosy.ui.dualscreen.gridEditorChrome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/**
 * Publishes one Home's grid editor controls on [channels]' current relay and runs the touches that
 * come back for [owner]. [grid] is null while Home shows another layout. Nothing is published until
 * [show] and after [hide], when edit mode ends, the relay is replaced or [scope] ends.
 */
class GridEditorChromePublisher(
    scope: CoroutineScope,
    private val owner: SlotOwner,
    grid: Flow<CustomGridState?>,
    focusedContent: Flow<CustomGridTileContent?>,
    channels: Flow<GridEditorChromeRelay?>,
    onCommand: (GridEditorCommand) -> Unit
) {
    private val shown = MutableStateFlow(false)
    private val hold = MutableStateFlow<GridEditorHold?>(null)

    init {
        scope.launch {
            channels.distinctUntilChanged().collectLatest { channel ->
                if (channel == null) return@collectLatest
                try {
                    combine(grid, focusedContent, hold, shown) { state, content, held, isShown ->
                        state?.takeIf { isShown }?.gridEditorChrome(owner, held, content)
                    }
                        .distinctUntilChanged()
                        .collect { chrome ->
                            if (chrome == null) channel.clear(owner) else channel.publish(chrome)
                        }
                } finally {
                    channel.clear(owner)
                }
            }
        }
        scope.launch {
            channels.distinctUntilChanged().collectLatest { channel ->
                channel?.touches
                    ?.filter { it.owner == owner }
                    ?.collect { onCommand(it.command) }
            }
        }
    }

    fun show() {
        shown.value = true
    }

    fun hide() {
        shown.value = false
        hold.value = null
    }

    fun holdStarted(cardId: EditorCardId, atMs: Long) {
        hold.value = GridEditorHold(cardId, atMs)
    }

    fun holdEnded() {
        hold.value = null
    }
}

/**
 * Runs a touch made on the grid editor's controls drawn on the other screen, through the same
 * controller calls the edited screen's own touches make.
 */
fun CustomGridCoordinator.runGridEditorCommand(command: GridEditorCommand) {
    when (command) {
        is GridEditorCommand.SetLevel -> editor.setLevel(command.level)
        is GridEditorCommand.FocusCard -> editor.focusCard(command.index)
        is GridEditorCommand.StepCard -> editor.stepCard(command.index, command.delta)
        is GridEditorCommand.ActivateCard -> editor.activateCard(command.index)
        is GridEditorCommand.Slide -> editor.slideTo(command.value)
        is GridEditorCommand.ConfirmDestructive -> editor.confirmDestructive(command.cardId)
        is GridEditorCommand.FocusThumb -> editor.focusThumb(command.index)
        is GridEditorCommand.ActivateThumb -> editor.activateThumb(command.index)
        is GridEditorCommand.SelectPickerTab -> pickers.selectTab(command.index)
        is GridEditorCommand.SelectPickerRow -> pickers.selectRow(command.index)
        is GridEditorCommand.SetPickerQuery -> pickers.setQuery(command.query)
        GridEditorCommand.OpenPickerSearch -> pickers.openSearch()
        GridEditorCommand.ClosePickerKeyboard -> pickers.closeKeyboard()
        GridEditorCommand.DismissPicker -> pickers.dismiss()
    }
}
