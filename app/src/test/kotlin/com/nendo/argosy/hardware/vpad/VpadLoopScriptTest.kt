package com.nendo.argosy.hardware.vpad

import org.junit.Assert.assertTrue
import org.junit.Test

class VpadLoopScriptTest {
    private val script = VpadLoopScript.render(
        vpadDir = "/data/user/0/com.nendo.argosy.debug/files/vpad",
        packageName = "com.nendo.argosy.debug",
        uid = 10234,
        dataDir = "/data/user/0/com.nendo.argosy.debug",
        mutedFile = "/data/user/0/com.nendo.argosy.debug/files/pad_driver_muted"
    )

    @Test
    fun `the daemon runs under the app_process launch env names`() {
        assertTrue(script.contains("\"\${APP_PROCESS:-app_process}\" -Djava.class.path=\"\$APK\""))
    }

    @Test
    fun `the muted list is emptied after every daemon exit`() {
        assertTrue(script.contains("MUTED='/data/user/0/com.nendo.argosy.debug/files/pad_driver_muted'"))
        val waited = script.indexOf("rc=\$?")
        val cleared = script.indexOf("[ -f \"\$MUTED\" ] && : > \"\$MUTED\"")
        assertTrue(waited in 0 until cleared)
    }
}
