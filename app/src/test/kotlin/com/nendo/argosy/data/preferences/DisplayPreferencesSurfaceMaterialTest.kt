package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DisplayPreferencesSurfaceMaterialTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private suspend fun TestScope.store(): DataStore<Preferences> {
        val file = tempFolder.newFile("settings.preferences_pb")
        return PreferenceDataStoreFactory.create(scope = CoroutineScope(StandardTestDispatcher(testScheduler))) { file }
            .apply { edit { it[booleanPreferencesKey("dual_screen_enabled")] = false } }
    }

    @Test
    fun `a fresh install reads Auto at the token strength`() = runTest {
        val prefs = DisplayPreferencesRepository(store()).preferences.first()
        assertEquals(SurfaceMaterial.AUTO, prefs.surfaceMaterial)
        assertEquals(ComponentDefaults.SurfaceMaterial.strengthDefault, prefs.surfaceMaterialStrength)
    }

    @Test
    fun `every material round-trips through its stored token`() = runTest {
        val backing = store()
        SurfaceMaterial.entries.forEach { material ->
            DisplayPreferencesRepository(backing).setSurfaceMaterial(material)
            assertEquals(material, DisplayPreferencesRepository(backing).preferences.first().surfaceMaterial)
        }
        assertEquals("GLASS", backing.data.first()[stringPreferencesKey("surface_material")])
    }

    @Test
    fun `an unknown stored token reads as Auto`() = runTest {
        val backing = store()
        backing.edit { it[stringPreferencesKey("surface_material")] = "FROSTED" }
        assertEquals(SurfaceMaterial.AUTO, DisplayPreferencesRepository(backing).preferences.first().surfaceMaterial)
    }

    @Test
    fun `strength persists and clamps to the token range`() = runTest {
        val backing = store()
        DisplayPreferencesRepository(backing).setSurfaceMaterialStrength(70)
        assertEquals(70, DisplayPreferencesRepository(backing).preferences.first().surfaceMaterialStrength)

        DisplayPreferencesRepository(backing).setSurfaceMaterialStrength(500)
        assertEquals(
            ComponentDefaults.SurfaceMaterial.strengthMax,
            DisplayPreferencesRepository(backing).preferences.first().surfaceMaterialStrength
        )

        DisplayPreferencesRepository(backing).setSurfaceMaterialStrength(0)
        assertEquals(
            ComponentDefaults.SurfaceMaterial.strengthMin,
            DisplayPreferencesRepository(backing).preferences.first().surfaceMaterialStrength
        )
    }
}
