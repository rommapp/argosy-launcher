package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.storage.AtomicFiles
import java.io.File
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

/**
 * Keeps one match's agreed saves in [folder]. A save counts from the moment its file has its final
 * name.
 */
class AgreedSaveFiles(private val folder: File) : AgreedSaves {

    override val decidedFrame: Long? get() = framesOf(DECIDED).maxOrNull()

    override val preparedFrames: List<Long>
        get() {
            val decided = decidedFrame ?: -1L
            return framesOf(PREPARED).filter { it > decided }.sorted()
        }

    fun decidedSave(): ByteArray? = decidedFrame?.let { file(DECIDED, it).readBytes() }

    fun preparedSave(frame: Long): ByteArray? = file(PREPARED, frame).takeIf(File::isFile)?.readBytes()

    override fun prepare(moment: SaveMoment) = write(file(PREPARED, moment.frame), moment.save)

    override fun decide(moment: SaveMoment) {
        write(file(DECIDED, moment.frame), moment.save)
        clean()
    }

    override fun decidePrepared(frame: Long) {
        if (!file(PREPARED, frame).renameTo(file(DECIDED, frame))) throw IOException("couldn't decide frame $frame")
        flushNames()
        clean()
    }

    override fun forgetPrepared() {
        framesOf(PREPARED).forEach { file(PREPARED, it).delete() }
    }

    private fun clean() {
        val decided = decidedFrame ?: return
        framesOf(DECIDED).filter { it < decided }.forEach { file(DECIDED, it).delete() }
        framesOf(PREPARED).filter { it <= decided }.forEach { file(PREPARED, it).delete() }
    }

    private fun write(target: File, bytes: ByteArray) {
        folder.mkdirs()
        if (!AtomicFiles.write(target, bytes)) throw IOException("couldn't keep ${target.name}")
        flushNames()
    }

    private fun flushNames() {
        runCatching { FileChannel.open(folder.toPath(), StandardOpenOption.READ).use { it.force(true) } }
    }

    private fun file(kind: String, frame: Long) = File(folder, "$kind$frame$SAVE")

    private fun framesOf(kind: String): List<Long> = folder.list().orEmpty()
        .filter { it.startsWith(kind) && it.endsWith(SAVE) }
        .mapNotNull { it.removePrefix(kind).removeSuffix(SAVE).toLongOrNull() }

    private companion object {
        const val PREPARED = "prepared-"
        const val DECIDED = "decided-"
        const val SAVE = ".sav"
    }
}
