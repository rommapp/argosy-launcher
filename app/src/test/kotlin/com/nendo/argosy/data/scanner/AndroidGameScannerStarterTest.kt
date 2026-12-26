package com.nendo.argosy.data.scanner

import com.nendo.argosy.data.local.dao.AppCategoryDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.AppCategoryEntity
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.AppsRepository
import com.nendo.argosy.data.repository.InstalledApp
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class AndroidGameScannerStarterTest {

    private val added = mutableListOf<GameEntity>()
    private val categories = mockk<AppCategoryDao> { coEvery { getByPackageName(any()) } returns null }
    private val games = mockk<GameDao>(relaxed = true) {
        coEvery { getByPlatform(any(), any()) } returns emptyList()
        coEvery { getByPackageName(any()) } returns null
        coEvery { insert(capture(added)) } returns 1L
    }

    private fun scan(vararg packages: String): List<String?> {
        val apps = packages.map { InstalledApp(it, label = it, isSystemApp = false, declaresGameCategory = true) }
        runBlocking {
            AndroidGameScanner(
                appsRepository = mockk<AppsRepository>(relaxed = true) {
                    coEvery { getInstalledApps(includeSystemApps = false) } returns apps
                },
                appCategoryDao = categories,
                gameDao = games,
                platformDao = mockk(relaxed = true),
                syncPreferencesRepository = mockk<SyncPreferencesRepository>(relaxed = true),
                metadataFetcher = mockk(relaxed = true),
                gameArtDao = mockk(relaxed = true)
            ).scanInstalledGames()
        }
        return added.map { it.packageName }
    }

    @Test
    fun `an app that starts Steam games isn't added as a game, and PUBG Mobile still is`() {
        assertEquals(
            listOf("com.mojang.minecraftpe", "com.tencent.ig"),
            scan("com.droiddeck.launcher", "app.gamenative", "gamehub.lite", "com.mojang.minecraftpe", "com.tencent.ig")
        )
    }

    @Test
    fun `one that the player marked as a game by hand is added`() {
        coEvery { categories.getByPackageName(DROID_DECK) } returns
            AppCategoryEntity(packageName = DROID_DECK, category = null, isGame = true, isManualOverride = true, fetchedAt = 0L)

        assertEquals(listOf(DROID_DECK), scan(DROID_DECK))
    }

    private companion object {
        const val DROID_DECK = "com.droiddeck.launcher"
    }
}
