package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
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

class DrawerHiddenPagesStorageTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun TestScope.store(): DataStore<Preferences> {
        val file = tempFolder.newFile("settings.preferences_pb")
        return PreferenceDataStoreFactory.create(scope = CoroutineScope(StandardTestDispatcher(testScheduler))) { file }
    }

    private suspend fun hiddenPages(store: DataStore<Preferences>) =
        ControlsPreferencesRepository(store).preferences.first().drawerHiddenPages

    @Test
    fun `nothing is hidden by default`() = runTest {
        assertEquals(emptySet<String>(), hiddenPages(store()))
    }

    @Test
    fun `hidden pages read back as the stored tokens`() = runTest {
        val backing = store()

        ControlsPreferencesRepository(backing).setDrawerHiddenPages(setOf("music", "quaypass"))

        assertEquals(setOf("music", "quaypass"), hiddenPages(backing))
    }

    @Test
    fun `showing every page again removes the stored key`() = runTest {
        val backing = store()
        val repository = ControlsPreferencesRepository(backing)

        repository.setDrawerHiddenPages(setOf("music"))
        repository.setDrawerHiddenPages(emptySet())

        assertEquals(emptySet<String>(), hiddenPages(backing))
        assertNull(backing.data.first()[stringPreferencesKey("drawer_hidden_pages")])
    }
}
