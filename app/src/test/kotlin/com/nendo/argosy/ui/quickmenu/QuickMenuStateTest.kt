package com.nendo.argosy.ui.quickmenu

import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.model.GameButtons
import com.nendo.argosy.ui.components.AppLaunchTarget
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.gameoptions.buildGameOptions
import com.nendo.argosy.ui.input.GamePress
import com.nendo.argosy.ui.screens.common.GamePlayRows
import com.nendo.argosy.ui.screens.stream.StreamOffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class QuickMenuStateTest {

    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 11, 17)

    private fun at(daysAgo: Long, hour: Int = 12): Instant =
        today.minusDays(daysAgo).atTime(hour, 0).toInstant(zone)

    private fun game(
        id: Long,
        title: String = "Game $id",
        lastPlayed: Instant? = null,
        addedAt: Instant = Instant.EPOCH,
        platformName: String? = "SNES",
        isFavorite: Boolean = false
    ) = QuickMenuGameUi(
        id = id,
        title = title,
        platformId = 1,
        platformSlug = "snes",
        platformName = platformName,
        coverPath = null,
        backdropPath = null,
        backdropIsScreenshotOrArt = false,
        year = null,
        developer = null,
        genre = null,
        rating = null,
        description = null,
        isDownloaded = true,
        needsInstall = false,
        isFavorite = isFavorite,
        playTimeMinutes = 0,
        lastPlayed = lastPlayed,
        addedAt = addedAt
    )

    private fun recentState(vararg ids: Long) = QuickMenuUiState(
        recent = RecentState(
            rows = ids.map { RecentRowUi(game(it), RecentGroup.TODAY, isRunning = false) },
            isLoaded = true
        )
    )

    @Test
    fun `sections wrap in both directions`() {
        val first = QuickMenuUiState(selectedOrb = QuickMenuOrb.SEARCH)
        assertEquals(QuickMenuOrb.FAVORITES, first.movingSection(-1).selectedOrb)
        val last = QuickMenuUiState(selectedOrb = QuickMenuOrb.FAVORITES)
        assertEquals(QuickMenuOrb.SEARCH, last.movingSection(1).selectedOrb)
        assertEquals(QuickMenuOrb.MOST_PLAYED, first.movingSection(2).selectedOrb)
    }

    @Test
    fun `each section keeps its own focus index across switches`() {
        val state = recentState(1, 2, 3)
            .withFocusIndex(QuickMenuOrb.RECENT, 2)
            .withFocusIndex(QuickMenuOrb.FAVORITES, 1)
        val away = state.movingSection(1)
        assertEquals(QuickMenuOrb.FAVORITES, away.selectedOrb)
        assertEquals(1, away.focusIndex)
        val back = away.movingSection(-1)
        assertEquals(QuickMenuOrb.RECENT, back.selectedOrb)
        assertEquals(2, back.focusIndex)
        assertEquals(3L, back.focusedGame()?.id)
    }

    @Test
    fun `first open of a session lands on recent`() {
        val opened = QuickMenuUiState(selectedOrb = QuickMenuOrb.FAVORITES, picker = QuickMenuPicker.SORT).opened(firstOpen = true)
        assertTrue(opened.isVisible)
        assertNull(opened.picker)
        assertEquals(QuickMenuOrb.RECENT, opened.selectedOrb)
    }

    @Test
    fun `bumpers onto search focus the field and open nothing`() {
        val state = QuickMenuUiState(selectedOrb = QuickMenuOrb.FAVORITES).withFocusIndex(QuickMenuOrb.SEARCH, 3)
        val onSearch = state.movingSection(1)
        assertEquals(QuickMenuOrb.SEARCH, onSearch.selectedOrb)
        assertEquals(SEARCH_FIELD_INDEX, onSearch.focusIndex)
    }

    @Test
    fun `reopen keeps the last section`() {
        val opened = QuickMenuUiState(selectedOrb = QuickMenuOrb.FAVORITES).opened(firstOpen = false)
        assertEquals(QuickMenuOrb.FAVORITES, opened.selectedOrb)
    }

    @Test
    fun `reopen left on search lands on recent`() {
        val opened = QuickMenuUiState(selectedOrb = QuickMenuOrb.SEARCH).opened(firstOpen = false)
        assertEquals(QuickMenuOrb.RECENT, opened.selectedOrb)
    }

    @Test
    fun `reload keeps focus on the same game after it moves`() {
        val before = recentState(1, 2, 3).withFocusIndex(QuickMenuOrb.RECENT, 1)
        val after = before.replacingSection(QuickMenuOrb.RECENT) {
            it.copy(recent = recentState(9, 4, 2, 1).recent)
        }
        assertEquals(2, after.focusIndexOf(QuickMenuOrb.RECENT))
        assertEquals(2L, after.focusedGame(QuickMenuOrb.RECENT)?.id)
    }

    @Test
    fun `reload clamps focus when the focused game is gone`() {
        val before = recentState(1, 2, 3).withFocusIndex(QuickMenuOrb.RECENT, 2)
        val after = before.replacingSection(QuickMenuOrb.RECENT) {
            it.copy(recent = recentState(7, 8).recent)
        }
        assertEquals(1, after.focusIndexOf(QuickMenuOrb.RECENT))
    }

    @Test
    fun `reload into an empty section resets focus`() {
        assertEquals(0, reconcileFocus(previousId = 5L, previousIndex = 3, ids = emptyList()))
    }

    private fun rolled(vararg ids: Long): RandomState =
        ids.fold(RandomState(platforms = listOf(RandomPlatform(1, "SNES"), RandomPlatform(4, "GBA")))) { state, id ->
            state.withRoll(game(id))
        }

    @Test
    fun `random history keeps the last five rolls and counts every roll`() {
        val state = (1L..7L).fold(RandomState()) { random, id -> random.withRoll(game(id)) }
        assertEquals(listOf(3L, 4L, 5L, 6L, 7L), state.rolls.map { it.id })
        assertEquals(7, state.rollNumber)
        assertEquals(3, state.picking(0).rollNumber)
    }

    @Test
    fun `an empty roll keeps the history and disables play and roll again`() {
        val state = rolled(1).focusing(RandomStop.ROLL).withRoll(null)
        assertEquals(1L, state.current?.id)
        assertTrue(state.isPoolEmpty)
        assertFalse(state.isEnabled(RandomStop.PLAY))
        assertFalse(state.isEnabled(RandomStop.ROLL))
        assertEquals(RandomStop.PLATFORM, state.focus)
        assertEquals(RandomStop.PLATFORM, RandomState().withRoll(null).focus)
    }

    @Test
    fun `random filters follow platform and installed only`() {
        val state = rolled(1)
        assertFalse(state.filters.downloadedOnly)
        assertTrue(state.filters.platformIds.isEmpty())
        val gba = state.cyclingPlatform(2).withInstalledOnly(true)
        assertEquals(setOf(4L), gba.filters.platformIds)
        assertTrue(gba.filters.downloadedOnly)
        assertEquals("GBA", gba.platformName)
    }

    @Test
    fun `platform cycling wraps through all platforms`() {
        val state = rolled(1)
        assertEquals(0, state.platformIndex)
        assertEquals(4L, state.cyclingPlatform(-1).platformId)
        assertNull(state.cyclingPlatform(3).platformId)
        val dropped = state.cyclingPlatform(2).withPlatforms(listOf(RandomPlatform(1, "SNES")))
        assertNull(dropped.platformId)
    }

    @Test
    fun `a pool change keeps a pick that still fits and drops one that does not`() {
        val state = rolled(1)
        assertTrue(state.pickFitsPool)
        assertTrue(state.cyclingPlatform(1).pickFitsPool)
        assertFalse(state.cyclingPlatform(2).pickFitsPool)
        val notInstalled = RandomState().withRoll(game(2).copy(isDownloaded = false))
        assertFalse(notInstalled.withInstalledOnly(true).pickFitsPool)
    }

    @Test
    fun `random opens on the main action with roll again on its left`() {
        val state = rolled(1, 2, 3).entered()
        assertEquals(RandomStop.PLAY, state.focus)
        assertNull(state.stepped(FocusStep.UP))
        assertNull(state.stepped(FocusStep.RIGHT))
        val roll = state.stepped(FocusStep.LEFT)!!
        assertEquals(RandomStop.ROLL, roll.focus)
        assertNull(roll.stepped(FocusStep.LEFT))
        assertEquals(RandomStop.PLAY, roll.stepped(FocusStep.RIGHT)?.focus)
        val history = roll.stepped(FocusStep.DOWN)!!
        assertEquals(RandomStop.HISTORY, history.focus)
        assertEquals(history.rollIndex, history.historyFocus)
        assertEquals(RandomStop.ROLL, history.stepped(FocusStep.UP)?.focus)
    }

    @Test
    fun `random history clamps and leads to the pool controls`() {
        val history = rolled(1, 2, 3).entered().focusing(RandomStop.HISTORY)
        assertNull(history.stepped(FocusStep.RIGHT))
        assertEquals(1, history.stepped(FocusStep.LEFT)?.historyFocus)
        val platform = history.stepped(FocusStep.DOWN)!!
        assertEquals(RandomStop.PLATFORM, platform.focus)
        val installed = platform.stepped(FocusStep.DOWN)!!
        assertEquals(RandomStop.INSTALLED, installed.focus)
        assertNull(installed.stepped(FocusStep.DOWN))
        assertEquals(RandomStop.HISTORY, platform.stepped(FocusStep.UP)?.focus)
    }

    @Test
    fun `picking a history tile makes it the pick and focuses play`() {
        val picked = rolled(1, 2, 3).focusingHistory(0).picking(0)
        assertEquals(1L, picked.current?.id)
        assertEquals(RandomStop.PLAY, picked.focus)
        assertEquals(1L, rolled(1, 2, 3).focusingHistory(0).focusedGame?.id)
    }

    @Test
    fun `a roll keeps the cursor except on the history row`() {
        for (stop in listOf(RandomStop.PLAY, RandomStop.ROLL, RandomStop.PLATFORM, RandomStop.INSTALLED)) {
            assertEquals(stop, rolled(1, 2).focusing(stop).readyToRoll().focus)
        }
        val fromHistory = rolled(1, 2).focusingHistory(0).readyToRoll().withRoll(game(3))
        assertEquals(RandomStop.PLAY, fromHistory.focus)
        assertEquals(3L, fromHistory.focusedGame?.id)
    }

    @Test
    fun `mini random goes from roll straight to the pool controls`() {
        val mini = rolled(1, 2, 3).entered().withMini(true)
        assertEquals(RandomStop.ROLL, mini.focus)
        assertNull(mini.stepped(FocusStep.LEFT))
        assertNull(mini.stepped(FocusStep.RIGHT))
        assertNull(mini.stepped(FocusStep.UP))
        val platform = mini.stepped(FocusStep.DOWN)!!
        assertEquals(RandomStop.PLATFORM, platform.focus)
        assertEquals(RandomStop.ROLL, platform.stepped(FocusStep.UP)?.focus)
        assertFalse(mini.isFocusable(RandomStop.PLAY))
        assertFalse(mini.isFocusable(RandomStop.HISTORY))
        assertTrue(mini.isEnabled(RandomStop.PLAY))
        assertTrue(mini.isEnabled(RandomStop.HISTORY))
    }

    @Test
    fun `mini random draws the main action beside roll in touch mode and roll alone for a controller`() {
        val mini = rolled(1, 2, 3).entered().withMini(true)
        assertEquals(listOf(RandomStop.ROLL, RandomStop.PLAY), mini.miniRow(touchMode = true))
        assertEquals(listOf(RandomStop.ROLL), mini.miniRow(touchMode = false))
        mini.miniRow(touchMode = true).forEach { assertTrue(mini.isEnabled(it)) }
        mini.miniRow(touchMode = false).forEach { assertTrue(mini.isFocusable(it)) }
    }

    @Test
    fun `mini random moves focus off hidden stops and full mode gets them back`() {
        val onPlay = rolled(1, 2, 3).entered().focusing(RandomStop.PLAY)
        assertEquals(RandomStop.ROLL, onPlay.withMini(true).focus)
        assertEquals(RandomStop.ROLL, rolled(1, 2, 3).entered().focusing(RandomStop.HISTORY).withMini(true).focus)
        assertEquals(RandomStop.ROLL, rolled(1, 2, 3).withMini(true).picking(0).focus)
        val full = rolled(1, 2, 3).withMini(true).withMini(false)
        assertEquals(RandomStop.PLAY, full.picking(0).focus)
        assertEquals(RandomStop.HISTORY, full.focusing(RandomStop.PLATFORM).stepped(FocusStep.UP)?.focus)
        assertEquals(RandomStop.PLATFORM, rolled(1).withMini(true).withRoll(null).focus)
    }

    private val detailsOnA = checkNotNull(
        GameButtons().withGlobal(GameButtons.A_PRESS, GameButtonAction.DETAILS)
            ?.withGlobal(GameButtons.A_HOLD, GameButtonAction.PLAY)
    )

    @Test
    fun `a game in a list follows the game buttons in both arrangements`() {
        for (orb in listOf(QuickMenuOrb.RECENT, QuickMenuOrb.MOST_PLAYED, QuickMenuOrb.FAVORITES)) {
            assertEquals(GameButtonAction.PLAY, quickMenuPressAction(orb, GameButtons(), GamePress.CONFIRM))
            assertEquals(GameButtonAction.DETAILS, quickMenuPressAction(orb, GameButtons(), GamePress.HOLD_GAMEPAD))
            assertEquals(GameButtonAction.DETAILS, quickMenuPressAction(orb, detailsOnA, GamePress.CONFIRM))
            assertEquals(GameButtonAction.PLAY, quickMenuPressAction(orb, detailsOnA, GamePress.HOLD_GAMEPAD))
            assertEquals(GameButtonAction.OPTIONS, quickMenuPressAction(orb, GameButtons(), GamePress.SELECT))
            assertEquals(GameButtonAction.OPTIONS, quickMenuPressAction(orb, GameButtons(), GamePress.HOLD_REMOTE))
            assertEquals(GameButtonAction.FAVORITE, quickMenuPressAction(orb, GameButtons(), GamePress.X))
        }
    }

    @Test
    fun `a gamepad hold on random opens details under either arrangement`() {
        for (buttons in listOf(GameButtons(), detailsOnA)) {
            assertEquals(
                GameButtonAction.DETAILS,
                quickMenuPressAction(QuickMenuOrb.RANDOM, buttons, GamePress.HOLD_GAMEPAD)
            )
            assertEquals(GameButtonAction.OPTIONS, quickMenuPressAction(QuickMenuOrb.RANDOM, buttons, GamePress.SELECT))
        }
    }

    @Test
    fun `a view-only action bound globally does nothing in the quick menu`() {
        val filterOnLibraryY = checkNotNull(
            GameButtons().withOverride(GameButtonView.LIBRARY, GameButtons.Y_PRESS, GameButtonAction.FILTER)
        )
        assertEquals(
            GameButtonAction.DETAILS,
            quickMenuPressAction(QuickMenuOrb.RECENT, filterOnLibraryY, GamePress.Y)
        )
    }

    @Test
    fun `the options menu confirms by A press and plays on random`() {
        val recent = GameActionsMenuState(game(1), QuickMenuOrb.RECENT)
        assertEquals(
            GameButtonAction.DETAILS,
            quickMenuGameOptionsContext(recent, GameButtonAction.DETAILS).confirmAction
        )
        val random = GameActionsMenuState(game(1), QuickMenuOrb.RANDOM)
        assertEquals(
            GameButtonAction.PLAY,
            quickMenuGameOptionsContext(random, GameButtonAction.DETAILS).confirmAction
        )
        assertEquals(GameButtonAction.DETAILS, QuickMenuUiState(gameButtons = detailsOnA).confirmAction)
    }

    @Test
    fun `the options menu carries the stream, screens and variant rows its game can use`() {
        val extraIds = setOf(GameOptionId.STREAM, GameOptionId.PLAY_ON_DISPLAY, GameOptionId.ACTIVE_VARIANT)
        fun extras(menu: GameActionsMenuState) =
            buildGameOptions(quickMenuGameOptionsContext(menu, GameButtonAction.PLAY)).map { it.id }.filter { it in extraIds }
        val rows = GamePlayRows(
            stream = StreamOffer(containerLabel = "Box", isLive = false),
            screens = listOf(AppLaunchTarget(displayId = 0, number = 1), AppLaunchTarget(displayId = 7, number = 2)),
            hasSiblingGroup = true
        )

        assertEquals(
            listOf(
                GameOptionId.STREAM,
                GameOptionId.PLAY_ON_DISPLAY,
                GameOptionId.PLAY_ON_DISPLAY,
                GameOptionId.ACTIVE_VARIANT
            ),
            extras(GameActionsMenuState(game(1), QuickMenuOrb.RECENT, rows))
        )
        assertEquals(emptyList<GameOptionId>(), extras(GameActionsMenuState(game(1), QuickMenuOrb.RECENT)))
    }

    @Test
    fun `installed only starts on when offline or metered`() {
        assertFalse(defaultInstalledOnly(isOnline = true, isMetered = false))
        assertTrue(defaultInstalledOnly(isOnline = false, isMetered = false))
        assertTrue(defaultInstalledOnly(isOnline = true, isMetered = true))
    }

    @Test
    fun `unfavoriting a favorite keeps its tile in place and restores on the second press`() {
        val favorites = FavoritesState(games = listOf(game(1), game(2), game(3)), isLoaded = true)
        val removed = favorites.markingFavorite(2L, isFavorite = false)
        assertEquals(listOf(1L, 2L, 3L), removed.games.map { it.id })
        assertEquals(setOf(2L), removed.removedIds)
        val restored = removed.markingFavorite(2L, isFavorite = true)
        assertEquals(listOf(1L, 2L, 3L), restored.games.map { it.id })
        assertTrue(restored.removedIds.isEmpty())
    }

    @Test
    fun `favorites count leaves out removed tiles`() {
        val state = QuickMenuUiState(
            favorites = FavoritesState(games = listOf(game(1), game(2)), isLoaded = true)
                .markingFavorite(2L, isFavorite = false)
                .markingFavorite(9L, isFavorite = false)
        )
        assertEquals(1, state.favorites.count)
    }

    @Test
    fun `up from the top of favorites reaches the sort control and down returns to the column`() {
        val games = (1L..12L).map { game(it) }
        val state = QuickMenuUiState(
            selectedOrb = QuickMenuOrb.FAVORITES,
            formFactor = QuickMenuFormFactor.DUAL_SCREEN,
            favorites = FavoritesState(games = games, isLoaded = true)
        ).withFocusIndex(QuickMenuOrb.FAVORITES, 3)
        val header = state.stepped(FocusStep.UP)!!
        assertTrue(header.isHeaderFocused)
        assertNull(header.actionGame())
        assertNull(header.stepped(FocusStep.UP))
        val back = header.stepped(FocusStep.DOWN)!!
        assertFalse(back.isHeaderFocused)
        assertEquals(3, back.focusIndex)
    }

    @Test
    fun `up from the top of recent and top new stays put`() {
        assertNull(recentState(1, 2).copy(selectedOrb = QuickMenuOrb.RECENT).stepped(FocusStep.UP))
        assertNull(recentState(1, 2).copy(selectedOrb = QuickMenuOrb.RECENT).stepped(FocusStep.LEFT))
        val topNew = QuickMenuUiState(
            selectedOrb = QuickMenuOrb.TOP_UNPLAYED,
            topNew = TopNewState(tiles = listOf(TopNewTileUi(game(1), null), TopNewTileUi(game(2), null)), isLoaded = true)
        )
        assertNull(topNew.stepped(FocusStep.UP))
        assertEquals(1, topNew.stepped(FocusStep.RIGHT)?.focusIndex)
    }

    @Test
    fun `up from the top of a section lands on the tab strip and down returns`() {
        val recent = recentState(1, 2).copy(selectedOrb = QuickMenuOrb.RECENT)
        val strip = recent.steppedWithTabs(FocusStep.UP, stripReachable = true)!!
        assertTrue(strip.tabsFocused)
        assertFalse(strip.showsCursor)
        assertTrue(strip.showsTabCursor)
        assertNull(strip.actionGame())
        assertNull(strip.steppedWithTabs(FocusStep.UP, stripReachable = true))
        val back = strip.steppedWithTabs(FocusStep.DOWN, stripReachable = true)!!
        assertFalse(back.tabsFocused)
        assertEquals(0, back.focusIndex)
    }

    @Test
    fun `up inside a section moves the cursor and leaves the strip alone`() {
        val second = recentState(1, 2).copy(selectedOrb = QuickMenuOrb.RECENT).withFocusIndex(QuickMenuOrb.RECENT, 1)
        val moved = second.steppedWithTabs(FocusStep.UP, stripReachable = true)!!
        assertFalse(moved.tabsFocused)
        assertEquals(0, moved.focusIndex)
    }

    @Test
    fun `a strip under the content is not reached with up`() {
        val recent = recentState(1, 2).copy(selectedOrb = QuickMenuOrb.RECENT)
        assertNull(recent.steppedWithTabs(FocusStep.UP, stripReachable = false))
    }

    @Test
    fun `left and right on the strip change the section and stop at either end`() {
        val strip = recentState(1, 2).copy(selectedOrb = QuickMenuOrb.RECENT, tabsFocused = true)
        val right = strip.steppedWithTabs(FocusStep.RIGHT, stripReachable = true)!!
        assertEquals(QuickMenuOrb.FAVORITES, right.selectedOrb)
        assertTrue(right.tabsFocused)
        assertNull(right.steppedWithTabs(FocusStep.RIGHT, stripReachable = true))
        val left = strip.steppedWithTabs(FocusStep.LEFT, stripReachable = true)!!
        assertEquals(QuickMenuOrb.TOP_UNPLAYED, left.selectedOrb)
        val first = strip.copy(selectedOrb = QuickMenuOrb.RANDOM).steppedWithTabs(FocusStep.LEFT, stripReachable = true)!!
        assertEquals(QuickMenuOrb.SEARCH, first.selectedOrb)
        assertTrue(first.tabsFocused)
        assertNull(first.steppedWithTabs(FocusStep.LEFT, stripReachable = true))
    }

    @Test
    fun `the shoulders keep the strip focused and reopening clears it`() {
        val strip = recentState(1, 2).copy(selectedOrb = QuickMenuOrb.RECENT, tabsFocused = true)
        assertTrue(strip.movingSection(1).tabsFocused)
        assertFalse(recentState(1, 2).movingSection(1).tabsFocused)
        assertFalse(strip.opened(firstOpen = false).tabsFocused)
    }

    @Test
    fun `a header enum does not hold the cursor while the strip does`() {
        val games = (1L..3L).map { game(it) }
        val header = QuickMenuUiState(
            selectedOrb = QuickMenuOrb.FAVORITES,
            favorites = FavoritesState(games = games, isLoaded = true)
        ).withHeaderFocus(QuickMenuOrb.FAVORITES)
        assertTrue(header.isHeaderFocused)
        val strip = header.steppedWithTabs(FocusStep.UP, stripReachable = true)!!
        assertFalse(strip.isHeaderFocused)
        assertTrue(strip.steppedWithTabs(FocusStep.DOWN, stripReachable = true)!!.isHeaderFocused)
    }

    @Test
    fun `search tab steps down from the field and along the row of recent searches`() {
        val state = QuickMenuUiState(
            selectedOrb = QuickMenuOrb.SEARCH,
            search = SearchTabState(
                recentSearches = listOf(RecentSearchUi("zelda", 14, emptyList()), RecentSearchUi("rpg", 3, emptyList())),
                isLoaded = true
            )
        )
        assertNull(state.stepped(FocusStep.UP))
        assertNull(state.stepped(FocusStep.RIGHT))
        val first = state.stepped(FocusStep.DOWN)!!
        assertEquals("zelda", first.focusedSearch?.query)
        assertNull(first.stepped(FocusStep.LEFT))
        assertNull(first.stepped(FocusStep.DOWN))
        val second = first.stepped(FocusStep.RIGHT)!!
        assertEquals("rpg", second.focusedSearch?.query)
        assertNull(second.stepped(FocusStep.RIGHT))
        assertNull(second.focusedGame())
        assertEquals("zelda", second.stepped(FocusStep.LEFT)?.focusedSearch?.query)
        assertEquals(SEARCH_FIELD_INDEX, second.stepped(FocusStep.UP)?.focusIndex)
    }

    @Test
    fun `search tab moves over the recently added covers as a grid`() {
        val state = QuickMenuUiState(
            selectedOrb = QuickMenuOrb.SEARCH,
            search = SearchTabState(recentlyAdded = (1L..7L).map { game(it) }, isLoaded = true),
            searchColumns = 5
        )
        val first = state.stepped(FocusStep.DOWN)!!
        assertEquals(1L, first.focusedGame()?.id)
        assertEquals(2L, first.stepped(FocusStep.RIGHT)?.focusedGame()?.id)
        assertEquals(6L, first.stepped(FocusStep.DOWN)?.focusedGame()?.id)
        val fifth = first.withFocusIndex(QuickMenuOrb.SEARCH, 5)
        assertNull(fifth.stepped(FocusStep.RIGHT))
        assertEquals(7L, fifth.stepped(FocusStep.DOWN)?.focusedGame()?.id)
        assertNull(fifth.withFocusIndex(QuickMenuOrb.SEARCH, 7).stepped(FocusStep.DOWN))
        assertEquals(SEARCH_FIELD_INDEX, fifth.stepped(FocusStep.UP)?.focusIndex)
    }

    @Test
    fun `search tab lists recently added games when nothing was searched`() {
        val state = QuickMenuUiState(
            selectedOrb = QuickMenuOrb.SEARCH,
            search = SearchTabState(recentlyAdded = listOf(game(5), game(6)), isLoaded = true)
        ).withFocusIndex(QuickMenuOrb.SEARCH, 2)
        assertTrue(state.search.showsRecentlyAdded)
        assertEquals(6L, state.focusedGame()?.id)
        assertNull(state.focusedSearch)
    }

    @Test
    fun `a game with no play time and no last played reads as never played`() {
        assertTrue(game(1).isNeverPlayed)
        assertFalse(game(1, lastPlayed = at(1)).isNeverPlayed)
        assertFalse(game(1).copy(playTimeMinutes = 5).isNeverPlayed)
    }

    @Test
    fun `favorites sort cycles and focus follows the game`() {
        val games = listOf(
            game(1, title = "Beta", addedAt = Instant.ofEpochSecond(30)),
            game(2, title = "Alpha", addedAt = Instant.ofEpochSecond(10)),
            game(3, title = "Gamma", addedAt = Instant.ofEpochSecond(20))
        )
        val state = QuickMenuUiState(
            selectedOrb = QuickMenuOrb.FAVORITES,
            favorites = FavoritesState(games = sortFavorites(games, FavoritesSort.RECENTLY_ADDED), isLoaded = true)
        ).withFocusIndex(QuickMenuOrb.FAVORITES, 0)
        assertEquals(1L, state.focusedGame()?.id)
        val sorted = state.replacingSection(QuickMenuOrb.FAVORITES) { it.copy(favorites = it.favorites.cyclingSort()) }
        assertEquals(FavoritesSort.TITLE, sorted.favorites.sort)
        assertEquals(listOf(2L, 1L, 3L), sorted.favorites.games.map { it.id })
        assertEquals(1L, sorted.focusedGame()?.id)
    }

    @Test
    fun `most played ranks by time with every arrangement of a pair`() {
        val a = PlayTally(1L, 120, at(3), "A")
        val b = PlayTally(2L, 60, at(1), "B")
        assertEquals(listOf(1L, 2L), rankPlayTallies(listOf(a, b), 20).map { it.tally.gameId })
        assertEquals(listOf(1L, 2L), rankPlayTallies(listOf(b, a), 20).map { it.tally.gameId })
        val bAhead = b.copy(minutes = 200)
        assertEquals(listOf(2L, 1L), rankPlayTallies(listOf(a, bAhead), 20).map { it.tally.gameId })
        val tied = b.copy(minutes = 120)
        assertEquals(listOf(2L, 1L), rankPlayTallies(listOf(a, tied), 20).map { it.tally.gameId })
    }

    @Test
    fun `most played ties on time and date fall back to title`() {
        val same = at(2)
        val ranked = rankPlayTallies(
            listOf(PlayTally(1L, 30, same, "zelda"), PlayTally(2L, 30, same, "Animal")),
            20
        )
        assertEquals(listOf(2L, 1L), ranked.map { it.tally.gameId })
    }

    @Test
    fun `most played leaves out unplayed games and scales bars to the leader`() {
        val ranked = rankPlayTallies(
            listOf(PlayTally(1L, 0, null, "A"), PlayTally(2L, 50, null, "B"), PlayTally(3L, 100, null, "C")),
            20
        )
        assertEquals(listOf(3L, 2L), ranked.map { it.tally.gameId })
        assertEquals(listOf(1, 2), ranked.map { it.rank })
        assertEquals(1f, ranked[0].fraction, 0.0001f)
        assertEquals(0.5f, ranked[1].fraction, 0.0001f)
        assertEquals(1, rankPlayTallies(ranked.map { it.tally }, 1).size)
    }

    @Test
    fun `recent puts running games first in resume order`() {
        val games = listOf(
            game(1, lastPlayed = at(0, 20)),
            game(2, lastPlayed = at(5)),
            game(3, lastPlayed = at(1)),
            game(4, lastPlayed = at(0, 9))
        )
        val rows = orderRecent(games, runningOrder = mapOf(2L to 1, 3L to 0), today = today, zone = zone)
        assertEquals(listOf(3L, 2L, 1L, 4L), rows.map { it.game.id })
        assertEquals(listOf(true, true, false, false), rows.map { it.isRunning })
        assertTrue(rows.take(2).all { it.group == RecentGroup.TODAY })
    }

    @Test
    fun `recent without running games is newest first`() {
        val rows = orderRecent(
            listOf(game(1, lastPlayed = at(3)), game(2, lastPlayed = at(0)), game(3, lastPlayed = null)),
            runningOrder = emptyMap(),
            today = today,
            zone = zone
        )
        assertEquals(listOf(2L, 1L, 3L), rows.map { it.game.id })
    }

    @Test
    fun `recent groups by day`() {
        assertEquals(RecentGroup.TODAY, recentGroupOf(at(0), today, zone))
        assertEquals(RecentGroup.YESTERDAY, recentGroupOf(at(1), today, zone))
        assertEquals(RecentGroup.THIS_WEEK, recentGroupOf(at(6), today, zone))
        assertEquals(RecentGroup.EARLIER, recentGroupOf(at(7), today, zone))
        assertEquals(RecentGroup.EARLIER, recentGroupOf(null, today, zone))
    }

    @Test
    fun `grid steps leave upward from the first row and wrap sideways`() {
        assertNull(stepFocus(index = 2, size = 10, columns = 4, direction = FocusStep.UP))
        assertEquals(1, stepFocus(index = 5, size = 10, columns = 4, direction = FocusStep.UP))
        assertEquals(9, stepFocus(index = 6, size = 10, columns = 4, direction = FocusStep.DOWN))
        assertEquals(9, stepFocus(index = 9, size = 10, columns = 4, direction = FocusStep.DOWN))
        assertEquals(9, stepFocus(index = 0, size = 10, columns = 4, direction = FocusStep.LEFT))
        assertEquals(0, stepFocus(index = 9, size = 10, columns = 4, direction = FocusStep.RIGHT))
    }

    @Test
    fun `list steps stop at the bottom and leave from the top`() {
        assertNull(stepFocus(index = 0, size = 3, columns = 1, direction = FocusStep.UP))
        assertEquals(2, stepFocus(index = 2, size = 3, columns = 1, direction = FocusStep.DOWN))
        assertEquals(1, stepFocus(index = 0, size = 3, columns = 1, direction = FocusStep.DOWN))
    }

    @Test
    fun `not interested toggles in place`() {
        val state = TopNewState(tiles = listOf(TopNewTileUi(game(1), null)), isLoaded = true)
        assertEquals(setOf(1L), state.togglingDismissal(1L).dismissedIds)
        assertTrue(state.togglingDismissal(1L).togglingDismissal(1L).dismissedIds.isEmpty())
        assertEquals(1, state.togglingDismissal(1L).tiles.size)
    }

    @Test
    fun `weekly strip sums days into weeks and finds the busiest`() {
        val days = (0 until PLAY_STRIP_WEEKS * 7).map { offset ->
            com.nendo.argosy.data.model.PlayDay(
                date = today.minusDays((PLAY_STRIP_WEEKS * 7 - 1 - offset).toLong()),
                activeMs = if (offset / 7 == 4) 600_000L else 0L
            )
        }
        val weeks = weeklyMinutes(days)
        assertEquals(PLAY_STRIP_WEEKS, weeks.size)
        assertEquals(70L, weeks[4])
        assertEquals(4, busiestWeekOf(weeks))
        assertNull(busiestWeekOf(List(PLAY_STRIP_WEEKS) { 0L }))
    }
}
