package com.nendo.argosy.libretro

import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.social.ArgosSocialService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LibretroNetplayCoordinatorStartTest {

    @Test
    fun `start returns while preferences have not been read yet`() {
        val preferences = mockk<UserPreferencesRepository>(relaxed = true)
        every { preferences.latest } returns UserPreferences(sync = SyncPreferences(socialUsername = "host"))
        every { preferences.userPreferences } returns flow { awaitCancellation() }
        val syncPreferences = mockk<SyncPreferencesRepository>(relaxed = true)
        every { syncPreferences.preferences } returns flow { awaitCancellation() }
        val social = mockk<ArgosSocialService>(relaxed = true)
        every { social.connectionState } returns MutableStateFlow(ArgosSocialService.ConnectionState.Disconnected)
        every { social.incomingMessages } returns MutableSharedFlow()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val coordinator = LibretroNetplayCoordinator(
            activity = mockk(relaxed = true),
            gameDao = mockk(relaxed = true),
            coreHashCache = mockk(relaxed = true),
            socialRepository = mockk(relaxed = true),
            argosSocialService = social,
            preferencesRepository = preferences,
            syncPreferencesRepository = syncPreferences,
            scope = scope,
            showNotice = {},
            onFastForwardRelease = {},
            getRetroView = { mockk(relaxed = true) },
            getResolvedCoreId = { null },
            getCorePath = { "" },
            getRomPath = { "" },
            getGameId = { 1L },
            getGameName = { "Game" },
            getRaSessionManager = { null }
        )

        val starter = Thread { coordinator.start() }
        starter.start()
        starter.join(5_000)

        try {
            assertFalse("start() blocked on a preferences read", starter.isAlive)
            assertEquals("host", coordinator.hudHostUsername)
        } finally {
            if (starter.isAlive) starter.interrupt()
            scope.cancel()
        }
    }
}
