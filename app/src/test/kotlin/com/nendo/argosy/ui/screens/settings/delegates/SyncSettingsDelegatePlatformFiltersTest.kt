package com.nendo.argosy.ui.screens.settings.delegates

import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.repository.PlatformRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SyncSettingsDelegatePlatformFiltersTest {

    private val preferences: SyncPreferencesRepository = mockk(relaxed = true) {
        every { this@mockk.preferences } returns MutableStateFlow(SyncPreferences())
    }
    private val platforms: PlatformRepository = mockk(relaxed = true) {
        every { observeAllPlatforms() } returns MutableStateFlow(
            (1L..4L).map { id ->
                PlatformEntity(id = id, slug = "p$id", name = "Platform $id", shortName = "P$id", romExtensions = "")
            }
        )
    }
    private val refresh = CompletableDeferred<Result<Int>>()
    private val romm: RomMRepository = mockk(relaxed = true) {
        coEvery { syncPlatformsOnly() } coAnswers { refresh.await() }
    }

    private fun delegate() = SyncSettingsDelegate(
        application = mockk(relaxed = true),
        syncPreferences = preferences,
        builtinEmulatorPreferences = mockk(relaxed = true),
        saveSyncRepository = mockk(relaxed = true),
        saveCacheRepository = mockk(relaxed = true),
        stateCacheManager = mockk(relaxed = true),
        syncCoordinator = mockk(relaxed = true),
        platformRepository = platforms,
        rommRepository = romm,
        imageCacheManager = mockk(relaxed = true),
        notificationManager = mockk(relaxed = true),
        attributionRepository = mockk(relaxed = true),
        retroAchievementsRepository = mockk(relaxed = true),
        saveSyncGate = mockk(relaxed = true)
    )

    @Test
    fun `stored platforms are listed while the server refresh runs`() = runTest {
        val delegate = delegate()
        delegate.observePlatforms(this)
        runCurrent()

        delegate.showPlatformFiltersModal(this)
        runCurrent()

        assertFalse(delegate.state.value.isLoadingPlatforms)
        assertEquals(4, delegate.state.value.platformFiltersList.size)
        refresh.complete(Result.success(4))
        runCurrent()
        coroutineContext.cancelChildren()
    }

    @Test
    fun `the refresh finishing keeps the row the user moved to`() = runTest {
        val delegate = delegate()
        delegate.observePlatforms(this)
        runCurrent()
        delegate.showPlatformFiltersModal(this)
        runCurrent()
        assertEquals(0, delegate.state.value.platformFiltersModalFocusIndex)

        delegate.updateState(delegate.state.value.copy(platformFiltersModalFocusIndex = 2))
        refresh.complete(Result.success(4))
        runCurrent()

        assertEquals(2, delegate.state.value.platformFiltersModalFocusIndex)
        coroutineContext.cancelChildren()
    }
}
