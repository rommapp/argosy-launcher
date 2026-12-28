package com.nendo.argosy.debugtools

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TestServerTest {

    @Test
    fun `only a marked build with another address counts as a test server`() {
        assertTrue(TestServer.isTest(isMarked = true, "https://staging.example.org/"))
        assertFalse(TestServer.isTest(isMarked = false, "https://staging.example.org/"))
    }

    @Test
    fun `the live address is never a test server, however it is written`() {
        val live = listOf(
            "https://api.argosy.dev/", "https://API.argosy.dev", "https://api.argosy.dev:443/", "https://api.argosy.dev./",
            "https://user@api.argosy.dev/", "", "api.argosy.dev", "not an address"
        )
        live.forEach { assertFalse(it, TestServer.isTest(isMarked = true, it)) }
    }
}
