package com.nendo.argosy.data.sync

import okhttp3.MediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import java.io.File
import java.io.RandomAccessFile

/**
 * A save's bytes on the way to RomM or into the cache. [InMemory] holds them. [Temporary] is a
 * file only its holder knows, which [moveTo] takes and [release] deletes. [Stored] is a file that
 * stays where it is, such as a cached copy, of which the first [Stored.length] bytes are the save.
 */
sealed class SaveBytes {
    abstract val size: Long

    /**
     * The bytes as a request body, readable once per request; a retry builds another.
     */
    abstract fun requestBody(type: MediaType?): RequestBody

    /**
     * Puts the bytes at [target], replacing what is there. A [Temporary] file is renamed there,
     * or copied and deleted when the rename fails; the others are copied.
     */
    abstract fun moveTo(target: File): Boolean

    /**
     * Deletes a [Temporary] file. Does nothing for the others.
     */
    open fun release() = Unit

    class InMemory(val data: ByteArray) : SaveBytes() {
        override val size: Long get() = data.size.toLong()
        override fun requestBody(type: MediaType?): RequestBody = data.toRequestBody(type)
        override fun moveTo(target: File): Boolean = runCatching { target.writeBytes(data) }.isSuccess
    }

    class Temporary(val file: File) : SaveBytes() {
        override val size: Long get() = file.length()
        override fun requestBody(type: MediaType?): RequestBody = file.asRequestBody(type)
        override fun moveTo(target: File): Boolean {
            if (file.renameTo(target)) return true
            val copied = runCatching { file.copyTo(target, overwrite = true) }.isSuccess
            file.delete()
            return copied
        }
        override fun release() {
            file.delete()
        }
    }

    class Stored(val file: File, val length: Long = file.length()) : SaveBytes() {
        override val size: Long get() = length
        override fun requestBody(type: MediaType?): RequestBody = FileRangeBody(file, length, type)
        override fun moveTo(target: File): Boolean = runCatching {
            RandomAccessFile(file, "r").use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(COPY_CHUNK)
                    var left = length
                    while (left > 0) {
                        val read = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                        if (read <= 0) error("${file.name} ended $left bytes early")
                        output.write(buffer, 0, read)
                        left -= read
                    }
                }
            }
        }.isSuccess
    }

    private class FileRangeBody(private val file: File, private val length: Long, private val type: MediaType?) : RequestBody() {
        override fun contentType(): MediaType? = type
        override fun contentLength(): Long = length
        override fun writeTo(sink: BufferedSink) {
            file.inputStream().source().use { source -> sink.write(source, length) }
        }
    }

    private companion object {
        const val COPY_CHUNK = 1 shl 20
    }
}
