package com.nendo.argosy.data.storage

import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.io.OutputStream

const val SAVE_ACCESS_NOT_PREPARED = "save folder access could not be prepared"

/**
 * Positional access to one file. A container reader needs a few kilobytes from scattered
 * offsets of a file that runs to gigabytes, which neither [FileAccessLayer.readBytes] nor
 * [FileAccessLayer.getInputStream] can express without reading everything up to the offset.
 */
interface SeekableFile : Closeable {
    val size: Long

    /**
     * Reads up to [length] bytes at [position] and returns how many landed, or -1 at the end
     * of the file. A short read is normal and callers that need exact bytes must loop.
     */
    fun read(position: Long, buffer: ByteArray, offset: Int = 0, length: Int = buffer.size): Int

    /**
     * Overwrites [length] bytes at [position]. Callers patch inside a file that already holds
     * the bytes they are replacing, so this never appends and never truncates.
     */
    fun write(position: Long, buffer: ByteArray, offset: Int = 0, length: Int = buffer.size)
}

data class FileInfo(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val isFile: Boolean,
    val size: Long,
    val lastModified: Long
) {
    val extension: String get() = name.substringAfterLast('.', "")
    val nameWithoutExtension: String get() = name.substringBeforeLast('.')
    val absolutePath: String get() = path
    val parent: String? get() = path.substringBeforeLast('/').takeIf { it != path && it.isNotEmpty() }
}

interface FileAccessLayer {

    // Query
    fun exists(path: String): Boolean
    fun isDirectory(path: String): Boolean
    fun isFile(path: String): Boolean
    fun length(path: String): Long
    fun lastModified(path: String): Long
    fun canRead(path: String): Boolean
    fun canWrite(path: String): Boolean

    // List
    fun listFiles(path: String): List<FileInfo>?

    // Union of alt-access, managed-access, and direct listings -- for Android/data paths
    // where per-UID mount views can return incomplete subsets.
    fun listFilesUnion(path: String): List<FileInfo>

    /**
     * True when some tier can enumerate the directory at [path], including when it is empty.
     * An empty [listFilesUnion] with this false means the device refused the listing, not that
     * the folder holds nothing.
     */
    fun isListable(path: String): Boolean

    // Create
    fun mkdirs(path: String): Boolean

    // Delete
    fun delete(path: String): Boolean
    fun deleteRecursively(path: String): Boolean

    // Read/Write
    fun readBytes(path: String): ByteArray?
    fun writeBytes(path: String, data: ByteArray): Boolean

    /**
     * Writes what [open] returns as the whole file at [path], through the tiers [writeBytes] tries.
     * On the direct and Android/data tiers a failed write leaves the file as it was. [open] is
     * called once for each tier tried, and every stream it returns is closed here.
     */
    fun writeFrom(path: String, open: () -> InputStream): Boolean
    fun getInputStream(path: String): InputStream?
    fun getOutputStream(path: String): OutputStream?

    /**
     * Opens [path] for positional access, trying the same tiers as [readBytes]. Returns null
     * when no tier can reach it, which for a restricted path is the device refusing rather
     * than the file being absent.
     */
    fun openSeekable(path: String, writable: Boolean): SeekableFile?

    // Copy
    fun copyFile(source: String, dest: String): Boolean
    fun copyDirectory(source: String, dest: String): Boolean

    /**
     * Moves the file at [source] onto [dest], replacing any file there. Atomic where both paths
     * sit on one volume that supports it. False leaves [dest] as it was.
     */
    fun move(source: String, dest: String): Boolean

    // Walk
    fun walk(path: String): Sequence<FileInfo>

    // Utilities
    fun isRestrictedPath(path: String): Boolean
    fun normalizeForDisplay(path: String): String
    fun externalStorageRoots(): List<String>

    /**
     * Names and sizes of the regular files directly inside [path]. Where Android/data is
     * mirrored, reads the real folder's listing without copying the files. Null when the folder
     * cannot be listed.
     */
    fun fileSizes(path: String): Map<String, Long>? =
        listFiles(path)?.filter { it.isFile }?.associate { it.name to it.size }

    // Escape hatch for third-party APIs requiring File
    fun getTransformedFile(path: String): File

    /**
     * The file at [path] to watch for another app's writes. Differs from [getTransformedFile] only
     * where that answers with a copy and the real file is reachable.
     */
    fun getLiveFile(path: String): File = getTransformedFile(path)

    /**
     * Makes the folders holding [paths] readable and writable before a save operation touches
     * them, through a root copy where the device has a root route. False when a mirrored copy of
     * Android/data could not be refreshed and holds stale bytes, and a caller about to overwrite a
     * save stops there.
     */
    fun prepareSaveAccess(vararg paths: String?): Boolean

    /**
     * [prepareSaveAccess] for folders that hold something other than saves: save states, BIOS
     * files, emulator settings. Opens the folders without moving them onto a root copy.
     */
    fun prepareFolderAccess(vararg paths: String?): Boolean = prepareSaveAccess(*paths)

    /**
     * Carries what an operation wrote under [paths] out to the real folders, where the device
     * keeps a mirrored copy of them, and reports whether every write landed. True and a
     * no-op everywhere else. Every save operation, and anything else that writes into another
     * app's Android/data, calls this once it has finished writing and fails the operation on false.
     */
    fun commitSaveAccess(vararg paths: String?): Boolean
}

/**
 * True only when the nearest listable folder above [path] holds no entry named like the next
 * component toward [path]. False when [path] exists, when no folder above it is listable, and
 * when that listing names the next component.
 */
fun FileAccessLayer.isProvenAbsent(path: String): Boolean {
    if (exists(path)) return false
    var child = File(path)
    while (true) {
        val parent = child.parentFile ?: return false
        if (isListable(parent.path)) {
            return listFilesUnion(parent.path).none { it.name.equals(child.name, ignoreCase = true) }
        }
        child = parent
    }
}

/**
 * True when both files can be read and their contents are equal.
 */
fun FileAccessLayer.holdSameBytes(first: String, second: String): Boolean {
    val bytes = readBytes(first) ?: return false
    return readBytes(second)?.contentEquals(bytes) == true
}
