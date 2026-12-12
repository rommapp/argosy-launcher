package com.nendo.argosy.ui.input

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.domain.model.ChangelogEntry
import com.nendo.argosy.domain.model.ReleaseOffer
import com.nendo.argosy.domain.model.RequiredAction
import com.nendo.argosy.ui.components.ChangelogButton

class ChangelogInputHandler(
    private val getEntry: () -> ChangelogEntry?,
    private val getFocus: () -> ChangelogButton,
    private val onFocusChange: (ChangelogButton) -> Unit,
    private val onDismiss: () -> Unit,
    private val onAction: (RequiredAction) -> Unit,
    private val onOffer: (ReleaseOffer) -> Unit
) : InputHandler {

    private fun hasRequiredAction(): Boolean =
        getEntry()?.requiredActions?.isNotEmpty() == true

    override fun onLeft(): InputResult = focus(ChangelogButton.CLOSE)

    override fun onRight(): InputResult = focus(ChangelogButton.OFFER)

    private fun focus(button: ChangelogButton): InputResult {
        if (getEntry()?.offer == null || getFocus() == button) return InputResult.handled(SoundType.BOUNDARY)
        onFocusChange(button)
        return InputResult.HANDLED
    }

    override fun onConfirm(): InputResult {
        val offer = getEntry()?.offer
        if (offer != null && getFocus() == ChangelogButton.OFFER) {
            onOffer(offer)
            return InputResult.HANDLED
        }
        return dismiss()
    }

    override fun onBack(): InputResult = dismiss()

    private fun dismiss(): InputResult {
        if (!hasRequiredAction()) onDismiss()
        return InputResult.HANDLED
    }

    override fun onContextMenu(): InputResult {
        val entry = getEntry() ?: return InputResult.UNHANDLED
        val firstAction = entry.requiredActions.firstOrNull() ?: return InputResult.UNHANDLED
        onAction(firstAction)
        return InputResult.HANDLED
    }
}
