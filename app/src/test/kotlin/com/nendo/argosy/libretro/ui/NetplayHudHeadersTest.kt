package com.nendo.argosy.libretro.ui

import com.nendo.argosy.data.netplay.MAX_ROOM_SEATS
import org.junit.Assert.assertEquals
import org.junit.Test

class NetplayHudHeadersTest {

    @Test
    fun `every seat of a room has its own heading`() {
        assertEquals(MAX_ROOM_SEATS, PLAYER_HEADERS.toSet().size)
    }
}
