package com.nendo.argosy.ui.common.savechannel.snapshot

import org.junit.Assert.assertEquals
import org.junit.Test

class SnapshotTimelineFocusTest {

    private fun tile(id: String) = SnapshotTileUi(
        channelId = id,
        label = id,
        thumbnailUrl = null,
        isOwn = true,
        isHardcore = false,
        isShared = false,
        ownerName = null,
        hasOnlyOlderSaves = false,
        isDeviceChannel = false,
        savedAt = null,
        device = null
    )

    private fun card(key: String) = SnapshotCardUi(
        key = key,
        snapshotId = 1L,
        saveId = null,
        savedAt = null,
        device = null,
        fileName = null,
        thumbnailUrl = null,
        isCurrent = false,
        isBranch = false,
        isPinned = false,
        isHardcore = false
    )

    private fun open(channelId: String, cards: Int, focusIndex: Int = 0) = SnapshotExpandedUi(
        channelId = channelId,
        isMine = true,
        cards = List(cards) { card("c$it") },
        isLoading = false,
        focusIndex = focusIndex
    )

    private val base = SnapshotViewState(
        isLoading = false,
        mine = listOf(tile("a"), tile("b"), tile("c")),
        stop = SnapshotStop.MineTiles
    )

    @Test
    fun `down from an open channel enters its first save`() {
        val state = base.copy(mineIndex = 1, expanded = open("b", cards = 2))
        val next = SnapshotFocus.moveVertical(state, 1)
        assertEquals(SnapshotStop.Cards, next.stop)
        assertEquals(0, next.expanded?.focusIndex)
    }

    @Test
    fun `down steps through the saves of the open channel`() {
        val state = base.copy(stop = SnapshotStop.Cards, mineIndex = 1, expanded = open("b", cards = 2))
        val next = SnapshotFocus.moveVertical(state, 1)
        assertEquals(SnapshotStop.Cards, next.stop)
        assertEquals(1, next.expanded?.focusIndex)
    }

    @Test
    fun `down from the last save reaches the channel below`() {
        val state = base.copy(stop = SnapshotStop.Cards, mineIndex = 1, expanded = open("b", cards = 2, focusIndex = 1))
        val next = SnapshotFocus.moveVertical(state, 1)
        assertEquals(SnapshotStop.MineTiles, next.stop)
        assertEquals(2, next.mineIndex)
    }

    @Test
    fun `up from the first save returns to its channel`() {
        val state = base.copy(stop = SnapshotStop.Cards, mineIndex = 1, expanded = open("b", cards = 2))
        val next = SnapshotFocus.moveVertical(state, -1)
        assertEquals(SnapshotStop.MineTiles, next.stop)
        assertEquals(1, next.mineIndex)
    }

    @Test
    fun `up from the channel below lands on the last save`() {
        val state = base.copy(mineIndex = 2, expanded = open("b", cards = 2))
        val next = SnapshotFocus.moveVertical(state, -1)
        assertEquals(SnapshotStop.Cards, next.stop)
        assertEquals(1, next.expanded?.focusIndex)
    }

    @Test
    fun `up from the open channel reaches the channel above`() {
        val state = base.copy(mineIndex = 1, expanded = open("b", cards = 2))
        val next = SnapshotFocus.moveVertical(state, -1)
        assertEquals(SnapshotStop.MineTiles, next.stop)
        assertEquals(0, next.mineIndex)
    }

    @Test
    fun `a closed channel moves row to row`() {
        val next = SnapshotFocus.moveVertical(base.copy(mineIndex = 0), 1)
        assertEquals(SnapshotStop.MineTiles, next.stop)
        assertEquals(1, next.mineIndex)
    }

    @Test
    fun `an open channel with no saves is passed like a closed one`() {
        val state = base.copy(mineIndex = 1, expanded = open("b", cards = 0))
        val next = SnapshotFocus.moveVertical(state, 1)
        assertEquals(SnapshotStop.MineTiles, next.stop)
        assertEquals(2, next.mineIndex)
    }

    @Test
    fun `left from a save returns to its channel and right does not move`() {
        val state = base.copy(stop = SnapshotStop.Cards, mineIndex = 1, expanded = open("b", cards = 2, focusIndex = 1))
        val left = SnapshotFocus.moveHorizontal(state, -1)
        assertEquals(SnapshotStop.MineTiles, left.stop)
        assertEquals(1, left.mineIndex)
        assertEquals(state, SnapshotFocus.moveHorizontal(state, 1))
    }

    @Test
    fun `right from an open channel enters its saves`() {
        val state = base.copy(mineIndex = 1, expanded = open("b", cards = 2, focusIndex = 1))
        val next = SnapshotFocus.moveHorizontal(state, 1)
        assertEquals(SnapshotStop.Cards, next.stop)
        assertEquals(0, next.expanded?.focusIndex)
    }

    @Test
    fun `the focused save is the scroll target`() {
        val state = base.copy(stop = SnapshotStop.Cards, mineIndex = 1, expanded = open("b", cards = 2, focusIndex = 1))
        val keys = snapshotListKeys(state)
        assertEquals(5, keys.size)
        assertEquals(3, keys.indexOf(snapshotFocusedKey(state)))
    }
}
