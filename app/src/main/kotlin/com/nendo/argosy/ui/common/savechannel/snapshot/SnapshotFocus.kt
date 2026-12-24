package com.nendo.argosy.ui.common.savechannel.snapshot

internal object SnapshotFocus {

    fun clampStop(state: SnapshotViewState, stop: SnapshotStop): SnapshotStop {
        if (stop == SnapshotStop.PanelButton) {
            return if (state.focusedTile?.hasSaves == true) stop else clampStop(state, state.panelStop)
        }
        val stops = state.stops
        if (stops.isEmpty() || stop in stops) return stop
        if (stop is SnapshotStop.Backup && state.backups.isNotEmpty()) {
            return SnapshotStop.Backup(stop.index.coerceAtMost(state.backups.lastIndex))
        }
        return stops.firstOrNull { it == SnapshotStop.MineTiles } ?: stops.first()
    }

    private fun tileIndex(state: SnapshotViewState): Int = when (state.listStop) {
        SnapshotStop.MineTiles -> state.mineIndex
        SnapshotStop.CommunityTiles -> state.communityIndex
        else -> NO_TILE
    }

    /**
     * Focuses a row of the list. The save picked in one channel is dropped on the way to another.
     */
    fun focusRow(state: SnapshotViewState, row: SnapshotStop, tileIndex: Int = NO_TILE): SnapshotViewState {
        val next = when (row) {
            SnapshotStop.MineTiles -> state.copy(stop = row, mineIndex = tileIndex)
            SnapshotStop.CommunityTiles -> state.copy(stop = row, communityIndex = tileIndex)
            else -> state.copy(stop = row)
        }
        val tile = next.focusedTile ?: return next
        return if (next.picked == null || next.picked.channelId == tile.channelId) next else next.copy(picked = null)
    }

    fun focusChannel(state: SnapshotViewState, channelId: String): SnapshotViewState {
        val mineIndex = state.mine.indexOfFirst { it.channelId == channelId }
        if (mineIndex >= 0) return focusRow(state, SnapshotStop.MineTiles, mineIndex)
        val communityIndex = state.community.indexOfFirst { it.channelId == channelId }
        return if (communityIndex >= 0) focusRow(state, SnapshotStop.CommunityTiles, communityIndex) else state
    }

    /**
     * Up and down through one row per channel, with the backups between the player's channels and
     * the community's. The panel's button holds focus until left.
     */
    fun moveVertical(state: SnapshotViewState, delta: Int): SnapshotViewState {
        if (state.stop == SnapshotStop.PanelButton) return state
        val rows = state.stops.flatMap { stop ->
            when (stop) {
                SnapshotStop.MineTiles -> state.mine.indices.map { stop to it }
                SnapshotStop.CommunityTiles -> state.community.indices.map { stop to it }
                else -> listOf(stop to NO_TILE)
            }
        }
        if (rows.isEmpty()) return state
        val current = rows.indexOf(state.stop to tileIndex(state)).coerceAtLeast(0)
        val (row, index) = rows[(current + delta).mod(rows.size)]
        return focusRow(state, row, index)
    }

    /**
     * Right from a channel with saves reaches the panel's button, and left returns to the channel.
     */
    fun moveHorizontal(state: SnapshotViewState, delta: Int): SnapshotViewState = when {
        delta < 0 -> leavePanel(state)
        state.stop != SnapshotStop.PanelButton && state.focusedTile?.hasSaves == true -> enterPanel(state)
        else -> state
    }

    fun enterPanel(state: SnapshotViewState): SnapshotViewState =
        state.copy(stop = SnapshotStop.PanelButton, panelStop = state.listStop)

    fun leavePanel(state: SnapshotViewState): SnapshotViewState = state.copy(stop = state.listStop)

    /**
     * Closes the list of past saves with [card] picked: its channel shows it in the panel, and the
     * panel's button is in focus.
     */
    fun pick(state: SnapshotViewState, channelId: String, card: SnapshotCardUi): SnapshotViewState {
        val onChannel = focusChannel(state.copy(pastSaves = null), channelId)
        return enterPanel(onChannel).copy(picked = SnapshotPickUi(channelId, card.key))
    }

    fun moveOverlay(state: SnapshotViewState, delta: Int): SnapshotViewState {
        state.copyPicker?.let { picker ->
            if (picker.rowCount == 0) return state
            return state.copy(copyPicker = picker.copy(focusIndex = (picker.focusIndex + delta).mod(picker.rowCount)))
        }
        state.channelMenu?.let { menu ->
            if (menu.actions.isEmpty()) return state
            return state.copy(channelMenu = menu.copy(focusIndex = (menu.focusIndex + delta).mod(menu.actions.size)))
        }
        state.pastSaves?.let { open -> return state.copy(pastSaves = movePastSaves(open, delta)) }
        state.detail?.let { detail ->
            if (detail.actions.isEmpty()) return state
            if (!detail.hasActivate) {
                return state.copy(detail = detail.copy(focusIndex = (detail.focusIndex + delta).mod(detail.actions.size)))
            }
            val column = detail.actions.size - 1
            if (detail.focusIndex == 0 || column == 0) return state
            return state.copy(detail = detail.copy(focusIndex = 1 + (detail.focusIndex - 1 + delta).mod(column)))
        }
        return state
    }

    private fun movePastSaves(open: SnapshotPastSavesUi, delta: Int): SnapshotPastSavesUi {
        if (open.rowCount == 0) return open
        val target = open.focusIndex + delta
        val next = if (open.hasMore) target.coerceIn(0, open.rowCount - 1) else target.mod(open.rowCount)
        return open.copy(focusIndex = next)
    }

    /**
     * Left and right between a detail sheet's Apply button and the column of its other actions.
     */
    fun moveDetailColumn(state: SnapshotViewState, delta: Int): SnapshotViewState {
        val detail = state.detail?.takeIf { it.hasActivate && it.actions.size > 1 } ?: return state
        if (state.channelMenu != null || state.copyPicker != null) return state
        val next = when {
            delta < 0 -> 0
            detail.focusIndex == 0 -> 1
            else -> detail.focusIndex
        }
        return state.copy(detail = detail.copy(focusIndex = next))
    }

    private const val NO_TILE = -1
}
