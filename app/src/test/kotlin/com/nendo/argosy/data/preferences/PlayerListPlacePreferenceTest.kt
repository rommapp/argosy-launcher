package com.nendo.argosy.data.preferences

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nendo.argosy.data.model.OverlayGroup
import com.nendo.argosy.ui.common.OverlayPlace
import com.nendo.argosy.ui.common.atPlace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PlayerListPlacePreferenceTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val store by lazy { PreferenceDataStoreFactory.create(scope = scope) { File(temp.root, "overlay.preferences_pb") } }
    private val preferences by lazy { GameOverlayPreferencesRepository(store) }

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `settings from before the player list had a place put it at the top left`() = runBlocking {
        store.edit { it[stringPreferencesKey("builtin_hud_corner")] = NoticeCorner.BOTTOM_END.token }
        val layout = preferences.layout.first()
        assertEquals(OverlayPlace.TOP_LEFT, OverlayPlace.of(layout.players))
        assertEquals(OverlayPlace.BOTTOM_RIGHT, OverlayPlace.of(layout.stats))
    }

    @Test
    fun `every place is kept, and the other groups stay where they are`() = runBlocking {
        val before = preferences.layout.first()
        for (place in OverlayPlace.entries) {
            preferences.update { it.withPlacement(OverlayGroup.PLAYERS, it.players.atPlace(place)) }
            assertEquals(before.copy(players = before.players.atPlace(place)), preferences.layout.first())
        }
    }
}
