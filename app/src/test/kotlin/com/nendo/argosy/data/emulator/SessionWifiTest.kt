package com.nendo.argosy.data.emulator

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionWifiTest {

    @Test
    fun `only the Odin 3 and the Portal go without the Wi-Fi lock`() {
        assertFalse(SessionWifi.isLockSafeOn("CQ8725S"))
        listOf("QCS8550", "SM8250", "SM8750", null).forEach { processor ->
            assertTrue("$processor", SessionWifi.isLockSafeOn(processor))
        }
    }
}
