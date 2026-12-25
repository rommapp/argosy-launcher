package com.nendo.argosy.data.netplay

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetplayRoomRevisionsTest {

    private val revisions = NetplayRoomRevisions()

    @Test
    fun `a late message with a lower revision is dropped, a repeat is not`() {
        assertTrue(revisions.accepts("room", 5))
        assertTrue(revisions.accepts("room", 5))
        assertFalse(revisions.accepts("room", 4))
        assertTrue(revisions.accepts("room", 9))
    }

    @Test
    fun `a state that arrives after the end doesn't bring the room back`() {
        assertTrue(revisions.accepts("room", 9))
        assertTrue(revisions.accepts("room", 10, isEnd = true))
        assertFalse(revisions.accepts("room", 9))
        assertFalse(revisions.accepts("room", 10))
        assertFalse(revisions.accepts("room", 10, isEnd = true))
    }

    @Test
    fun `joining again after an end counts, and rooms don't affect each other`() {
        revisions.accepts("room", 10, isEnd = true)

        assertTrue(revisions.accepts("room", 11))
        assertTrue(revisions.accepts("other", 1))
    }
}
