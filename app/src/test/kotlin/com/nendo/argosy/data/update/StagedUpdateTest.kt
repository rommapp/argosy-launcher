package com.nendo.argosy.data.update

import android.content.pm.ApplicationInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StagedUpdateTest {

    @Test
    fun `only a persistent system app updates on restart`() {
        assertTrue(StagedUpdate.isPersistentSystemApp(ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_PERSISTENT))
        assertFalse(StagedUpdate.isPersistentSystemApp(ApplicationInfo.FLAG_SYSTEM))
        assertFalse(StagedUpdate.isPersistentSystemApp(ApplicationInfo.FLAG_PERSISTENT))
        assertFalse(StagedUpdate.isPersistentSystemApp(0))
    }

    @Test
    fun `the script abandons this package's staged update before staging the new one`() {
        val script = StagedUpdate.script("com.nendo.argosy", "/data/user/0/com.nendo.argosy/files/updates/a.apk")

        assertTrue(script.indexOf("pm install-abandon") < script.indexOf("pm install --staged"))
        assertTrue("grep -F 'appPackageName = com.nendo.argosy;'" in script)
        assertTrue(script.endsWith("pm install --staged -r '/data/user/0/com.nendo.argosy/files/updates/a.apk'"))
    }

    @Test
    fun `staging succeeds only when the last line reports success`() {
        assertTrue(StagedUpdate.succeeded(0, listOf("Success", "Success. Reboot device to apply staged session")))
        assertFalse(StagedUpdate.succeeded(1, listOf("Success", "Error [-119] has been staged already")))
        assertFalse(StagedUpdate.succeeded(0, listOf("Success", "Failure [INSTALL_FAILED_INVALID_APK]")))
        assertFalse(StagedUpdate.succeeded(null, listOf("Success. Reboot device to apply staged session")))
    }
}
