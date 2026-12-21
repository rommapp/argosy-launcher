package com.nendo.argosy.hardware.vpad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VirtualPadSourcesTest {

    private fun status(state: String, pads: String) =
        """{"schema":1,"state":"$state","pid":1,"lastError":"","pads":[$pads],"unseated":[],"mapperClones":[]}"""

    private val horipad =
        """{"controllerId":"3853:220:fc00ea1f","descriptor":"fc00ea1f","name":"HORIPAD FPS for Nintendo Switch","builtIn":false,"player":1,"nodes":[]}"""
    private val odin =
        """{"controllerId":"8224:273:8e1073ea","descriptor":"8e1073ea","name":"Odin Controller","builtIn":true,"player":2,"nodes":[]}"""

    @Test
    fun `each seated pad is keyed by its player number`() {
        val sources = VirtualPadSources.parse(status("running", "$horipad,$odin"))
        assertEquals(VirtualPadSource(3853, 220, "HORIPAD FPS for Nintendo Switch", false), sources[1])
        assertEquals(VirtualPadSource(8224, 273, "Odin Controller", true), sources[2])
    }

    @Test
    fun `a pad that has not pressed yet holds no player`() {
        val unseated = horipad.replace("\"player\":1", "\"player\":0")
        assertTrue(VirtualPadSources.parse(status("running", unseated)).isEmpty())
    }

    @Test
    fun `a daemon that is not running names no pads`() {
        assertTrue(VirtualPadSources.parse(status("suspended", horipad)).isEmpty())
        assertTrue(VirtualPadSources.parse("not json").isEmpty())
    }
}
