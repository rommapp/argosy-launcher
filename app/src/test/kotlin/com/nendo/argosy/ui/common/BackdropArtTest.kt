package com.nendo.argosy.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackdropArtTest {

    @Test
    fun `a background on disk wins over a cover on disk`() {
        assertEquals("/bg", backdropArtPath("/bg", "/cover"))
    }

    @Test
    fun `a cover on disk wins over a background still on the server`() {
        assertEquals("/cover", backdropArtPath("http://server/bg", "/cover"))
    }

    @Test
    fun `the background wins when neither is on disk`() {
        assertEquals("http://server/bg", backdropArtPath("http://server/bg", "http://server/cover"))
    }

    @Test
    fun `the one that exists is used`() {
        assertEquals("http://server/cover", backdropArtPath(null, "http://server/cover"))
        assertNull(backdropArtPath(null, null))
    }
}
