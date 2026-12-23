package com.nendo.argosy.data.remote

import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApiRequestSignerTest {

    @Test
    fun `the signature matches the one the server computes`() {
        val signed = signRequest(
            secret = "secret",
            deviceToken = "dev",
            query = "Zelda & Link",
            fpHash = "42",
            timestamp = 1_700_000_000
        )

        assertEquals("85bf48247b5bd8da5ffd32ad1624612a2dd938f31c2da6606fb52a627c0c3bf9", signed.signature)
        assertEquals("dev", signed.deviceToken)
        assertEquals("42", signed.fpHash)
        assertEquals(1_700_000_000, signed.timestamp)
    }

    @Test
    fun `a build without a secret signs nothing`() {
        assertNull(ApiRequestSigner(mockk()).sign("", "dev", "Zelda"))
    }
}
