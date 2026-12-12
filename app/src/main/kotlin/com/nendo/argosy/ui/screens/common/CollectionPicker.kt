package com.nendo.argosy.ui.screens.common

import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * One screen's hold on the app-wide Add to Collection picker. [state] is null unless this screen
 * opened it, so a picker opened elsewhere is never drawn twice.
 */
class CollectionPicker(
    private val scope: CoroutineScope,
    private val modal: CollectionModalDelegate
) {
    private val isOwner = MutableStateFlow(false)

    val state: StateFlow<CollectionModalDelegate.State?> =
        combine(modal.state, isOwner) { picker, owned -> picker.takeIf { owned } }
            .stateIn(scope, SharingStarted.Eagerly, null)

    init {
        scope.launch {
            modal.state.collect { picker ->
                if (!picker.isVisible && !picker.showCreateDialog) isOwner.value = false
            }
        }
    }

    val isOpen: Boolean
        get() = isOwner.value && modal.state.value.isVisible

    fun show(gameId: Long) {
        isOwner.value = true
        modal.show(scope, gameId)
    }

    fun dismiss() = modal.dismiss()

    fun toggle(collectionId: Long) = modal.toggleCollection(scope, collectionId)

    fun showCreate() = modal.showCreateDialog()

    fun hideCreate() = modal.hideCreateDialog()

    fun create(name: String) = modal.createAndAdd(scope, name)

    /**
     * Takes every press while the picker is open.
     */
    val input: InputHandler = object : InputHandler {
        override fun onUp(): InputResult = handled { modal.moveFocusUp() }
        override fun onDown(): InputResult = handled { modal.moveFocusDown() }
        override fun onLeft(): InputResult = InputResult.HANDLED
        override fun onRight(): InputResult = InputResult.HANDLED
        override fun onConfirm(): InputResult = handled { modal.confirmSelection(scope) }
        override fun onBack(): InputResult = handled { modal.dismiss() }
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
        override fun onRightStickUp(): InputResult = InputResult.HANDLED
        override fun onRightStickDown(): InputResult = InputResult.HANDLED
        override fun onRightStickLeft(): InputResult = InputResult.HANDLED
        override fun onRightStickRight(): InputResult = InputResult.HANDLED
        override fun onLongConfirm(): InputResult = InputResult.HANDLED
        override fun onLongSelect(): InputResult = InputResult.HANDLED
        override fun onLongSecondaryAction(): InputResult = InputResult.HANDLED
        override fun onLongContextMenu(): InputResult = InputResult.HANDLED

        private fun handled(action: () -> Unit): InputResult {
            action()
            return InputResult.HANDLED
        }
    }
}
