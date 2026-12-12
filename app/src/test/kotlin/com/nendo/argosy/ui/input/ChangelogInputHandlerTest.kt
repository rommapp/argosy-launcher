package com.nendo.argosy.ui.input

import com.nendo.argosy.domain.model.ChangelogEntry
import com.nendo.argosy.domain.model.ReleaseOffer
import com.nendo.argosy.domain.model.RequiredAction
import com.nendo.argosy.ui.components.ChangelogButton
import org.junit.Assert.assertEquals
import org.junit.Test

class ChangelogInputHandlerTest {

    private var entry = ChangelogEntry(version = "3.6", highlights = emptyList(), offer = ReleaseOffer.SEE_CONTROLS)
    private var focus = ChangelogButton.OFFER
    private val calls = mutableListOf<String>()

    private val handler = ChangelogInputHandler(
        getEntry = { entry },
        getFocus = { focus },
        onFocusChange = { focus = it },
        onDismiss = { calls += "dismiss" },
        onAction = { calls += "action" },
        onOffer = { calls += "offer" }
    )

    @Test
    fun `confirm opens the offer while it is focused`() {
        handler.onConfirm()
        assertEquals(listOf("offer"), calls)
    }

    @Test
    fun `left moves to close, where confirm only closes`() {
        handler.onLeft()
        handler.onConfirm()
        assertEquals(listOf("dismiss"), calls)
    }

    @Test
    fun `right returns to the offer`() {
        handler.onLeft()
        handler.onRight()
        handler.onConfirm()
        assertEquals(listOf("offer"), calls)
    }

    @Test
    fun `back closes from either button`() {
        handler.onBack()
        assertEquals(listOf("dismiss"), calls)
    }

    @Test
    fun `a required action cannot be closed`() {
        entry = ChangelogEntry("3.6", emptyList(), requiredActions = listOf(RequiredAction.ResyncLibrary))
        handler.onConfirm()
        handler.onBack()
        assertEquals(emptyList<String>(), calls)
        handler.onContextMenu()
        assertEquals(listOf("action"), calls)
    }
}
