package com.nendo.argosy.data.preferences

import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountScopedPreferenceKeysTest {

    private fun perServerKeyNames(): List<String> {
        val path = "src/main/kotlin/com/nendo/argosy/data/preferences/SyncPreferencesRepository.kt"
        val source = listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        return Regex("perServer(?:Flag)?\\((?:string|boolean)PreferencesKey\\(\"([a-z_]+)\"\\)\\)")
            .findAll(source)
            .map { it.groupValues[1] }
            .toList()
    }

    @Test
    fun `every key kept apart for a test social server is per account and stays out of backups`() {
        val names = perServerKeyNames()

        assertTrue("social_session_token" in names && "quaypass_greeting" in names)
        names.map(AccountScopedPreferenceKeys::socialTestServerName).forEach { name ->
            assertTrue(name, AccountScopedPreferenceKeys.isPerAccount(stringPreferencesKey(name)))
            assertFalse(name, name in SettingsBackupKeys.BY_NAME)
        }
    }

    @Test
    fun `the names stored on a test social server do not change`() {
        assertEquals("social_test_session_token", AccountScopedPreferenceKeys.socialTestServerName("social_session_token"))
        assertEquals("test_quaypass_greeting", AccountScopedPreferenceKeys.socialTestServerName("quaypass_greeting"))
    }

    @Test
    fun `both library sync times are kept per account`() {
        assertTrue(AccountScopedPreferenceKeys.isPerAccount(stringPreferencesKey("last_romm_sync")))
        assertTrue(AccountScopedPreferenceKeys.isPerAccount(stringPreferencesKey("romm_changes_watermark")))
    }
}
