package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AccountSignInChoicesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val activeAccount = longPreferencesKey("romm_user_id")
    private val homeLayout = stringPreferencesKey("home_layout_config")
    private val batteryNotices = booleanPreferencesKey("notify_battery")
    private val raUsername = stringPreferencesKey("ra_username")
    private val syncWatermark = stringPreferencesKey("last_romm_sync")

    private fun TestScope.store(name: String): DataStore<Preferences> {
        val file = File(tempFolder.root, "$name.preferences_pb")
        return PreferenceDataStoreFactory.create(scope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())) {
            file
        }
    }

    private fun TestScope.settings(): Pair<DataStore<Preferences>, AccountPreferenceStoreRegistry> {
        val global = store("settings")
        val registry = AccountPreferenceStoreRegistry(global) { store("account_$it") }
        return AccountScopedDataStore(global, registry) to registry
    }

    private suspend fun DataStore<Preferences>.signIn(userId: Long) = edit { it[activeAccount] = userId }

    private suspend fun DataStore<Preferences>.signOut() = edit { it.remove(activeAccount) }

    @Test
    fun `the first account keeps everything set up before it signed in`() = runTest {
        val (settings, _) = settings()
        settings.edit {
            it[homeLayout] = "columns"
            it[raUsername] = "player"
        }

        settings.signIn(1L)

        assertEquals("columns", settings.data.first()[homeLayout])
        assertEquals("player", settings.data.first()[raUsername])
    }

    @Test
    fun `an account signed in after another was removed keeps the look on screen`() = runTest {
        val (settings, registry) = settings()
        settings.edit { it[homeLayout] = "columns" }
        settings.signIn(3L)
        registry.clearFor(3L)
        settings.signOut()
        settings.edit { it[batteryNotices] = false }

        settings.signIn(1L)

        assertEquals("columns", settings.data.first()[homeLayout])
        assertEquals(false, settings.data.first()[batteryNotices])
    }

    @Test
    fun `it takes over no login or sync state`() = runTest {
        val (settings, registry) = settings()
        settings.edit {
            it[raUsername] = "someone else"
            it[syncWatermark] = "2026-12-01"
        }
        settings.signIn(3L)
        registry.clearFor(3L)
        settings.signOut()

        settings.signIn(1L)

        assertNull(settings.data.first()[raUsername])
        assertNull(settings.data.first()[syncWatermark])
    }

    @Test
    fun `an account that already has settings gets its own back`() = runTest {
        val (settings, _) = settings()
        settings.signIn(1L)
        settings.edit { it[homeLayout] = "carousel" }
        settings.signOut()
        settings.edit { it[homeLayout] = "columns" }

        settings.signIn(1L)

        assertEquals("carousel", settings.data.first()[homeLayout])
    }

    @Test
    fun `an account added beside another starts with its own defaults`() = runTest {
        val (settings, _) = settings()
        settings.edit { it[homeLayout] = "columns" }
        settings.signIn(1L)

        settings.signIn(2L)

        assertNull(settings.data.first()[homeLayout])
    }
}
