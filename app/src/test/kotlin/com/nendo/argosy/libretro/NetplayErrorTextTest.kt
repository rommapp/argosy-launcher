package com.nendo.argosy.libretro

import com.nendo.argosy.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class NetplayErrorTextTest {

    @Test
    fun `every reason a host turns someone away has its own text`() {
        assertEquals(R.string.ingame_netplay_error_declined, netplayErrorText("host_declined"))
        assertEquals(R.string.ingame_netplay_error_not_invited, netplayErrorText("not_invited"))
        assertEquals(R.string.ingame_netplay_error_full, netplayErrorText("session_busy"))
    }

    @Test
    fun `a failed handshake from the server is not reported as unknown`() {
        assertNotEquals(R.string.ingame_netplay_error_unknown, netplayErrorText("handshake_failed"))
    }

    @Test
    fun `a reason nobody wrote a text for never shows its code`() {
        assertEquals(R.string.ingame_netplay_error_unknown, netplayErrorText("something_new"))
    }
}
