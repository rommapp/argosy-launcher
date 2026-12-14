package com.nendo.argosy.data.steam

import android.content.Context
import android.util.Log
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import `in`.dragonbra.javasteam.steam.handlers.steamapps.License
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test

class SteamLicenseSyncGateTest {

    private val connection = mockk<SteamConnectionManager>(relaxed = true)

    private val manager = SteamLibraryManager(
        context = mockk<Context>(relaxed = true),
        gameDao = mockk(relaxed = true),
        platformDao = mockk(relaxed = true),
        steamAccountDao = mockk(relaxed = true),
        steamLicenseDao = mockk(relaxed = true),
        cachedLicenseDao = mockk(relaxed = true),
        imageCacheManager = mockk(relaxed = true),
        steamRepository = mockk(relaxed = true),
        steamIgdbResolver = mockk(relaxed = true),
        preferencesRepository = mockk(relaxed = true),
        syncPreferencesRepository = mockk(relaxed = true),
        steamLibraryRepair = mockk(relaxed = true),
        gameArtDao = mockk(relaxed = true),
        steamConnection = { connection },
        steamAchievements = mockk(relaxed = true)
    )

    @Before
    fun setup() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
        every { Log.e(any(), any()) } returns 0
        every { Log.e(any(), any(), any()) } returns 0
    }

    @After
    fun tearDown() = unmockkAll()

    @Test
    fun `a sign-in nobody asked a sync of caches the licenses and starts no sync`() = runTest {
        manager.onLicenseList(emptyList())

        verify(exactly = 0) { connection.hold() }
    }

    @Test
    fun `a requested sign-in sync runs once and the next sign-in starts none`() = runTest {
        manager.syncOnNextSignIn()

        manager.onLicenseList(emptyList())
        verify(exactly = 1) { connection.hold() }

        manager.onLicenseList(emptyList())
        verify(exactly = 1) { connection.hold() }
    }

    @Test
    fun `a cached license list is not a settled sync run and a requested one is`() = runTest {
        manager.onLicenseList(emptyList())
        org.junit.Assert.assertEquals(0L, manager.settledSyncRuns.value)

        manager.syncOnNextSignIn()
        manager.onLicenseList(emptyList())
        org.junit.Assert.assertEquals(1L, manager.settledSyncRuns.value)
    }

    @Test
    fun `a forced sync from cached licenses starts no second sync when the sign-in license list arrives`() = runTest {
        val license = mockk<License>(relaxed = true)
        manager.onLicenseList(listOf(license))

        manager.forceSync()
        withContext(Dispatchers.Default) {
            withTimeout(10_000) { manager.settledSyncRuns.first { it >= 1 } }
        }
        verify(exactly = 1) { connection.hold() }

        manager.onLicenseList(listOf(license))
        verify(exactly = 1) { connection.hold() }
    }

    @Test
    fun `an abandoned sign-in leaves no sync behind for the next sign-in`() = runTest {
        manager.syncOnNextSignIn()
        manager.cancelSyncOnNextSignIn()

        manager.onLicenseList(emptyList())

        verify(exactly = 0) { connection.hold() }
    }
}
