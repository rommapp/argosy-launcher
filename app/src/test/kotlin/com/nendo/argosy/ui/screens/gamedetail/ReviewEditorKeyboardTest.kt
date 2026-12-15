package com.nendo.argosy.ui.screens.gamedetail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewEditorKeyboardTest {

    private val draft = ReviewEditorState.forGame(
        igdbId = 1,
        gameTitle = "Game",
        platformName = "Platform",
        coverPath = null,
        existing = null
    )

    @Test
    fun `confirm on the review text asks for the keyboard`() {
        val onBody = draft.focusedOn(ReviewEditorSection.BODY)

        assertEquals(ReviewEditorAction.OPEN_KEYBOARD, onBody.confirmAction())
    }

    @Test
    fun `requesting the keyboard opens it on the review text`() {
        val opened = draft.requestingKeyboard()

        assertTrue(opened.keyboardOpen)
        assertEquals(ReviewEditorSection.BODY, opened.section)
    }

    @Test
    fun `the keyboard stays closed while a confirmation is up`() {
        val prompting = draft.withBody("text").promptingDiscard()

        assertFalse(prompting.requestingKeyboard().keyboardOpen)
    }

    @Test
    fun `closing the keyboard keeps the text and the section`() {
        val closed = draft.requestingKeyboard().withBody("good game").closingKeyboard()

        assertFalse(closed.keyboardOpen)
        assertEquals("good game", closed.body)
        assertEquals(ReviewEditorSection.BODY, closed.section)
    }

    @Test
    fun `sending the review closes the keyboard`() {
        val sending = draft.requestingKeyboard().withBody("good game").submitting()

        assertFalse(sending.keyboardOpen)
        assertTrue(sending.isSubmitting)
    }

    @Test
    fun `text over the limit still blocks sending`() {
        val over = draft.requestingKeyboard().withBody("a".repeat(REVIEW_BODY_MAX_RUNES + 1))

        assertFalse(over.canSubmit)
        assertTrue(over.keyboardOpen)
    }
}
