package com.nendo.argosy.ui.gamesview

enum class GamesViewDirection { UP, DOWN, LEFT, RIGHT }

enum class GamesViewConfirm { GAME, SWITCHER, SEARCH, FILTER, ACTION, VIEW, CONSUMED }

const val GAMES_VIEW_MIN_JUMP_LABELS = 2

/**
 * What the navigator reads and drives on the screen that owns a games view. [moveGames] moves
 * focus among the games and returns false at an edge; [jumpTo] moves it to the first game of a
 * jump label. The `has` flags say which stops the host's header draws.
 */
interface GamesViewNavHost {
    var focus: GamesViewFocus
    val jumpLabels: List<String>
    val currentJumpLabel: String
    val hasSwitcher: Boolean
    val hasViewButton: Boolean get() = true
    val hasActionButton: Boolean get() = false
    val hasFilterButtons: Boolean get() = false
    fun moveGames(direction: GamesViewDirection): Boolean
    fun jumpTo(label: String)
}

/**
 * Focus travel between the games, the jump list on their left and the header stops above them.
 * One implementation for every screen that hosts a games view.
 */
class GamesViewNavigator(private val host: GamesViewNavHost) {

    private val jumpListShown: Boolean
        get() = host.jumpLabels.size >= GAMES_VIEW_MIN_JUMP_LABELS

    private val headerStops: List<GamesViewRegion>
        get() = buildList {
            if (host.hasSwitcher) add(GamesViewRegion.SWITCHER)
            if (host.hasFilterButtons) {
                add(GamesViewRegion.SEARCH_BUTTON)
                add(GamesViewRegion.FILTER_BUTTON)
            }
            if (host.hasActionButton) add(GamesViewRegion.ACTION_BUTTON)
            if (host.hasViewButton) add(GamesViewRegion.VIEW_BUTTON)
        }

    /**
     * Moves focus one step. False when the press belongs to the app, as Left past the jump list
     * does.
     */
    fun move(direction: GamesViewDirection): Boolean = when (host.focus.region) {
        GamesViewRegion.GAMES -> moveFromGames(direction)
        GamesViewRegion.JUMP_LIST -> moveOnJumpList(direction)
        GamesViewRegion.SWITCHER,
        GamesViewRegion.SEARCH_BUTTON,
        GamesViewRegion.FILTER_BUTTON,
        GamesViewRegion.ACTION_BUTTON,
        GamesViewRegion.VIEW_BUTTON -> moveOnHeader(direction)
    }

    fun confirm(): GamesViewConfirm = when (host.focus.region) {
        GamesViewRegion.GAMES -> GamesViewConfirm.GAME
        GamesViewRegion.SWITCHER -> GamesViewConfirm.SWITCHER
        GamesViewRegion.SEARCH_BUTTON -> GamesViewConfirm.SEARCH
        GamesViewRegion.FILTER_BUTTON -> GamesViewConfirm.FILTER
        GamesViewRegion.ACTION_BUTTON -> GamesViewConfirm.ACTION
        GamesViewRegion.VIEW_BUTTON -> GamesViewConfirm.VIEW
        GamesViewRegion.JUMP_LIST -> {
            focusGames()
            GamesViewConfirm.CONSUMED
        }
    }

    /**
     * Returns focus to the games. False when it was already there.
     */
    fun back(): Boolean {
        if (host.focus.onGames) return false
        focusGames()
        return true
    }

    fun focusGames() {
        if (!host.focus.onGames) host.focus = host.focus.copy(region = GamesViewRegion.GAMES)
    }

    private fun moveFromGames(direction: GamesViewDirection): Boolean {
        if (host.moveGames(direction)) return true
        return when (direction) {
            GamesViewDirection.LEFT -> enterJumpList()
            GamesViewDirection.UP -> enterHeader()
            GamesViewDirection.RIGHT, GamesViewDirection.DOWN -> false
        }
    }

    private fun enterHeader(): Boolean {
        val region = headerStops.firstOrNull() ?: return false
        host.focus = host.focus.copy(region = region)
        return true
    }

    private fun enterJumpList(): Boolean {
        if (!jumpListShown) return false
        val index = host.jumpLabels.indexOf(host.currentJumpLabel).coerceAtLeast(0)
        host.focus = GamesViewFocus(GamesViewRegion.JUMP_LIST, index)
        return true
    }

    private fun moveOnJumpList(direction: GamesViewDirection): Boolean = when (direction) {
        GamesViewDirection.UP -> stepJumpList(-1)
        GamesViewDirection.DOWN -> stepJumpList(1)
        GamesViewDirection.RIGHT -> {
            focusGames()
            true
        }
        GamesViewDirection.LEFT -> false
    }

    private fun stepJumpList(delta: Int): Boolean {
        val labels = host.jumpLabels
        if (labels.isEmpty()) {
            focusGames()
            return true
        }
        val current = host.focus.jumpIndex.coerceIn(0, labels.lastIndex)
        val target = (current + delta).coerceIn(0, labels.lastIndex)
        if (target == current) return true
        host.jumpTo(labels[target])
        host.focus = GamesViewFocus(GamesViewRegion.JUMP_LIST, target)
        return true
    }

    private fun moveOnHeader(direction: GamesViewDirection): Boolean {
        val stops = headerStops
        val position = stops.indexOf(host.focus.region)
        return when (direction) {
            GamesViewDirection.DOWN -> {
                focusGames()
                true
            }
            GamesViewDirection.UP -> true
            GamesViewDirection.RIGHT -> {
                stops.getOrNull(position + 1)?.let { host.focus = host.focus.copy(region = it) }
                true
            }
            GamesViewDirection.LEFT -> {
                val previous = stops.getOrNull(position - 1) ?: return false
                host.focus = host.focus.copy(region = previous)
                true
            }
        }
    }
}
