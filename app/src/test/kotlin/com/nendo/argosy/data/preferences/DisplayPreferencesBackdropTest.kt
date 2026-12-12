package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DisplayPreferencesBackdropTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val enabledKey = booleanPreferencesKey("backdrop_enabled")
    private val presetKey = stringPreferencesKey("backdrop_preset")

    private suspend fun TestScope.store(): DataStore<Preferences> {
        val file = tempFolder.newFile("settings.preferences_pb")
        return PreferenceDataStoreFactory.create(scope = CoroutineScope(StandardTestDispatcher(testScheduler))) { file }
            .apply { edit { it[booleanPreferencesKey("dual_screen_enabled")] = false } }
    }

    private suspend fun DataStore<Preferences>.backdrop(): Pair<Boolean, BackdropPreset> =
        DisplayPreferencesRepository(this).preferences.first().let { it.backdropEnabled to it.backdropPreset }

    @Test
    fun `a backdrop nobody has touched is Cover Glow, switched on`() = runTest {
        assertEquals(true to BackdropPreset.COVER_GLOW, store().backdrop())
    }

    @Test
    fun `a backdrop switched on before a preset was ever stored stays Dots`() = runTest {
        val store = store().apply { edit { it[enabledKey] = true } }
        assertEquals(true to BackdropPreset.DOTS, store.backdrop())
    }

    @Test
    fun `a backdrop switched off stays off`() = runTest {
        val store = store().apply { edit { it[enabledKey] = false } }
        assertEquals(false, store.backdrop().first)
    }

    @Test
    fun `a preset stored while the backdrop was never switched on stays off`() = runTest {
        val store = store().apply { edit { it[presetKey] = "HEX" } }
        assertEquals(false to BackdropPreset.HEX, store.backdrop())
    }

    @Test
    fun `switching the default off and on again returns Cover Glow`() = runTest {
        val store = store()
        val repository = DisplayPreferencesRepository(store)
        repository.setBackdropEnabled(false)
        assertEquals(false to BackdropPreset.COVER_GLOW, store.backdrop())
        repository.setBackdropEnabled(true)
        assertEquals(true to BackdropPreset.COVER_GLOW, store.backdrop())
    }

    @Test
    fun `picking a pattern over the default keeps the backdrop on`() = runTest {
        val store = store()
        DisplayPreferencesRepository(store)
            .setBackdropPreset(BackdropPreset.HEX, BackdropEdgeStyle.NONE, BackdropVertexIcon.NONE)
        assertEquals(true to BackdropPreset.HEX, store.backdrop())
    }
}
