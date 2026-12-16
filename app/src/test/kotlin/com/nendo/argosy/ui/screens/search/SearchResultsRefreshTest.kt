package com.nendo.argosy.ui.screens.search

import androidx.lifecycle.viewModelScope
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.DownloadFileStatusRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.ui.screens.common.CollectionModalDelegate
import com.nendo.argosy.ui.screens.common.DownloadIndicatorSource
import com.nendo.argosy.ui.screens.home.HomeGameUi
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SearchResultsRefreshTest {

    private val found = MutableStateFlow(listOf(game(1), game(2)))
    private val games = mockk<GameRepository>(relaxed = true)
    private val platforms = mockk<PlatformRepository>(relaxed = true)
    private val preferences = mockk<UserPreferencesRepository>(relaxed = true)
    private val files = mockk<DownloadFileStatusRepository>(relaxed = true)
    private val indicators = mockk<DownloadIndicatorSource>(relaxed = true)
    private var opened: SearchViewModel? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        every { games.search(any()) } returns found
        every { games.observeRecentlyPlayed(any()) } returns emptyFlow()
        coEvery { games.getArt(any<Collection<Long>>()) } returns emptyMap()
        every { platforms.observeAllPlatforms() } returns flowOf(emptyList())
        every { preferences.preferences } returns flowOf(UserPreferences())
        every { indicators.indicators } returns MutableStateFlow(emptyMap())
    }

    @After
    fun tearDown() {
        opened?.viewModelScope?.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `a game that finishes downloading shows as downloaded without searching again`() = runBlocking {
        val viewModel = searched()
        assertFalse(viewModel.uiState.value.gameResults[1].card.isDownloaded)

        found.value = listOf(game(1), game(2, localPath = "/roms/game2.sfc"))

        val refreshed = viewModel.awaitState { it.gameResults[1].card.isDownloaded }
        assertFalse(refreshed.gameResults[0].card.isDownloaded)
    }

    @Test
    fun `a refresh keeps focus on the same game`() = runBlocking {
        val viewModel = searched()
        viewModel.closeKeyboard()
        assertEquals(1L, viewModel.uiState.value.focusedGame?.gameId)

        found.value = listOf(game(9), game(1), game(2))

        val refreshed = viewModel.awaitState { it.gameResults.size == 3 }
        assertEquals(1L, refreshed.focusedGame?.gameId)
    }

    @Test
    fun `an open Options menu follows its game`() {
        val before = SearchUiState(query = "game", gameResults = listOf(result(2, isDownloaded = false)))
        val open = before.copy(optionsMenu = SearchOptionsMenu(before.gameResults[0], GameButtonAction.PLAY))

        val refreshed = open.withResultsRefreshed(listOf(result(2, isDownloaded = true)))

        assertTrue(refreshed.optionsMenu!!.game.card.isDownloaded)
    }

    private suspend fun searched(): SearchViewModel {
        val viewModel = SearchViewModel(
            gameRepository = games,
            platformRepository = platforms,
            preferencesRepository = preferences,
            appPreferencesRepository = mockk(relaxed = true),
            downloadFileStatusRepository = files,
            gameNavigationContext = mockk(relaxed = true),
            gameActions = mockk(relaxed = true),
            collectionModal = CollectionModalDelegate(
                collectionRepository = mockk(relaxed = true),
                romMRepository = mockk(relaxed = true),
                soundManager = mockk(relaxed = true)
            ),
            playOptionsFactory = mockk(relaxed = true),
            downloadIndicatorSource = indicators
        )
        opened = viewModel
        viewModel.updateQuery("game")
        viewModel.awaitState { it.gameResults.size == 2 }
        return viewModel
    }

    private suspend fun SearchViewModel.awaitState(matches: (SearchUiState) -> Boolean): SearchUiState =
        withTimeout(TIMEOUT_MS) { uiState.first(matches) }

    private fun result(id: Long, isDownloaded: Boolean) = SearchResultUi.Game(
        key = "game:$id",
        title = "Game $id",
        gameId = id,
        card = HomeGameUi(
            id = id,
            title = "Game $id",
            platformId = 1,
            platformSlug = "snes",
            platformDisplayName = "SNES",
            platformShortName = "SNES",
            coverPath = null,
            backgroundPath = null,
            developer = null,
            releaseYear = null,
            genre = null,
            isFavorite = false,
            isDownloaded = isDownloaded
        )
    )

    private fun game(id: Long, localPath: String? = null) = GameEntity(
        id = id,
        platformId = 1L,
        platformSlug = "snes",
        title = "Game $id",
        sortTitle = "game $id",
        localPath = localPath,
        rommId = id,
        igdbId = null,
        source = GameSource.ROMM_SYNCED
    )

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
