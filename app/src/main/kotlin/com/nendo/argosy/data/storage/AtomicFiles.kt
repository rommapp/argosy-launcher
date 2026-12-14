package com.nendo.argosy.data.storage

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Whole-file replacement that leaves [target] either as it was or holding the new bytes: the
 * bytes go to a sibling temporary file, are flushed to the device, and the temporary file is
 * renamed over [target]. A temporary file left by an earlier interrupted write is removed first.
 */
object AtomicFiles {
    const val TEMP_SUFFIX = ".argosy-tmp"

    fun write(target: File, data: ByteArray): Boolean = replace(target) { it.write(data) }

    fun copy(source: File, target: File): Boolean =
        source.inputStream().use { input -> replace(target) { input.copyTo(it) } }

    fun copy(source: InputStream, target: File): Boolean = replace(target) { source.copyTo(it) }

    fun tempOf(target: File): File = File(target.parentFile, ".${target.name}$TEMP_SUFFIX")

    private fun replace(target: File, fill: (FileOutputStream) -> Unit): Boolean {
        val temp = tempOf(target)
        temp.delete()
        return try {
            FileOutputStream(temp).use { out ->
                fill(out)
                out.fd.sync()
            }
            moveOver(temp, target)
        } catch (e: Exception) {
            temp.delete()
            throw e
        }
    }

    private fun moveOver(temp: File, target: File): Boolean {
        val moved = runCatching {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        }.isSuccess || temp.renameTo(target)
        if (!moved) temp.delete()
        return moved
    }
}
