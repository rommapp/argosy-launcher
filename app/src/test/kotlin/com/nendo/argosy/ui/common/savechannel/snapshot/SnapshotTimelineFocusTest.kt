package com.nendo.argosy.ui.common.savechannel.snapshot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SnapshotTimelineFocusTest {

    private fun tile(id: String, hasSnapshot: Boolean = true) = SnapshotTileUi(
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
        device = null,
        hasSnapshot = hasSnapshot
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

    private val base = SnapshotViewState(
        isLoading = false,
        mine = listOf(tile("a"), tile("b"), tile("empty", hasSnapshot = false)),
        community = listOf(tile("shared")),
        stop = SnapshotStop.MineTiles
    )

    private fun list(cards: Int, focusIndex: Int = 0, hasMore: Boolean = false, fork: SnapshotForkUi? = null) = SnapshotPastSavesUi(
        channelId = "a", label = "a", cards = List(cards) { card("c$it") }, fork = fork, isLoading = false, hasMore = hasMore, focusIndex = focusIndex
    )

    @Test
    fun `up and down go channel by channel and wrap`() {
        assertEquals(1, SnapshotFocus.moveVertical(base, 1).mineIndex)
        val shared = SnapshotFocus.moveVertical(base.copy(mineIndex = 2), 1)
        assertEquals(SnapshotStop.CommunityTiles, shared.stop)
        assertEquals(SnapshotStop.MineTiles, SnapshotFocus.moveVertical(shared, 1).stop)
    }

    @Test
    fun `the version row is above the timeline and only there with a version to name`() {
        val named = base.copy(versionName = "USA", showsTimeline = true)

        assertEquals(listOf(SnapshotStop.Version, SnapshotStop.Timeline, SnapshotStop.MineTiles), named.stops.take(3))
        assertEquals(listOf("version", "timeline"), snapshotListKeys(named).take(2))
        assertEquals(SnapshotStop.Timeline, base.copy(showsTimeline = true).stops.first())
    }

    @Test
    fun `picking a save closes the list and puts focus on the panel's button`() {
        val next = SnapshotFocus.pick(base.copy(pastSaves = list(cards = 3, focusIndex = 2)), "a", card("c2"))

        assertNull(next.pastSaves)
        assertEquals(SnapshotStop.PanelButton, next.stop)
        assertEquals(SnapshotPickUi("a", "c2"), next.picked)
        assertEquals("a", next.focusedTile?.channelId)
    }

    @Test
    fun `picking a save of another channel moves the list behind to it`() {
        val next = SnapshotFocus.pick(base.copy(pastSaves = list(cards = 1)), "shared", card("c0"))

        assertEquals(SnapshotStop.PanelButton, next.stop)
        assertEquals("shared", next.focusedTile?.channelId)
    }

    @Test
    fun `leaving the button returns to the channel with the save still picked`() {
        val onButton = SnapshotFocus.pick(base.copy(mineIndex = 1), "b", card("c1"))

        val back = SnapshotFocus.leavePanel(onButton)

        assertEquals(SnapshotStop.MineTiles, back.stop)
        assertEquals(1, back.mineIndex)
        assertEquals(SnapshotPickUi("b", "c1"), back.picked)
        assertEquals(back, SnapshotFocus.moveHorizontal(onButton, -1))
        assertEquals(onButton, SnapshotFocus.moveVertical(onButton, 1))
    }

    @Test
    fun `moving to another channel drops the picked save`() {
        val picked = SnapshotFocus.leavePanel(SnapshotFocus.pick(base, "a", card("c1")))

        val other = SnapshotFocus.moveVertical(picked, 1)

        assertNull(other.picked)
        assertNull(SnapshotFocus.moveVertical(other, -1).picked)
    }

    @Test
    fun `right reaches the button only on a channel with saves`() {
        assertEquals(SnapshotStop.PanelButton, SnapshotFocus.moveHorizontal(base, 1).stop)
        assertEquals(SnapshotStop.MineTiles, SnapshotFocus.moveHorizontal(base.copy(mineIndex = 2), 1).stop)
    }

    @Test
    fun `the past saves cursor includes the fork row and wraps once everything is loaded`() {
        val fork = SnapshotForkUi("shared", "shared", card("parent"))
        val atLast = base.copy(pastSaves = list(cards = 2, focusIndex = 1, fork = fork))

        val onFork = SnapshotFocus.moveOverlay(atLast, 1)

        assertEquals(true, onFork.pastSaves?.isForkFocused)
        assertEquals(0, SnapshotFocus.moveOverlay(onFork, 1).pastSaves?.focusIndex)
    }

    @Test
    fun `the past saves cursor stops at the end while older saves are still to come`() {
        val atLast = base.copy(pastSaves = list(cards = 2, focusIndex = 1, hasMore = true))

        assertEquals(1, SnapshotFocus.moveOverlay(atLast, 1).pastSaves?.focusIndex)
        assertEquals(0, SnapshotFocus.moveOverlay(base.copy(pastSaves = list(cards = 2, hasMore = true)), -1).pastSaves?.focusIndex)
    }

    @Test
    fun `the channel stays the scroll target while its button is in focus`() {
        val onButton = SnapshotFocus.enterPanel(base.copy(mineIndex = 1))

        assertEquals(snapshotFocusedKey(base.copy(mineIndex = 1)), snapshotFocusedKey(onButton))
    }
}
