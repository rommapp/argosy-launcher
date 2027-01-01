package com.nendo.argosy.data.preferences

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.domain.model.RetroAccentFrom
import com.nendo.argosy.domain.model.RetroConfig
import com.nendo.argosy.ui.components.QuickSettingsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AccentColorPreferenceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val color = 0xFF9575CD.toInt()

    private fun TestScope.repository(): DisplayPreferencesRepository {
        val file = tempFolder.newFile("settings.preferences_pb")
        return DisplayPreferencesRepository(
            PreferenceDataStoreFactory.create(scope = CoroutineScope(StandardTestDispatcher(testScheduler))) { file }
        )
    }

    @Test
    fun `picking a color or the default takes the accent back from the cover`() = runTest {
        val repository = repository()
        val followsCover = RetroConfig(accentFrom = RetroAccentFrom.COVER, windowShade = 70)

        listOf(color, null).forEach { picked ->
            repository.setHomeLayout(HomeLayoutSettings(retro = followsCover))
            repository.setPrimaryColor(picked)

            val stored = repository.preferences.first()
            assertEquals(picked, stored.primaryColor)
            assertEquals(followsCover.copy(accentFrom = RetroAccentFrom.MINE), stored.homeLayout.retro)
        }
    }

    @Test
    fun `the quick menu marks the game's color while the accent follows it`() {
        val game = 0xFF4DB6AC.toInt()
        val own = QuickSettingsState(primaryColor = color)
        val follows = own.copy(accentFrom = RetroAccentFrom.CONSOLE)

        assertEquals(color, own.accentInUse(game))
        assertEquals(game, follows.accentInUse(game))
        assertEquals(color, follows.accentInUse(null))
        assertTrue(QuickSettingsState(accentFrom = RetroAccentFrom.COVER).hasAccent)
        assertFalse(QuickSettingsState().hasAccent)
    }
}
