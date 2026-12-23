package com.nendo.argosy.data.setup

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.util.AttachedScreen
import com.nendo.argosy.util.ScreenCatalog
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DualScreenModeSeedTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val key = booleanPreferencesKey("dual_screen_enabled")

    private fun TestScope.dataStore(): DataStore<Preferences> {
        val file = tempFolder.newFile("settings.preferences_pb")
        return PreferenceDataStoreFactory.create(scope = CoroutineScope(StandardTestDispatcher(testScheduler))) { file }
    }

    private suspend fun DataStore<Preferences>.stored(): Boolean? = data.first()[key]

    private suspend fun DataStore<Preferences>.seedWith(vararg builtIn: Boolean) {
        val catalog = mockk<ScreenCatalog>()
        every { catalog.litScreens() } returns builtIn.mapIndexed { index, isBuiltIn ->
            AttachedScreen("screen$index", index, index + 1, 1920, 1080, isBuiltIn)
        }
        DualScreenModeSeed(catalog, DisplayPreferencesRepository(this)).run()
    }

    @Test
    fun `two lit built-in screens turn dual-screen mode on`() = runTest {
        val store = dataStore()

        store.seedWith(true, true)

        assertEquals(true, store.stored())
    }

    @Test
    fun `one built-in screen leaves it unset, with or without a monitor`() = runTest {
        val store = dataStore()

        store.seedWith(true)
        store.seedWith(true, false)

        assertNull(store.stored())
    }

    @Test
    fun `a switch the player turned off stays off`() = runTest {
        val store = dataStore()
        DisplayPreferencesRepository(store).setDualScreenEnabled(false)

        store.seedWith(true, true)

        assertEquals(false, store.stored())
    }
}
