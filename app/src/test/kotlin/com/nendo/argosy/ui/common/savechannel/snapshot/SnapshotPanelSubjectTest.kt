package com.nendo.argosy.ui.common.savechannel.snapshot

import com.nendo.argosy.data.sync.snapshot.SnapshotSaveSource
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
        device = null,
        hasSnapshot = true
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

    private val backup = SnapshotBackupUi(SnapshotSaveSource.ServerSave(7), fileName = "old.srm", savedAt = null, thumbnailUrl = null)

    private val panel = SnapshotPanelUi(channelId = "main", card = card("b"), behindLatest = 1)

    private val base = SnapshotViewState(
        isLoading = false,
        mine = listOf(tile("main", "Main"), tile("run")),
        backups = listOf(backup),
        community = listOf(tile("shared")),
        panel = panel
    )

    @Test
    fun `a focused channel shows the save the panel has for it`() {
        assertEquals(SnapshotPanelSubject.Save(panel), snapshotPanelSubject(base))
    }

    @Test
    fun `the save stays while the panel's button is in focus`() {
        assertEquals(SnapshotPanelSubject.Save(panel), snapshotPanelSubject(SnapshotFocus.enterPanel(base)))
    }

    @Test
    fun `a channel never shows another channel's save`() {
        assertEquals(SnapshotPanelSubject.Channel(tile("run")), snapshotPanelSubject(base.copy(mineIndex = 1)))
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
    fun `the version, timeline and new channel rows have no subject`() {
        listOf(SnapshotStop.Version, SnapshotStop.Timeline, SnapshotStop.NewChannel).forEach {
            assertNull(snapshotPanelSubject(base.copy(stop = it)))
        }
    }

    @Test
    fun `an open sheet keeps the subject it was opened from`() {
        val withSheet = base.copy(
            channelMenu = SnapshotChannelMenuUi(channelId = "main", label = "Main", actions = emptyList())
        )
        assertEquals(SnapshotPanelSubject.Save(panel), snapshotPanelSubject(withSheet))
    }
}
