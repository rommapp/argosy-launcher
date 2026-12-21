package com.nendo.argosy.hardware.vpad

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyPadDriverTest {
    private val script = LegacyPadDriver.retireScript()

    @Test
    fun `only app_process running the old driver class is killed`() {
        assertTrue(script.contains("app_process*|*/app_process*) ;;"))
        assertTrue(script.contains("*\" ${LegacyPadDriver.DRIVER_CLASS} \"*) kill"))
        assertFalse(script.contains("kill -9"))
    }

    @Test
    fun `every input device left inhibited is cleared`() {
        assertTrue(script.contains("for f in /sys/class/input/input*/inhibited; do"))
        assertTrue(script.contains("= 1 ] && echo 0 > \"\$f\""))
    }

    @Test
    fun `the script runs on to the loop start`() {
        assertFalse(script.contains("exit"))
    }
}
