package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nendo.argosy.core.input.ControllerProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ControllerProfileStorageTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val padId = "11720:12290:pad"

    private fun TestScope.store(): DataStore<Preferences> {
        val file = tempFolder.newFile("settings.preferences_pb")
        return PreferenceDataStoreFactory.create(scope = CoroutineScope(StandardTestDispatcher(testScheduler))) { file }
    }

    private suspend fun profiles(store: DataStore<Preferences>) =
        ControlsPreferencesRepository(store).preferences.first().controllerProfiles

    @Test
    fun `the default icon style reads back`() = runTest {
        val backing = store()
        assertEquals(ControllerProfile.ICONS_POSITION, profiles(backing).defaults.buttonIcons)

        ControlsPreferencesRepository(backing)
            .editControllerProfile(null) { it.copy(buttonIcons = ControllerProfile.ICONS_SHAPES) }

        assertEquals(ControllerProfile.ICONS_SHAPES, profiles(backing).defaults.buttonIcons)
    }

    @Test
    fun `a pad keeps its icon style and leaves the default alone`() = runTest {
        val backing = store()

        ControlsPreferencesRepository(backing)
            .editControllerProfile(padId) { it.copy(buttonIcons = ControllerProfile.ICONS_LETTERS) }

        assertEquals(ControllerProfile.ICONS_LETTERS, profiles(backing).forController(padId).buttonIcons)
        assertEquals(ControllerProfile.ICONS_POSITION, profiles(backing).defaults.buttonIcons)
    }

    @Test
    fun `a pad saved without an icon style keeps its swaps and draws positions`() = runTest {
        val backing = store()
        backing.edit {
            it[stringPreferencesKey("controller_profiles")] = """{"$padId":{"layout":"xbox","swap_ab":true}}"""
        }

        assertEquals(
            ControllerProfile(controllerLayout = "xbox", swapAB = true),
            profiles(backing).forController(padId)
        )
    }
}
