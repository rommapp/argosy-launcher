package com.nendo.argosy.data.preferences

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DisplayPreferencesScreenRoomTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private suspend fun TestScope.repository(): DisplayPreferencesRepository {
        val file = tempFolder.newFile("settings.preferences_pb")
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }.apply {
            edit { it[booleanPreferencesKey("dual_screen_enabled")] = false }
        }
        return DisplayPreferencesRepository(dataStore)
    }

    private suspend fun DisplayPreferencesRepository.layout() = preferences.first().homeLayout

    private val small = ScreenRoom(largestUiScale = UiScaleStep.LARGE)

    @Test
    fun `a stored layout gives way while the screen is small and comes back after`() = runTest {
        val repository = repository()
        repository.setHomeLayout(HomeLayoutSettings(selected = HomeLayoutKind.COLUMNS))

        repository.reportScreenRoom("screen", small)
        assertEquals(HomeLayoutKind.AUTO_GRID, repository.layout().selected)

        repository.setHomeLayout(repository.layout().copy(boxArt3d = true))
        repository.reportScreenRoom("screen", ScreenRoom())
        assertEquals(HomeLayoutKind.COLUMNS, repository.layout().selected)
    }

    @Test
    fun `a stored scale step past the screen's largest is kept`() = runTest {
        val repository = repository()
        repository.setUiScaleStep(UiScaleStep.EXTRA_LARGE)

        repository.reportScreenRoom("screen", small)
        val shown = repository.preferences.first()

        assertEquals(UiScaleStep.EXTRA_LARGE, shown.uiScaleStep)
        assertEquals(UiScaleStep.LARGE, shown.largestUiScale)
    }

    @Test
    fun `when Home leaves the big screen, the small one still drawing it counts again`() = runTest {
        val repository = repository()
        repository.reportScreenRoom("small", small)
        repository.reportScreenRoom("big", ScreenRoom())
        assertEquals(ScreenRoom(), repository.room.value)

        repository.withdrawScreenRoom("big")
        assertEquals(small, repository.room.value)

        repository.withdrawScreenRoom("small")
        assertEquals(small, repository.room.value)
    }

    @Test
    fun `a screen that stops drawing Home after the move changes nothing`() = runTest {
        val repository = repository()
        repository.reportScreenRoom("small", small)
        repository.reportScreenRoom("big", ScreenRoom())

        repository.withdrawScreenRoom("small")

        assertEquals(ScreenRoom(), repository.room.value)
    }
}
