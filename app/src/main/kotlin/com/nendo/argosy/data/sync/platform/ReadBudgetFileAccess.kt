package com.nendo.argosy.data.sync.platform

import com.nendo.sigil.SigilFileAccess
import com.nendo.sigil.SigilFileEntry

/**
 * [inner] with a cap of [budgetBytes] on the bytes one Sigil call reads. The read that crosses
 * the cap returns null, which Sigil reports as an I/O error, and sets [exceeded]; every read after
 * it returns null without reaching [inner].
 */
class ReadBudgetFileAccess(
    private val inner: SigilFileAccess,
    private val budgetBytes: Long
) : SigilFileAccess {
    private var spent = 0L

    var exceeded = false
        private set

    override fun list(root: String, path: String): List<SigilFileEntry>? = inner.list(root, path)

    override fun read(root: String, path: String): ByteArray? {
        if (exceeded) return null
        val data = inner.read(root, path) ?: return null
        spent += data.size
        if (spent > budgetBytes) {
            exceeded = true
            return null
        }
        return data
    }

    override fun write(root: String, path: String, data: ByteArray): Boolean = inner.write(root, path, data)

    override fun remove(root: String, path: String): Boolean = inner.remove(root, path)

    companion object {
        const val IN_MEMORY_UNIT_BYTES = 256L * 1024 * 1024
    }
}
