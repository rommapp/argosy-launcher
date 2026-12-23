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

class HomeBackgroundTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val modeKey = stringPreferencesKey("home_background_mode")
    private val gameArtKey = booleanPreferencesKey("use_game_background")
    private val backdropKey = booleanPreferencesKey("backdrop_enabled")
    private var stores = 0

    private suspend fun TestScope.store(
        mode: String? = null,
        usesGameArt: Boolean? = null,
        backdropEnabled: Boolean? = null
    ): DataStore<Preferences> {
        val file = tempFolder.newFile("settings${stores++}.preferences_pb")
        return PreferenceDataStoreFactory.create(
            scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        ) { file }.apply {
            edit { prefs ->
                prefs[booleanPreferencesKey("dual_screen_enabled")] = false
                mode?.let { prefs[modeKey] = it }
                usesGameArt?.let { prefs[gameArtKey] = it }
                backdropEnabled?.let { prefs[backdropKey] = it }
            }
        }
    }

    private suspend fun DataStore<Preferences>.background(): HomeBackground =
        DisplayPreferencesRepository(this).preferences.first().homeBackground

    private suspend fun DataStore<Preferences>.stored(): Pair<String?, Boolean?> =
        data.first().let { it[modeKey] to it[gameArtKey] }

    private fun choiceOlderVersionsDrew(mode: String?, usesGameArt: Boolean?, backdropEnabled: Boolean): HomeBackground {
        val showedArt = !backdropEnabled || mode != "PATTERN"
        return when {
            !showedArt -> HomeBackground.BACKDROP
            usesGameArt != false -> HomeBackground.GAME_ART
            else -> HomeBackground.CUSTOM_IMAGE
        }
    }

    @Test
    fun `every combination an older version stored keeps the Home it drew`() {
        listOf(null, "GAME_ART", "PATTERN", "GONE").forEach { mode ->
            listOf(null, true, false).forEach { usesGameArt ->
                listOf(true, false).forEach { backdropEnabled ->
                    assertEquals(
                        "$mode, $usesGameArt, backdrop $backdropEnabled",
                        choiceOlderVersionsDrew(mode, usesGameArt, backdropEnabled),
                        HomeBackground.fromStored(mode, usesGameArt, backdropEnabled)
                    )
                }
            }
        }
    }

    @Test
    fun `a picked backdrop is the backdrop whether Theme's is on or off`() {
        listOf(null, true, false).forEach { usesGameArt ->
            listOf(true, false).forEach { backdropEnabled ->
                assertEquals(
                    HomeBackground.BACKDROP,
                    HomeBackground.fromStored("BACKDROP", usesGameArt, backdropEnabled)
                )
            }
        }
    }

    @Test
    fun `nothing stored is game art`() = runTest {
        assertEquals(HomeBackground.GAME_ART, store().background())
    }

    @Test
    fun `every choice reads back as itself, with Theme's backdrop on and off`() = runTest {
        listOf(true, false).forEach { backdropEnabled ->
            HomeBackground.entries.forEach { choice ->
                val store = store(mode = "PATTERN", usesGameArt = true, backdropEnabled = backdropEnabled)
                DisplayPreferencesRepository(store).setHomeBackground(choice)
                assertEquals(choice, store.background())
            }
        }
    }

    @Test
    fun `the choices are written under the two older keys`() = runTest {
        val store = store()
        val repository = DisplayPreferencesRepository(store)

        repository.setHomeBackground(HomeBackground.CUSTOM_IMAGE)
        assertEquals("GAME_ART" to false, store.stored())
        repository.setHomeBackground(HomeBackground.BACKDROP)
        assertEquals("BACKDROP" to false, store.stored())
        repository.setHomeBackground(HomeBackground.GAME_ART)
        assertEquals("GAME_ART" to true, store.stored())
    }

    @Test
    fun `an old pattern under a switched off backdrop keeps its art when the backdrop comes back on`() = runTest {
        mapOf(true to HomeBackground.GAME_ART, false to HomeBackground.CUSTOM_IMAGE).forEach { (usesGameArt, art) ->
            val store = store(mode = "PATTERN", usesGameArt = usesGameArt, backdropEnabled = false)
            assertEquals(art, store.background())

            DisplayPreferencesRepository(store).setBackdropEnabled(true)

            assertEquals(art, store.background())
            assertEquals("GAME_ART" to usesGameArt, store.stored())
        }
    }

    @Test
    fun `an old pattern under a switched on backdrop stays the backdrop when that is switched off`() = runTest {
        listOf(true, null).forEach { backdropEnabled ->
            val store = store(mode = "PATTERN", usesGameArt = true, backdropEnabled = backdropEnabled)
            assertEquals(HomeBackground.BACKDROP, store.background())

            DisplayPreferencesRepository(store).setBackdropEnabled(false)

            assertEquals(HomeBackground.BACKDROP, store.background())
        }
    }

    @Test
    fun `switching the backdrop writes no background choice for someone who never made one`() = runTest {
        val store = store()
        DisplayPreferencesRepository(store).setBackdropEnabled(false)
        assertEquals(null to null, store.stored())
    }
}
