package com.nendo.argosy.ui.screens.home.overview

import com.nendo.argosy.data.model.PlatformSystem
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.domain.model.draws
import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.gamesview.gamesViewLaneMove
import com.nendo.argosy.ui.home.sections.HomeSectionsEditor
import com.nendo.argosy.ui.screens.home.HomeRow
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.library.LandingFanLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Home's page with a card for every section: what the platform cards show, focus travel over the
 * cards, and the mode that rearranges them.
 */
class HomeOverviewDelegate @Inject constructor(
    private val platformRepository: PlatformRepository,
    private val gameRepository: GameRepository,
    private val displayPreferences: DisplayPreferencesRepository,
    private val fanLoader: LandingFanLoader,
    val editor: HomeSectionsEditor
) {
    private class OpenedCard(val row: HomeRow, val index: Int)

    private val refreshes = MutableStateFlow(0)
    private var opened: OpenedCard? = null

    @Volatile private var columns = 1

    fun observe(scope: CoroutineScope, state: MutableStateFlow<HomeUiState>) {
        val wanted = state.map { it.offersOverview || it.isEditingSections }.distinctUntilChanged()
        val installedOnly = displayPreferences.preferences.map { it.installedOnlyHome }.distinctUntilChanged()
        scope.launch {
            combine(wanted, platformRepository.observePlatformSystemsWithGames(), installedOnly, refreshes) {
                    isWanted, systems, installed, _ -> Triple(isWanted, systems, installed)
            }.collectLatest { (isWanted, systems, installed) ->
                if (!isWanted) return@collectLatest
                val sets = withContext(Dispatchers.Default) { platformSets(systems, installed) }
                state.update { it.copy(platformSets = sets) }
            }
        }
    }

    fun refresh() = refreshes.update { it + 1 }

    fun setColumns(count: Int) {
        columns = count
    }

    fun columns(): Int = columns

    fun moved(state: HomeUiState, direction: GamesViewDirection): Int? =
        gamesViewLaneMove(state.focusedGameIndex, state.currentItems.size, columns, direction, horizontal = false)

    fun openedFrom(state: HomeUiState, row: HomeRow) {
        opened = OpenedCard(row, state.focusedGameIndex)
    }

    /**
     * The card [state]'s row was opened from, or null when the player got there another way.
     */
    fun cardToReturnTo(state: HomeUiState): Int? =
        opened?.takeIf { it.row == state.currentRow && HomeRow.Overview in state.availableRows }?.index

    fun leftRow() {
        opened = null
    }

    fun startEditing(scope: CoroutineScope, state: MutableStateFlow<HomeUiState>) {
        val focused = (state.value.focusedItem as? HomeRowItem.Section)?.section?.key
        editor.open(scope, focused)
        state.update { it.copy(isEditingSections = true) }
    }

    fun stopEditing(state: MutableStateFlow<HomeUiState>) {
        if (!state.value.isEditingSections) return
        editor.close()
        val edited = editor.state.value
        state.update { before ->
            val sections = if (edited.offered.isEmpty()) before.sections else edited.sections
            val after = before.copy(isEditingSections = false, sections = sections)
            val index = after.currentItems.indexOfFirst { (it as? HomeRowItem.Section)?.section?.key == edited.focused?.key }
            if (index < 0) after else after.copy(focusedGameIndex = index)
        }
    }

    private suspend fun platformSets(
        systems: List<PlatformSystem>,
        installedOnly: Boolean
    ): Map<HomeSectionKey, HomeSectionSet> {
        val source = if (installedOnly) gameRepository.observePlayableList() else gameRepository.observeAllList()
        val games = source.firstOrNull().orEmpty()
        val counts = if (installedOnly) {
            games.groupingBy { it.platformId }.eachCount()
        } else {
            gameRepository.countsByPlatform()
        }
        val fans = fanLoader.load(systems, games)
        return systems.mapIndexed { index, system ->
            HomeSectionKey.platform(system.platform.slug, system.platform.fsSlug) to
                HomeSectionSet(system.memberIds.sumOf { counts[it] ?: 0 }, fans.bySystem[index])
        }.toMap()
    }
}

private val HomeUiState.offersOverview: Boolean
    get() = layoutKind.draws(HomeSectionKey.OVERVIEW) && !sections.isHidden(HomeSectionKey.OVERVIEW)
