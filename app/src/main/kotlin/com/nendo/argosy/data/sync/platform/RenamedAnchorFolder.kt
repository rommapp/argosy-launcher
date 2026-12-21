package com.nendo.argosy.data.sync.platform

import com.nendo.sigil.SigilFileAccess
import com.nendo.sigil.SigilFileEntry
import com.nendo.sigil.SigilFolderFileAccess
import com.nendo.sigil.SigilReadable
import com.nendo.sigil.SigilStreamFileAccess

/**
 * A folder an emulator's settings name in place of one of its layout's anchor folders, such as a
 * Cemu MLC folder outside `mlc01` or a Dolphin NAND root outside `Wii`.
 */
object RenamedAnchorFolder {

    /**
     * The save root handed to Sigil for such a folder. [RenamedAnchorAccess] maps it back.
     */
    const val SIGIL_ROOT = "/renamed-anchor-root"

    /**
     * The path inside the folder for [relative], a path under [SIGIL_ROOT] in the layout's own
     * terms, or null when [relative] lies outside [anchor].
     */
    fun inside(relative: String, anchor: String): String? = when {
        relative == anchor -> ""
        relative.startsWith("$anchor/") -> relative.substring(anchor.length + 1)
        else -> null
    }
}

/**
 * [delegate] over [folder], presented to Sigil as a root that holds it as [anchor]. Nothing
 * outside the anchor is listed, read, written or removed.
 */
open class RenamedAnchorAccess(
    private val delegate: SigilFileAccess,
    protected val folder: String,
    protected val anchor: String
) : SigilFolderFileAccess {

    override fun list(root: String, path: String): List<SigilFileEntry>? {
        if (path.isEmpty()) return listOf(SigilFileEntry(anchor, true))
        return inFolder(path)?.let { delegate.list(folder, it) }
    }

    override fun read(root: String, path: String): ByteArray? =
        inFolder(path)?.let { delegate.read(folder, it) }

    override fun write(root: String, path: String, data: ByteArray): Boolean =
        inFolder(path)?.let { delegate.write(folder, it, data) } ?: false

    override fun remove(root: String, path: String): Boolean =
        inFolder(path)?.takeIf { it.isNotEmpty() }?.let { delegate.remove(folder, it) } ?: false

    override fun makeFolder(root: String, path: String): Boolean {
        val inside = inFolder(path) ?: return false
        if (inside.isEmpty()) return true
        return (delegate as? SigilFolderFileAccess)?.makeFolder(folder, inside) ?: false
    }

    protected fun inFolder(path: String): String? = RenamedAnchorFolder.inside(path, anchor)
}

/**
 * [RenamedAnchorAccess] over a [SigilStreamFileAccess], which reads and writes in pieces too.
 */
class RenamedAnchorStreamAccess(
    private val stream: SigilStreamFileAccess,
    folder: String,
    anchor: String
) : RenamedAnchorAccess(stream, folder, anchor), SigilStreamFileAccess {

    override fun open(root: String, path: String): SigilReadable? =
        inFolder(path)?.let { stream.open(folder, it) }

    override fun writeFrom(root: String, path: String, source: SigilReadable): Boolean =
        inFolder(path)?.let { stream.writeFrom(folder, it, source) } ?: false
}
