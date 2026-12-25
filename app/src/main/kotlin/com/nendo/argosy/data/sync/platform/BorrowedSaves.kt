package com.nendo.argosy.data.sync.platform

import com.nendo.argosy.data.sync.SaveBytes
import com.nendo.sigil.SigilFileAccess
import com.nendo.sigil.SigilFileEntry
import com.nendo.sigil.SigilSyncResult

internal class Collected(
    val result: SigilSyncResult,
    val bytes: SaveBytes?,
    val state: ByteArray = result.state,
    val isBorrowed: Boolean = false
)

internal object BorrowedSaves {

    fun idsIn(collected: SigilSyncResult): List<String> =
        if (collected.unitSize > 0L) emptyList() else collected.otherIds.map { it.id }

    fun collect(collectAccepting: (borrowedIds: List<String>) -> Collected): Collected {
        val own = collectAccepting(emptyList())
        val borrowed = idsIn(own.result)
        if (borrowed.isEmpty()) return own
        own.bytes?.release()
        val taken = collectAccepting(borrowed)
        return Collected(taken.result, taken.bytes, state = own.result.state, isBorrowed = true)
    }

    fun isLostAfter(restored: SigilSyncResult, collectOwn: () -> SigilSyncResult): Boolean {
        if (restored.otherIds.isEmpty()) return false
        val own = collectOwn()
        return own.unitSize <= 0L && idsIn(own).isEmpty()
    }
}

internal class TrialFileAccess(private val inner: SigilFileAccess) : SigilFileAccess {
    private val written = mutableMapOf<String, ByteArray>()
    private val removed = mutableSetOf<String>()

    override fun list(root: String, path: String): List<SigilFileEntry>? {
        val prefix = if (path.isEmpty()) "" else "$path/"
        val present = inner.list(root, path)
        val added = written.keys.filter { it.startsWith(prefix) }.map { file ->
            val below = file.removePrefix(prefix)
            SigilFileEntry(below.substringBefore('/'), isDirectory = '/' in below)
        }
        if (present == null && added.isEmpty()) return null
        return (present.orEmpty().filterNot { "$prefix${it.name}" in removed } + added).distinct()
    }

    override fun read(root: String, path: String): ByteArray? =
        written[path] ?: if (path in removed) null else inner.read(root, path)

    override fun write(root: String, path: String, data: ByteArray): Boolean {
        written[path] = data
        removed -= path
        return true
    }

    override fun remove(root: String, path: String): Boolean {
        val target = path.trimEnd('/')
        written -= target
        removed += target
        return true
    }
}
