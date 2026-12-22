package com.nendo.argosy.ui.gameoptions

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.quickmenu.GameActionsMenuState
import com.nendo.argosy.ui.quickmenu.QuickMenuInputHandler
import com.nendo.argosy.ui.quickmenu.QuickMenuOrb
import com.nendo.argosy.ui.quickmenu.QuickMenuViewModel
import com.nendo.argosy.ui.quickmenu.quickMenuGameOptionsContext
import com.nendo.argosy.ui.screens.collections.GameSetGameActions
import com.nendo.argosy.ui.screens.collections.GameSetGameHooks
import com.nendo.argosy.ui.screens.collections.GameSetGameMenu
import com.nendo.argosy.ui.screens.common.CollectionModalDelegate
import com.nendo.argosy.ui.screens.common.PlayGameRoute
import com.nendo.argosy.ui.screens.common.testPlayOptions
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.ui.screens.home.delegates.homeGame
import com.nendo.argosy.ui.screens.home.delegates.homeMenuState
import com.nendo.argosy.ui.screens.home.homeGameOptionHandlers
import com.nendo.argosy.ui.screens.home.homeGameOptionsContext
import com.nendo.argosy.ui.screens.search.SearchGameActions
import com.nendo.argosy.ui.screens.search.SearchOptionsMenu
import com.nendo.argosy.ui.screens.search.SearchViewModel
import com.nendo.argosy.ui.screens.search.searchGameOptionsContext
import com.nendo.argosy.ui.screens.stream.StreamOffer
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GameOptionHandlersTest {
    private val calls = mutableListOf<String>()

    private val collectionModal = CollectionModalDelegate(
        collectionRepository = mockk(relaxed = true),
        romMRepository = mockk(relaxed = true),
        soundManager = mockk(relaxed = true)
    )

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val handlers = GameOptionHandlers(
        closeMenu = { calls += "close" },
        keepsMenuOpen = setOf(GameOptionId.FAVORITE),
        handlers = mapOf(
            GameOptionId.PLAY to { _ -> calls += "play" },
            GameOptionId.FAVORITE to { _ -> calls += "favorite" }
        )
    )

    private fun row(id: GameOptionId, disabledReasonRes: Int? = null) = GameOptionRow(
        id = id,
        group = GameOptionGroup.PLAY,
        label = GameOptionText(),
        icon = GameOptionIcon.PLAY,
        disabledReasonRes = disabledReasonRes
    )

    @Test
    fun `a row closes the menu before it acts, unless it keeps the menu open`() {
        assertEquals(InputResult.HANDLED, handlers.run(row(GameOptionId.PLAY)))
        assertEquals(InputResult.handled(SoundType.SILENT), handlers.run(row(GameOptionId.FAVORITE)))

        assertEquals(listOf("close", "play", "favorite"), calls)
    }

    @Test
    fun `a disabled row and an unknown row do nothing`() {
        assertEquals(InputResult.handled(SoundType.SILENT), handlers.run(row(GameOptionId.PLAY, disabledReasonRes = 1)))
        assertEquals(InputResult.handled(SoundType.BOUNDARY), handlers.run(row(GameOptionId.HIDE)))

        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun `home handles every row its menu can show`() {
        val game = homeGame(isAndroidApp = true, canRemoveFromLibrary = true)
            .copy(canRemoveOriginal = true, isDownloaded = true)
        val platformRow = homeMenuState(game, onPlatformRow = true)
        val shown = everyRowOf(homeGameOptionsContext(platformRow, game, isDownloadPaused = false)) +
            everyRowOf(
                homeGameOptionsContext(
                    platformRow.copy(layoutKind = HomeLayoutKind.CUSTOM_GRID),
                    game,
                    isDownloadPaused = false
                )
            )

        val handled = homeGameOptionHandlers(platformRow, game, mockk(relaxed = true)).handledIds

        assertEquals(setOf(GameOptionId.SHOW), shown - handled)
    }

    @Test
    fun `search handles every row its menu can show`() {
        val card = homeGame(isDownloaded = true)
        val viewModel = SearchViewModel(
            gameRepository = mockk(relaxed = true),
            platformRepository = mockk(relaxed = true),
            preferencesRepository = mockk(relaxed = true),
            appPreferencesRepository = mockk(relaxed = true),
            downloadFileStatusRepository = mockk(relaxed = true),
            gameNavigationContext = mockk(relaxed = true),
            gameActions = mockk(relaxed = true),
            collectionModal = collectionModal,
            playOptionsFactory = testPlayOptions(),
            downloadIndicatorSource = mockk(relaxed = true)
        )
        val menu = SearchOptionsMenu(mockk(relaxed = true), GameButtonAction.PLAY)
        val running = requireNotNull(searchGameOptionsContext(card, GameButtonAction.PLAY, isRunning = true).running)

        val shown = everyRowOf(searchGameOptionsContext(card, GameButtonAction.PLAY, isRunning = false), running)

        val actions = SearchGameActions(onSelect = {}, onPlay = PlayGameRoute { })
        assertEquals(emptySet<GameOptionId>(), shown - viewModel.gameOptionHandlers(menu, emptyList(), actions).handledIds)
    }

    @Test
    fun `a collection handles every row its menu can show`() {
        val actions = GameSetGameActions.Dependencies(
            gameRepository = mockk(relaxed = true),
            downloadFileStatusRepository = mockk(relaxed = true),
            preferencesRepository = mockk(relaxed = true),
            displayPreferencesRepository = mockk(relaxed = true),
            controlsPreferencesRepository = mockk(relaxed = true),
            gameActions = mockk(relaxed = true),
            collectionModal = collectionModal,
            runningGameMenu = mockk(relaxed = true),
            playOptions = testPlayOptions()
        ).create(TestScope()) { null }
        val menu = GameSetGameMenu(
            gameId = 1L,
            title = "Game",
            game = GameOptionsGame(isRommGame = true),
            confirmAction = GameButtonAction.PLAY,
            offersFilter = true,
            offersRemoveFromCollection = true
        )
        val hooks = GameSetGameHooks(onGameSelect = {}, onGamePlay = PlayGameRoute { })

        val shown = everyRowOf(menu.context)

        assertEquals(emptySet<GameOptionId>(), shown - actions.gameOptionHandlers(menu, hooks).handledIds)
    }

    @Test
    fun `the quick menu handles every row its menu can show`() {
        val viewModel = mockk<QuickMenuViewModel>(relaxed = true) {
            every { playOptions } returns testPlayOptions().create(TestScope())
        }
        val handler = QuickMenuInputHandler(
            viewModel = viewModel,
            onGameSelect = {},
            onGamePlay = PlayGameRoute { },
            onOpenSearch = {},
            onDismiss = {}
        )
        val menu = GameActionsMenuState(mockk(relaxed = true), QuickMenuOrb.TOP_UNPLAYED)

        val running = requireNotNull(quickMenuGameOptionsContext(menu, GameButtonAction.PLAY, isRunning = true).running)
        val shown = everyRowOf(quickMenuGameOptionsContext(menu, GameButtonAction.PLAY), running)

        assertEquals(emptySet<GameOptionId>(), shown - handler.gameOptionHandlers(menu).handledIds)
    }

}

/**
 * Every row a menu built like [context] can show, over a game in each install state, with [running]
 * and without.
 */
internal fun everyRowOf(
    context: GameOptionsContext,
    running: GameOptionsRunning = GameOptionsRunning(moveTargetScreens = listOf(2))
): Set<GameOptionId> {
    val games = listOf(true, false).flatMap { downloaded ->
        listOf(true, false).map { hidden -> context.game.copy(isDownloaded = downloaded, isHidden = hidden) }
    }
    return games.flatMap { game ->
        listOf(true, false).flatMap { leads ->
            listOf(null, running).map { state ->
                context.copy(
                    game = game,
                    running = state,
                    stream = StreamOffer(containerLabel = "Box", isLive = false, leads = leads),
                    playScreens = listOf(1, 2),
                    hasSiblingGroup = true
                )
            }
        }
    }.flatMap(::buildGameOptions).map { it.id }.toSet()
}
