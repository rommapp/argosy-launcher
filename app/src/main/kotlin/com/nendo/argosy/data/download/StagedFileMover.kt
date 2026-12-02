package com.nendo.argosy.data.download

import android.system.ErrnoException
import android.system.Os
import com.nendo.argosy.util.Logger
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val TAG = "StagedFileMover"
private const val COPY_BUFFER_SIZE = 256 * 1024

internal sealed interface PartialPlan {
    data object Recreate : PartialPlan
    data class Append(val from: Long) : PartialPlan
    data object VerifyComplete : PartialPlan
}

internal fun planPartial(existingBytes: Long, expectedBytes: Long): PartialPlan = when {
    existingBytes in 1 until expectedBytes -> PartialPlan.Append(existingBytes)
    existingBytes == expectedBytes && expectedBytes > 0L -> PartialPlan.VerifyComplete
    else -> PartialPlan.Recreate
}

internal fun renameInPlace(source: File, target: File): Boolean = try {
    Os.rename(source.absolutePath, target.absolutePath)
    true
} catch (e: ErrnoException) {
    Logger.info(TAG, "Rename refused, copying | ${source.name} errno=${e.errno}")
    false
}

internal class StagedFileMover(
    private val renameFile: (File, File) -> Boolean = ::renameInPlace
) {
    fun rename(source: File, target: File): Boolean {
        if (target.isDirectory) target.deleteRecursively()
        return renameFile(source, target)
    }

    suspend fun copyToPartial(source: File, partial: File, onBytes: (Long) -> Unit): Long? = try {
        val expected = source.length()
        val plan = planPartial(if (partial.isFile) partial.length() else 0L, expected)
        if (plan == PartialPlan.VerifyComplete && sameContent(source, partial)) {
            onBytes(expected)
            expected
        } else {
            val startAt = (plan as? PartialPlan.Append)?.from ?: 0L
            if (startAt == 0L && partial.exists() && !partial.delete()) {
                throw IOException("Could not replace ${partial.name}")
            }
            appendFrom(source, partial, startAt, onBytes)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Logger.warn(TAG, "Copy failed | file=${source.name}", e)
        null
    }

    fun promote(partial: File, target: File): Boolean {
        if (target.isDirectory) target.deleteRecursively()
        if (renameFile(partial, target)) return true
        return runCatching {
            partial.copyTo(target, overwrite = true)
            partial.delete()
            true
        }.getOrDefault(false)
    }

    private suspend fun appendFrom(source: File, partial: File, startAt: Long, onBytes: (Long) -> Unit): Long =
        FileOutputStream(partial, true).use { output ->
            FileInputStream(source).use { input ->
                input.channel.position(startAt)
                val buffer = ByteArray(COPY_BUFFER_SIZE)
                var written = startAt
                var read = input.read(buffer)
                while (read > 0) {
                    currentCoroutineContext().ensureActive()
                    output.write(buffer, 0, read)
                    written += read
                    onBytes(written)
                    read = input.read(buffer)
                }
                output.fd.sync()
                written
            }
        }

    private fun sameContent(first: File, second: File): Boolean =
        FileInputStream(first).use { left ->
            FileInputStream(second).use { right -> streamsMatch(left, right) }
        }

    private fun streamsMatch(left: InputStream, right: InputStream): Boolean {
        val leftBuffer = ByteArray(COPY_BUFFER_SIZE)
        val rightBuffer = ByteArray(COPY_BUFFER_SIZE)
        var count: Int
        do {
            count = fill(left, leftBuffer)
            if (count != fill(right, rightBuffer)) return false
            for (index in 0 until count) {
                if (leftBuffer[index] != rightBuffer[index]) return false
            }
        } while (count > 0)
        return true
    }

    private fun fill(stream: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val count = stream.read(buffer, total, buffer.size - total)
            if (count < 0) break
            total += count
        }
        return total
    }
}
