package com.nendo.argosy.ui.startup

import com.nendo.argosy.data.preferences.DisplayPreferences
import com.nendo.argosy.data.preferences.JellyfinPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.HomeTileRepository
import com.nendo.argosy.domain.model.CustomGridConfig
import com.nendo.argosy.domain.model.GridAxis
import com.nendo.argosy.domain.model.HomeGridKind
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.screens.home.HomeFirstFrameCache
import com.nendo.argosy.ui.screens.home.phaseOneTilesSnapshot
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class HomeTilePreloaderTest {

    private val gameTile = HomeTile(id = 1L, pageIndex = 0, rect = TileRect(0, 0), target = HomeTileTargetRef.Game(5L))
    private val mediaTile = HomeTile(id = 2L, pageIndex = 0, rect = TileRect(1, 0), target = HomeTileTargetRef.Media("m"))

    private val cache = HomeFirstFrameCache()
    private val tiles = mockk<HomeTileRepository>()
    private val sync = mockk<SyncPreferencesRepository>().also {
        coEvery { it.getRommUserId() } returns 7L
    }

    private fun preloader(prefs: UserPreferences) = HomeTilePreloader(
        preferencesRepository = mockk<UserPreferencesRepository>().also {
            coEvery { it.awaitLatest() } returns prefs
        },
        syncPreferencesRepository = sync,
        homeTileRepository = tiles,
        firstFrameCache = cache
    )

    private fun prefs(
        layout: HomeLayoutKind,
        customGrid: CustomGridConfig = CustomGridConfig(),
        mediaToken: String? = null
    ) = UserPreferences(
        display = DisplayPreferences(homeLayout = HomeLayoutSettings(selected = layout, customGrid = customGrid)),
        jellyfin = JellyfinPreferences(accessToken = mediaToken)
    )

    @Test
    fun `a carousel home skips the preload and reads no tiles`() = runTest {
        val outcome = preloader(prefs(HomeLayoutKind.CAROUSEL)).preload()

        assertEquals(HomeTilePreload.NOT_CUSTOM_GRID, outcome)
        assertNull(cache.tiles)
        verify(exactly = 0) { tiles.observeTiles(any(), any()) }
    }

    @Test
    fun `an empty tile table caches nothing`() = runTest {
        every { tiles.observeTiles(7L, HomeGridKind.PAGED) } returns flowOf(emptyList())

        val outcome = preloader(prefs(HomeLayoutKind.CUSTOM_GRID)).preload()

        assertEquals(HomeTilePreload.NO_TILES, outcome)
        assertNull(cache.tiles)
    }

    @Test
    fun `a custom grid caches its stored tiles as a phase one snapshot`() = runTest {
        every { tiles.observeTiles(7L, HomeGridKind.PAGED) } returns flowOf(listOf(gameTile, mediaTile))

        val outcome = preloader(prefs(HomeLayoutKind.CUSTOM_GRID, mediaToken = "token")).preload()

        assertEquals(HomeTilePreload.CACHED, outcome)
        assertEquals(phaseOneTilesSnapshot(HomeGridKind.PAGED, listOf(gameTile, mediaTile)), cache.tiles)
    }

    @Test
    fun `signed out of media the snapshot leaves media tiles off`() = runTest {
        every { tiles.observeTiles(7L, HomeGridKind.PAGED) } returns flowOf(listOf(gameTile, mediaTile))

        preloader(prefs(HomeLayoutKind.CUSTOM_GRID)).preload()

        assertEquals(listOf(gameTile), cache.tiles?.tiles)
    }

    @Test
    fun `a scrolling grid reads the scrolling tile set`() = runTest {
        val scrolling = CustomGridConfig(rows = GridAxis.Scroll)
        every { tiles.observeTiles(7L, HomeGridKind.SCROLL) } returns flowOf(listOf(gameTile))

        preloader(prefs(HomeLayoutKind.CUSTOM_GRID, customGrid = scrolling)).preload()

        assertEquals(HomeGridKind.SCROLL, cache.tiles?.gridKind)
    }

    @Test
    fun `a snapshot a Home already published is kept`() = runTest {
        val published = phaseOneTilesSnapshot(HomeGridKind.PAGED, listOf(mediaTile))
        cache.tiles = published

        val outcome = preloader(prefs(HomeLayoutKind.CUSTOM_GRID)).preload()

        assertEquals(HomeTilePreload.ALREADY_CACHED, outcome)
        assertSame(published, cache.tiles)
    }
}
