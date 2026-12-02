package com.nendo.argosy.ui.home.grid

import com.nendo.argosy.ui.components.EditorLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeEditorRequestTest {

    private val request = HomeEditorRequest()

    @Test
    fun `nothing is pending until a level is requested`() {
        assertNull(request.pending.value)
        assertNull(request.consume())
    }

    @Test
    fun `a request waits until it is consumed`() {
        request.request(EditorLevel.ALL)

        assertEquals(EditorLevel.ALL, request.pending.value)
        assertEquals(EditorLevel.ALL, request.consume())
    }

    @Test
    fun `a request is handed out exactly once`() {
        request.request(EditorLevel.TILE)

        request.consume()

        assertNull(request.consume())
        assertNull(request.pending.value)
    }

    @Test
    fun `a later request replaces one not yet consumed`() {
        request.request(EditorLevel.ALL)
        request.request(EditorLevel.TILE)

        assertEquals(EditorLevel.TILE, request.consume())
        assertNull(request.consume())
    }
}
