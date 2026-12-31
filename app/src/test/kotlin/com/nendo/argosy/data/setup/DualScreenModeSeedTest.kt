package com.nendo.argosy.data.setup

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.nendo.argosy.data.preferences.AppPreferencesRepository
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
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

private const val THOR = "AYN Thor"
private const val ODIN = "Odin2"

class DualScreenModeSeedTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val key = booleanPreferencesKey("dual_screen_enabled")

    private fun TestScope.dataStore(name: String = "settings"): DataStore<Preferences> {
        val file = tempFolder.newFile("${name.replace(' ', '_')}.preferences_pb")
        return PreferenceDataStoreFactory.create(scope = CoroutineScope(StandardTestDispatcher(testScheduler))) { file }
    }

    private suspend fun DataStore<Preferences>.stored(): Boolean? = data.first()[key]

    private suspend fun DataStore<Preferences>.turnedOn() = DisplayPreferencesRepository(this).setDualScreenEnabled(true)

    private suspend fun DataStore<Preferences>.seedWith(vararg builtIn: Boolean, model: String = THOR) {
        val catalog = mockk<ScreenCatalog>()
        every { catalog.litScreens() } returns builtIn.mapIndexed { index, isBuiltIn ->
            AttachedScreen("screen$index", index, index + 1, 1920, 1080, isBuiltIn)
        }
        DualScreenModeSeed(
            catalog,
            DisplayPreferencesRepository(this),
            AppPreferencesRepository(this),
            SyncPreferencesRepository(this)
        ).run(model)
    }

    @Test
    fun `devices sold with two lit screens start with dual-screen mode on`() = runTest {
        listOf(THOR, "Retroid Pocket Duo", "Pocket DS").forEach { model ->
            val store = dataStore(model)

            store.seedWith(true, true, model = model)

            assertEquals(model, true, store.stored())
        }
    }

    @Test
    fun `any other device starts on one screen, even when Android reports two built-in ones`() = runTest {
        val store = dataStore()

        store.seedWith(true, true, model = ODIN)

        assertEquals(false, store.stored())
    }

    @Test
    fun `an install stuck in setup on a screen that isn't there gets its one screen back`() = runTest {
        val store = dataStore()
        store.turnedOn()

        store.seedWith(true, true, model = ODIN)

        assertEquals(false, store.stored())
    }

    @Test
    fun `dual-screen mode turned on by the player survives setup running again`() = runTest {
        val withServer = dataStore("server").apply { SyncPreferencesRepository(this).confirmRommLibrary() }
        val withoutServer = dataStore("local").apply { SyncPreferencesRepository(this).confirmLocalLibrary() }
        val finished = dataStore("finished").apply { AppPreferencesRepository(this).finishSetupFlow() }

        listOf(withServer, withoutServer, finished).forEach { store ->
            store.turnedOn()
            store.seedWith(true, true, model = ODIN)
            assertEquals(true, store.stored())
        }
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
