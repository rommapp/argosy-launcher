package com.nendo.argosy.data.sync.snapshot

data class SaveHashes(val contentHash: String, val identityHash: String) {
    fun sameSaveAs(other: SaveHashes): Boolean =
        identityHash == other.identityHash || contentHash == other.contentHash
}

data class SnapshotPoint(val id: Long, val save: SaveHashes?, val byChoice: Boolean = false)

/**
 * One snapshot's states for the core this device runs, as slot to content hash. [slots] is null
 * when they could not be read, which never matches the live states.
 */
data class StatesPoint(
    val id: Long,
    val slots: Map<String, String>?,
    val hasSave: Boolean = false,
    val byChoice: Boolean = false
)

sealed class SnapshotAction {
    data object Nothing : SnapshotAction()
    data class Push(val expectedCurrentId: Long?, val parentSnapshotId: Long? = null) : SnapshotAction()
    data class Download(val snapshotId: Long) : SnapshotAction()
    data class Adopt(val snapshotId: Long) : SnapshotAction()
    data class Conflict(val currentId: Long) : SnapshotAction()
}

/**
 * The spec's decide table for one channel, from [held] (last pushed or applied here), [current] (the
 * server's) and [local] (on disk). A missing local save is refilled, never pushed as empty; a
 * restored [SnapshotPoint.byChoice] is kept while clean and pushed on top of current once played.
 * A local save equal to current adopts it, and every push names [held] as its parent.
 */
object SnapshotDecision {
    fun decide(held: SnapshotPoint?, current: SnapshotPoint?, local: SaveHashes?): SnapshotAction {
        if (current == null) {
            return if (local != null) {
                SnapshotAction.Push(expectedCurrentId = null, parentSnapshotId = held?.id)
            } else {
                SnapshotAction.Nothing
            }
        }
        if (held == null) {
            return when {
                local == null -> SnapshotAction.Download(current.id)
                current.save != null && local.sameSaveAs(current.save) -> SnapshotAction.Adopt(current.id)
                else -> SnapshotAction.Conflict(current.id)
            }
        }
        val dirty = local != null && (held.save == null || !local.sameSaveAs(held.save))
        return when {
            local == null && held.byChoice && held.save != null -> SnapshotAction.Download(held.id)
            local == null && held.id == current.id && current.save != null -> SnapshotAction.Download(current.id)
            held.id == current.id -> if (dirty) SnapshotAction.Push(current.id, parentSnapshotId = held.id) else SnapshotAction.Nothing
            held.byChoice -> if (dirty) SnapshotAction.Push(current.id, parentSnapshotId = held.id) else SnapshotAction.Nothing
            dirty && local != null && current.save != null && local.sameSaveAs(current.save) -> SnapshotAction.Adopt(current.id)
            dirty -> SnapshotAction.Conflict(current.id)
            else -> SnapshotAction.Download(current.id)
        }
    }

    /**
     * The same table for a game with no save on this device and none held, where the states are the
     * progress. [local] is the live states as slot to content hash. States are replaced unasked only
     * by a snapshot that holds every one of them, or when they are unchanged since [held].
     */
    fun decideStates(held: StatesPoint?, current: StatesPoint?, local: Map<String, String>): SnapshotAction {
        if (current == null) {
            return if (local.isEmpty()) SnapshotAction.Nothing else SnapshotAction.Push(null, parentSnapshotId = held?.id)
        }
        val currentSlots = current.slots.orEmpty()
        if (held == null) {
            return when {
                local.isEmpty() -> SnapshotAction.Download(current.id)
                current.hasSave && local.isNotHeldBy(currentSlots) -> SnapshotAction.Conflict(current.id)
                current.hasSave -> SnapshotAction.Download(current.id)
                local == currentSlots -> SnapshotAction.Adopt(current.id)
                currentSlots.isEmpty() -> SnapshotAction.Push(current.id, parentSnapshotId = current.id)
                local.isNotHeldBy(currentSlots) -> SnapshotAction.Conflict(current.id)
                else -> SnapshotAction.Download(current.id)
            }
        }
        val dirty = local.isNotEmpty() && local != held.slots
        return when {
            held.id == current.id -> when {
                dirty -> SnapshotAction.Push(current.id, parentSnapshotId = held.id)
                local.isEmpty() && currentSlots.isNotEmpty() -> SnapshotAction.Download(current.id)
                else -> SnapshotAction.Nothing
            }
            held.byChoice -> when {
                dirty -> SnapshotAction.Push(current.id, parentSnapshotId = held.id)
                local.isEmpty() && !held.slots.isNullOrEmpty() -> SnapshotAction.Download(held.id)
                else -> SnapshotAction.Nothing
            }
            dirty && local == currentSlots -> SnapshotAction.Adopt(current.id)
            dirty -> SnapshotAction.Conflict(current.id)
            else -> SnapshotAction.Download(current.id)
        }
    }

    private fun Map<String, String>.isNotHeldBy(bank: Map<String, String>): Boolean =
        any { (slot, hash) -> bank[slot] != hash }
}
