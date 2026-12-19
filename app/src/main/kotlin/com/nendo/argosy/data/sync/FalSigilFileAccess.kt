package com.nendo.argosy.data.sync

import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.SeekableFile
import com.nendo.sigil.SigilFileEntry
import com.nendo.sigil.SigilFolderFileAccess
import com.nendo.sigil.SigilReadable
import com.nendo.sigil.SigilStreamFileAccess
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sigil's file access over Argosy's [FileAccessLayer], so Sigil reaches Android/data through the
 * same tiers every other save operation uses. Callers still bracket a Sigil call with
 * [FileAccessLayer.prepareSaveAccess] and [FileAccessLayer.commitSaveAccess] on the save root.
 * Sigil reads every file through [open] and writes profile saves through [writeFrom], in pieces;
 * [whole] is the same access with files read and written whole.
 */
@Singleton
class FalSigilFileAccess @Inject constructor(private val fal: FileAccessLayer) :
    SigilStreamFileAccess, SigilFolderFileAccess {

    override fun list(root: String, path: String): List<SigilFileEntry>? {
        val dir = resolve(root, path)
        if (!fal.isDirectory(dir)) return null
        val entries = fal.listFilesUnion(dir)
        if (entries.isEmpty() && !fal.isListable(dir)) throw IOException("can't list $dir")
        return entries.mapNotNull { info ->
            when {
                info.isDirectory -> SigilFileEntry(info.name, true)
                info.isFile -> SigilFileEntry(info.name, false)
                else -> null
            }
        }
    }

    override fun read(root: String, path: String): ByteArray? = fal.readBytes(resolve(root, path))

    override fun write(root: String, path: String, data: ByteArray): Boolean {
        val target = resolve(root, path)
        if (!makeParent(target)) return false
        return fal.writeBytes(target, data)
    }

    override fun open(root: String, path: String): SigilReadable? =
        fal.openSeekable(resolve(root, path), writable = false)?.let(::SeekableReadable)

    override fun writeFrom(root: String, path: String, source: SigilReadable): Boolean {
        val target = resolve(root, path)
        if (!makeParent(target)) return false
        return fal.writeFrom(target) { ReadableStream(source) }
    }

    override fun remove(root: String, path: String): Boolean {
        val target = resolve(root, path.trimEnd('/'))
        return if (path.endsWith('/')) fal.deleteRecursively(target) else fal.delete(target)
    }

    override fun makeFolder(root: String, path: String): Boolean {
        val target = resolve(root, path)
        return fal.isDirectory(target) || fal.mkdirs(target)
    }

    val whole: SigilFolderFileAccess = object : SigilFolderFileAccess {
        override fun list(root: String, path: String) = this@FalSigilFileAccess.list(root, path)
        override fun read(root: String, path: String) = this@FalSigilFileAccess.read(root, path)
        override fun write(root: String, path: String, data: ByteArray) = this@FalSigilFileAccess.write(root, path, data)
        override fun remove(root: String, path: String) = this@FalSigilFileAccess.remove(root, path)
        override fun makeFolder(root: String, path: String) = this@FalSigilFileAccess.makeFolder(root, path)
    }

    private fun makeParent(target: String): Boolean {
        val parent = target.substringBeforeLast('/', "")
        return parent.isEmpty() || fal.isDirectory(parent) || fal.mkdirs(parent)
    }

    private fun resolve(root: String, path: String): String =
        if (path.isEmpty()) root.trimEnd('/') else "${root.trimEnd('/')}/$path"

    private class SeekableReadable(private val file: SeekableFile) : SigilReadable {
        override val size: Long get() = file.size
        override fun read(position: Long, buffer: ByteArray, offset: Int, length: Int): Int =
            file.read(position, buffer, offset, length)
        override fun close() = file.close()
    }
}

internal class ReadableStream(private val source: SigilReadable) : InputStream() {
    private var position = 0L

    override fun read(): Int {
        val one = ByteArray(1)
        return if (read(one, 0, 1) == 1) one[0].toInt() and 0xFF else -1
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val left = source.size - position
        if (left <= 0) return -1
        val read = source.read(position, buffer, offset, minOf(length.toLong(), left).toInt())
        if (read <= 0) throw IOException("source ended at byte $position of ${source.size}")
        position += read
        return read
    }
}
