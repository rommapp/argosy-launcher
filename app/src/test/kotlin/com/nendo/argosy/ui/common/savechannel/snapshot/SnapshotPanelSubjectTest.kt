package com.nendo.argosy.ui.common.savechannel.snapshot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SnapshotPanelSubjectTest {

    private fun tile(id: String, label: String = id) = SnapshotTileUi(
        channelId = id,
        label = label,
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
        snapshotId = 1,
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

    private val backup = SnapshotBackupUi(source = com.nendo.argosy.data.sync.snapshot.SnapshotSaveSource.ServerSave(7), fileName = "old.srm", savedAt = null, thumbnailUrl = null)

    private val open = SnapshotExpandedUi(
        channelId = "main",
        isMine = true,
        cards = listOf(card("a"), card("b")),
        isLoading = false,
        hasMore = true,
        focusIndex = 1
    )

    private val base = SnapshotViewState(
        isLoading = false,
        mine = listOf(tile("main", "Main"), tile("run")),
        backups = listOf(backup),
        community = listOf(tile("shared")),
        expanded = open
    )

    @Test
    fun `a focused save is the subject with its channel and its place in the list`() {
        val subject = snapshotPanelSubject(base.copy(stop = SnapshotStop.Cards))
        assertEquals(SnapshotPanelSubject.Save(card("b"), 1, "Main"), subject)
    }

    @Test
    fun `the load more row has no subject`() {
        assertNull(snapshotPanelSubject(base.copy(stop = SnapshotStop.Cards, expanded = open.copy(focusIndex = 2))))
    }

    @Test
    fun `a focused channel is the subject on either list`() {
        assertEquals(
            SnapshotPanelSubject.Channel(tile("run")),
            snapshotPanelSubject(base.copy(stop = SnapshotStop.MineTiles, mineIndex = 1))
        )
        assertEquals(
            SnapshotPanelSubject.Channel(tile("shared")),
            snapshotPanelSubject(base.copy(stop = SnapshotStop.CommunityTiles))
        )
    }

    @Test
    fun `a focused backup is the subject and a missing one is not`() {
        assertEquals(SnapshotPanelSubject.Backup(backup), snapshotPanelSubject(base.copy(stop = SnapshotStop.Backup(0))))
        assertNull(snapshotPanelSubject(base.copy(stop = SnapshotStop.Backup(4))))
    }

    @Test
    fun `the timeline and new playthrough rows have no subject`() {
        assertNull(snapshotPanelSubject(base.copy(stop = SnapshotStop.Timeline)))
        assertNull(snapshotPanelSubject(base.copy(stop = SnapshotStop.NewChannel)))
    }

    @Test
    fun `an open sheet keeps the subject it was opened from`() {
        val withSheet = base.copy(
            stop = SnapshotStop.Cards,
            channelMenu = SnapshotChannelMenuUi(channelId = "main", label = "Main", actions = emptyList())
        )
        assertEquals(SnapshotPanelSubject.Save(card("b"), 1, "Main"), snapshotPanelSubject(withSheet))
    }
}
