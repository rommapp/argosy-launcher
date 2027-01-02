package com.nendo.argosy.data.audiobook

import android.content.Context
import com.nendo.argosy.data.local.dao.AudiobookDownloadDao
import com.nendo.argosy.data.local.entity.AudiobookDownloadEntity
import com.nendo.argosy.data.local.entity.AudiobookFileEntity
import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import com.nendo.argosy.util.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "AudiobookFolder"
private const val FOLDER = "audiobooks"
private const val COVER = "cover"
private const val PART_SUFFIX = ".part"
private const val WRITE_PROBE = ".argosy"
private val UNSAFE = Regex("[^A-Za-z0-9_-]")

/**
 * Where downloaded audiobooks are. New ones go in the folder the player chose, or on internal
 * storage, with one folder per server and one per book inside it. A book keeps its own folder when
 * the choice changes.
 */
@Singleton
class AudiobookFolder(
    private val internal: () -> File,
    private val chosen: suspend () -> String? = { null },
    private val stored: suspend () -> List<AudiobookDownloadEntity> = { emptyList() }
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        preferences: StoragePreferencesRepository,
        downloads: AudiobookDownloadDao
    ) : this(
        internal = { context.getExternalFilesDir(null) ?: context.filesDir },
        chosen = { preferences.preferences.first().audiobookStoragePath },
        stored = downloads::getAll
    )

    val internalRoot: File get() = File(internal(), FOLDER)

    suspend fun root(): File = chosen()?.let(::File) ?: internalRoot

    suspend fun bookFolders(): List<File> = stored().map(::of)

    fun bookFolder(root: File, serverId: String, itemId: String): File = File(File(root, safe(serverId)), safe(itemId))

    fun of(download: AudiobookDownloadEntity): File =
        download.folder?.let(::File) ?: bookFolder(internalRoot, download.serverId, download.itemId)

    fun fileIn(folder: File, file: AudiobookFileEntity): File = File(folder, "${file.fileIndex}-${safe(file.ino)}")

    fun partIn(folder: File, file: AudiobookFileEntity): File =
        fileIn(folder, file).let { File(folder, it.name + PART_SUFFIX) }

    fun coverIn(folder: File): File = File(folder, COVER)

    fun isWritable(root: File): Boolean {
        val probe = File(root, WRITE_PROBE)
        return try {
            (root.isDirectory || root.mkdirs()) && (probe.createNewFile() || probe.exists())
        } catch (_: IOException) {
            false
        } finally {
            probe.delete()
        }
    }

    /**
     * Puts everything of a book in [to]. What is in [from] stays when it had to be copied, for the
     * caller to delete. False when nothing has changed.
     */
    fun place(from: File, to: File): Boolean {
        val source = from.canonicalFile
        val target = to.canonicalFile
        if (target.startsWith(source) || source.startsWith(target)) return false
        if (to.exists() && !to.deleteRecursively()) return false
        val parent = to.parentFile ?: return false
        if (!parent.isDirectory && !parent.mkdirs()) return false
        if (from.renameTo(to)) return true
        return try {
            from.copyRecursively(to, overwrite = true)
        } catch (e: IOException) {
            Logger.warn(TAG, "A book was not copied: ${e.javaClass.simpleName}")
            to.deleteRecursively()
            false
        }
    }

    /**
     * Deletes a book's folder, and its server's folder after the last book. False when something is left.
     */
    fun delete(folder: File): Boolean {
        val isGone = folder.deleteRecursively()
        folder.parentFile?.takeIf { it.list()?.isEmpty() == true }?.delete()
        return isGone
    }

    private fun safe(name: String): String = name.replace(UNSAFE, "_")
}
