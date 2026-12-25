package com.nendo.argosy.hardware

import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import com.nendo.argosy.util.Logger
import java.io.File
import java.io.FileDescriptor

/**
 * System settings for the LEDs, sent to a running [ScreenColorMain]. [put] is false while none runs.
 */
object LedSettingPipe {
    private const val TAG = "LedSettingPipe"
    private const val LINE_LIMIT = 512

    private var writer: FileDescriptor? = null

    @Synchronized
    fun open(pipe: File) {
        close()
        writer = try {
            Os.open(pipe.absolutePath, OsConstants.O_WRONLY or OsConstants.O_NONBLOCK, 0)
        } catch (e: ErrnoException) {
            Logger.warn(TAG, "LED pipe not opened: ${e.message}")
            null
        }
    }

    @Synchronized
    fun close() {
        writer?.let { runCatching { Os.close(it) } }
        writer = null
    }

    @Synchronized
    fun put(key: String, value: String): Boolean {
        val target = writer ?: return false
        val line = lineOf(key, value).takeIf { it.size <= LINE_LIMIT } ?: return false
        return try {
            Os.write(target, line, 0, line.size) == line.size
        } catch (e: ErrnoException) {
            Logger.debug(TAG, "LED pipe write failed: ${e.message}")
            false
        }
    }

    internal fun lineOf(key: String, value: String): ByteArray = "$key $value\n".toByteArray()

    internal fun lastValuesIn(text: String): Map<String, String> = text.lineSequence()
        .filter { ' ' in it }
        .associate { it.substringBefore(' ') to it.substringAfter(' ') }
}
