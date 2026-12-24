package com.nendo.argosy.ui.common.savechannel.snapshot

import com.nendo.argosy.data.remote.romm.RomMSnapshot
import com.nendo.argosy.data.sync.snapshot.SnapshotChannelEntry
import com.nendo.argosy.data.sync.snapshot.SnapshotLibrary

internal class SnapshotLineage(
    private val mapper: SnapshotUiMapper,
    private val library: SnapshotLibrary,
    private val histories: Map<String, List<RomMSnapshot>>,
    private val parents: Map<Long, RomMSnapshot?> = emptyMap()
) {
    private class Placed(val entry: SnapshotChannelEntry, val snapshot: RomMSnapshot)

    private val entries: List<SnapshotChannelEntry> = library.mine + library.community

    fun entryOf(channelId: String): SnapshotChannelEntry? = entries.firstOrNull { it.channel.id == channelId }

    fun ownSaves(entry: SnapshotChannelEntry): List<RomMSnapshot> =
        histories[entry.channel.id] ?: listOfNotNull(entry.channel.current)

    fun cards(entry: SnapshotChannelEntry): List<SnapshotCardUi> =
        mapper.cards(entry, ownSaves(entry), library.deviceSnapshotId)

    fun isKnown(snapshotId: Long): Boolean = snapshotId in parents || find(snapshotId) != null

    fun panel(tile: SnapshotTileUi, pickedKey: String?): SnapshotPanelUi? {
        val entry = entryOf(tile.channelId) ?: return null
        val cards = cards(entry)
        val latest = cards.firstOrNull { it.isCurrent }
            ?: cards.firstOrNull { !it.isOlderClient && !it.isBranch }
            ?: cards.firstOrNull()
        val card = cards.firstOrNull { it.key == pickedKey } ?: latest ?: return null
        val own = ownSaves(entry)
        val snapshot = own.firstOrNull { it.id == card.snapshotId }
        val isLatest = card.key == latest?.key
        return SnapshotPanelUi(
            channelId = tile.channelId,
            card = card,
            core = snapshot?.save?.core ?: snapshot?.emulator,
            latest = latest.takeUnless { isLatest || snapshot == null },
            behindLatest = if (isLatest || snapshot == null) 0 else own.takeWhile { it.id != snapshot.id }.count { !it.isBranch },
            origin = snapshot?.let { originOf(entry, it) },
            states = snapshot?.let(mapper::stateThumbs).orEmpty()
        )
    }

    fun forkOf(entry: SnapshotChannelEntry): SnapshotForkUi? {
        val parent = ownSaves(entry).lastOrNull()?.parentSnapshotId?.let(::find) ?: return null
        if (parent.entry.channel.id == entry.channel.id) return null
        return SnapshotForkUi(parent.entry.channel.id, parent.entry.channel.label, cardOf(parent))
    }

    private fun originOf(entry: SnapshotChannelEntry, snapshot: RomMSnapshot): SnapshotOriginUi? {
        val parent = snapshot.parentSnapshotId?.let(::find) ?: return null
        val card = cardOf(parent)
        return if (parent.entry.channel.id == entry.channel.id) {
            SnapshotOriginUi.Continues(card)
        } else {
            SnapshotOriginUi.Forked(parent.entry.channel.label, card)
        }
    }

    private fun cardOf(placed: Placed): SnapshotCardUi =
        mapper.snapshotCard(placed.snapshot, placed.entry.channel, library.deviceSnapshotId)

    private fun find(snapshotId: Long): Placed? {
        entries.forEach { entry ->
            ownSaves(entry).firstOrNull { it.id == snapshotId }?.let { return Placed(entry, it) }
        }
        val fetched = parents[snapshotId] ?: return null
        return fetched.ownChannelId?.let(::entryOf)?.let { Placed(it, fetched) }
    }
}
