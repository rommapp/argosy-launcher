package com.nendo.argosy.data.audiobook

import android.content.Context
import com.nendo.argosy.data.local.entity.AudiobookFileEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val FOLDER = "audiobooks"
private const val COVER = "cover"
private const val PART_SUFFIX = ".part"
private val UNSAFE = Regex("[^A-Za-z0-9_-]")

/**
 * The folder downloaded audiobooks are in: one folder per server, and one per book inside it.
 */
@Singleton
class AudiobookFolder(private val parent: () -> File) {
    @Inject
    constructor(@ApplicationContext context: Context) : this({ context.getExternalFilesDir(null) ?: context.filesDir })

    val root: File get() = File(parent(), FOLDER)

    fun of(serverId: String, itemId: String): File = File(File(root, safe(serverId)), safe(itemId))

    fun fileFor(file: AudiobookFileEntity): File =
        File(of(file.serverId, file.itemId), "${file.fileIndex}-${safe(file.ino)}")

    fun partFor(file: AudiobookFileEntity): File = fileFor(file).let { File(it.parentFile, it.name + PART_SUFFIX) }

    fun coverFor(serverId: String, itemId: String): File = File(of(serverId, itemId), COVER)

    /**
     * Deletes everything of a book. False when something of it is left.
     */
    fun delete(serverId: String, itemId: String): Boolean {
        val book = of(serverId, itemId)
        val isGone = book.deleteRecursively()
        book.parentFile?.takeIf { it.list()?.isEmpty() == true }?.delete()
        return isGone
    }

    private fun safe(name: String): String = name.replace(UNSAFE, "_")
}
